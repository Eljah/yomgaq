package org.yomgaq.gis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.locationtech.jts.geom.Coordinate;
import org.yomgaq.geo.Boundary;
import org.yomgaq.osm.OsmData;
import static org.junit.jupiter.api.Assertions.*;

class ContextExporterTest {
    @TempDir Path directory;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test void preservesPrivateWaysAndClipsCityHoleWithoutExportingBuildings() throws Exception {
        OsmData data = new OsmData();
        way(data, 1, Map.of("highway", "service", "access", "private", "name", "Закрытый проезд"), -1, 5, 11, 5);
        way(data, 2, Map.of("highway", "steps"), 1, 1, 2, 2);
        way(data, 3, Map.of("building", "yes"), 1, 1, 2, 1, 2, 2, 1, 2, 1, 1);
        way(data, 4, Map.of("natural", "cliff"), 1, 9, 2, 9);
        var shell = Boundary.WGS84.createLinearRing(coords(0, 0, 10, 0, 10, 10, 0, 10, 0, 0));
        var hole = Boundary.WGS84.createLinearRing(coords(4, 4, 6, 4, 6, 6, 4, 6, 4, 4));
        Boundary city = new Boundary(100, "Test", Boundary.WGS84.createPolygon(shell, new org.locationtech.jts.geom.LinearRing[]{hole}));
        ContextExporter.write(data, city, directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(3, result.path("features").size());
        JsonNode privateRoad = result.path("features").get(0);
        assertEquals("private", privateRoad.path("properties").path("access").asText());
        assertEquals("highway", privateRoad.path("properties").path("kind").asText());
        assertEquals("service", privateRoad.path("properties").path("highway").asText());
        assertEquals("MultiLineString", privateRoad.path("geometry").path("type").asText());
        JsonNode lines = privateRoad.path("geometry").path("coordinates");
        assertEquals(2, lines.size(), "The city hole must split the road into separate geometry");
        for (JsonNode line : lines) for (JsonNode p : line) {
            assertTrue(p.get(0).asDouble() >= 0 && p.get(0).asDouble() <= 10);
            assertFalse(p.get(0).asDouble() > 4 && p.get(0).asDouble() < 6);
        }
        assertTrue(result.path("metadata").path("contextGeometryComplete").asBoolean());
        assertEquals("cliff", result.path("features").get(2).path("properties").path("subtype").asText());
        assertEquals("LineString", result.path("features").get(2).path("geometry").path("type").asText());
        assertEquals(result.path("metadata"), JSON.readTree(directory.resolve("context-metadata.json").toFile()),
                "The UI sidecar is the same metadata as the source GeoJSON");
    }

    @Test void multipolygonKeepsInnerHoleAndSuppressesDuplicateAreaFillsButKeepsMemberHighway() throws Exception {
        OsmData data = new OsmData();
        way(data, 10, Map.of("natural", "water", "highway", "track"), 1, 1, 9, 1, 9, 9, 1, 9, 1, 1);
        way(data, 11, Map.of("natural", "water"), 4, 4, 6, 4, 6, 6, 4, 6, 4, 4);
        data.relations.put(20, new OsmData.Relation(20, List.of(new OsmData.Member("way", 10, "outer"), new OsmData.Member("way", 11, "inner")),
                Map.of("type", "multipolygon", "natural", "water", "water", "lake", "name", "Озеро")));
        ContextExporter.write(data, city(), directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(2, result.path("features").size());
        JsonNode water = result.path("features").get(0);
        assertEquals("relation:20", water.path("properties").path("id").asText());
        assertEquals("water", water.path("properties").path("kind").asText());
        assertEquals("lake", water.path("properties").path("subtype").asText());
        assertEquals(2, water.path("geometry").path("coordinates").size(), "The inner ring stays a hole");
        assertEquals("highway", result.path("features").get(1).path("properties").path("kind").asText());
        assertEquals(2, result.path("metadata").path("counts").path("suppressedMemberAreas").asInt());
    }

    @Test void incompleteRelationIsReportedAndNeverInventedOrUsedToSuppressValidWays() throws Exception {
        OsmData data = new OsmData();
        way(data, 30, Map.of("landuse", "forest"), 1, 1, 3, 1, 3, 3, 1, 3, 1, 1);
        data.relations.put(31, new OsmData.Relation(31, List.of(new OsmData.Member("way", 30, "outer"), new OsmData.Member("way", 9999, "inner")),
                Map.of("type", "multipolygon", "landuse", "forest")));
        Files.writeString(directory.resolve("osm-context.geojson"), "old version");
        ContextExporter.write(data, city(), directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(1, result.path("features").size());
        assertEquals("way:30", result.path("features").get(0).path("properties").path("id").asText());
        assertFalse(result.path("metadata").path("contextGeometryComplete").asBoolean());
        assertEquals("OSM_CONTEXT_INCOMPLETE_GEOMETRY", result.path("metadata").path("warnings").get(0).asText());
        assertEquals(1, result.path("metadata").path("skippedGeometryByReason").path("relation:incomplete_or_invalid_polygon").asInt());
        assertEquals(result.path("metadata"), JSON.readTree(directory.resolve("context-metadata.json").toFile()));
        try (var files = Files.list(directory)) { assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".part"))); }
    }

