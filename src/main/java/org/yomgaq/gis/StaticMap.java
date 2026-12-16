package org.yomgaq.gis;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/** Build a portable map with local OSM geometry and a directory of immutable tile packs. */
public final class StaticMap {
  static final ObjectMapper JSON = new ObjectMapper();

  static int style(JsonNode p) {
    String sub = p.path("subtype").asText();
    return switch (p.path("kind").asText()) {
      case "water", "waterway" -> 2;
      case "natural", "landuse" ->
          switch (sub) {
            case "water", "reservoir", "basin" -> 2;
            case "wood",
                "forest",
                "grass",
                "meadow",
                "village_green",
                "scrub",
                "grassland",
                "allotments" ->
                1;
            default -> 0;
          };
      case "railway" -> 4;
      case "highway" ->
          switch (sub) {
            case "footway", "path", "cycleway", "steps", "bridleway", "track" -> 5;
            case "service", "living_street" -> 6;
            case "primary", "secondary", "motorway", "trunk", "tertiary" -> 8;
            default -> 7;
          };
      default -> 0;
    };
  }

  static void geometry(DataOutputStream out, JsonNode g, int style, String label)
      throws IOException {
    String type = g.path("type").asText();
    var coords = g.path("coordinates");
    if (type.equals("GeometryCollection")) {
      for (var child : g.path("geometries")) geometry(out, child, style, label);
    } else if (type.startsWith("Multi")) {
      for (var c : coords) write(out, c, type.equals("MultiPolygon"), style, label);
    } else if (type.equals("Polygon") || type.equals("LineString"))
      write(out, coords, type.equals("Polygon"), style, label);
  }

  static void write(DataOutputStream out, JsonNode coords, boolean area, int style, String label)
      throws IOException {
    if (style == 0) return;
    out.writeByte(style + (area ? 16 : 0));
    var bytes = label.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    out.writeShort(bytes.length);
    out.write(bytes);
    out.writeInt(area ? coords.size() : 1);
    for (int i = 0; i < (area ? coords.size() : 1); i++) {
      var ring = area ? coords.get(i) : coords;
      out.writeInt(ring.size());
      int x = 0, y = 0;
      for (var pt : ring) {
        var p = WebMercator.pixel(pt.get(0).asDouble(), pt.get(1).asDouble(), 19);
        int a = (int) Math.round(p.x), b = (int) Math.round(p.y);
        delta(out, a - x);
        delta(out, b - y);
        x = a;
        y = b;
      }
    }
  }

  static void delta(DataOutput out, int d) throws IOException {
    int v = (d << 1) ^ (d >> 31);
    while (v >= 128) {
      out.writeByte(128 | (v & 127));
      v >>>= 7;
    }
    out.writeByte(v);
  }

  static String directory(Path dir) throws IOException {
    var blocks = new TreeMap<String, List<Object>>();
    try (var files = Files.list(dir)) {
      for (Path path : files.filter(p -> p.toString().endsWith(".bin")).sorted().toList()) {
        String name = path.getFileName().toString();
        try (var file = new RandomAccessFile(path.toFile(), "r")) {
          long first = -1, last = -1;
          while (file.getFilePointer() < file.length()) {
            long key = ((long) file.readInt() << 20) + file.readInt();
            if (key <= last) throw new IOException("Unsorted " + path);
            if (first < 0) first = key;
            last = key;
            int n = file.readInt();
            file.seek(file.getFilePointer() + n);
          }
          blocks
              .computeIfAbsent(
                  Integer.valueOf(name.substring(1, 3)).toString(), k -> new ArrayList<>())
              .add(List.of(first, last, name));
        }
      }
    }
    return JSON.writeValueAsString(blocks);
  }

  // Pages keeps content-addressed gzip streams separate. The portable HTML embeds the same bytes.
  private static String asset(Path pages, String key, byte[] bytes) throws IOException {
    if (pages == null) return Base64.getEncoder().encodeToString(bytes);
    String name = key + "-" + UUID.nameUUIDFromBytes(bytes) + ".bin";
    Files.write(pages.resolve(name), bytes);
    return "./" + name;
  }

