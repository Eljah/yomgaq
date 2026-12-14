package org.yomgaq.web;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;
import org.yomgaq.gis.RasterTileService;
import org.yomgaq.graph.*;
import org.yomgaq.graph.Status.Profile;

/** Portable map supplements. All IDs refer to the exact graph in the report. */
public final class MapDetails {
  static final ObjectMapper JSON = new ObjectMapper();

  static List<Integer> xy(Graph g, int id) {
    var v = g.vertices.get(id);
    return List.of((int) Math.round(v.lat() * 1e6), (int) Math.round(v.lon() * 1e6));
  }

  static List<Integer> line(Graph g, List<Integer> ids) {
    var result = new ArrayList<Integer>();
    int x = 0, y = 0;
    for (int id : ids) {
      var q = xy(g, id);
      result.add(q.get(0) - x);
      result.add(q.get(1) - y);
      x = q.get(0);
      y = q.get(1);
    }
    return result;
  }

  static Map<String, Object> comparison(Graph graph, JsonNode point) {
    int a = point.required("sourceVertex").asInt(), b = point.required("targetVertex").asInt();
    var old = graph.route(a, b, Profile.POTENTIAL, false, Double.POSITIVE_INFINITY);
    var edges = new ArrayList<Graph.Edge>();
    var fix = new ArrayList<List<Integer>>();
    Graph.Route next;
    // Private export graph only. Reopen exactly one candidate, restoring it even on failure.
    try {
      for (var id : point.required("repairEdges")) {
        var e = graph.edges.get(id.asInt());
        edges.add(e);
        fix.add(line(graph, List.of(e.from(), e.to())));
        graph.edges.set(
            e.id(),
            new Graph.Edge(
                e.id(),
                e.from(),
                e.to(),
                e.lengthM(),
                Status.CONFIRMED,
                e.walkAllowed(),
                e.forward(),
                e.backward(),
                e.kind(),
                e.osmType(),
                e.osmId(),
                e.reasons()));
      }
      next = graph.route(a, b, Profile.POTENTIAL, false, Double.POSITIVE_INFINITY);
    } finally {
      for (var e : edges) graph.edges.set(e.id(), e);
    }
    if (next == null
        || (old == null) != (point.required("restored").asLong() > 0)
        || (old != null && old.distanceM() <= next.distanceM() + 1e-6)
        || edges.stream().anyMatch(e -> !next.edgeIds().contains(e.id())))
      throw new IllegalStateException(
          point.get("id").asText()
              + " "
              + (old == null ? "none" : old.distanceM())
              + " "
              + (next == null ? "none" : next.distanceM())
              + " "
              + edges);
    return Map.of(
        "before",
        old == null ? List.of() : line(graph, old.vertexIds()),
        "after",
        line(graph, next.vertexIds()),
        "oldM",
        old == null ? -1 : Math.round(old.distanceM()),
        "newM",
        Math.round(next.distanceM()),
        "fix",
        fix);
  }

  static Map<String, Object> unions(Graph g, Map<String, Integer> doors, Profile p) {
    int[] walk = g.components(p, false), ride = g.components(p, true);
    var groups = new TreeMap<Integer, Map<Integer, Integer>>();
    for (int v : doors.values())
      groups.computeIfAbsent(ride[v], k -> new TreeMap<>()).merge(walk[v], 1, Integer::sum);
    groups.values().removeIf(m -> m.size() < 2);
    var main = new HashMap<Integer, Integer>();
    var sizes = new HashMap<Integer, Integer>();
    for (var e : groups.entrySet()) {
      main.put(
          e.getKey(),
          Collections.max(e.getValue().entrySet(), Map.Entry.comparingByValue()).getKey());
      sizes.put(e.getKey(), e.getValue().values().stream().mapToInt(Integer::intValue).sum());
    }
    var members = new TreeMap<String, List<Integer>>();
    int gained = 0;
    for (var d : doors.entrySet()) {
      int v = d.getValue(), c = ride[v], w = walk[v];
      if (!groups.containsKey(c)) continue;
      boolean core = main.get(c) == w;
      if (!core) gained++;
      members.put(d.getKey(), List.of(w, c, groups.get(c).get(w), sizes.get(c), core ? 1 : 0));
    }
    var stops = new TreeMap<Integer, List<Integer>>();
    for (var e : g.edges) {
      if (!e.kind().equals("transit")
          || !g.allowed(e, p, true)
          || e.lengthM() != 0
          || ride[e.from()] != ride[e.to()]) continue;
      int v = g.vertices.get(e.from()).level().startsWith("vehicle:") ? e.to() : e.from();
      if (groups.containsKey(ride[v]) && groups.get(ride[v]).containsKey(walk[v]))
        stops.put(v, xy(g, v));
    }
    int clusters = groups.values().stream().mapToInt(Map::size).sum();
    System.out.println(
        p
            + " clusters="
            + clusters
            + " groups="
            + groups.size()
            + " members="
            + members.size()
            + " gained="
            + gained
            + " stops="
            + stops.size());
    return Map.of(
        "members",
        members,
        "stops",
        stops.values(),
        "groups",
        groups.size(),
        "clusters",
        clusters,
        "gained",
        gained);
  }

