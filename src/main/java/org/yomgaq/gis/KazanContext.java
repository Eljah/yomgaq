package org.yomgaq.gis;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.linemerge.LineMerger;
import org.locationtech.jts.operation.polygonize.Polygonizer;
import org.yomgaq.geo.*;
import org.yomgaq.osm.*;

/** Supplement the clipped graph report using the matching regional OSM snapshot. */
public final class KazanContext {
  static final ObjectMapper json = new ObjectMapper();
  static final GeometryFactory gf = Boundary.WGS84;
  static final Envelope frame = new Envelope(48.50, 49.75, 55.4, 56.16);

  static Geometry reservoir(OsmData d) {
    var box = gf.toGeometry(frame);
    List<Geometry> lines = new ArrayList<>();
    lines.add(box.getBoundary());
    var used = new HashSet<Long>();
    for (long id : new long[] {116061, 2101875}) {
      var r = Objects.requireNonNull(d.relations.get(id), "Regional reservoir relation " + id);
      for (var m : r.members()) {
        if (!m.type().equals("way") || !used.add(m.ref())) continue;
        var w = d.ways.get(m.ref());
        if (w == null) continue;
        var line = Geo.line(d, w);
        if (line != null && frame.intersects(line.getEnvelopeInternal()))
          lines.add(line.intersection(box));
      }
    }
    var polygonizer = new Polygonizer();
    polygonizer.add(gf.buildGeometry(lines).union());
    if (!polygonizer.getDangles().isEmpty() || !polygonizer.getCutEdges().isEmpty())
      throw new IllegalStateException("Unclosed shoreline inside frame");
    // Interior water samples distinguish wet faces from opposite banks and islands.
    var samples = List.of(Geo.point(48.98340, 55.62490), Geo.point(49.35706, 55.43253));
    var wet = new ArrayList<Polygon>();
    for (Object o : polygonizer.getPolygons()) {
      var p = (Polygon) o;
      if (samples.stream().anyMatch(p::covers)) wet.add(p);
    }
    if (wet.size() != 2 || wet.stream().anyMatch(p -> p.getArea() > .10))
      throw new IllegalStateException("Unexpected water extent");
    return gf.createMultiPolygon(wet.toArray(Polygon[]::new));
  }

  static String name(Map<String, String> t) {
    return t.getOrDefault("name:ru", t.getOrDefault("name", "")).strip();
  }

  static String tt(Map<String, String> t) {
    return t.getOrDefault("name:tt", t.getOrDefault("name:tt-Cyrl", "")).strip();
  }

  static void address(List<Object> out, Map<String, String> tags, Coordinate pos) {
    if (tags == null || pos == null) return;
    String num = tags.getOrDefault("addr:housenumber", "").strip();
    if (num.isEmpty()) return;
    var p = WebMercator.pixel(pos.x, pos.y, 19);
    out.add(
        List.of(
            Math.round(p.x),
            Math.round(p.y),
            num,
            tags.getOrDefault("addr:street", tags.getOrDefault("addr:place", ""))));
  }

  static JsonNode read(Path dir) throws java.io.IOException {
    var path = dir.resolve("context-extra.json.gz");
    if (!Files.isRegularFile(path)) path = Path.of("examples/kazan/context-extra.json.gz");
    if (!Files.isRegularFile(path)
        || !Files.isRegularFile(dir.resolve("graph.json.gz"))
        || !Files.isRegularFile(dir.resolve("entrance-index.json"))
        || !Files.isRegularFile(dir.resolve("summary.json"))) return null;
    try (var in = new java.util.zip.GZIPInputStream(Files.newInputStream(path))) {
      var node = json.readTree(in);
      return RasterTileService.fingerprint(dir).equals(node.path("dataset").asText()) ? node : null;
    }
  }

