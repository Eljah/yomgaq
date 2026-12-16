package org.yomgaq.web;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.yomgaq.gis.*;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status.Profile;

/**
 * Single repair scenarios on the pedestrian graph. All affected paths can leave the radius of the
 * origin.
 */
public final class RepairAnalysis {
  static final ObjectMapper JSON = new ObjectMapper();

  record Segment(
      String id,
      List<String> reasons,
      int a,
      int b,
      double length,
      double lon,
      double lat,
      String kind,
      long way,
      int edges,
      double cost,
      List<Integer> edgeIds) {}

  public record Point(
      String id,
      List<String> reasons,
      int rank,
      double lon,
      double lat,
      String kind,
      long way,
      int edges,
      double length,
      double cost,
      long improved,
      long restored,
      double before,
      double after,
      double savedMeters,
      double score,
      List<Integer> repairEdges,
      int sourceVertex,
      int targetVertex) {}

  public record Result(
      String dataset,
      String profile,
      int radiusMeters,
      int candidates,
      long orderedPairs,
      long comparablePairs,
      double baseline,
      List<Point> points) {}

  static class Effect {
    long improved, restored;
    double before, after, saved;
    int start = -1, end = -1;
    double best = -1;

    void example(int a, int b, double gain) {
      if (gain > best) {
        start = a;
        end = b;
        best = gain;
      }
    }

    void merge(Effect e) {
      example(e.start, e.end, e.best);
      improved += e.improved;
      restored += e.restored;
      before += e.before;
      after += e.after;
      saved += e.saved;
    }
  }

  static String type(Graph.Edge e) {
    String reasons = String.join(" ", e.reasons());
    if (reasons.contains("steps_without") || e.kind().equals("steps")) return "steps";
    if (reasons.contains("incline_")) return "incline";
    if (reasons.contains("width_below")) return "width";
    if (reasons.contains("smoothness_") || reasons.contains("surface_requires")) return "surface";
    if (reasons.contains("kerb_not_flush") || reasons.contains("kerb_too_high")) return "kerb";
    return "unknown";
  }

  static List<Segment> segments(Graph graph, Map<String, Integer> entrances, JsonNode costs) {
    var eligible = new TreeMap<Integer, Graph.Edge>();
    var incident = new HashMap<Integer, List<Graph.Edge>>();
    for (var e : graph.edges) {
      if (!graph.allowed(e, Profile.WALK, false) || (!e.forward() && !e.backward())) continue;
      if (graph.allowed(e, Profile.POTENTIAL, false) && e.forward() != e.backward())
        throw new IllegalArgumentException(
            "Priority model requires a bidirectional POTENTIAL network");
      for (int v : new int[] {e.from(), e.to()})
        incident.computeIfAbsent(v, k -> new ArrayList<>()).add(e);
      if (e.forward()
          && e.backward()
          && !graph.allowed(e, Profile.POTENTIAL, false)
          && "way".equals(e.osmType())
          && !e.kind().endsWith("_connection")
          && !String.join(" ", e.reasons()).contains("physical_barrier:")
          && !e.reasons().contains("conveyor_or_escalator_not_wheelchair_path"))
        eligible.put(e.id(), e);
    }
    var doors = new HashSet<>(entrances.values());
    var list = new ArrayList<Segment>();
    while (!eligible.isEmpty()) {
      var first = eligible.pollFirstEntry().getValue();
      var reasons = new TreeSet<>(first.reasons());
      var edgeIds = new ArrayList<>(List.of(first.id()));
      var path = new LinkedList<Integer>(List.of(first.from(), first.to()));
      var lengths = new LinkedList<Double>(List.of(first.lengthM()));
      for (boolean left : new boolean[] {true, false}) {
        while (true) {
          int v = left ? path.getFirst() : path.getLast();
          var adj = incident.get(v);
          if (doors.contains(v) || adj.size() != 2) break;
          var next =
              adj.stream()
                  .filter(
                      e ->
                          eligible.containsKey(e.id())
                              && e.osmId() == first.osmId()
                              && type(e).equals(type(first)))
                  .findFirst()
                  .orElse(null);
          if (next == null) break;
          eligible.remove(next.id());
          edgeIds.add(next.id());
          reasons.addAll(next.reasons());
          int u = next.from() == v ? next.to() : next.from();
          if (left) {
            path.addFirst(u);
            lengths.addFirst(next.lengthM());
          } else {
            path.addLast(u);
            lengths.addLast(next.lengthM());
          }
        }
      }
      double len = lengths.stream().mapToDouble(x -> x).sum();
      if (path.getFirst().equals(path.getLast()) || len <= 0) continue;
      double offset = len / 2;
      int mid = 0;
      while (mid + 1 < lengths.size() && offset > lengths.get(mid)) offset -= lengths.get(mid++);
      var a = graph.vertices.get(path.get(mid));
      var b = graph.vertices.get(path.get(mid + 1));
      double t = offset / lengths.get(mid);
      String kind = type(first);
      var rate = costs.required(kind);
      double cost = rate.required(0).asDouble() + len * rate.required(1).asDouble();
      String id = first.osmId() + "-" + first.id();
      if (costs.path("overrides").has(id)) cost = costs.get("overrides").get(id).asDouble();
      if (!(cost > 0 && Double.isFinite(cost)))
        throw new IllegalArgumentException("Invalid price: " + kind);
      list.add(
          new Segment(
              id,
              List.copyOf(reasons),
              path.getFirst(),
              path.getLast(),
              len,
              a.lon() + (b.lon() - a.lon()) * t,
              a.lat() + (b.lat() - a.lat()) * t,
              kind,
              first.osmId(),
              lengths.size(),
              cost,
              List.copyOf(edgeIds)));
    }
    return list;
  }

