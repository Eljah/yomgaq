package org.yomgaq.gis;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.yomgaq.graph.Status.Profile;

/** Immutable tiles tied to an exact raster dataset fingerprint. */
public final class PackedTiles implements Closeable {
  /** Read a PNG from a checkout without the source report, graph or running server. */
  public static void main(String[] args) throws IOException {
    if (args.length != 8)
      throw new IllegalArgumentException(
          "PackedTiles DIRECTORY LAYER PROFILE Z X Y CELL_PIXELS OUTPUT.png");
    String layer = args[1];
    Profile profile = Profile.valueOf(args[2]);
    int z = Integer.parseInt(args[3]),
        x = Integer.parseInt(args[4]),
        y = Integer.parseInt(args[5]),
        size = Integer.parseInt(args[6]);
    if (!RasterTileService.LAYERS.contains(layer))
      throw new IllegalArgumentException("Unknown layer");
    WebMercator.validateTile(z, x, y);
    if (layer.startsWith("elbow") && (z < 12 || z > 19))
      throw new IllegalArgumentException("Index zoom must be 12..19");
    try (var pack = new PackedTiles(Path.of(args[0]))) {
      byte[] data = pack.png(layer, profile, z, x, y, size);
      if (data == null) throw new IllegalArgumentException("Layer/profile/zoom unavailable");
      Files.write(Path.of(args[7]), data);
    }
  }

  private record Location(Path path, long offset, int size) {}

  private final Map<Long, Location> locations = new HashMap<>();
  private final Map<String, ZipFile> indices = new HashMap<>();
  private final byte[] blank;

  public PackedTiles(Path root) throws IOException {
    if (Files.isRegularFile(root.resolve("COMPLETE"))) {
      for (String name : Files.readAllLines(root.resolve("COMPLETE"))) {
        if (!Files.isRegularFile(root.resolve(name)))
          throw new IOException("Missing tile archive: " + name);
      }
    }
    blank = Files.readAllBytes(root.resolve("blank.png"));
    try (var files = Files.list(root)) {
      for (Path file : files.toList()) {
        String name = file.getFileName().toString();
        if (name.endsWith(".zip")) indices.put(name, new ZipFile(file.toFile()));
        if (!name.matches("z[0-9]{2}-[0-9]+[.]bin")) continue;
        int z = Integer.parseInt(name.substring(1, 3));
        try (var in = new RandomAccessFile(file.toFile(), "r")) {
          long length = in.length();
          while (in.getFilePointer() < length) {
            int x = in.readInt(), y = in.readInt(), n = in.readInt();
            long offset = in.getFilePointer();
            if (n <= 0 || n > 5000000 || offset + n > length)
              throw new IOException("Invalid record in " + file);
            if (locations.put(key(z, x, y), new Location(file, offset, n)) != null)
              throw new IOException("Duplicate tile in " + file);
            in.seek(offset + n);
          }
        }
      }
    } catch (IOException ex) {
      close();
      throw ex;
    }
  }

  private static long key(int z, int x, int y) {
    return ((long) z << 40) | ((long) x << 20) | y;
  }

  boolean hasIndex(Profile p, int size) {
    return indices.containsKey(p + "-" + size + ".zip");
  }

  public byte[] png(String layer, Profile profile, int z, int x, int y, int size)
      throws IOException {
    if (layer.startsWith("elbow")) {
      ZipFile zip = indices.get(profile + "-" + size + ".zip");
      if (zip == null) return null;
      ZipEntry entry =
          zip.getEntry(profile + "/" + size + "/" + layer + "/" + z + "/" + x + "/" + y + ".png");
      if (entry == null) return blank;
      try (var in = zip.getInputStream(entry)) {
        return in.readAllBytes();
      }
    }
    if (z < 9 || z > 19) return null;
    Location location = locations.get(key(z, x, y));
    if (location == null) return blank;
    byte[] bytes = new byte[location.size];
    try (var in = new RandomAccessFile(location.path.toFile(), "r")) {
      in.seek(location.offset);
      in.readFully(bytes);
    }
    int frame =
        switch (profile) {
          case STRICT -> 1;
          case POTENTIAL -> 2;
          case ASSISTED -> 3;
          case WALK -> 4;
        };
    if (layer.equals("connectivity_transit")) frame += 4;
    int[] pixels = decode(bytes, frame);
    BufferedImage image = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
    System.arraycopy(
        pixels, 0, ((DataBufferInt) image.getRaster().getDataBuffer()).getData(), 0, 65536);
    return RasterDrawing.png(image);
  }

  static int[] decode(byte[] bytes, int target) throws IOException {
    int[][] frames = new int[target + 1][];
    frames[0] = new int[65536];
    try (var in =
        new DataInputStream(
            new BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(bytes))))) {
      for (int i = 1; i <= target; i++) {
        int base = in.readUnsignedByte(), count = in.readInt();
        if (base >= i || count < 0 || count > 65536) throw new IOException("Invalid raster delta");
        if (count == 0) {
          frames[i] = frames[base];
          continue;
        }
        int[] pixels = frames[i] = frames[base].clone();
        int[] positions = new int[count];
        int pos = -1;
        for (int k = 0; k < count; k++) {
          int gap = in.readUnsignedByte();
          pos += 1 + (gap == 255 ? in.readUnsignedShort() : gap);
          if (pos >= 65536) throw new IOException("Invalid pixel offset");
          positions[k] = pos;
          pixels[pos] = 0;
        }
        for (int shift = 0; shift < 32; shift += 8)
          for (int j : positions) pixels[j] |= in.readUnsignedByte() << shift;
      }
    }
    return frames[target];
  }

  @Override
  public void close() throws IOException {
    for (ZipFile zip : indices.values()) zip.close();
  }
}
