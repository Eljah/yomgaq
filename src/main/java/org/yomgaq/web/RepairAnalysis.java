package org.yomgaq.web;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.yomgaq.gis.*;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status.Profile;

/**
 * Single repair scenarios on the pedestrian graph. All affected paths can leave their source cell.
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
      double cost) {}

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
      double score) {}

  public record Result(
      String dataset,
      String profile,
      int zoom,
      int cellPixels,
      int candidates,
      long orderedPairs,
      long comparablePairs,
      double baseline,
      List<Point> points) {}

  static class Effect {
    long improved, restored;
    double before, after, saved;

    void merge(Effect e) {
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
              cost));
    }
    return list;
  }

  public static Result compute(
      Graph graph, Map<String, Integer> doors, JsonNode prices, String dataset) {
    var segments = segments(graph, doors, prices);
    var engine = new RasterAnalysisEngine(graph, doors);
    int[] comp = engine.network(Profile.POTENTIAL, false).componentByVertex();
    var cells = new TreeMap<Long, List<String>>();
    for (String id : new TreeSet<>(doors.keySet())) {
      var v = graph.vertices.get(doors.get(id));
      var p = WebMercator.pixel(v.lon(), v.lat(), 13);
      cells
          .computeIfAbsent(((long) (p.x / 64) << 32) + (long) (p.y / 64), k -> new ArrayList<>())
          .add(id);
    }
    var endpoints =
        segments.stream()
            .flatMapToInt(s -> java.util.stream.IntStream.of(s.a, s.b))
            .distinct()
            .toArray();
    var pos = new HashMap<Integer, Integer>();
    for (int i = 0; i < endpoints.length; i++) pos.put(endpoints[i], i);
    var workers = ThreadLocal.withInitial(() -> engine.new CellSearch());
    record Cell(long pairs, long compared, double sum, Map<Integer, Effect> effects) {}
    var results =
        cells.values().parallelStream()
            .filter(c -> c.size() > 1)
            .map(
                ids -> {
                  int n = ids.size();
                  var counts = new HashMap<Integer, Integer>();
                  for (String id : ids) counts.merge(comp[doors.get(id)], 1, Integer::sum);
                  double[][] access = new double[n][],
                      walk = new double[n][],
                      links = new double[n][endpoints.length];
                  long compared = 0;
                  double sum = 0;
                  for (int i = 0; i < n; i++) {
                    access[i] =
                        workers
                            .get()
                            .distances(Profile.POTENTIAL, ids.get(i), ids, endpoints, links[i]);
                    walk[i] =
                        workers
                            .get()
                            .distances(Profile.WALK, ids.get(i), ids, new int[0], new double[0]);
                    for (int j = 0; j < n; j++)
                      if (Double.isFinite(access[i][j])
                          && Double.isFinite(walk[i][j])
                          && walk[i][j] > 1e-6) {
                        compared++;
                        sum += access[i][j] / walk[i][j];
                      }
                  }
                  var effects = new HashMap<Integer, Effect>();
                  for (int k = 0; k < segments.size(); k++) {
                    var s = segments.get(k);
                    int ca = comp[s.a], cb = comp[s.b];
                    if (!counts.containsKey(ca) || !counts.containsKey(cb)) continue;
                    var effect = new Effect();
                    if (ca != cb) effect.restored = 2L * counts.get(ca) * counts.get(cb);
                    else {
                      int a = pos.get(s.a), b = pos.get(s.b);
                      for (int i = 0; i < n; i++) {
                        if (!Double.isFinite(links[i][a]) && !Double.isFinite(links[i][b]))
                          continue;
                        for (int j = 0; j < n; j++) {
                          double old = access[i][j], w = walk[i][j];
                          if (!(w > 1e-6 && Double.isFinite(w) && Double.isFinite(old))) continue;
                          double improved =
                              s.length
                                  + Math.min(links[i][a] + links[j][b], links[i][b] + links[j][a]);
                          if (improved + 1e-6 < old) {
                            effect.before += old / w;
                            effect.after += improved / w;
                            effect.saved += old - improved;
                            effect.improved++;
                          }
                        }
                      }
                    }
                    if (effect.improved + effect.restored > 0) effects.put(k, effect);
                  }
                  return new Cell((long) n * (n - 1), compared, sum, effects);
                })
            .toList();
    workers.remove();
    long pairs = 0, compared = 0;
    double sum = 0;
    var total = new TreeMap<Integer, Effect>();
    for (var c : results) {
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
              (e.before - e.after) / s.cost));
    }
    return new Result(
        dataset,
        "POTENTIAL",
        13,
        64,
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
    try {
      result =
          pool.submit(
                  () ->
                      compute(
                          server.graph,
                          server.entrances,
                          JSON.readTree(Path.of(args[1]).toFile()),
                          RasterTileService.fingerprint(report)))
              .get();
    } finally {
      pool.shutdown();
    }
    JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), result);
    System.out.println(result.candidates + " candidates, " + result.points.size() + " beneficial");
  }
}