    @Test void aCityEntirelyInsideAnMpHoleDoesNotGetRefilledByTaggedMemberWays() throws Exception {
        OsmData data = new OsmData();
        way(data, 40, Map.of("natural", "water"), -10, -10, 20, -10, 20, 20, -10, 20, -10, -10);
        way(data, 41, Map.of("natural", "water"), -5, -5, 15, -5, 15, 15, -5, 15, -5, -5);
        data.relations.put(42, new OsmData.Relation(42, List.of(new OsmData.Member("way", 40, "outer"), new OsmData.Member("way", 41, "inner")),
                Map.of("type", "multipolygon", "natural", "water")));
        ContextExporter.write(data, city(), directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(0, result.path("features").size(), "The entire city is excluded by the valid multipolygon hole");
        assertTrue(result.path("metadata").path("contextGeometryComplete").asBoolean());
    }

    @Test void reliefWaysAreLinesWhileOpenWoodRemainsAnAreaError() throws Exception {
        OsmData data = new OsmData();
        long id = 50;
        for (String natural : List.of("earth_bank", "gully", "cliff", "tree_row", "ridge", "arete", "valley")) {
            way(data, id++, Map.of("natural", natural), 1, 1, 3, 3, 5, 2);
        }
        ContextExporter.write(data, city(), directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(7, result.path("features").size());
        assertTrue(result.path("metadata").path("contextGeometryComplete").asBoolean());
        for (JsonNode feature : result.path("features")) assertEquals("LineString", feature.path("geometry").path("type").asText());

        way(data, 60, Map.of("natural", "wood"), 1, 1, 4, 4, 5, 1);
        ContextExporter.write(data, city(), directory);
        result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertFalse(result.path("metadata").path("contextGeometryComplete").asBoolean());
        assertEquals(1, result.path("metadata").path("skippedGeometryByReason").path("way:open_area_way").asInt());
        assertEquals(7, result.path("features").size(), "An open forest is not silently closed or treated as a relief line");
    }

    @Test void explicitlyMappedEarthBankAreaRemainsAnArea() throws Exception {
        OsmData data = new OsmData();
        way(data, 70, Map.of("natural", "earth_bank", "earth_bank", "scarp", "area", "yes"), 1, 1, 3, 1, 3, 3, 1, 3, 1, 1);
        ContextExporter.write(data, city(), directory);
        JsonNode result = JSON.readTree(directory.resolve("osm-context.geojson").toFile());
        assertEquals(1, result.path("features").size());
        assertEquals("Polygon", result.path("features").get(0).path("geometry").path("type").asText());
        assertEquals("scarp", result.path("features").get(0).path("properties").path("earth_bank").asText());
        assertTrue(result.path("metadata").path("contextGeometryComplete").asBoolean());
    }

    private static Boundary city() { return new Boundary(100, "Test", Boundary.WGS84.createPolygon(coords(0, 0, 10, 0, 10, 10, 0, 10, 0, 0))); }
    private static Coordinate[] coords(double... values) {
        Coordinate[] result = new Coordinate[values.length / 2];
        for (int i = 0; i < result.length; i++) result[i] = new Coordinate(values[i * 2], values[i * 2 + 1]);
        return result;
    }
    private static void way(OsmData data, long id, Map<String, String> tags, double... values) {
        Coordinate[] coordinates = coords(values); long[] ids = new long[coordinates.length];
        for (int i = 0; i < coordinates.length; i++) {
            if (i > 0 && i == coordinates.length - 1 && coordinates[i].equals2D(coordinates[0])) ids[i] = ids[0];
            else { ids[i] = id * 100 + i; data.nodes.put(ids[i], new OsmData.Node(ids[i], coordinates[i].y, coordinates[i].x, Map.of())); }
        }
        data.ways.put(id, new OsmData.Way(id, ids, tags));
    }
}
