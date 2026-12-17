package org.yomgaq.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.yomgaq.geo.Geo;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Optional real Chromium smoke test, enabled by YOMGAQ_BROWSER=1. No npm or WebDriver is needed.
 * Uses public DOM controls and CDP observation; production code has no test hooks.
 * Protocol: https://chromedevtools.github.io/devtools-protocol/ (Page, Runtime, Network).
 */
class BrowserSmokeTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration WAIT = Duration.ofSeconds(25);
    @TempDir Path temporary;

    @Test @Timeout(value = 3, unit = TimeUnit.MINUTES)
    void realBrowserLoadsWmsAndAllRasterModesWithoutJavascriptErrors() throws Exception {
        Assumptions.assumeTrue("1".equals(System.getenv("YOMGAQ_BROWSER")), "Set YOMGAQ_BROWSER=1 to run the optional Chrome/CDP smoke test");
        Path artifacts = Path.of("target"); Files.createDirectories(artifacts);
        Path screenshot = artifacts.resolve("browser-smoke.png"), resultFile = artifacts.resolve("browser-smoke.json");
        Path chromeLog = artifacts.resolve("browser-chrome.log");
        Files.deleteIfExists(screenshot); Files.deleteIfExists(resultFile);
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> checks = new ArrayList<>();
        result.put("startedAt", Instant.now().toString()); result.put("java", System.getProperty("java.version"));
        result.put("fixture", "Synthetic local Kazan graph; no external map or account"); result.put("checks", checks);
        HttpServer server = null; Process chrome = null; Cdp cdp = null;
        try {
            Path fixture = temporary.resolve("report"); Files.createDirectories(fixture); fixture(fixture);
            server = ReportServer.start(fixture, "127.0.0.1", 0);
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            Path profile = temporary.resolve("chrome-profile"); Files.createDirectories(profile);
            String binary = chromeBinary(); result.put("browserBinary", binary);
            chrome = new ProcessBuilder(binary, "--headless", "--no-sandbox", "--disable-dev-shm-usage",
                    "--remote-debugging-port=0", "--remote-debugging-address=127.0.0.1", "--user-data-dir=" + profile,
                    "--no-first-run", "--no-default-browser-check", "--disable-background-networking", "--disable-extensions",
                    "--window-size=1440,1000", "about:blank").redirectErrorStream(true).redirectOutput(chromeLog.toFile()).start();
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            int debugPort = debugPort(chrome, profile);
            cdp = Cdp.connect(http, pageTarget(http, debugPort));
            cdp.command("Page.enable", Map.of()); cdp.command("Runtime.enable", Map.of()); cdp.command("Network.enable", Map.of());
            cdp.command("Emulation.setDeviceMetricsOverride", Map.of("width", 1440, "height", 1000, "deviceScaleFactor", 1, "mobile", false));
            cdp.command("Page.navigate", Map.of("url", base + "/")); cdp.command("Page.bringToFront", Map.of());
            cdp.await("initial application summary and local WMS", "document.readyState==='complete' && document.querySelector('#networkIslandTotal')?.textContent.trim()!=='—'"
                    + " && document.querySelector('#networkIslandTotal')?.textContent.trim().length>0 && " + loadedImages("/wms?"), WAIT);
            assertTrue(cdp.responses.stream().anyMatch(r -> r.path("url").asText().contains("/api/raster/summary") && r.path("status").asInt() == 200),
                    "The application must request and render the real raster summary");
            checks.add("Initial DOM, /api/raster/summary and decoded local WMS images");

            for (String layer : List.of("connectivity", "connectivity_transit", "elbow_walk", "elbow_air")) {
                cdp.click("input[name=analysisLayer][value=" + layer + "]");
                String condition = "document.querySelector('input[name=analysisLayer]:checked')?.value===" + js(layer)
                        + " && " + loadedImages("/tiles/" + layer + "/POTENTIAL/");
                if (layer.startsWith("elbow_")) condition += " && document.querySelector('#calculationState')?.textContent.trim()==='Готово'";
                cdp.await("ready raster mode " + layer, condition, WAIT);
                cdp.assertHealthy(); checks.add("Layer ready: " + layer);
            }
            cdp.evaluate("(()=>{const s=document.querySelector('#analysisProfile');s.value='STRICT';s.dispatchEvent(new Event('change',{bubbles:true}));return true})()");
            cdp.await("strict profile recalculation", "document.querySelector('#summaryProfile')?.textContent.trim()==='строгий' && document.querySelector('#networkIslandTotal')?.textContent.trim()!=='—' && "
                    + loadedImages("/tiles/elbow_air/STRICT/") + " && document.querySelector('#calculationState')?.textContent.trim()==='Готово'", WAIT);
            checks.add("Profile change updates summary and ready raster URLs");

            cdp.click("#inspectCenter");
            cdp.await("computed cell popup", "!!document.querySelector('.analysis-cell-popup .cell-counts') && !!document.querySelector('.analysis-cell-popup .cell-ratios')", WAIT);
            checks.add("inspectCenter opens a computed cell popup");
            cdp.evaluate("document.querySelector('.leaflet-popup-close-button')?.click();true");

            // Leaflet can pan to fit the cell popup. At z16 that offset can
            // leave both fixture entrances just outside the visible bounds.
            cdp.click("#fitCity");
            cdp.await("fixture view restored after cell inspection",
                    "!document.querySelector('#map .leaflet-pan-anim, #map .leaflet-zoom-anim, #map .analysis-cell-popup')", WAIT);
            cdp.click("#tab-route");
            cdp.await("route tab", "document.querySelector('#tab-route')?.getAttribute('aria-selected')==='true' && !document.querySelector('#panel-route')?.hidden", WAIT);
            cdp.evaluate("document.querySelector('#entrancePicker').open=true;true");
            cdp.await("visible entrance list after zoom", "[...document.querySelectorAll('#entranceSelect option')].some(o=>o.value==='node:1') && [...document.querySelectorAll('#entranceSelect option')].some(o=>o.value==='node:2')", WAIT);
            chooseEntrance(cdp, "node:1", "#listFrom"); chooseEntrance(cdp, "node:2", "#listTo");
            cdp.await("route button", "document.querySelector('#buildRoute') && !document.querySelector('#buildRoute').disabled", WAIT);
            cdp.click("#buildRoute");
            cdp.await("route result", "!!document.querySelector('#routeResult .route-success') && !document.querySelector('#routeResult .route-busy')", WAIT);
            checks.add("Route tab selects two actual fixture entrances and displays a successful graph route");

            cdp.await("all attached map images settled", "[...document.querySelectorAll('#map img.leaflet-tile')].length>0 && [...document.querySelectorAll('#map img.leaflet-tile')].every(i=>i.complete&&i.naturalWidth>0)", WAIT);
            assertEquals(0, cdp.evaluate("[...document.images].filter(i=>i.complete&&i.naturalWidth===0).length").asInt(), "No broken images");
            cdp.assertHealthy(); checks.add("No JS exceptions, console errors, HTTP errors or broken images");
            result.put("status", "passed");
        } catch (Exception | AssertionError failure) {
            result.put("status", "failed"); result.put("failure", failure.toString()); throw failure;
        } finally {
            if (cdp != null) {
                try {
                    result.put("page", cdp.evaluate("({url:location.href,title:document.title,profile:document.querySelector('#analysisProfile')?.value,layer:document.querySelector('input[name=analysisLayer]:checked')?.value,calculation:document.querySelector('#calculationState')?.textContent,bodyText:document.body?.innerText.slice(0,16000),images:[...document.images].map(i=>({src:i.src,complete:i.complete,width:i.naturalWidth,height:i.naturalHeight}))})"));
                } catch (Exception error) { result.put("pageCaptureError", error.toString()); }
                try {
                    JsonNode png = cdp.command("Page.captureScreenshot", Map.of("format", "png", "captureBeyondViewport", false, "fromSurface", true));
                    Files.write(screenshot, Base64.getDecoder().decode(png.path("data").asText())); result.put("screenshot", screenshot.toString());
                } catch (Exception error) { result.put("screenshotError", error.toString()); }
                result.put("javascriptErrors", cdp.errors); result.put("networkResponses", cdp.responses); result.put("networkFailures", cdp.networkFailures);
                cdp.close();
            }
            if (chrome != null) {
                chrome.descendants().forEach(ProcessHandle::destroy); chrome.destroy();
                if (!chrome.waitFor(3, TimeUnit.SECONDS)) chrome.destroyForcibly();
            }
            if (server != null) server.stop(0);
            boolean missingScreenshot = "passed".equals(result.get("status")) && !Files.isRegularFile(screenshot);
            if (missingScreenshot) { result.put("status", "failed"); result.put("failure", "The browser checks passed but no screenshot was captured"); }
            result.put("finishedAt", Instant.now().toString()); result.put("chromeLog", chromeLog.toString());
            JSON.writerWithDefaultPrettyPrinter().writeValue(resultFile.toFile(), result);
            if (missingScreenshot) throw new AssertionError("Browser screenshot missing; inspect target/browser-smoke.json");
        }
    }

    private static String loadedImages(String urlFragment) throws IOException {
        return "(()=>{const images=[...document.querySelectorAll('#map img.leaflet-tile')].filter(i=>i.src.includes(" + js(urlFragment)
                + "));return images.length>0 && images.every(i=>i.complete&&i.naturalWidth===256&&i.naturalHeight===256&&i.classList.contains('leaflet-tile-loaded'))})()";
    }
    private static void chooseEntrance(Cdp cdp, String id, String button) throws Exception {
        cdp.evaluate("(()=>{const s=document.querySelector('#entranceSelect');s.value=" + js(id) + ";s.dispatchEvent(new Event('change',{bubbles:true}));return s.value})()");
        cdp.click(button);
    }
    private static String js(String value) throws IOException { return JSON.writeValueAsString(value); }

    private static String chromeBinary() {
        String configured = System.getenv("CHROME_BIN");
        if (configured != null && !configured.isBlank()) {
            assertTrue(Files.isExecutable(Path.of(configured)), "CHROME_BIN is not executable: " + configured); return configured;
        }
        for (String directory : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
            for (String name : List.of("google-chrome", "google-chrome-stable", "chromium", "chromium-browser")) {
                Path file = Path.of(directory, name); if (Files.isRegularFile(file) && Files.isExecutable(file)) return file.toString();
            }
        }
        throw new AssertionError("YOMGAQ_BROWSER=1 requires Chrome/Chromium on PATH or an executable CHROME_BIN");
    }
    private static int debugPort(Process chrome, Path profile) throws Exception {
        Path active = profile.resolve("DevToolsActivePort"); long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < end) {
            if (!chrome.isAlive()) throw new IOException("Chrome exited before CDP became ready; inspect target/browser-chrome.log");
            if (Files.isRegularFile(active)) {
                List<String> lines = Files.readAllLines(active);
                if (!lines.isEmpty()) try { int port = Integer.parseInt(lines.get(0).trim()); if (port > 0 && port <= 65535) return port; } catch (NumberFormatException ignored) { }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Chrome did not publish DevToolsActivePort within 20 seconds");
    }
    private static URI pageTarget(HttpClient http, int port) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        URI uri = URI.create("http://127.0.0.1:" + port + "/json/list");
        while (System.nanoTime() < end) {
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) for (JsonNode target : JSON.readTree(response.body())) {
                if (target.path("type").asText().equals("page") && target.path("webSocketDebuggerUrl").isTextual()) return URI.create(target.path("webSocketDebuggerUrl").asText());
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Chrome has no debuggable page target");
    }

    private static final class Cdp implements WebSocket.Listener, AutoCloseable {
        private final AtomicInteger sequence = new AtomicInteger();
        private final Map<Integer, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
        private final StringBuilder buffer = new StringBuilder();
        final List<JsonNode> errors = new CopyOnWriteArrayList<>(), responses = new CopyOnWriteArrayList<>(), networkFailures = new CopyOnWriteArrayList<>();
        private WebSocket socket;
        static Cdp connect(HttpClient http, URI uri) throws Exception {
            Cdp cdp = new Cdp(); cdp.socket = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5)).buildAsync(uri, cdp).get(8, TimeUnit.SECONDS); return cdp;
        }
        @Override public void onOpen(WebSocket socket) { socket.request(1); }
        @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                try {
                    JsonNode message = JSON.readTree(buffer.toString());
                    if (message.has("id")) {
                        CompletableFuture<JsonNode> result = pending.remove(message.path("id").asInt());
                        if (result != null) result.complete(message);
                    } else {
                        String method = message.path("method").asText(); JsonNode params = message.path("params");
                        if (method.equals("Runtime.exceptionThrown") || (method.equals("Runtime.consoleAPICalled") && params.path("type").asText().equals("error"))) errors.add(message);
                        else if (method.equals("Network.responseReceived")) responses.add(params.path("response"));
                        else if (method.equals("Network.loadingFailed") && !params.path("canceled").asBoolean() && !params.path("errorText").asText().equals("net::ERR_ABORTED")) networkFailures.add(params);
                    }
                } catch (Exception error) { pending.values().forEach(f -> f.completeExceptionally(error)); }
                finally { buffer.setLength(0); }
            }
            socket.request(1); return CompletableFuture.completedFuture(null);
        }
        @Override public void onError(WebSocket socket, Throwable error) { pending.values().forEach(f -> f.completeExceptionally(error)); }
        JsonNode command(String method, Map<String, ?> params) throws Exception {
            int id = sequence.incrementAndGet(); CompletableFuture<JsonNode> future = new CompletableFuture<>(); pending.put(id, future);
            try {
                socket.sendText(JSON.writeValueAsString(Map.of("id", id, "method", method, "params", params)), true).get(5, TimeUnit.SECONDS);
                JsonNode response = future.get(10, TimeUnit.SECONDS);
                if (response.has("error")) throw new IOException("CDP " + method + ": " + response.path("error"));
                return response.path("result");
            } finally { pending.remove(id); }
        }
        JsonNode evaluate(String expression) throws Exception {
            JsonNode result = command("Runtime.evaluate", Map.of("expression", expression, "returnByValue", true, "awaitPromise", true, "timeout", 5000));
            if (result.has("exceptionDetails")) throw new AssertionError("Browser expression failed: " + result.path("exceptionDetails"));
            return result.path("result").path("value");
        }
        void click(String selector) throws Exception {
            assertTrue(evaluate("(()=>{const e=document.querySelector(" + js(selector) + ");if(!e||e.disabled)return false;e.click();return true})()").asBoolean(), "Missing or disabled UI control: " + selector);
        }
        void await(String description, String expression, Duration timeout) throws Exception {
            long end = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < end) {
                assertHealthy();
                if (evaluate("Boolean(" + expression + ")").asBoolean()) return;
                Thread.sleep(150);
            }
            throw new AssertionError("Timed out waiting for " + description + "; see browser-smoke.json and browser-smoke.png");
        }
        void assertHealthy() {
            assertTrue(errors.isEmpty(), () -> "JavaScript errors: " + errors);
            assertTrue(networkFailures.isEmpty(), () -> "Browser network failures: " + networkFailures);
            List<JsonNode> failed = responses.stream().filter(r -> r.path("status").asInt() >= 400).toList();
            assertTrue(failed.isEmpty(), () -> "HTTP errors observed by Chrome: " + failed);
        }
        @Override public void close() {
            try { socket.sendClose(WebSocket.NORMAL_CLOSURE, "smoke complete").get(1, TimeUnit.SECONDS); }
            catch (Exception ignored) { socket.abort(); }
        }
    }

    private static void fixture(Path directory) throws IOException {
        Graph graph = new Graph();
        double[][] coordinates = {{49.1114,55.794},{49.112,55.794},{49.1126,55.794},{49.1132,55.7944},{49.1138,55.7944},{49.111,55.7948}};
        for (int i = 0; i < coordinates.length; i++) graph.vertex(i + 1, coordinates[i][0], coordinates[i][1], "0");
        addEdge(graph, 0, 1, Status.CONFIRMED, "footway"); addEdge(graph, 1, 2, Status.UNKNOWN, "footway");
        addEdge(graph, 3, 4, Status.CONFIRMED, "footway"); addEdge(graph, 2, 3, Status.CONFIRMED, "transit");
        try (OutputStream output = new GZIPOutputStream(Files.newOutputStream(directory.resolve("graph.json.gz")))) {
            Map<String, Object> saved = new LinkedHashMap<>(); saved.put("vertices", graph.vertices); saved.put("edges", graph.edges);
            JSON.writeValue(output, saved);
        }
        Map<String, Integer> index = new LinkedHashMap<>(); List<Object> entrances = new ArrayList<>(), network = new ArrayList<>(), context = new ArrayList<>();
        for (Graph.Vertex vertex : graph.vertices) {
            String id = "node:" + vertex.osmNodeId(); index.put(id, vertex.id());
            entrances.add(feature(Map.of("type", "Point", "coordinates", List.of(vertex.lon(), vertex.lat())),
                    Map.of("id", id, "osmId", vertex.osmNodeId(), "name", "CI вход " + vertex.osmNodeId(), "address", "Тестовая улица " + vertex.osmNodeId(),
                            "status", "CONFIRMED", "connection", "DIRECT", "connectedStrict", vertex.id() < 2, "connectedPotential", vertex.id() < 5)));
        }
        for (Graph.Edge edge : graph.edges) {
            Graph.Vertex a = graph.vertices.get(edge.from()), b = graph.vertices.get(edge.to());
            Map<String, Object> line = Map.of("type", "LineString", "coordinates", List.of(List.of(a.lon(), a.lat()), List.of(b.lon(), b.lat())));
            if (!edge.kind().equals("transit")) {
                network.add(feature(line, Map.of("id", edge.id(), "osmId", edge.osmId(), "kind", edge.kind(), "status", edge.status().name(), "lengthM", edge.lengthM())));
                context.add(feature(line, Map.of("id", "way:" + edge.osmId(), "kind", "highway", "subtype", "footway", "name", "Тестовая дорожка")));
            }
        }
        JSON.writeValue(directory.resolve("entrance-index.json").toFile(), index);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("city", "Казань — синтетический браузерный тест"); summary.put("bounds", List.of(49.107,55.790,49.117,55.798));
        summary.put("snapshot", "2026-12-13T00:02:44Z"); summary.put("generatedAt", "2026-12-14T00:00:00Z");
        summary.put("source", Map.of("timestamp", "2026-12-13T00:02:44Z"));
        summary.put("counts", Map.of("entrances", 6, "buildings", 2, "buildingsWithoutEntrances", 0, "graphVertices", 6, "graphEdges", 4, "transitRoutes", 1, "vehicleConfirmedTransitRoutes", 1));
        summary.put("metrics", Map.of("entranceMappingCoverage", 1)); summary.put("warnings", List.of()); summary.put("limits", List.of("Synthetic fixture for browser verification"));
        JSON.writeValue(directory.resolve("summary.json").toFile(), summary);
        Map<String, Object> city = rectangle(49.107,55.790,49.117,55.798);
        writeLayer(directory, "city", List.of(feature(city, Map.of("name", "Тестовая граница"))));
        writeLayer(directory, "districts", List.of(feature(city, Map.of("name", "Тестовый район"))));
        writeLayer(directory, "entrances", entrances); writeLayer(directory, "network", network); writeLayer(directory, "roads", context);
        writeLayer(directory, "buildings", List.of(feature(rectangle(49.1113,55.7938,49.1117,55.794), Map.of("id", "way:500", "name", "Тестовый дом 1", "entrances", 1)),
                feature(rectangle(49.1131,55.7944,49.1135,55.7946), Map.of("id", "way:501", "name", "Тестовый дом 2", "entrances", 1))));
        for (String layer : List.of("cells", "transit", "gaps")) writeLayer(directory, layer, List.of());
        Map<String, Object> metadata = Map.of("contextGeometryComplete", true, "source", "Synthetic OSM-compatible fixture", "warnings", List.of());
        JSON.writeValue(directory.resolve("osm-context.geojson").toFile(), Map.of("type", "FeatureCollection", "features", context, "metadata", metadata));
        JSON.writeValue(directory.resolve("context-metadata.json").toFile(), metadata);
    }
    private static void addEdge(Graph graph, int from, int to, Status status, String kind) {
        Graph.Vertex a = graph.vertices.get(from), b = graph.vertices.get(to);
        graph.edge(from, to, Geo.distance(a.lon(), a.lat(), b.lon(), b.lat()), status, true, true, true, kind,
                kind.equals("transit") ? "relation" : "way", 100 + graph.edges.size(), List.of());
    }
    private static Map<String, Object> rectangle(double w, double s, double e, double n) {
        return Map.of("type", "Polygon", "coordinates", List.of(List.of(List.of(w,s),List.of(e,s),List.of(e,n),List.of(w,n),List.of(w,s))));
    }
    private static Map<String, Object> feature(Map<String, Object> geometry, Map<String, ?> properties) { return Map.of("type", "Feature", "geometry", geometry, "properties", properties); }
    private static void writeLayer(Path directory, String name, List<?> features) throws IOException {
        JSON.writeValue(directory.resolve(name + ".geojson").toFile(), Map.of("type", "FeatureCollection", "features", features));
    }
}