  private static byte[] compressed(Object value) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var out = new GZIPOutputStream(bytes)) {
      JSON.writeValue(out, value);
    }
    return bytes.toByteArray();
  }

  public static void main(String[] args) throws Exception {
    Path report = Path.of(args[0]),
        dest = Path.of(args[1]),
        vendor = Path.of("src/main/resources/web/vendor/leaflet");
    String dataset = RasterTileService.fingerprint(report);
    var data = RepairLayer.read(report);
    if (data == null) throw new IOException("Run priorities first");
    var dir = Path.of("examples/kazan");
    var extra = KazanContext.read(report);
    if (extra == null) throw new IOException("Run KazanContext for this dataset");
    JsonNode heat;
    try (var in =
        new java.util.zip.GZIPInputStream(
            Files.newInputStream(dir.resolve("entrance-windows.json.gz")))) {
      heat = JSON.readTree(in);
    }
    if (!dataset.equals(heat.path("dataset").asText())
        || heat.path("radiusMeters").asInt() != RasterAnalysisEngine.RADIUS_M
        || data.path("radiusMeters").asInt() != RasterAnalysisEngine.RADIUS_M)
      throw new IOException("Window dataset mismatch");
    var points = heat.required("points");
    long pairs = 0, comparable = 0;
    for (var point : points) {
      pairs += point.get("POTENTIAL").get("orderedPairs").asLong();
      comparable += point.get("POTENTIAL").get("disabilityToWalkPairs").asLong();
    }
    if (pairs != data.required("orderedPairs").asLong()
        || comparable != data.required("comparablePairs").asLong())
      throw new IOException("Priority and heatmap windows disagree");
    JsonNode details;
    try (var in =
        new java.util.zip.GZIPInputStream(
            Files.newInputStream(dir.resolve("map-details.json.gz")))) {
      details = JSON.readTree(in);
    }
    if (!dataset.equals(details.required("dataset").asText())
        || points.size() != details.required("info").size())
      throw new IOException("Entrance dataset mismatch");
    for (var point : points)
      details.required("info").required(point.get("id").asText()).required(12);
    for (var repair : data.required("points"))
      details.required("routes").required(repair.required("id").asText());
    Path pages = args.length > 2 ? Files.createDirectories(Path.of(args[2])) : null;
    var metricData = new LinkedHashMap<String, JsonNode>();
    metricData.put("streets", extra.required("streets"));
    metricData.put("points", points);
    var labels = compressed(metricData);
    String catalog = "null";
    byte[] webLabels = labels;
    if (pages != null && args.length > 3) {
      Path dirPacks = Path.of(args[3]);
      var index = JSON.readTree(dirPacks.resolve("catalog.json").toFile());
      var coordinates = JSON.readTree(dirPacks.resolve("positions.json").toFile());
      String hash =
          UUID.nameUUIDFromBytes(Files.readAllBytes(dir.resolve("entrance-windows.json.gz")))
              .toString();
      if (!index.required("windows").asText().equals(hash) || coordinates.size() != points.size())
        throw new IOException("Mismatched heat pyramid");
      for (var file : index.required("parts"))
        if (!Files.exists(pages.resolve(file.asText()))) throw new IOException(file.asText());
      for (var channel : index.required("channels"))
        for (var pack : channel)
          if (!Files.exists(pages.resolve(pack.get(0).asText())))
            throw new IOException(pack.get(0).asText());
      metricData.put("points", coordinates);
      webLabels = compressed(metricData);
      catalog = JSON.writeValueAsString(index);
    }
    var weights = RepairLayer.residents(report,data);
    var properties = compressed(details);
    var addresses = compressed(extra.get("addresses"));
    var geo = new ByteArrayOutputStream();
    var paths = new ByteArrayOutputStream();
    try (var out = new DataOutputStream(new GZIPOutputStream(geo));
        var fine = new DataOutputStream(new GZIPOutputStream(paths))) {
      var waterIds = new HashSet<String>();
      for (var feature : extra.get("water")) {
        geometry(out, feature.get("geometry"), 2, "");
        waterIds.add(feature.path("properties").path("id").asText());
      }
      RasterDrawing.features(
          report.resolve("osm-context.geojson"),
          f -> {
            var p = f.path("properties");
            int s = style(p);
            if (s == 2 && waterIds.contains(p.path("id").asText())) return;
            geometry(s == 5 ? fine : out, f.path("geometry"), s, "");
          });
      RasterDrawing.features(
          report.resolve("buildings.geojson"), f -> geometry(out, f.path("geometry"), 3, ""));
    }
    String html =
        Files.readString(Path.of("static-map/template.html"))
            .replace(
                "@@WORDMARK@@",
                Files.readString(vendor.resolve("../../yomgaq.svg"))
                    .replace("#103f3c", "#f5faef")
                    .replace("#cc551a", "#ffae66"))
            .replace(
                "@@ICON@@",
                Base64.getEncoder()
                    .encodeToString(Files.readAllBytes(vendor.resolve("../../favicon.svg"))))
            .replace("@@OVERLAYS@@", Files.readString(Path.of("static-map/overlays.js")))
            .replace("@@HYBRID@@", Files.readString(Path.of("static-map/hybrid.js")))
            .replace("@@GUIDE@@", Files.readString(Path.of("static-map/guide.js")))
            .replace("@@CSS@@", Files.readString(vendor.resolve("leaflet.css")))
            .replace("@@LIB@@", Files.readString(vendor.resolve("leaflet.js")))
            .replace("@@LICENSE@@", Files.readString(vendor.resolve("LICENSE")))
            .replace("@@BLOCKS@@", directory(Path.of("tiles", dataset)))
            .replace("@@REPAIRS@@", JSON.writeValueAsString(data).replace("<", "\\u003c"))
            .replace("@@DATASET@@", dataset)
            .replace("\r\n", "\n");
    Files.createDirectories(dest.toAbsolutePath().getParent());
    for (Path output : pages == null ? List.of(dest) : List.of(dest, pages.resolve("index.html"))) {
      Path folder = output.equals(dest) ? null : pages;
      String page =
          html.replace("@@RESIDENTS@@", weights == null ? "" : asset(folder, "residents", compressed(weights)))
              .replace("@@CATALOG@@", folder == null ? "null" : catalog)
              .replace("@@METRIC@@", asset(folder, "metrics", folder == null ? labels : webLabels))
              .replace("@@GEOMETRY@@", asset(folder, "base", geo.toByteArray()))
              .replace("@@PATHS@@", asset(folder, "paths", paths.toByteArray()))
              .replace("@@ADDRESSES@@", asset(folder, "addresses", addresses))
              .replace("@@DETAILS@@", asset(folder, "details", properties));
      Files.writeString(output, page);
      System.out.println(output + " bytes " + Files.size(output));
    }
  }
}
