package org.yomgaq.gis;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Offline XYZ renderer for the overlapping entrance windows. No routing inside tiles. */
public final class HeatPyramid {
  static final int Z = 14, N = 256, AREA = N * N;
  static final String[] PROFILES = {"STRICT", "POTENTIAL", "ASSISTED"};

  record Source(double x, double y, JsonNode point) {}

  record Cell(int x, int y) {}

  static Source source(JsonNode p) {
    double lat = Math.toRadians(p.required("lat").asDouble()), s = N * (1 << Z);
    return new Source(
        (p.required("lon").asDouble() + 180) / 360 * s,
        (.5 - Math.log(Math.tan(Math.PI / 4 + lat / 2)) / (2 * Math.PI)) * s,
        p);
  }

  static final class Field {
    final double[] a = new double[AREA],
        b = new double[AREA],
        h = new double[AREA],
        sum = new double[AREA],
        gap = new double[AREA];

    void add(Source o, Cell tile, double r, String profile, boolean air) {
      var stats = o.point.required(profile);
      int n = stats.required("orderedPairs").asInt();
      if (n == 0) return;
      var val = stats.required(air ? "meanDisabilityToAir" : "meanDisabilityToWalk");
      boolean defined = !val.isNull();
      double ratio = val.asDouble();
      int gaps =
          air
              ? n - stats.required("accessibleReachablePairs").asInt()
              : stats.required("accessibilityGapPairs").asInt();
      int den = air ? n : stats.required("walkingReachablePairs").asInt();
      double f = den == 0 ? 0 : (double) gaps / den;
      double x = o.x - tile.x * N - .5, y = o.y - tile.y * N - .5, rr = r * r;
      int lo = Math.max(0, (int) Math.ceil(x - r)), hi = Math.min(255, (int) (x + r));
      int end = Math.min(255, (int) (y + r));
      for (int j = Math.max(0, (int) Math.ceil(y - r)); j <= end; j++) {
        double dy = (j - y) * (j - y);
        for (int i = lo; i <= hi; i++) {
          double q = ((i - x) * (i - x) + dy) / rr;
          if (q >= 1) continue;
          int k = j * N + i;
          double w = (1 - q) * (1 - q) / (.025 + q);
          if (defined) {
            a[k] += w;
            sum[k] += w * ratio;
          } else if (gaps == 0) h[k] += w;
          if (den > 0) {
            b[k] += w;
            gap[k] += w * f;
          }
        }
      }
    }

    int[] render(int channel) {
      int[] pixels = new int[AREA];
      boolean visible = false;
      for (int i = 0; i < AREA; i++) {
        int color;
        if (channel == 0) {
          if (a[i] == 0) continue;
          double t = Math.min(1, Math.max(0, (sum[i] / a[i] - 1) / 2)), light = .64 - .20 * t;
          double c = (1 - Math.abs(2 * light - 1)) * (.30 + .70 * t), m = light - c / 2;
          color = argb((.17 + .43 * t) * Math.min(1, a[i] / 3), m + c, m + c * 16 / 60, m);
        } else if (channel == 1) {
          if (gap[i] == 0) continue;
          color = argb(.60 * gap[i] / Math.max(3, b[i]), 105. / 255, 55. / 255, 174. / 255);
        } else color = argb(.25 * Math.min(1, h[i] / 3), 89. / 255, 103. / 255, 119. / 255);
        if ((color >>> 24) > 0) {
          pixels[i] = color;
          visible = true;
        }
      }
      return visible ? pixels : null;
    }
  }

  static int byteOf(double t) {
    return (int) Math.rint(255 * t);
  }

  static int argb(double a, double r, double g, double b) {
    return byteOf(a) << 24 | byteOf(r) << 16 | byteOf(g) << 8 | byteOf(b);
  }

  // Box filter in premultiplied alpha. Transparent samples never darken the rim.
  static int average(int[] p, int i) {
    int a = 0, r = 0, g = 0, b = 0;
    for (int j = 0; j < 4; j++) {
      int c = p[i + (j & 1) + (j >> 1) * N], w = c >>> 24;
      a += w;
      r += w * ((c >> 16) & 255);
      g += w * ((c >> 8) & 255);
      b += w * (c & 255);
    }
    if (a < 2) return 0;
    return ((a + 2) / 4) << 24 | ((r + a / 2) / a) << 16 | ((g + a / 2) / a) << 8 | (b + a / 2) / a;
  }

  static void chunk(DataOutputStream out, String name, byte[] bytes) throws IOException {
    CRC32 crc = new CRC32();
    out.writeInt(bytes.length);
    out.writeBytes(name);
    for (char c : name.toCharArray()) crc.update(c);
    out.write(bytes);
    crc.update(bytes);
    out.writeInt((int) crc.getValue());
  }