  public static void main(String[] args) throws Exception {
    var dir = Path.of(args[0]);
    var server = new ReportServer(dir);
    var graph = server.graph;
    var info = new TreeMap<String, Object>();
    var connectors = new HashMap<Integer, Graph.Edge>();
    for (var e : graph.edges)
      if (e.kind().equals("entrance_connection")) connectors.put(e.from(), e);
    for (var f : JSON.readTree(dir.resolve("entrances.geojson").toFile()).required("features")) {
      var props = f.get("properties");
      String id = props.required("id").asText();
      var e = connectors.get(server.entrances.get(id));
      var roads = new TreeSet<Integer>();
      if (e != null)
        for (var arc : graph.outgoing.get(e.to())) {
          var link = graph.edges.get(arc.edge());
          if (link.osmType().equals("way") && !link.kind().endsWith("_connection"))
            roads.add(link.id());
        }
      info.put(
          id,
          List.of(
              props.path("address").asText(""),
              props.path("connection").asText(),
              props.path("status").asText(),
              props.path("connectionDistanceM").asDouble(),
              e == null ? -1 : e.id(),
              roads,
              props.path("buildingIds"),
              e == null ? List.of() : xy(graph, e.to()),
              props.path("district").asText(""),
              props.path("buildingAssociation").asText(""),
              props.required("connectedStrict").asBoolean(),
              props.required("connectedPotential").asBoolean(),
              props.required("connectedAssisted").asBoolean()));
    }
    if (!info.keySet().equals(server.entrances.keySet()))
      throw new IllegalStateException("Door mismatch");
    var transit = new TreeMap<String, Object>();
    for (var p : Profile.values()) transit.put(p.name(), unions(graph, server.entrances, p));
    var rank = JSON.readTree(Path.of(args[1]).toFile());
    var dataset = RasterTileService.fingerprint(dir);
    if (!dataset.equals(rank.path("dataset").asText()))
      throw new IllegalStateException("Report mismatch");
    var routes = new TreeMap<String, Object>();
    var nearby = new STRtree();
    for (var edge : graph.edges)
      if (graph.allowed(edge, Profile.POTENTIAL, false)) {
        var a = graph.vertices.get(edge.from());
        var b = graph.vertices.get(edge.to());
        nearby.insert(new Envelope(a.lon(), b.lon(), a.lat(), b.lat()), edge);
      }
    for (var point : rank.required("points")) {
      var view = new LinkedHashMap<>(comparison(graph, point));
      double lon = point.get("lon").asDouble(), lat = point.get("lat").asDouble();
      double dy = 135.0 / 111320, dx = dy / Math.cos(Math.toRadians(lat));
      var network = new ArrayList<List<Integer>>();
      var box = new Envelope(lon - dx, lon + dx, lat - dy, lat + dy);
      for (var id : point.required("repairEdges")) {
        var e = graph.edges.get(id.asInt());
        for (int i : new int[] {e.from(), e.to()}) {
          var v = graph.vertices.get(i);
          box.expandToInclude(
              new Envelope(v.lon() - dx / 3, v.lon() + dx / 3, v.lat() - dy / 3, v.lat() + dy / 3));
        }
      }
      for (Object hit : nearby.query(box)) {
        var edge = (Graph.Edge) hit;
        network.add(line(graph, List.of(edge.from(), edge.to())));
      }
      view.put("network", network);
      routes.put(point.get("id").asText(), view);
    }
    try (var out = new GZIPOutputStream(Files.newOutputStream(Path.of(args[2])))) {
      JSON.writeValue(
          out,
          Map.of(
              "dataset",
              dataset,
              "snapshot",
              JSON.readTree(dir.resolve("summary.json").toFile()).get("snapshot"),
              "info",
              info,
              "routes",
              routes,
              "transit",
              transit));
    }
    System.out.println(routes.size() + " comparisons verified");
  }
}