  public static Result compute(
      Graph graph, Map<String, Integer> doors, JsonNode prices, String dataset) {
    return compute(graph, doors, prices, dataset, null);
  }

  // Preserve the origin until aggregation so a new household census needs no routing run.
  static Result compute(Graph graph, Map<String, Integer> doors, JsonNode prices,
      String dataset, java.io.DataOutputStream contributions) {
    var segments = segments(graph, doors, prices);
    var engine = new RasterAnalysisEngine(graph, doors);
    int[] comp = engine.network(Profile.POTENTIAL, false).componentByVertex();
    var windows = engine.windows().stream().filter(w -> !w.targets().isEmpty()).toList();
    var index = new HashMap<String, Integer>();
    for (int i = 0; i < windows.size(); i++) index.put(windows.get(i).source(), i);
    var endpoints =
        segments.stream()
            .flatMapToInt(s -> java.util.stream.IntStream.of(s.a, s.b))
            .distinct()
            .toArray();
    var pos = new HashMap<Integer, Integer>();
    for (int i = 0; i < endpoints.length; i++) pos.put(endpoints[i], i);
    var workers = ThreadLocal.withInitial(() -> engine.new CellSearch());
    record Row(int vertex, int[] targets, double[] walk, double[] access, double[] links) {}
    // Each source is routed once per profile. Symmetric radius membership ensures that
    // both rows exist for each pair. On the bidirectional accessible graph, a useful
    // repair endpoint must be closer than the original route at each respective end.
    var rows =
        windows.parallelStream()
            .map(
                w -> {
                  var links = new double[endpoints.length];
                  var access =
                      workers
                          .get()
                          .distances(Profile.POTENTIAL, w.source(), w.targets(), endpoints, links);
                  var walk =
                      workers
                          .get()
                          .distances(
                              Profile.WALK, w.source(), w.targets(), new int[0], new double[0]);
                  return new Row(
                      doors.get(w.source()),
                      w.targets().stream().mapToInt(index::get).toArray(),
                      walk,
                      access,
                      links);
                })
            .toList();
    record Cell(long pairs, long compared, double sum, Map<Integer, Effect> effects) {}
    var results =
        rows.parallelStream()
            .map(
                row -> {
                  int source = comp[row.vertex];
                  long compared = 0;
                  double sum = 0, longest = 0;
                  var counts = new HashMap<Integer, Integer>();
                  for (int j = 0; j < row.targets.length; j++) {
                    counts.merge(comp[rows.get(row.targets[j]).vertex], 1, Integer::sum);
                    double old = row.access[j], walk = row.walk[j];
                    if (Double.isFinite(old) && Double.isFinite(walk) && walk > 1e-6) {
                      compared++;
                      longest = Math.max(longest, old);
                      sum += old / walk;
                    }
                  }
                  var effects = new HashMap<Integer, Effect>();
                  for (int k = 0; k < segments.size(); k++) {
                    var s = segments.get(k);
                    int ca = comp[s.a], cb = comp[s.b];
                    if (source != ca && source != cb) continue;
                    if (ca != cb) {
                      int n = counts.getOrDefault(source == ca ? cb : ca, 0);
                      if (n > 0) {
                        var e = new Effect();
                        e.restored = n;
                        for (int t : row.targets)
                          if (comp[rows.get(t).vertex] == (source == ca ? cb : ca)) {
                            e.example(row.vertex, rows.get(t).vertex, 0);
                            break;
                          }
                        effects.put(k, e);
                      }
                      continue;
                    }
                    int a = pos.get(s.a), b = pos.get(s.b);
                    if (s.length + Math.min(row.links[a], row.links[b]) >= longest) continue;
                    for (int j = 0; j < row.targets.length; j++) {
                      double old = row.access[j], w = row.walk[j];
                      if (!(w > 1e-6 && Double.isFinite(w) && Double.isFinite(old))) continue;
                      var other = rows.get(row.targets[j]).links;
                      double improved =
                          s.length + Math.min(row.links[a] + other[b], row.links[b] + other[a]);
                      if (improved + 1e-6 < old) {
                        var effect = effects.computeIfAbsent(k, x -> new Effect());
                        effect.before += old / w;
                        effect.after += improved / w;
                        effect.saved += old - improved;
                        effect.improved++;
                        effect.example(row.vertex, rows.get(row.targets[j]).vertex, old - improved);
                      }
                    }
                  }
                  return new Cell(row.targets.length, compared, sum, effects);
                })
            .toList();
    workers.remove();
    long pairs = 0, compared = 0;
    double sum = 0;
    var total = new TreeMap<Integer, Effect>();
    int rowIndex = 0;
    for (var c : results) {
      if (contributions != null) {
        try {
          contributions.writeUTF(windows.get(rowIndex++).source());
          contributions.writeInt(c.effects.size());
          for (var entry : new TreeMap<>(c.effects).entrySet()) {
            var effect = entry.getValue();
            contributions.writeUTF(segments.get(entry.getKey()).id);
            contributions.writeLong(effect.restored);
            contributions.writeLong(effect.improved);
            contributions.writeDouble(effect.before);
            contributions.writeDouble(effect.after);
          }
        } catch (java.io.IOException ex) {
          throw new java.io.UncheckedIOException(ex);
        }
      }
      pairs += c.pairs;
      compared += c.compared;
      sum += c.sum;
      c.effects.forEach((k, v) -> total.computeIfAbsent(k, x -> new Effect()).merge(v));
    }
    var order = new ArrayList<>(total.keySet());
    order.sort(
        Comparator.<Integer>comparingDouble(
                k -> (total.get(k).before - total.get(k).after) / segments.get(k).cost)
            .reversed()
            .thenComparingDouble(k -> -total.get(k).restored / segments.get(k).cost));
    var points = new ArrayList<Point>();
    for (int k : order) {
      var s = segments.get(k);
      var e = total.get(k);
      long n = Math.max(1, e.improved);
      points.add(
          new Point(
              s.id,
              s.reasons,
              points.size() + 1,
              s.lon,
              s.lat,
              s.kind,
              s.way,
              s.edges,
              s.length,
              s.cost,
              e.improved,
              e.restored,
              e.before / n,
              e.after / n,
              e.saved,
              (e.before - e.after) / s.cost,
              s.edgeIds,
              e.start,
              e.end));
    }
    return new Result(
        dataset,
        "POTENTIAL",
        RasterAnalysisEngine.RADIUS_M,
        segments.size(),
        pairs,
        compared,
        sum / Math.max(1, compared),
        points);
  }

  public static void main(String[] args) throws Exception {
    Path report = Path.of(args[0]);
    var server = new ReportServer(report);
    var pool = new ForkJoinPool(Math.min(5, Runtime.getRuntime().availableProcessors()));
    Result result;
    try (var out = args.length < 4 ? null : new java.io.DataOutputStream(
        new java.io.BufferedOutputStream(new java.util.zip.GZIPOutputStream(
            Files.newOutputStream(Path.of(args[3])))))) {
      if (out != null) out.writeUTF("origins-v1/" + RasterTileService.fingerprint(report));
      result =
          pool.submit(
                  () ->
                      compute(
                          server.graph,
                          server.entrances,
                          JSON.readTree(Path.of(args[1]).toFile()),
                          RasterTileService.fingerprint(report), out))
              .get();
      if (out != null) out.writeUTF("");
    } finally {
      pool.shutdown();
    }
    JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), result);
    System.out.println(result.candidates + " candidates, " + result.points.size() + " beneficial");
  }
}
