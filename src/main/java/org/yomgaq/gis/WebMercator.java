package org.yomgaq.gis;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;

/** EPSG:3857 and the global, north-origin 256-pixel XYZ tile grid. */
public final class WebMercator {
    public static final int TILE_SIZE = 256;
    public static final double RADIUS = 6_378_137.0;
    public static final double ORIGIN = Math.PI * RADIUS;
    public static final double MAX_LATITUDE = 85.0511287798066;

    private WebMercator() { }

    public static Coordinate project(double lon, double lat) {
        if (!Double.isFinite(lon) || !Double.isFinite(lat) || lon < -180 || lon > 180 || lat < -90 || lat > 90)
            throw new IllegalArgumentException("Invalid WGS84 coordinate");
        double clamped = Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, lat));
        return new Coordinate(RADIUS * Math.toRadians(lon), RADIUS * Math.log(Math.tan(Math.PI / 4 + Math.toRadians(clamped) / 2)));
    }

    public static Coordinate unproject(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Invalid projected coordinate");
        return new Coordinate(Math.toDegrees(x / RADIUS), Math.toDegrees(2 * Math.atan(Math.exp(y / RADIUS)) - Math.PI / 2));
    }

    public static Coordinate pixel(double lon, double lat, int z) {
        if (z < 0 || z > 22) throw new IllegalArgumentException("Tile zoom must be between 0 and 22");
        Coordinate p = project(lon, lat);
        double size = TILE_SIZE * (double) (1L << z);
        return new Coordinate(Math.max(0, Math.min(Math.nextDown(size), (p.x + ORIGIN) / (2 * ORIGIN) * size)),
                Math.max(0, Math.min(Math.nextDown(size), (ORIGIN - p.y) / (2 * ORIGIN) * size)));
    }

    public static void validateTile(int z, int x, int y) {
        if (z < 0 || z > 22) throw new IllegalArgumentException("Tile zoom must be between 0 and 22");
        long size = 1L << z;
        if (x < 0 || y < 0 || x >= size || y >= size) throw new IllegalArgumentException("Tile coordinates are outside this zoom");
    }

    public static Envelope tileBounds(int z, int x, int y) {
        validateTile(z, x, y);
        double size = 2 * ORIGIN / (1L << z);
        double left = -ORIGIN + x * size, top = ORIGIN - y * size;
        return new Envelope(left, left + size, top - size, top);
    }

    public static Envelope wgs84Bounds(Envelope meters) {
        Coordinate low = unproject(meters.getMinX(), meters.getMinY());
        Coordinate high = unproject(meters.getMaxX(), meters.getMaxY());
        return new Envelope(low.x, high.x, low.y, high.y);
    }
}