  public static void main(String[] args) throws Exception {
    var d = DataLoader.load(Path.of(args[0]));
    var report = Path.of(args[1]);
    var output = Path.of(args[2]);
    Files.createDirectories(output);
    var g = reservoir(d);
    System.out.println("Reservoir area " + g.getArea() + " points " + g.getNumPoints());
    var water = new ArrayList<Object>();
    water.add(
        Geo.feature(
            g,
            Map.of(
                "kind",
                "water",
                "name",
                "Куйбышевское водохранилище",
                "name:tt",
                "Куйбышев сусаклагычы")));
    var known = new TreeMap<String, Set<String>>();
    var wayIds = new TreeSet<Long>();
    RasterDrawing.features(
        report.resolve("osm-context.geojson"),
        f -> {
          var p = f.path("properties");
          long id = p.path("osmId").asLong();
          boolean rel = p.path("osmType").asText().equals("relation");
          if (p.path("kind").asText().equals("water")) {
            Geometry shape;
            try {
              shape = rel ? Boundary.relationGeometry(d, id) : Geo.polygon(d, d.ways.get(id));
            } catch (IllegalArgumentException ex) {
              return;
            }
            if (shape != null && !shape.isEmpty() && frame.contains(shape.getEnvelopeInternal()))
              water.add(Geo.feature(shape, Map.of("kind", "water", "id", p.path("id").asText())));
          }
          if (rel || !p.path("kind").asText().equals("highway")) return;
          var w = d.ways.get(id);
          if (w == null) return;
          var tags = w.tags();
          String ru = name(tags), tt = tt(tags);
          if (ru.isEmpty() && tt.isEmpty()) return;
          wayIds.add(id);
          if (!tt.isEmpty() && !ru.isEmpty())
            known.computeIfAbsent(ru, k -> new TreeSet<>()).add(tt);
        });
    var names = new TreeMap<String, String>();
    var mergers = new TreeMap<String, LineMerger>();
    var addresses = new ArrayList<Object>();
    for (long id : wayIds) {
      var w = d.ways.get(id);
      var tags = w.tags();
      String ru = name(tags), tt = tt(tags);
      if (tt.isEmpty() && known.containsKey(ru) && known.get(ru).size() == 1)
        tt = known.get(ru).iterator().next();
      if (ru.equals(tt)) tt = "";
      String label = tt + "\n" + ru;
      names.put("way:" + id, label);
      int rank =
          switch (tags.getOrDefault("highway", "")) {
            case "primary", "secondary", "trunk", "motorway", "tertiary" -> 0;
            case "residential", "unclassified", "pedestrian", "living_street" -> 1;
            default -> 2;
          };
      var line = Geo.line(d, w);
      if (line != null) mergers.computeIfAbsent(rank + label, k -> new LineMerger()).add(line);
    }
    var streets = new ArrayList<Object>();
    for (var entry : mergers.entrySet()) {
      for (Object o : entry.getValue().getMergedLineStrings()) {
        var line = (LineString) o;
        var coords = new ArrayList<Integer>();
        for (var c : line.getCoordinates()) {
          var p = WebMercator.pixel(c.x, c.y, 19);
          coords.add((int) Math.round(p.x));
          coords.add((int) Math.round(p.y));
        }
        streets.add(List.of(entry.getKey().charAt(0) - '0', entry.getKey().substring(1), coords));
      }
    }
    RasterDrawing.features(
        report.resolve("buildings.geojson"),
        f -> {
          var id = f.path("properties").path("osmId").asText().split(":");
          if (id.length != 2) return;
          long key = Long.parseLong(id[1]);
          var tags = id[0].equals("way") ? d.ways.get(key).tags() : d.relations.get(key).tags();
          if (!tags.containsKey("addr:housenumber")) return;
          var geom = RasterDrawing.projectedGeometry(f.path("geometry"));
          if (geom == null || geom.isEmpty()) return;
          var point = geom.getInteriorPoint().getCoordinate();
          address(addresses, tags, WebMercator.unproject(point.x, point.y));
        });
    var city =
        org.locationtech.jts.geom.prep.PreparedGeometryFactory.prepare(
            Boundary.build(d, 367666L).geometry());
    for (var n : d.nodes.values())
      if (n.tags() != null
          && n.tags().containsKey("addr:housenumber")
          && city.covers(Geo.point(n.lon(), n.lat())))
        address(addresses, n.tags(), new Coordinate(n.lon(), n.lat()));
    System.out.println(
        "Water "
            + water.size()
            + " streets "
            + names.size()
            + " bilingual "
            + names.values().stream().filter(x -> !x.startsWith("\n")).count()
            + " addresses "
            + addresses.size());
    var result =
        Map.of(
            "dataset",
            RasterTileService.fingerprint(report),
            "water",
            water,
            "names",
            names,
            "streets",
            streets,
            "addresses",
            addresses);
    try (var stream =
        new GZIPOutputStream(Files.newOutputStream(output.resolve("context-extra.json.gz")))) {
      json.writeValue(stream, result);
    }
  }
}
