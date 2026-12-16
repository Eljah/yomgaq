package org.yomgaq.web;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;
import org.yomgaq.geo.Geo;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import org.yomgaq.gis.RasterTileService;
import org.yomgaq.gis.WmsService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** HTTP GIS over a completed analysis. Only the derived raster cache is written. */
public final class ReportServer {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> LAYERS = Set.of("city", "districts", "cells", "buildings", "entrances", "network", "roads", "transit", "gaps");
    private static final int FEATURE_LIMIT = 50_000;
    private static final String ATTRIBUTION = "© OpenStreetMap contributors, ODbL 1.0";
    private static final Set<String> RESOURCES = Set.of("/index.html", "/app.js", "/style.css", "/favicon.svg", "/yomgaq.svg",
            "/vendor/leaflet/leaflet.js", "/vendor/leaflet/leaflet.css", "/vendor/leaflet/LICENSE",
            "/vendor/leaflet/images/layers.png", "/vendor/leaflet/images/layers-2x.png",
            "/vendor/leaflet/images/marker-icon.png", "/vendor/leaflet/images/marker-icon-2x.png",
            "/vendor/leaflet/images/marker-shadow.png");

    private final Path reportDirectory;
    private final JsonNode summary;
    private final double detourGoodRatio = Double.parseDouble(System.getProperty("yomgaq.map.detourGoodRatio", "1"));
    private final double detourBadRatio = Double.parseDouble(System.getProperty("yomgaq.map.detourBadRatio", "3"));
    private final int minimumDetourPairs = Integer.parseInt(System.getProperty("yomgaq.map.minimumDetourPairs", "5"));
    final Map<String, Integer> entrances = new LinkedHashMap<>();
    final Graph graph = new Graph();
    private volatile WmsService wms;
    private volatile RasterTileService raster;
    /** A few layers, not a second full copy of every city layer, remain in memory. */
    private final LinkedHashMap<String, LayerData> cache = new LinkedHashMap<>(8, .75f, true);

    ReportServer(Path reportDirectory) throws IOException {
        if (!Double.isFinite(detourGoodRatio) || !Double.isFinite(detourBadRatio) || detourGoodRatio <= 0 || detourBadRatio <= detourGoodRatio || minimumDetourPairs < 1) throw new IllegalArgumentException("Invalid detour map scale");
        this.reportDirectory = reportDirectory.toAbsolutePath().normalize();
        summary = JSON.readTree(this.reportDirectory.resolve("summary.json").toFile());
        if (summary == null || !summary.isObject()) throw new IOException("Analysis summary is missing or invalid");
        JsonNode index = JSON.readTree(this.reportDirectory.resolve("entrance-index.json").toFile());
        if (index == null || !index.isObject()) throw new IOException("Entrance index is missing or invalid");
        Iterator<Map.Entry<String, JsonNode>> entries = index.fields();
        while (entries.hasNext()) {
            var entry = entries.next();
            if (!entry.getValue().canConvertToInt()) throw new IOException("Invalid entrance vertex index");
            entrances.put(entry.getKey(), entry.getValue().intValue());
        }
        loadGraph(this.reportDirectory.resolve("graph.json.gz"));
        for (int vertex : entrances.values()) if (vertex >= graph.vertices.size()) throw new IOException("Entrance vertex is outside the saved graph");
    }

    public static HttpServer start(Path reportDirectory, String bind, int port) throws IOException {
        if (port < 0 || port > 65535) throw new IllegalArgumentException("Port must be between 0 and 65535");
        ReportServer application = new ReportServer(reportDirectory);
        HttpServer server = HttpServer.create(new InetSocketAddress(bind, port), 64);
        AtomicInteger sequence = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(4, task -> {
            Thread worker = new Thread(task, "yomgaq-http-" + sequence.incrementAndGet());
            worker.setDaemon(true);
            return worker;
        });
        server.setExecutor(executor);
        server.createContext("/", application::handle);
        server.start();
        return new ManagedServer(server, executor, application);
    }

    private synchronized WmsService wms() throws IOException {
        if (wms == null) wms = new WmsService(reportDirectory);
        return wms;
    }

