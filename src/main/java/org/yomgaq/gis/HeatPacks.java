package org.yomgaq.gis;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Independently cacheable PNG packets and spatially sorted full-resolution statistics. */
public final class HeatPacks {
  record Entry(int z, int x, int y, Path path) {}

  static long morton(int x, int y) {
    long code = 0;
    for (int i = 0; i < 23; i++)
      code |= ((long) ((x >> i) & 1) << 2 * i) | ((long) ((y >> i) & 1) << (2 * i + 1));
    return code;
  }

  static String store(Path folder, String category, byte[] bytes) throws IOException {
    String name = category + "-" + UUID.nameUUIDFromBytes(bytes) + ".bin";
    Files.write(folder.resolve(name), bytes);
    return "./" + name;
  }

  static List<Path> children(Path folder) throws IOException {
    try (var files = Files.list(folder)) {
      return files.sorted().toList();
    }
  }

  static void flush(
      Path folder, List<Object> packs, List<Integer> keys, ByteArrayOutputStream bytes)
      throws IOException {
    if (keys.isEmpty()) return;
    packs.add(List.of(store(folder, "heat", bytes.toByteArray()), List.copyOf(keys)));
    keys.clear();
    bytes.reset();
  }

  public static void main(String[] args) throws Exception {
    var root = Path.of(args[0]);
    var folder = Files.createDirectories(Path.of(args[1]));
    var manifest = new TreeMap<String, Object>();
    int count = 0;
    var input = Path.of("examples/kazan/entrance-windows.json.gz");
    String fingerprint = UUID.nameUUIDFromBytes(Files.readAllBytes(input)).toString();
    if (!fingerprint.equals(Files.readString(root.resolve("windows.id"))))
      throw new IOException("Rebuild the complete pyramid for these entrance windows");
    for (var channel : children(root)) {
      if (!Files.isDirectory(channel)) continue;
      List<Object> packs = new ArrayList<>();
      manifest.put(channel.getFileName().toString(), packs);
      var bytes = new ByteArrayOutputStream();
      var out = new DataOutputStream(bytes);
      List<Integer> keys = new ArrayList<>();
      for (var level :
          children(channel).stream()
              .sorted(Comparator.comparingInt(f -> Integer.parseInt(f.getFileName().toString())))
              .toList()) {
        int z = Integer.parseInt(level.getFileName().toString());
        if (z >= 13) flush(folder, packs, keys, bytes);
        List<Entry> tiles = new ArrayList<>();
        for (var tile : children(level)) {
          String[] pair = tile.getFileName().toString().replace(".png", "").split("-");
          tiles.add(new Entry(z, Integer.parseInt(pair[0]), Integer.parseInt(pair[1]), tile));
        }
        tiles.sort(Comparator.comparingLong(e -> morton(e.x, e.y)));
        for (var tile : tiles) {
          var png = Files.readAllBytes(tile.path);
          if (bytes.size() + png.length > (z == 14 ? 950000 : 380000))
            flush(folder, packs, keys, bytes);
          int key = (z - 9) * 268435456 + tile.x * 16384 + tile.y;
          keys.add(key);
          out.writeInt(key);
          out.writeInt(png.length);
          out.write(png);
          count++;
        }
      }
      flush(folder, packs, keys, bytes);
    }
    var stats = new ArrayList<JsonNode>();
    try (var in = new GZIPInputStream(Files.newInputStream(input))) {
      StaticMap.JSON.readTree(in).required("points").forEach(stats::add);
    }
    stats.sort(
        Comparator.comparingLong(
            p -> {
              var s = HeatPyramid.source(p);
              return morton((int) s.x(), (int) s.y());
            }));
    var parts = new ArrayList<String>();
    var rows = StaticMap.JSON.createArrayNode();
    for (int start = 0; start < stats.size(); start += 1000) {
      var bytes = new ByteArrayOutputStream();
      var group = stats.subList(start, Math.min(start + 1000, stats.size()));
      for (var p : group) {
        var stub = rows.addObject();
        for (var k : List.of("id", "lat", "lon")) stub.set(k, p.required(k));
        stub.put("part", parts.size());
      }
      try (var z = new GZIPOutputStream(bytes)) {
        StaticMap.JSON.writeValue(z, group);
      }
      parts.add(store(folder, "values", bytes.toByteArray()));
    }
    var catalog = new TreeMap<String, Object>();
    catalog.put("parts", parts);
    catalog.put("channels", manifest);
    catalog.put("windows", fingerprint);
    StaticMap.JSON.writeValue(root.resolveSibling("catalog.json").toFile(), catalog);
    StaticMap.JSON.writeValue(root.resolveSibling("positions.json").toFile(), rows);
    System.out.println(count + " tiles, " + children(folder).size() + " assets");
  }
}
