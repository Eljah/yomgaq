package org.yomgaq.gis;

import java.util.*;
import org.locationtech.jts.geom.Coordinate;

/** WGS84 on the local east/north tangent plane at Kazan. The grid is independent of zoom. */
public final class MetricGrid {
  public static final int STEP = 500;
  private static final double LON = 49.10, LAT = 55.80, A = 6378137, E2 = 0.0066943799901413165;
  private static final double S = Math.sin(Math.toRadians(LAT)),
      C = Math.cos(Math.toRadians(LAT)),
      N = A / Math.sqrt(1 - E2 * S * S);

  private MetricGrid() {}

  public static Coordinate project(double lon, double lat) {
    double l = Math.toRadians(lon - LON),
        p = Math.toRadians(lat),
        s = Math.sin(p),
        c = Math.cos(p),
        n = A / Math.sqrt(1 - E2 * s * s);
    return new Coordinate(
        n * c * Math.sin(l), -S * (n * c * Math.cos(l) - N * C) + C * (1 - E2) * (n * s - N * S));
  }

  public static Coordinate inverse(double east, double north) {
    double x = LON, y = LAT;
    for (int i = 0; i < 7; i++) {
      var p = project(x, y);
      x += Math.toDegrees((east - p.x) / (N * C));
      y += Math.toDegrees((north - p.y) / N);
    }
    return new Coordinate(x, y);
  }

  public static long key(double lon, double lat) {
    var q = project(lon, lat);
    return ((long) Math.floor(q.x / STEP) << 32) | ((long) Math.floor(q.y / STEP) & 0xffffffffL);
  }

  public static List<List<Double>> corners(long key) {
    double x = (key >> 32) * STEP, y = (int) key * STEP;
    var list = new ArrayList<List<Double>>();
    for (int i : new int[] {0, 1, 3, 2}) {
      var v = inverse(x + (i & 1) * STEP, y + (i >> 1) * STEP);
      list.add(List.of(v.x, v.y));
    }
    return list;
  }
}
