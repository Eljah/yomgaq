package org.yomgaq.gis;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import static org.junit.jupiter.api.Assertions.*;

class TechnicalMapRendererTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    @TempDir Path directory;
    private final Coordinate center = WebMercator.project(49.10, 55.80);

    @Test void projectsExactPolygonsAndKeepsWaterHolesOpen() throws Exception {
        Map<String, Object> water = feature(Map.of("type", "Polygon", "coordinates", List.of(ring(50, 50, 950, 950), ring(400, 400, 600, 600))),
                Map.of("kind", "water", "subtype", "lake"));
        Map<String, Object> mixed = feature(Map.of("type", "GeometryCollection", "geometries", List.of(
                Map.of("type", "LineString", "coordinates", List.of(point(100, 800), point(800, 800))),
                Map.of("type", "Point", "coordinates", point(900, 800)))),
                Map.of("kind", "highway", "subtype", "service", "access", "private"));
        write("osm-context", List.of(water, mixed), Map.of("contextGeometryComplete", true));
        TechnicalMapRenderer renderer = new TechnicalMapRenderer(directory);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(renderer.render(bounds(), 500, 500)));
        assertEquals(500, image.getWidth());
        assertEquals(new Color(195, 220, 230).getRGB(), image.getRGB(100, 250), "Water uses the actual outer polygon");
        assertEquals(new Color(246, 246, 241).getRGB(), image.getRGB(250, 250), "An island/hole is not filled as water");
        assertFalse(renderer.fallback());
        assertEquals(2, renderer.metadata().get("contextFeatures"));
        assertNotEquals(new Color(195, 220, 230).getRGB(), image.getRGB(250, 100), "A private source way is still technical map context");
    }

    @Test void fallbackIsExplicitAndDoesNotPaintTransitOrInventedConnections() throws Exception {
        Map<String, Object> geometry = Map.of("type", "LineString", "coordinates", List.of(point(100, 500), point(900, 500)));
        write("network", List.of(
                feature(geometry, Map.of("kind", "footway")),
                feature(geometry, Map.of("kind", "transit")),
                feature(geometry, Map.of("kind", "entrance_connection")),
                feature(geometry, Map.of("kind", "platform_connection"))), Map.of());
        TechnicalMapRenderer renderer = new TechnicalMapRenderer(directory);
        assertTrue(renderer.fallback());
        assertEquals(true, renderer.metadata().get("contextIncomplete"));
        assertEquals(1, renderer.metadata().get("contextFeatures"));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(renderer.render(bounds(), 256, 256)));
        assertEquals(new Color(246, 246, 241).getRGB(), image.getRGB(15, 12), "A 256px WMS tile has no repeated warning badge");
        assertEquals(new Color(246, 246, 241).getRGB(), image.getRGB(20, 247), "Leaflet provides attribution once for the tile layer");
    }

    @Test void validatesDimensionsAndMalformedGeometry() throws Exception {
        write("osm-context", List.of(), Map.of("contextGeometryComplete", true));
        TechnicalMapRenderer renderer = new TechnicalMapRenderer(directory);
        assertThrows(IllegalArgumentException.class, () -> renderer.render(new Envelope(0, 0, 0, 100), 256, 256));
        assertThrows(IllegalArgumentException.class, () -> renderer.render(bounds(), 4097, 500));
        write("osm-context", List.of(feature(Map.of("type", "GeometryCollection", "geometries", List.of(List.of(point(1, 1), point(2, 2)))), Map.of("kind", "highway"))), Map.of());
        assertThrows(java.io.IOException.class, () -> new TechnicalMapRenderer(directory), "GeometryCollection members must be geometries, not coordinate arrays");
    }

    @Test void anOpenNaturalReliefLineDoesNotFillAnInventedTriangle() throws Exception {
        Map<String, Object> relief = feature(Map.of("type", "LineString", "coordinates",
                List.of(point(100, 100), point(500, 900), point(900, 100))), Map.of("kind", "natural", "subtype", "earth_bank"));
        write("osm-context", List.of(relief), Map.of("contextGeometryComplete", true));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(new TechnicalMapRenderer(directory).render(bounds(), 500, 500)));
        assertEquals(new Color(246, 246, 241).getRGB(), image.getRGB(250, 250), "Only the actual line is drawn, its interior remains background");
        int changed = 0;
        for (int y = 60; y < 440; y++) for (int x = 50; x < 450; x++) if (image.getRGB(x, y) != new Color(246, 246, 241).getRGB()) changed++;
        assertTrue(changed > 50 && changed < 3000, "A narrow dashed line is present without polygon fill");
    }

    private Envelope bounds() { return new Envelope(center.x, center.x + 1000, center.y, center.y + 1000); }
    private List<Double> point(double x, double y) {
        Coordinate p = WebMercator.unproject(center.x + x, center.y + y); return List.of(p.x, p.y);
    }
    private List<List<Double>> ring(double x1, double y1, double x2, double y2) {
        return List.of(point(x1, y1), point(x2, y1), point(x2, y2), point(x1, y2), point(x1, y1));
    }
    private void write(String name, List<?> features, Map<String, ?> metadata) throws Exception {
        JSON.writeValue(directory.resolve(name + ".geojson").toFile(), Map.of("type", "FeatureCollection", "features", features, "metadata", metadata));
    }
    private static Map<String, Object> feature(Map<String, Object> geometry, Map<String, ?> properties) {
        return Map.of("type", "Feature", "geometry", geometry, "properties", properties);
    }
}