  static byte[] png(int[] p) throws IOException {
    var raw = new ByteArrayOutputStream();
    try (var z = new BufferedOutputStream(new DeflaterOutputStream(raw), 32768)) {
      for (int y = 0; y < N; y++) {
        z.write(1);
        int prev = 0;
        for (int x = 0; x < N; x++) {
          int c = p[y * N + x];
          z.write((c >> 16) - (prev >> 16));
          z.write((c >> 8) - (prev >> 8));
          z.write(c - prev);
          z.write((c >>> 24) - (prev >>> 24));
          prev = c;
        }
      }
    }
    var bytes = new ByteArrayOutputStream();
    var out = new DataOutputStream(bytes);
    out.writeLong(0x89504e470d0a1a0aL);
    chunk(out, "IHDR", new byte[] {0, 0, 1, 0, 0, 0, 1, 0, 8, 6, 0, 0, 0});
    chunk(out, "IDAT", raw.toByteArray());
    chunk(out, "IEND", new byte[0]);
    return bytes.toByteArray();
  }

  static class Layer {
    final Path path;
    final Map<Cell, int[]> parents = new HashMap<>();

    Layer(Path root, String key) {
      path = root.resolve(key);
    }

    void tile(int z, Cell cell, int[] pixels) throws IOException {
      if (pixels == null) return;
      var dir = path.resolve("" + z);
      Files.createDirectories(dir);
      Files.write(dir.resolve(cell.x + "-" + cell.y + ".png"), png(pixels));
      if (z == 9) return;
      int[] parent = parents.computeIfAbsent(new Cell(cell.x / 2, cell.y / 2), k -> new int[AREA]);
      int offset = (cell.y % 2) * 128 * N + (cell.x % 2) * 128;
      for (int j = 0; j < 128; j++)
        for (int i = 0; i < 128; i++) parent[offset + j * N + i] = average(pixels, 2 * (j * N + i));
    }

    void finish() throws IOException {
      for (int z = Z - 1; z >= 9; z--) {
        var old = new HashMap<>(parents);
        parents.clear();
        for (var entry : old.entrySet()) tile(z, entry.getKey(), entry.getValue());
      }
    }
  }

  static void generate(Path dir, List<Source> sources, int radius, int profile, boolean air)
      throws IOException {
    double r = radius * (1 << Z) / 88000.;
    Map<Cell, List<Source>> bins = new LinkedHashMap<>();
    for (var o : sources)
      for (int x = (int) ((o.x - r) / N); x <= (int) ((o.x + r) / N); x++)
        for (int y = (int) ((o.y - r) / N); y <= (int) ((o.y + r) / N); y++)
          bins.computeIfAbsent(new Cell(x, y), k -> new ArrayList<>()).add(o);
    String key = radius + "-" + profile + "-" + (air ? 1 : 0);
    Layer[] layers = {
      new Layer(dir, key + "-red"), new Layer(dir, key + "-purple"), new Layer(dir, key + "-grey")
    };
    for (var e : bins.entrySet()) {
      Field field = new Field();
      for (var o : e.getValue()) field.add(o, e.getKey(), r, PROFILES[profile], air);
      for (int i = 0; i < 3; i++) layers[i].tile(Z, e.getKey(), field.render(i));
    }
    for (var l : layers) l.finish();
    System.out.println("Rendered " + key);
  }

  public static void main(String[] args) throws Exception {
    var dir = Path.of(args[0]);
    if (Files.exists(dir) && !HeatPacks.children(dir).isEmpty())
      throw new IOException("Use an empty pyramid directory to avoid stale tiles");
    Path input = Path.of("examples/kazan/entrance-windows.json.gz");
    byte[] data = Files.readAllBytes(input);
    List<Source> sources = new ArrayList<>();
    try (var in = new GZIPInputStream(new ByteArrayInputStream(data))) {
      var windows = StaticMap.JSON.readTree(in);
      if (windows.required("radiusMeters").asInt() != 2000)
        throw new IOException("Window mismatch");
      for (var p : windows.required("points")) sources.add(source(p));
    }
    java.util.stream.IntStream.range(0, 12)
        .parallel()
        .forEach(
            i -> {
              try {
                generate(dir, sources, i < 6 ? 500 : 55, (i % 6) / 2, i % 2 == 1);
              } catch (IOException ex) {
                throw new UncheckedIOException(ex);
              }
            });
    Files.writeString(dir.resolve("windows.id"), UUID.nameUUIDFromBytes(data).toString());
  }
}
