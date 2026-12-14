package org.yomgaq.web;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.LongAdder;
import java.util.zip.*;
import org.locationtech.jts.geom.Coordinate;
import org.yomgaq.gis.*;
import org.yomgaq.graph.Status.Profile;

public class TileExport {
  record Tile(int x, int y) {}

  public static void main(String[] args) throws Exception {
    if (args.length != 2) throw new IllegalArgumentException("TileExport REPORT OUTPUT_PARENT");
    Path destination = Path.of(args[1]).resolve(RasterTileService.fingerprint(Path.of(args[0])));
    Files.createDirectories(destination.getParent());
    Files.createDirectory(destination);
    var server = new ReportServer(Path.of(args[0]));
    var graph = server.graph;
    var engine = new RasterAnalysisEngine(graph, server.entrances);
    var renderer = new AnalysisTileRenderer(graph, server.entrances);
    var root = Files.createTempDirectory("yomgaq-export");
    javax.imageio.ImageIO.setUseCache(false);
    var blank =
        renderer.elbow(
            new RasterAnalysisEngine.TileMetrics(12, 0, 0, 64, List.of(), Map.of()), "elbow_walk");
    Files.createDirectories(root);
    Files.write(destination.resolve("blank.png"), blank);
    {
      var networks = new RasterAnalysisEngine.Network[8];
      for (int i = 0; i < 8; i++) networks[i] = engine.network(PROFILES[i % 4], i >= 4);
      for (int zoom = 9; zoom <= 19; zoom++) {
        int z = zoom;
        var points = new Coordinate[graph.vertices.size()];
        for (var v : graph.vertices) points[v.id()] = WebMercator.pixel(v.lon(), v.lat(), z);
        var tiles = new HashSet<Tile>();
        for (int i : server.entrances.values()) add(tiles, points[i].x, points[i].y, 8);
        // Every point is within 48 pixels of a sample. The extra eight cover the render margin.
        for (var e : graph.edges)
          if (graph.allowed(e, Profile.WALK, true)) {
            var a = points[e.from()];
            var b = points[e.to()];
            int steps = Math.max(1, (int) Math.ceil(a.distance(b) / 96));
            for (int k = 0; k <= steps; k++)
              add(tiles, a.x + (b.x - a.x) * k / steps, a.y + (b.y - a.y) * k / steps, 56);
          }
        var sorted =
            tiles.stream()
                .sorted(Comparator.comparingInt(Tile::x).thenComparingInt(Tile::y))
                .toList();
        try (var parts = new Parts(destination, z)) {
          for (int start = 0; start < sorted.size(); start += 512) {
            var batch = sorted.subList(start, Math.min(start + 512, sorted.size()));
            var data =
                batch.parallelStream()
                    .map(
                        t -> {
                          try {
                            return encode(renderer, networks, z, t);
                          } catch (IOException e) {
                            throw new UncheckedIOException(e);
                          }
                        })
                    .toList();
            for (int j = 0; j < data.size(); j++)
              if (data.get(j) != null) parts.add(batch.get(j), data.get(j));
            System.out.println(z + " " + (start + batch.size()) + "/" + sorted.size());
          }
        }
      }
    }
    try (var stats = Files.newBufferedWriter(destination.resolve("indices.txt"))) {
      for (var profile : List.of(Profile.POTENTIAL, Profile.STRICT, Profile.ASSISTED)) {
        for (int size : new int[] {64, 128, 32}) {
          Files.createDirectories(root.resolve(profile + "/" + size));
          for (int zoom = 12; zoom <= 19; zoom++) {
            int z = zoom;
            var seen = new HashSet<Tile>();
            var tiles = new HashSet<Tile>();
            for (int i : server.entrances.values()) {
              var v = graph.vertices.get(i);
              var p = WebMercator.pixel(v.lon(), v.lat(), z);
              if (!seen.add(new Tile((int) p.x / size, (int) p.y / size)))
                tiles.add(new Tile((int) p.x / 256, (int) p.y / 256));
            }
            var pairs = new LongAdder();
            tiles.parallelStream()
                .forEach(
                    t -> {
                      var m = engine.computeTile(profile, z, t.x, t.y, size, null);
                      pairs.add(((Number) m.summary().get("orderedPairs")).longValue());
                      try {
                        for (String layer : List.of("elbow_walk", "elbow_air"))
                          write(
                              root.resolve(profile + "/" + size + "/" + layer),
                              z,
                              t,
                              renderer.elbow(m, layer));
                      } catch (IOException e) {
                        throw new UncheckedIOException(e);
                      }
                    });
            stats.write(profile + " " + size + " " + z + " " + tiles.size() + " " + pairs + "\n");
          }
          try (var zip =
                  new ZipOutputStream(
                      new BufferedOutputStream(
                          Files.newOutputStream(
                              destination.resolve(profile + "-" + size + ".zip"))));
              var paths = Files.walk(root.resolve(profile + "/" + size))) {
            for (Path p : paths.filter(Files::isRegularFile).sorted().toList()) {
              zip.putNextEntry(
                  new ZipEntry(root.relativize(p).toString().replace(File.separatorChar, '/')));
              Files.copy(p, zip);
              zip.closeEntry();
            }
          }
        }
      }
    }
    try (var paths = Files.walk(root)) {
      for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
    }
    try (var files = Files.list(destination)) {
      Files.write(
          destination.resolve("COMPLETE"),
          files.map(p -> p.getFileName().toString()).sorted().toList());
    }
  }

