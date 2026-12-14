package org.yomgaq.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import org.yomgaq.gis.WebMercator;

import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ReportServerTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    @TempDir Path directory;
    private HttpServer server;
    private String base;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach void startServer() throws Exception {
        Graph graph = new Graph();
        int a = graph.vertex(1, 49.10, 55.80, "0"), b = graph.vertex(2, 49.101, 55.80, "0");
        int c = graph.vertex(3, 49.102, 55.80, "0"), d = graph.vertex(4, 49.20, 55.85, "0");
        graph.edge(a, b, 10, Status.CONFIRMED, true, true, true, "footway", "way", 10, List.of("wheelchair_yes"));
        graph.edge(b, c, 20, Status.UNKNOWN, true, true, true, "footway", "way", 11, List.of("wheelchair_evidence_missing"));
        graph.edge(a, d, 100, Status.CONFIRMED, true, true, false, "transit", "relation", 12, List.of("STATIC_TRANSIT_NO_TIMETABLE"));
        try (OutputStream output = new GZIPOutputStream(Files.newOutputStream(directory.resolve("graph.json.gz")))) {
            var generator = JSON.getFactory().createGenerator(output);
            generator.writeStartObject(); generator.writeObjectField("vertices", graph.vertices);
            generator.writeObjectField("edges", graph.edges); generator.writeEndObject(); generator.close();
        }
        JSON.writeValue(directory.resolve("entrance-index.json").toFile(), Map.of("node:1", a, "node:2", b, "node:3", c, "node:4", d, "node:99", -1));
        JSON.writeValue(directory.resolve("summary.json").toFile(), Map.of("city", "Казань — синтетическая проверка", "counts", Map.of("entrances", 5)));
        Map<String, Object> entranceA = feature(Map.of("type", "Point", "coordinates", List.of(49.10, 55.80)), Map.of("id", "node:1", "status", "CONFIRMED", "componentStrict", 1, "componentPotential", 2, "connectedStrict", true, "connectedPotential", true));
        Map<String, Object> entranceD = feature(Map.of("type", "Point", "coordinates", List.of(49.20, 55.85)), Map.of("id", "node:4"));
        writeLayer("entrances", List.of(entranceA, entranceD));
        Map<String, Object> districtProperties = new LinkedHashMap<>(Map.of("name", "Контрольный район", "strictPairConnectivity", .25, "potentialPairConnectivity", .75, "entranceMappingCoverage", .4, "coverage", .9));
        districtProperties.putAll(Map.of("strictCircuityP90", 2.0, "potentialCircuityP90", 3.0, "strictReachablePairs", 5, "potentialReachablePairs", 9, "strictRatioP90", 1.15));
        Map<String, Object> district = feature(Map.of("type", "Polygon", "coordinates", List.of(List.of(List.of(49.0, 55.7), List.of(49.3, 55.7), List.of(49.3, 56.0), List.of(49.0, 56.0), List.of(49.0, 55.7)))), districtProperties);
        writeLayer("districts", List.of(district));
        writeLayer("cells", List.of(
                feature(Map.of("type", "Point", "coordinates", List.of(49.10, 55.80)), Map.of("strictCircuityP90", 1.0, "strictReachablePairs", 5)),
                feature(Map.of("type", "Point", "coordinates", List.of(49.11, 55.81)), Map.of("strictCircuityP90", 1.2, "strictReachablePairs", 4))));
        for (String name : List.of("city", "buildings", "network", "roads", "transit", "gaps")) writeLayer(name, List.of());
        server = ReportServer.start(directory, "127.0.0.1", 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach void stopServer() { if (server != null) server.stop(0); }

    @Test void servesOfflineInterfaceAndSummary() throws Exception {
        assertEquals("ok", json("/api/health").path("status").asText());
        assertEquals(4, json("/api/health").path("graphVertices").asInt());
        assertTrue(json("/api/summary").path("city").asText().contains("Казань"));
        HttpResponse<String> page = get("/");
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("/vendor/leaflet/leaflet.js"));
        assertTrue(page.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        assertEquals(200, get("/vendor/leaflet/leaflet.js").statusCode());
        assertEquals(200, get("/style.css").statusCode());
    }

    @Test void servesWmsAndExactRasterTilesAndReusesFinishedCache() throws Exception {
        var p = WebMercator.pixel(49.10, 55.80, 12);
        int x = (int) (p.x / 256), y = (int) (p.y / 256), column = (int) (p.x % 256 / 64), row = (int) (p.y % 256 / 64);
        JsonNode summary = json("/api/raster/summary?profile=POTENTIAL");
        assertFalse(summary.path("sampling").asBoolean(true));
        assertEquals(1, summary.path("unlocatedEntrances").asInt());
        assertTrue(summary.path("walking").path("islandCount").asInt() >= 2);
        String key = "12/" + x + "/" + y;
        String tile = "/tiles/elbow_walk/POTENTIAL/" + key + ".png?cellPixels=64";
        var initial = client.send(HttpRequest.newBuilder(URI.create(base + tile)).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertTrue(initial.statusCode() == 202 || initial.statusCode() == 200);
        assertEquals(256, javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(initial.body())).getWidth());
        String status = "";
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (!status.equals("ready") && System.nanoTime() < end) {
            status = json("/api/raster/status?profile=POTENTIAL&cellPixels=64&tiles=" + key).path("tiles").get(0).path("status").asText();
            assertNotEquals("error", status); if (!status.equals("ready")) Thread.sleep(10);
        }
        assertEquals("ready", status);
        String cellUrl = "/api/raster/cell?layer=elbow_walk&profile=POTENTIAL&z=12&x=" + x + "&y=" + y + "&column=" + column + "&row=" + row + "&cellPixels=64";
        JsonNode cell = json(cellUrl).path("cell");
        assertTrue(cell.path("entrances").asInt() >= 2);
        long n = cell.path("entrances").asLong();
        assertEquals(n * (n - 1), cell.path("orderedPairs").asLong());
        assertEquals(1.0, cell.path("meanDisabilityToWalk").asDouble(), 1e-10);
        var finished = client.send(HttpRequest.newBuilder(URI.create(base + tile)).header("Accept-Encoding", "gzip").build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, finished.statusCode());
        assertEquals("image/png", finished.headers().firstValue("Content-Type").orElse(""));
        assertFalse(finished.headers().firstValue("Content-Encoding").isPresent(), "PNG should not be gzip wrapped");
        for (String layer : List.of("elbow_air", "connectivity", "connectivity_transit")) {
            var image = client.send(HttpRequest.newBuilder(URI.create(base + "/tiles/" + layer + "/POTENTIAL/" + key + ".png")).build(), HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, image.statusCode()); assertNotNull(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image.body())));
        }
        assertEquals(400, get("/tiles/elbow_walk/WALK/" + key + ".png").statusCode());
        assertEquals(400, get("/tiles/elbow_walk/POTENTIAL/11/0/0.png").statusCode());
        assertEquals(400, get("/tiles/connectivity/POTENTIAL/12/4096/0.png").statusCode());
        assertEquals(400, get(cellUrl.replace("column=" + column, "column=4")).statusCode());
        var caps = get("/wms?SERVICE=WMS&REQUEST=GetCapabilities&VERSION=1.3.0");
        assertEquals(200, caps.statusCode()); assertTrue(caps.body().contains("osm_technical"));
        assertEquals(400, get("/wms?REQUEST=GetMap&LAYERS=unknown").statusCode());
        server.stop(0); server = ReportServer.start(directory, "127.0.0.1", 0); base = "http://127.0.0.1:" + server.getAddress().getPort();
        var cached = client.send(HttpRequest.newBuilder(URI.create(base + tile)).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, cached.statusCode()); assertArrayEquals(finished.body(), cached.body());
        assertEquals(cell.path("orderedPairs").asLong(), json(cellUrl).path("cell").path("orderedPairs").asLong());
        JsonNode cachedState = json("/api/raster/status?profile=POTENTIAL&cellPixels=64&tiles=" + key).path("tiles").get(0);
        assertTrue(cachedState.path("totalSources").asInt() >= 2);
        assertEquals(cachedState.path("totalSources").asInt(), cachedState.path("doneSources").asInt());
    }

    @Test void filtersViewportAndKeepsProfileLayersIndependent() throws Exception {
        JsonNode selected = json("/api/layer?name=entrances&bbox=49.05,55.75,49.15,55.84&profile=POTENTIAL");
        assertEquals(1, selected.path("features").size());
        assertEquals("node:1", selected.path("features").get(0).path("properties").path("id").asText());
        assertEquals(2, selected.path("features").get(0).path("properties").path("component").asInt());
        assertFalse(selected.path("truncated").asBoolean());
        JsonNode potential = json("/api/layer?name=districts&profile=POTENTIAL").path("features").get(0).path("properties");
        assertEquals(75, potential.path("score").asDouble());
        assertEquals(.4, potential.path("coverage").asDouble());
        JsonNode strict = json("/api/layer?name=districts&profile=STRICT").path("features").get(0).path("properties");
        assertEquals(25, strict.path("score").asDouble());
    }

    @Test void reconstructsGraphAndDistinguishesUnknownLinksFromStrictPaths() throws Exception {
        JsonNode direct = json("/api/route?from=node:1&to=node:2&profile=STRICT&transit=false");
        assertTrue(direct.path("found").asBoolean());
        assertEquals(10, direct.path("distanceM").asDouble());
        assertEquals("LineString", direct.path("geometry").path("type").asText());
        assertFalse(json("/api/route?from=node:1&to=node:3&profile=STRICT").path("found").asBoolean());
        JsonNode potential = json("/api/route?from=node:1&to=node:3&profile=POTENTIAL");
        assertTrue(potential.path("found").asBoolean());
        assertEquals(30, potential.path("distanceM").asDouble());
        assertEquals(1, potential.path("unknownEdges").asInt());
        assertEquals(1, potential.path("detourRatio").asDouble());
        assertTrue(potential.path("reasons").size() >= 2);
        assertFalse(json("/api/route?from=node:99&to=node:2").path("found").asBoolean());
    }

    @Test void mapsDetoursRelativeToStraightDistanceAndKeepsSparseSamplesUnknown() throws Exception {
        JsonNode strict = json("/api/layer?name=districts&profile=STRICT&metric=detour").path("features").get(0).path("properties");
        assertEquals(50, strict.path("score").asDouble());
        assertEquals(2.0, strict.path("metricValue").asDouble(), "The color metric is route / straight line, not route / WALK");
        assertEquals(1.15, strict.path("strictRatioP90").asDouble(), "The separate WALK baseline stays visible");
        assertEquals(5, strict.path("metricSamplePairs").asInt());
        JsonNode potential = json("/api/layer?name=districts&profile=POTENTIAL&metric=detour").path("features").get(0).path("properties");
        assertEquals(0, potential.path("score").asDouble());
        JsonNode cells = json("/api/layer?name=cells&metric=detour").path("features");
        assertEquals(100, cells.get(0).path("properties").path("score").asDouble());
        assertTrue(cells.get(1).path("properties").path("score").isNull(), "Four reachable pairs cannot support the map color");
        assertEquals(1.2, cells.get(1).path("properties").path("metricValue").asDouble());
        JsonNode coverage = json("/api/layer?name=districts&metric=coverage").path("features").get(0).path("properties");
        assertEquals(40, coverage.path("score").asDouble(), "Coverage means buildings with mapped entrances, not wheelchair tag completeness");
        assertEquals(3, json("/api/summary").path("mapMetrics").path("detour").path("badRatio").asDouble());
        assertEquals(400, get("/api/layer?name=districts&metric=other").statusCode());
    }

    @Test void requiresTransitOptInAndPreservesDirection() throws Exception {
        assertFalse(json("/api/route?from=node:1&to=node:4&profile=STRICT&transit=false").path("found").asBoolean());
        JsonNode transit = json("/api/route?from=node:1&to=node:4&profile=STRICT&transit=true");
        assertTrue(transit.path("found").asBoolean());
        assertTrue(transit.path("transitUsed").asBoolean());
        assertFalse(transit.has("detourRatio"), "A ride estimate must not become a walking detour ratio");
        assertFalse(json("/api/route?from=node:4&to=node:1&profile=STRICT&transit=true").path("found").asBoolean());
    }

    @Test void rejectsInvalidParametersAndOnlyServesKnownFiles() throws Exception {
        assertEquals(400, get("/api/layer?name=missing").statusCode());
        assertEquals(400, get("/api/layer?name=entrances&bbox=NaN,55,49,56").statusCode());
        assertEquals(400, get("/api/layer?name=entrances&bbox=50,55,49,56").statusCode());
        assertEquals(400, get("/api/layer?name=entrances&name=roads").statusCode());
        assertEquals(400, get("/api/route?from=node:1&to=node:2&profile=OTHER").statusCode());
        assertEquals(400, get("/api/route?from=node:1&to=node:2&transit=maybe").statusCode());
        assertEquals(404, get("/summary.json").statusCode());
        assertEquals(404, get("/graph.json.gz").statusCode());
        HttpResponse<String> post = client.send(HttpRequest.newBuilder(URI.create(base + "/api/summary")).POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(405, post.statusCode());
    }

    private void writeLayer(String name, List<?> features) throws Exception { JSON.writeValue(directory.resolve(name + ".geojson").toFile(), Map.of("type", "FeatureCollection", "features", features)); }
    private static Map<String, Object> feature(Map<String, Object> geometry, Map<String, Object> properties) { return Map.of("type", "Feature", "geometry", geometry, "properties", properties); }
    private HttpResponse<String> get(String path) throws Exception { return client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(), HttpResponse.BodyHandlers.ofString()); }
    private JsonNode json(String path) throws Exception { HttpResponse<String> response = get(path); assertEquals(200, response.statusCode(), response.body()); return JSON.readTree(response.body()); }
}