    private synchronized RasterTileService raster() throws IOException {
        if (raster == null) raster = new RasterTileService(reportDirectory, graph, entrances);
        return raster;
    }

    private void loadGraph(Path path) throws IOException {
        try (InputStream input = new GZIPInputStream(Files.newInputStream(path)); JsonParser parser = JSON.getFactory().createParser(input)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) throw new IOException("Invalid graph object");
            boolean verticesSeen = false, edgesSeen = false;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                if (parser.currentToken() != JsonToken.FIELD_NAME) throw new IOException("Invalid graph field");
                String field = parser.currentName();
                JsonToken token = parser.nextToken();
                if ("vertices".equals(field)) {
                    if (verticesSeen || token != JsonToken.START_ARRAY) throw new IOException("Invalid vertices array");
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        Graph.Vertex vertex = JSON.readValue(parser, Graph.Vertex.class);
                        if (vertex.id() != graph.vertices.size() || !Double.isFinite(vertex.lon()) || !Double.isFinite(vertex.lat())) throw new IOException("Invalid ordered graph vertex");
                        int actual = graph.vertex(vertex.osmNodeId(), vertex.lon(), vertex.lat(), vertex.level());
                        if (actual != vertex.id()) throw new IOException("Duplicate graph vertex key");
                    }
                    verticesSeen = true;
                } else if ("edges".equals(field)) {
                    if (!verticesSeen || edgesSeen || token != JsonToken.START_ARRAY) throw new IOException("Edges must follow vertices");
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        Graph.Edge edge = JSON.readValue(parser, Graph.Edge.class);
                        if (edge.from() < 0 || edge.to() < 0 || edge.from() >= graph.vertices.size() || edge.to() >= graph.vertices.size()
                                || !Double.isFinite(edge.lengthM()) || edge.lengthM() < 0 || edge.status() == null || edge.kind() == null) throw new IOException("Invalid graph edge");
                        // Disabled edges were omitted by Analyzer; regenerate contiguous IDs and adjacency.
                        graph.edge(edge.from(), edge.to(), edge.lengthM(), edge.status(), edge.walkAllowed(), edge.forward(), edge.backward(), edge.kind(), edge.osmType(), edge.osmId(), edge.reasons() == null ? List.of() : edge.reasons());
                    }
                    edgesSeen = true;
                } else parser.skipChildren();
            }
            if (!verticesSeen || !edgesSeen) throw new IOException("Incomplete saved graph");
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if (!method.equals("GET") && !method.equals("HEAD")) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                sendJson(exchange, 405, Map.of("error", "method_not_allowed", "message", "Доступно только чтение: GET или HEAD"));
                return;
            }
            String path = exchange.getRequestURI().getPath();
            Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
            if (path.startsWith("/tiles/")) { rasterImage(exchange, path, query); return; }
            switch (path) {
                case "/api/health" -> sendJson(exchange, 200, Map.of("status", "ok", "application", "yomgaq", "graphVertices", graph.vertices.size(), "graphEdges", graph.edges.size()));
                case "/api/summary" -> sendJson(exchange, 200, summaryView());
                case "/api/layer" -> sendJson(exchange, 200, layer(query));
                case "/api/route" -> sendJson(exchange, 200, route(query));
                case "/api/repair-priority" -> {
                    var data="flats".equals(query.get("weight")) ? wms().weighted() : wms().priorities();
                    if(data==null) sendJson(exchange,404,Map.of("message","Для этого отчёта выполните команду priorities и перезапустите сервер."));
                    else sendJson(exchange,200,data);
                }
                case "/wms" -> wms(exchange, query);
                case "/api/raster/summary" -> sendJson(exchange, 200, raster().summary(profile(query.getOrDefault("profile", "POTENTIAL"))));
                case "/api/raster/status" -> sendJson(exchange, 200, raster().status(profile(query.getOrDefault("profile", "POTENTIAL")),
                        RasterTileService.integer(query.getOrDefault("cellPixels", "64")), query.get("tiles")));
                case "/api/raster/cell" -> rasterCell(exchange, query);
                default -> staticResource(exchange, path);
            }
        } catch (IllegalArgumentException error) {
            sendJson(exchange, 400, Map.of("error", "invalid_request", "message", error.getMessage() == null ? "Некорректный запрос" : error.getMessage()));
        } catch (IOException error) {
            System.err.println("HTTP data error: " + error.getClass().getSimpleName() + ": " + error.getMessage());
            sendJson(exchange, 500, Map.of("error", "report_unavailable", "message", "Не удалось прочитать данные завершённого анализа"));
        } catch (RuntimeException error) {
            System.err.println("HTTP calculation error: " + error.getClass().getSimpleName());
            sendJson(exchange, 500, Map.of("error", "calculation_failed", "message", "Расчёт временно недоступен"));
        } finally {
            exchange.close();
        }
    }

    private void wms(HttpExchange exchange, Map<String, String> query) throws IOException {
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (host == null || host.length() > 255 || !host.matches("[A-Za-z0-9.\\[\\]:-]+")) host = "localhost:" + exchange.getLocalAddress().getPort();
        WmsService.Response response = wms().request(query, "http://" + host + "/wms");
        exchange.getResponseHeaders().set("Cache-Control", response.cacheable() ? "no-cache" : "no-store");
        send(exchange, response.status(), response.contentType(), response.body());
    }

    private void rasterImage(HttpExchange exchange, String path, Map<String, String> query) throws IOException {
        String[] parts = path.split("/", -1);
        if (parts.length != 7 || !parts[6].endsWith(".png")) throw new IllegalArgumentException("Tile URL must be /tiles/layer/profile/z/x/y.png");
        RasterTileService.ImageResponse response = raster().tile(parts[2], profile(parts[3]), RasterTileService.integer(parts[4]),
                RasterTileService.integer(parts[5]), RasterTileService.integer(parts[6].substring(0, parts[6].length() - 4)),
                RasterTileService.integer(query.getOrDefault("cellPixels", "64")));
        exchange.getResponseHeaders().set("Cache-Control", response.ready() ? "no-cache" : "no-store");
        exchange.getResponseHeaders().set("X-Yomgaq-Dataset", response.datasetId());
        exchange.getResponseHeaders().set("X-Yomgaq-Tile-State", response.ready() ? "ready" : response.status() == 202 ? "pending" : "error");
        if (!response.ready()) exchange.getResponseHeaders().set("Retry-After", "2");
        send(exchange, response.status(), "image/png", response.body());
    }

    private void rasterCell(HttpExchange exchange, Map<String, String> query) throws IOException {
        RasterTileService.ApiResponse response = raster().cell(required(query, "layer"), profile(query.getOrDefault("profile", "POTENTIAL")),
                RasterTileService.integer(required(query, "z")), RasterTileService.integer(required(query, "x")), RasterTileService.integer(required(query, "y")),
                RasterTileService.integer(required(query, "column")), RasterTileService.integer(required(query, "row")),
                RasterTileService.integer(query.getOrDefault("cellPixels", "64")));
        sendJson(exchange, response.status(), response.body());
    }

    private ObjectNode layer(Map<String, String> query) throws IOException {
        String name = query.getOrDefault("name", "");
        if (!LAYERS.contains(name)) throw new IllegalArgumentException("Неизвестный слой карты");
        Status.Profile profile = profile(query.getOrDefault("profile", "STRICT"));
        if (profile != Status.Profile.STRICT && profile != Status.Profile.POTENTIAL) throw new IllegalArgumentException("Для тематических слоёв доступны STRICT и POTENTIAL");
        String metric = query.getOrDefault("metric", "connectivity");
        if (!Set.of("connectivity", "detour", "coverage").contains(metric)) throw new IllegalArgumentException("Неизвестная метрика: доступны connectivity, detour, coverage");
        Envelope bounds = query.containsKey("bbox") ? bbox(query.get("bbox")) : null;
        if (query.containsKey("zoom")) {
            int zoom;
            try { zoom = Integer.parseInt(query.get("zoom")); } catch (NumberFormatException error) { throw new IllegalArgumentException("Некорректный масштаб карты"); }
            if (zoom < 0 || zoom > 22) throw new IllegalArgumentException("Масштаб должен быть от 0 до 22");
        }
        LayerData layer = getLayer(name);
        List<IndexedFeature> selected = bounds == null ? layer.features : layer.query(bounds);
        ObjectNode response = JSON.createObjectNode(); response.put("type", "FeatureCollection");
        response.put("layer", name); response.put("profile", profile.name()); response.put("metric", metric); response.put("attribution", ATTRIBUTION);
        response.put("matched", selected.size()); response.put("limit", FEATURE_LIMIT); response.put("truncated", selected.size() > FEATURE_LIMIT);
        ArrayNode features = response.putArray("features");
        int limit = Math.min(FEATURE_LIMIT, selected.size());
        for (int i = 0; i < limit; i++) features.add(scenarioFeature(selected.get(i).feature, name, profile, metric));
        return response;
    }

    private ObjectNode summaryView() {
        ObjectNode response = summary.deepCopy();
        response.set("mapMetrics", JSON.valueToTree(Map.of("detour", Map.of("goodRatio", detourGoodRatio, "badRatio", detourBadRatio,
                "minimumPairs", minimumDetourPairs, "statistic", "P90 of route length / straight-line distance in sampled reachable entrance pairs"))));
        return response;
    }

    private ObjectNode scenarioFeature(ObjectNode original, String layer, Status.Profile profile, String metric) {
        if (!Set.of("districts", "cells", "network", "entrances").contains(layer)) return original;
        // Only properties vary by scenario; keep immutable coordinate arrays shared.
        ObjectNode feature = JSON.createObjectNode(); feature.setAll(original);
        ObjectNode properties = original.path("properties").isObject() ? ((ObjectNode) original.get("properties")).deepCopy() : JSON.createObjectNode();
        feature.set("properties", properties);
        boolean strict = profile == Status.Profile.STRICT;
        if (layer.equals("districts") || layer.equals("cells")) {
            String scenario = strict ? "strict" : "potential";
            properties.put("metric", metric); properties.putNull("score"); properties.putNull("metricValue");
            if (metric.equals("detour")) {
                JsonNode circuity = properties.get(scenario + "CircuityP90");
                int pairs = properties.path(scenario + "ReachablePairs").asInt(0);
                properties.put("metricSamplePairs", pairs); properties.put("metricMinimumPairs", minimumDetourPairs);
                if (circuity != null && circuity.isNumber() && Double.isFinite(circuity.doubleValue()) && circuity.doubleValue() > 0) {
                    properties.set("metricValue", circuity);
                    if (pairs >= minimumDetourPairs) properties.put("score", Math.max(0, Math.min(100, (detourBadRatio - circuity.doubleValue()) / (detourBadRatio - detourGoodRatio) * 100)));
                }
            } else {
                JsonNode value = properties.get(metric.equals("coverage") ? "entranceMappingCoverage" : scenario + "PairConnectivity");
                if (value != null && value.isNumber() && Double.isFinite(value.doubleValue())) {
                    properties.set("metricValue", value); properties.put("score", Math.max(0, Math.min(100, value.doubleValue() * 100)));
                }
            }
            JsonNode connected = properties.get(strict ? "strictConnected" : "potentialConnected");
            if (connected != null) properties.set("connected", connected);
            if (properties.has("entranceMappingCoverage")) properties.set("coverage", properties.get("entranceMappingCoverage"));
        }
        if (layer.equals("network") || layer.equals("entrances")) {
            JsonNode component = properties.get(strict ? "componentStrict" : "componentPotential");
            if (component != null) properties.set("component", component);
            JsonNode connected = properties.get(strict ? "connectedStrict" : "connectedPotential");
            if (connected != null) properties.set("connected", connected);
        }
        return feature;
    }

    private synchronized LayerData getLayer(String name) throws IOException {
        LayerData found = cache.get(name); if (found != null) return found;
        Path file = reportDirectory.resolve(name + ".geojson");
        if (!Files.isRegularFile(file)) throw new IOException("Requested report layer is unavailable");
        LayerData loaded = new LayerData();
        try (JsonParser parser = JSON.getFactory().createParser(Files.newInputStream(file))) {
            if (parser.nextToken() != JsonToken.START_OBJECT) throw new IOException("Invalid GeoJSON collection");
            boolean featuresSeen = false;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                if (parser.currentToken() != JsonToken.FIELD_NAME) throw new IOException("Invalid GeoJSON field");
                String field = parser.currentName(); JsonToken token = parser.nextToken();
                if ("features".equals(field)) {
                    if (featuresSeen || token != JsonToken.START_ARRAY) throw new IOException("Invalid GeoJSON features");
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        JsonNode feature = JSON.readTree(parser);
                        if (!feature.isObject() || !feature.path("type").asText().equals("Feature")) throw new IOException("Invalid report feature");
                        Envelope envelope = new Envelope(); extendEnvelope(feature.path("geometry"), envelope);
                        IndexedFeature indexed = new IndexedFeature(loaded.features.size(), (ObjectNode) feature, envelope);
                        loaded.features.add(indexed);
                        if (!envelope.isNull()) loaded.index.insert(envelope, indexed);
                    }
                    featuresSeen = true;
                } else parser.skipChildren();
            }
            if (!featuresSeen) throw new IOException("GeoJSON features were not found");
        }
        loaded.index.build();
        while (cache.size() >= 3) cache.remove(cache.keySet().iterator().next());
        cache.put(name, loaded);
        return loaded;
    }

    private Map<String, Object> route(Map<String, String> query) {
        String from = required(query, "from"), to = required(query, "to");
        if (!entrances.containsKey(from) || !entrances.containsKey(to)) throw new IllegalArgumentException("Начало и конец должны быть входами из текущего набора данных");
        Status.Profile profile = profile(query.getOrDefault("profile", "STRICT"));
        String transitParameter = query.getOrDefault("transit", "false");
        if (!transitParameter.equals("true") && !transitParameter.equals("false")) throw new IllegalArgumentException("Параметр transit должен быть true или false");
        boolean transit = Boolean.parseBoolean(transitParameter);
        int source = entrances.get(from), target = entrances.get(to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from); result.put("to", to); result.put("profile", profile.name()); result.put("transitAllowed", transit);
        result.put("attribution", ATTRIBUTION);
        if (source < 0 || target < 0) {
            result.put("found", false); result.put("reasons", List.of("Один из входов не имеет подключения к пешеходному графу."));
            return result;
        }
        Graph.Route route = graph.route(source, target, profile, transit, Double.POSITIVE_INFINITY);
        if (route == null) {
            result.put("found", false);
            List<String> reasons = new ArrayList<>();
            reasons.add("В выбранном сценарии между входами нет направленного пути в загруженном графе.");
            if (profile == Status.Profile.STRICT) reasons.add("Неизвестные и ограниченные проходы исключены из строгого сценария.");
            if (transit) reasons.add("Учтены только транспортные связи из модели, соответствующие выбранному профилю.");
            reasons.add("Доступность такси и места посадки не установлена: автоматическая связь между островами не добавлена.");
            result.put("reasons", reasons); return result;
        }
        List<List<Double>> coordinates = new ArrayList<>();
        for (int vertexId : route.vertexIds()) { Graph.Vertex v = graph.vertices.get(vertexId); coordinates.add(List.of(v.lon(), v.lat())); }
        if (coordinates.size() == 1) coordinates.add(coordinates.get(0));
        LinkedHashSet<String> reasons = new LinkedHashSet<>();
        boolean transitUsed = false; int unknownEdges = 0, limitedEdges = 0, blockedEdges = 0;
        for (int edgeId : route.edgeIds()) {
            Graph.Edge edge = graph.edges.get(edgeId);
            transitUsed |= edge.kind().equals("transit");
            if (edge.status() == Status.UNKNOWN) unknownEdges++;
            if (edge.status() == Status.LIMITED) limitedEdges++;
            if (edge.status() == Status.BLOCKED) blockedEdges++;
            if (reasons.size() < 50) reasons.addAll(edge.reasons());
        }
        if (unknownEdges > 0) reasons.add("Маршрут содержит проходы с неизвестными условиями: " + unknownEdges + ".");
        if (limitedEdges > 0) reasons.add("Маршрут содержит проходы с ограничениями: " + limitedEdges + ".");
        if (profile == Status.Profile.WALK) reasons.add("Это маршрут обычной ходьбы, а не подтверждение инклюзивной доступности.");
        if (transitUsed) {
            reasons.add("Время ожидания, расписание и фактический выход доступного транспорта не проверялись.");
            reasons.add("Расстояние поездки между платформами оценено по прямой и не является геометрией транспортного маршрута.");
        }
        Graph.Vertex a = graph.vertices.get(source), b = graph.vertices.get(target);
        double straight = Geo.distance(a.lon(), a.lat(), b.lon(), b.lat());
        result.put("found", true); result.put("distanceM", Geo.round(route.distanceM(), 2));
        result.put("straightDistanceM", Geo.round(straight, 2)); result.put("transitUsed", transitUsed);
        result.put("unknownEdges", unknownEdges); result.put("limitedEdges", limitedEdges); result.put("blockedEdges", blockedEdges);
        result.put("geometry", Map.of("type", "LineString", "coordinates", coordinates));
        result.put("reasons", reasons.stream().limit(60).toList());
        if (!transitUsed) {
            if (straight > .01) result.put("circuityRatio", Geo.round(route.distanceM() / straight, 3));
            Graph.Route baseline = profile == Status.Profile.WALK ? route : graph.route(source, target, Status.Profile.WALK, false, Double.POSITIVE_INFINITY);
            if (baseline != null) {
                result.put("walkingBaselineM", Geo.round(baseline.distanceM(), 2));
                if (baseline.distanceM() > .01) result.put("detourRatio", Geo.round(route.distanceM() / baseline.distanceM(), 3));
                result.put("extraDistanceM", Geo.round(Math.max(0, route.distanceM() - baseline.distanceM()), 2));
            }
        }
        return result;
    }

    private void staticResource(HttpExchange exchange, String requestedPath) throws IOException {
        String path = requestedPath.equals("/") ? "/index.html" : requestedPath;
        if (!RESOURCES.contains(path)) {
            sendJson(exchange, 404, Map.of("error", "not_found", "message", "Ресурс не найден")); return;
        }
        try (InputStream input = ReportServer.class.getResourceAsStream("/web" + path)) {
            if (input == null) { sendJson(exchange, 404, Map.of("error", "not_found", "message", "Ресурс интерфейса не найден")); return; }
            String type = path.endsWith(".html") ? "text/html; charset=utf-8" : path.endsWith(".js") ? "application/javascript; charset=utf-8" : path.endsWith(".css") ? "text/css; charset=utf-8" : path.endsWith(".svg") ? "image/svg+xml" : path.endsWith(".png") ? "image/png" : "text/plain; charset=utf-8";
            exchange.getResponseHeaders().set("Cache-Control", path.startsWith("/vendor/") ? "public, max-age=86400" : "no-cache");
            send(exchange, 200, type, input.readAllBytes());
        }
    }

    private static void sendJson(HttpExchange exchange, int status, Object object) throws IOException {
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        send(exchange, status, "application/json; charset=utf-8", JSON.writeValueAsBytes(object));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] bytes) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", type); headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
        headers.set("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https://tile.openstreetmap.org; connect-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'");
        headers.set("Vary", "Accept-Encoding");
        boolean gzip = !type.equals("image/png") && bytes.length > 1024 && exchange.getRequestHeaders().getFirst("Accept-Encoding") != null
                && exchange.getRequestHeaders().getFirst("Accept-Encoding").toLowerCase(Locale.ROOT).contains("gzip");
        if (gzip) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (GZIPOutputStream compressed = new GZIPOutputStream(buffer)) { compressed.write(bytes); }
            bytes = buffer.toByteArray(); headers.set("Content-Encoding", "gzip");
        }
        if (exchange.getRequestMethod().equals("HEAD")) {
            headers.set("Content-Length", Integer.toString(bytes.length)); exchange.sendResponseHeaders(status, -1); return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private static Map<String, String> query(String raw) {
        if (raw == null || raw.isBlank()) return Map.of();
        if (raw.length() > 8192) throw new IllegalArgumentException("Слишком длинный запрос");
        String[] parts = raw.split("&"); if (parts.length > 16) throw new IllegalArgumentException("Слишком много параметров");
        Map<String, String> result = new LinkedHashMap<>();
        for (String part : parts) {
            String[] pair = part.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8), value = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
            if (key.length() > 40 || value.length() > 4096 || result.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Некорректные или повторяющиеся параметры");
        }
        return result;
    }

    private static String required(Map<String, String> query, String key) {
        String value = query.getOrDefault(key, "");
        if (value.isBlank() || value.length() > 100) throw new IllegalArgumentException("Не указан корректный параметр " + key);
        return value;
    }

    private static Status.Profile profile(String value) {
        try { return Status.Profile.valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("Неизвестный профиль: доступны STRICT, POTENTIAL, ASSISTED, WALK"); }
    }

    private static Envelope bbox(String value) {
        String[] parts = value.split(",", -1);
        if (parts.length != 4) throw new IllegalArgumentException("bbox должен содержать west,south,east,north");
        double[] v = new double[4];
        try { for (int i = 0; i < 4; i++) { v[i] = Double.parseDouble(parts[i]); if (!Double.isFinite(v[i])) throw new NumberFormatException(); } }
        catch (NumberFormatException error) { throw new IllegalArgumentException("Координаты bbox должны быть конечными числами"); }
        if (v[0] < -180 || v[2] > 180 || v[1] < -90 || v[3] > 90 || v[0] > v[2] || v[1] > v[3]) throw new IllegalArgumentException("Некорректные границы bbox");
        return new Envelope(v[0], v[2], v[1], v[3]);
    }

    private static void extendEnvelope(JsonNode geometry, Envelope envelope) {
        if (geometry.isMissingNode() || geometry.isNull()) return;
        if (geometry.path("type").asText().equals("GeometryCollection")) {
            for (JsonNode item : geometry.path("geometries")) extendEnvelope(item, envelope);
        } else coordinatesEnvelope(geometry.path("coordinates"), envelope);
    }

    private static void coordinatesEnvelope(JsonNode node, Envelope envelope) {
        if (!node.isArray()) return;
        if (node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber()) {
            double x = node.get(0).doubleValue(), y = node.get(1).doubleValue();
            if (Double.isFinite(x) && Double.isFinite(y)) envelope.expandToInclude(x, y);
        } else for (JsonNode item : node) coordinatesEnvelope(item, envelope);
    }

    private record IndexedFeature(int order, ObjectNode feature, Envelope envelope) { }
    /** Closing a server also interrupts queued exact calculations and releases its workers. */
    private static final class ManagedServer extends HttpServer {
        private final HttpServer delegate;
        private final ExecutorService executor;
        private final ReportServer application;
        ManagedServer(HttpServer delegate, ExecutorService executor, ReportServer application) { this.delegate = delegate; this.executor = executor; this.application = application; }
        @Override public void bind(InetSocketAddress address, int backlog) throws IOException { delegate.bind(address, backlog); }
        @Override public void start() { delegate.start(); }
        @Override public void setExecutor(Executor executor) { delegate.setExecutor(executor); }
        @Override public Executor getExecutor() { return delegate.getExecutor(); }
        @Override public void stop(int delay) { delegate.stop(delay); if (application.raster != null) application.raster.close(); executor.shutdownNow(); }
        @Override public com.sun.net.httpserver.HttpContext createContext(String path, com.sun.net.httpserver.HttpHandler handler) { return delegate.createContext(path, handler); }
        @Override public com.sun.net.httpserver.HttpContext createContext(String path) { return delegate.createContext(path); }
        @Override public void removeContext(String path) { delegate.removeContext(path); }
        @Override public void removeContext(com.sun.net.httpserver.HttpContext context) { delegate.removeContext(context); }
        @Override public InetSocketAddress getAddress() { return delegate.getAddress(); }
    }
    private static final class LayerData {
        private final List<IndexedFeature> features = new ArrayList<>();
        private final STRtree index = new STRtree();
        @SuppressWarnings("unchecked")
        private List<IndexedFeature> query(Envelope bounds) {
            List<IndexedFeature> matches = new ArrayList<>((List<IndexedFeature>) index.query(bounds));
            matches.sort(Comparator.comparingInt(IndexedFeature::order)); return matches;
        }
    }
}