  private static final class Parts implements Closeable {
    final Path dest;
    final int z;
    int part;
    DataOutputStream out;

    Parts(Path dest, int z) {
      this.dest = dest;
      this.z = z;
    }

    void add(Tile tile, byte[] data) throws IOException {
      if (out == null || out.size() + data.length + 12 > 5600000) {
        close();
        Path file = dest.resolve(String.format(Locale.ROOT, "z%02d-%03d.bin", z, part++));
        out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)));
      }
      out.writeInt(tile.x);
      out.writeInt(tile.y);
      out.writeInt(data.length);
      out.write(data);
    }

    public void close() throws IOException {
      if (out != null) out.close();
    }
  }

  static final Profile[] PROFILES = {
    Profile.STRICT, Profile.POTENTIAL, Profile.ASSISTED, Profile.WALK
  };

  static byte[] encode(
      AnalysisTileRenderer renderer, RasterAnalysisEngine.Network[] networks, int z, Tile t)
      throws IOException {
    var raw = new ByteArrayOutputStream();
    var out = new DataOutputStream(raw);
    int[][] frames = new int[9][];
    frames[0] = EMPTY;
    boolean nonempty = false;
    for (int i = 0; i < 8; i++) {
      var image = renderer.connectivityImage(networks[i], PROFILES[i % 4], i >= 4, z, t.x, t.y);
      int[] pixels = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData();
      frames[i + 1] = pixels;
      // Reuse the preceding profile, the same profile without transit, or a blank image.
      int base = 0, min = 65537;
      for (int b : new int[] {i, i >= 4 ? i - 3 : 0, 0}) {
        int n = 0;
        for (int k = 0; k < 65536 && n < min; k++) if (pixels[k] != frames[b][k]) n++;
        if (n < min) {
          base = b;
          min = n;
        }
        if (min == 0) break;
      }
      out.writeByte(base);
      out.writeInt(min);
      if (min == 0) continue;
      nonempty = true;
      int last = -1;
      int[] colors = new int[min];
      int count = 0;
      for (int k = 0; k < 65536; k++)
        if (pixels[k] != frames[base][k]) {
          int gap = k - last - 1;
          if (gap < 255) out.writeByte(gap);
          else {
            out.writeByte(255);
            out.writeShort(gap);
          }
          colors[count++] = pixels[k];
          last = k;
        }
      for (int shift = 0; shift < 32; shift += 8)
        for (int color : colors) out.writeByte(color >>> shift);
    }
    if (!nonempty) return null;
    var result = new ByteArrayOutputStream();
    try (var def = new java.util.zip.DeflaterOutputStream(result)) {
      raw.writeTo(def);
    }
    return result.toByteArray();
  }

  static final int[] EMPTY = new int[65536];

  static void add(Set<Tile> tiles, double x, double y, int margin) {
    for (int i = (int) (x - margin) / 256; i <= (int) (x + margin) / 256; i++)
      for (int j = (int) (y - margin) / 256; j <= (int) (y + margin) / 256; j++)
        tiles.add(new Tile(i, j));
  }

  static void write(Path dir, int z, Tile t, byte[] png) throws IOException {
    Path parent = dir.resolve(z + "/" + t.x);
    Files.createDirectories(parent);
    Files.write(parent.resolve(t.y + ".png"), png);
  }
}
