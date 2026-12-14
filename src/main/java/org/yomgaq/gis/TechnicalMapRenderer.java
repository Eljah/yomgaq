package org.yomgaq.gis;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.CoordinateFilter;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryCollection;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.index.strtree.STRtree;

/** Local neutral OSM context renderer. It makes no assertion about pedestrian access. */
public final class TechnicalMapRenderer {
    private static final Set<String> PEDESTRIAN = Set.of("footway", "path", "steps", "pedestrian", "cycleway", "bridleway", "corridor");
    private static final Set<String> MAIN_ROADS = Set.of("motorway", "motorway_link", "trunk", "trunk_link", "primary", "primary_link", "secondary", "secondary_link");
    private static final Set<String> GREEN = Set.of("forest", "wood", "grass", "meadow", "scrub", "heath", "grassland", "recreation_ground", "village_green", "orchard", "allotments", "cemetery");
    private static final Color BACKGROUND = new Color(246, 246, 241), WATER = new Color(195, 220, 230);
    private final STRtree index = new STRtree();
    private final boolean fallback;
    private final Map<String, Object> metadata;
    private final boolean incomplete;
    private int nextId;

    private record Feature(int id, Geometry geometry, String kind, String subtype, String name, String ref, int layer) {}
    private record Label(String text, double x, double y, int priority, double angle) {}
    private JsonNode streetNames;

    /** Indexes compact projected geometries while reading one GeoJSON feature at a time. */
    public TechnicalMapRenderer(Path reportDir) throws IOException {
        Map<String, Object> info = new LinkedHashMap<>();
        Path context = reportDir.resolve("osm-context.geojson");
        fallback = !Files.isRegularFile(context);
        JsonNode extra = KazanContext.read(reportDir);
        if (extra != null) {
            for (var water : extra.path("water")) add(water, "water");
            streetNames = extra.path("names");
            double scale = 2 * WebMercator.ORIGIN / (1 << 27);
            for (var addr : extra.path("addresses")) {
                var point = org.yomgaq.geo.Geo.point(addr.get(0).asDouble() * scale - WebMercator.ORIGIN,
                        WebMercator.ORIGIN - addr.get(1).asDouble() * scale);
                index.insert(point.getEnvelopeInternal(), new Feature(nextId++, point, "number", "", addr.get(2).asText(), "", 0));
            }
            info.put("addresses", extra.path("addresses").size());
        }
        if (!fallback) {
            JsonNode sourceMetadata = RasterDrawing.features(context, node -> add(node, null));
            info.put("contextSource", "osm-context.geojson");
            info.put("contextMetadata", RasterDrawing.JSON.convertValue(sourceMetadata, Map.class));
            incomplete = sourceMetadata.path("contextGeometryComplete").isBoolean()
                    && !sourceMetadata.path("contextGeometryComplete").asBoolean();
        } else {
            Path roads = reportDir.resolve("roads.geojson"), network = reportDir.resolve("network.geojson");
            if (Files.isRegularFile(roads)) RasterDrawing.features(roads, node -> add(node, "highway"));
            if (Files.isRegularFile(network)) RasterDrawing.features(network, node -> {
                String kind = node.path("properties").path("kind").asText("");
                if (kind.equals("transit") || kind.endsWith("_connection")) return;
                add(node, "highway");
            });
            info.put("contextSource", "roads.geojson + physical network.geojson fallback");
            incomplete = true;
        }
        int contextFeatures = nextId;
        Path buildings = reportDir.resolve("buildings.geojson");
        if (Files.isRegularFile(buildings)) RasterDrawing.features(buildings, node -> add(node, "building"));
        index.build();
        info.put("fallback", fallback); info.put("contextIncomplete", incomplete);
        info.put("contextFeatures", contextFeatures); info.put("buildingFeatures", nextId - contextFeatures);
        info.put("attribution", "© OpenStreetMap contributors · ODbL 1.0");
        info.put("projection", "EPSG:3857");
        metadata = Map.copyOf(info);
    }

    public boolean fallback() { return fallback; }
    public Map<String, Object> metadata() { return metadata; }

    private void add(JsonNode feature, String overrideKind) throws IOException {
        JsonNode p = feature.path("properties");
        Geometry geometry = RasterDrawing.projectedGeometry(feature.path("geometry"));
        if (geometry == null || geometry.isEmpty()) return;
        String kind = overrideKind == null ? p.path("kind").asText("natural") : overrideKind;
        String subtype = p.path("subtype").asText("");
        if (subtype.isBlank()) subtype = p.path(kind).asText(p.path("kind").asText(""));
        String name = p.path("name").asText(""), ref = p.path("ref").asText("");
        if (kind.equals("highway")) {
            String ru = p.path("name:ru").asText(name), tt = p.path("name:tt").asText(p.path("name:tt-Cyrl").asText(""));
            name = tt.isBlank() || tt.equals(ru) ? ru : tt + "\n" + ru;
            if (streetNames != null) name = streetNames.path(p.path("id").asText()).asText(name).strip();
        }
        int layer = 0;
        try { layer = Math.max(-10, Math.min(10, Integer.parseInt(p.path("layer").asText("0")))); }
        catch (NumberFormatException ignored) { /* Unknown level remains a neutral drawing order. */ }
        Feature value = new Feature(nextId++, geometry, kind, subtype, name, ref, layer);
        index.insert(geometry.getEnvelopeInternal(), value);
    }

    /** bbox is always x/y Web Mercator metres; WMS axis order belongs to the HTTP adapter. */
    public byte[] render(Envelope bbox3857, int width, int height) throws IOException {
        RasterDrawing.validateImage(bbox3857, width, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = RasterDrawing.graphics(image);
        RasterDrawing.View view = new RasterDrawing.View(bbox3857, width, height);
        try {
            g.setColor(BACKGROUND); g.fillRect(0, 0, width, height);
            Envelope query = new Envelope(bbox3857); query.expandBy(view.metresPerPixel * 12);
            List<Feature> selected = new ArrayList<>();
            for (Object item : index.query(query)) {
                Feature feature = (Feature) item;
                if (visible(feature, view.metresPerPixel)) selected.add(feature);
            }
            selected.sort(Comparator.comparingInt(TechnicalMapRenderer::order).thenComparingInt(Feature::layer).thenComparingInt(Feature::id));
            for (Feature feature : selected) draw(g, feature, view);
            if (view.metresPerPixel <= 16) labels(g, selected, view, width, height);
            // Leaflet attributes 256px tiles once. Larger detached WMS images carry their own source note.
            if (width >= 512) {
                RasterDrawing.badge(g, "© OpenStreetMap contributors · ODbL 1.0", 4, height - 18, 11, new Color(65, 77, 80), new Color(255, 255, 255, 232));
                if (incomplete) {
                    String message = fallback ? "Неполный контекст: roads + network" : "Есть неполные исходные объекты OSM";
                    RasterDrawing.wrappedBadge(g, message, 5, 5, width - 10, 11, new Color(112, 76, 27), new Color(255, 245, 217, 240));
                }
            }
        } finally { g.dispose(); }
        return RasterDrawing.png(image);
    }

    private static boolean visible(Feature feature, double resolution) {
        if (feature.kind.equals("number")) return resolution <= 2.5;
        if (feature.kind.equals("building")) return resolution <= 22 && feature.geometry.getEnvelopeInternal().getArea() / (resolution * resolution) >= .8;
        if (feature.kind.equals("highway")) {
            if (PEDESTRIAN.contains(feature.subtype)) return resolution <= 10;
            if (!MAIN_ROADS.contains(feature.subtype) && !feature.subtype.startsWith("tertiary")) return resolution <= 50;
        }
        return true;
    }

    private static int order(Feature f) {
        return switch (f.kind) {
            case "landuse", "natural" -> 0;
            case "water" -> 1;
            case "building" -> 2;
            case "waterway" -> 3;
            case "highway" -> PEDESTRIAN.contains(f.subtype) ? 6 : 4;
            case "railway" -> 5;
            default -> 0;
        };
    }

    private static void draw(Graphics2D g, Feature f, RasterDrawing.View view) {
        if (f.kind.equals("number")) return;
        Shape shape = RasterDrawing.shape(f.geometry, view);
        double resolution = view.metresPerPixel;
        switch (f.kind) {
            case "water" -> {
                g.setColor(WATER); g.fill(shape);
                g.setColor(new Color(164, 194, 205)); g.setStroke(new BasicStroke(.6f)); g.draw(shape);
            }
            case "landuse", "natural" -> {
                if (f.geometry.getDimension() < 2) {
                    g.setColor(f.subtype.equals("tree_row") ? new Color(152, 171, 140) : new Color(166, 157, 139));
                    g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND,
                            10, new float[]{4, 3}, 0));
                    g.draw(shape);
                    break;
                }
                g.setColor(GREEN.contains(f.subtype) ? new Color(224, 233, 216)
                        : Set.of("farmland", "farmyard", "bare_rock", "sand").contains(f.subtype) ? new Color(237, 232, 215)
                        : Set.of("industrial", "commercial", "retail").contains(f.subtype) ? new Color(233, 229, 228)
                        : new Color(236, 237, 229));
                g.fill(shape);
            }
            case "building" -> {
                g.setColor(new Color(211, 211, 204)); g.fill(shape);
                if (resolution <= 8) {
                    g.setColor(new Color(180, 184, 176)); g.setStroke(new BasicStroke(.65f)); g.draw(shape);
                }
            }
            case "waterway" -> {
                g.setColor(new Color(158, 194, 208));
                g.setStroke(new BasicStroke(f.subtype.equals("river") ? 2.3f : 1.15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shape);
            }
            case "railway" -> {
                g.setColor(new Color(137, 143, 143)); g.setStroke(new BasicStroke(resolution <= 10 ? 2.1f : 1.1f)); g.draw(shape);
                if (resolution <= 10) {
                    g.setColor(new Color(245, 245, 241));
                    g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{5, 5}, 0)); g.draw(shape);
                }
            }
            case "highway" -> {
                if (PEDESTRIAN.contains(f.subtype)) {
                    g.setColor(f.subtype.equals("steps") ? new Color(127, 124, 117) : new Color(155, 151, 140));
                    g.setStroke(new BasicStroke(f.subtype.equals("steps") ? 1.6f : 1.2f,
                            BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{3.3f, 2.5f}, 0)); g.draw(shape);
                } else {
                    float roadWidth = roadWidth(f.subtype, resolution);
                    g.setColor(new Color(180, 179, 167));
                    g.setStroke(new BasicStroke(roadWidth + 1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shape);
                    g.setColor(MAIN_ROADS.contains(f.subtype) ? new Color(253, 251, 238) : new Color(254, 254, 250));
                    g.setStroke(new BasicStroke(roadWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(shape);
                }
            }
            default -> { /* An unrecognised tag does not acquire invented cartographic meaning. */ }
        }
    }

    private static float roadWidth(String type, double resolution) {
        float base = type.startsWith("motorway") || type.startsWith("trunk") ? 5.8f
                : type.startsWith("primary") ? 5.0f : type.startsWith("secondary") ? 4.1f
                : type.startsWith("tertiary") ? 3.3f : type.equals("service") ? 1.5f : 2.6f;
        return (float) (base * Math.max(.27, Math.min(1, 12 / Math.max(1, resolution))));
    }

    private static void labels(Graphics2D g, List<Feature> features, RasterDrawing.View view, int width, int height) {
        List<Label> labels = new ArrayList<>();
        for (Feature f : features) {
            boolean road = f.kind.equals("highway");
            if (f.kind.equals("number")) {
                var p = f.geometry.getCoordinate();
                labels.add(new Label(f.name, view.x(p.x), view.y(p.y), 3, 0));
                continue;
            }
            if (!road && !(f.kind.equals("water") && f.geometry.getDimension() == 2)) continue;
            String name = f.name.isBlank() ? f.ref : f.name;
            if (name.isBlank() || (road && PEDESTRIAN.contains(f.subtype) && view.metresPerPixel > 3)) continue;
            double[] best = {0, 0, -1, 0};
            Coordinate anchor = labelAnchor(f.geometry, view.bounds, best);
            if (anchor == null) continue;
            int priority = f.kind.equals("water") ? 1 : MAIN_ROADS.contains(f.subtype) ? 0 : 2;
            labels.add(new Label(name, view.x(anchor.x), view.y(anchor.y), priority, best[3]));
        }
        labels.sort(Comparator.comparingInt(Label::priority).thenComparing(Label::text).thenComparingDouble(Label::x));
        List<Rectangle2D> occupied = new ArrayList<>();
        Set<String> named = new java.util.HashSet<>();
        g.setFont(RasterDrawing.font(12, false));
        for (Label label : labels) {
            boolean number = label.priority == 3;
            if (!number && named.contains(label.text)) continue;
            int size = number ? 10 : 12;
            g.setFont(RasterDrawing.font(size, false));
            String[] lines = label.text.split("\n");
            double w = java.util.Arrays.stream(lines).mapToInt(g.getFontMetrics()::stringWidth).max().orElse(0) + 6;
            double h = lines.length * (size + 2) + 4;
            var transform = g.getTransform();
            g.translate(label.x, label.y);
            g.rotate(label.angle);
            var rect = g.getTransform().createTransformedShape(new Rectangle2D.Double(-w/2, -h/2, w, h)).getBounds2D();
            if (rect.getMinX() >= 2 && rect.getMaxX() <= width - 2 && rect.getMinY() >= 29 && rect.getMaxY() <= height - 23
                    && occupied.stream().noneMatch(r -> r.intersects(rect))) {
                for (int i = 0; i < lines.length; i++) {
                    double x = -g.getFontMetrics().stringWidth(lines[i]) / 2.0;
                    RasterDrawing.haloText(g, lines[i], x, (i + 1) * (size + 2) - h/2, size, new Color(41, 66, 69));
                }
                occupied.add(rect);
                if (!number) named.add(label.text);
            }
            g.setTransform(transform);
        }
    }

    private static Coordinate labelAnchor(Geometry geometry, Envelope view, double[] best) {
        if (geometry instanceof Polygon p) {
            Coordinate center = p.getInteriorPoint().getCoordinate();
            return view.covers(center) ? center : null;
        }
        labelSegments(geometry, view, best);
        return best[2] < 0 ? null : new Coordinate(best[0], best[1]);
    }

    private static void labelSegments(Geometry geometry, Envelope view, double[] best) {
        if (geometry instanceof LineString line) {
            for (int i = 1; i < line.getNumPoints(); i++) {
                Coordinate a = line.getCoordinateN(i - 1), b = line.getCoordinateN(i);
                // A label belongs to an actual visible segment; no viewport-centre proxy is used.
                double x = (a.x + b.x) / 2, y = (a.y + b.y) / 2;
                double length = a.distance(b);
                if (view.covers(x, y) && length > best[2]) { best[0] = x; best[1] = y; best[2] = length;
                    best[3] = Math.IEEEremainder(Math.atan2(a.y - b.y, b.x - a.x), Math.PI);
                }
            }
        } else if (geometry instanceof Polygon polygon) {
            Coordinate p = polygon.getInteriorPoint().getCoordinate();
            double size = Math.sqrt(polygon.getArea());
            if (view.covers(p) && size > best[2]) { best[0] = p.x; best[1] = p.y; best[2] = size; }
        } else if (geometry instanceof GeometryCollection) {
            for (int i = 0; i < geometry.getNumGeometries(); i++) labelSegments(geometry.getGeometryN(i), view, best);
        }
    }
}

/** Package-local drawing and streaming helpers shared by the two renderers. */
final class RasterDrawing {
    static final ObjectMapper JSON = new ObjectMapper();
    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private RasterDrawing() {}
    @FunctionalInterface interface FeatureConsumer { void accept(JsonNode feature) throws IOException; }

    static JsonNode features(Path file, FeatureConsumer consumer) throws IOException {
        JsonNode metadata = JSON.createObjectNode();
        try (JsonParser parser = JSON.getFactory().createParser(file.toFile())) {
            if (parser.nextToken() != JsonToken.START_OBJECT) throw new IOException("Invalid GeoJSON collection: " + file);
            boolean seen = false;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                if (parser.currentToken() != JsonToken.FIELD_NAME) throw new IOException("Invalid GeoJSON field: " + file);
                String key = parser.currentName(); JsonToken value = parser.nextToken();
                if (key.equals("features")) {
                    if (seen || value != JsonToken.START_ARRAY) throw new IOException("Invalid GeoJSON features: " + file);
                    seen = true;
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        if (parser.currentToken() == null) throw new IOException("Truncated GeoJSON: " + file);
                        JsonNode feature = JSON.readTree(parser);
                        if (!feature.isObject() || !feature.path("type").asText().equals("Feature")) throw new IOException("Invalid GeoJSON feature: " + file);
                        consumer.accept(feature);
                    }
                } else if (key.equals("metadata")) metadata = JSON.readTree(parser);
                else parser.skipChildren();
            }
            if (!seen) throw new IOException("Missing GeoJSON features: " + file);
        }
        return metadata == null || !metadata.isObject() ? JSON.createObjectNode() : metadata;
    }

    static Geometry projectedGeometry(JsonNode node) throws IOException {
        Geometry geometry = geometry(node);
        if (geometry == null || geometry.isEmpty()) return geometry;
        try {
            geometry.apply((CoordinateFilter) p -> {
                Coordinate xy = WebMercator.project(p.x, p.y); p.x = xy.x; p.y = xy.y;
            });
        } catch (IllegalArgumentException ex) { throw new IOException("GeoJSON coordinate outside WGS84", ex); }
        geometry.geometryChanged(); geometry.setSRID(3857); return geometry;
    }

    static Geometry geometry(JsonNode node) throws IOException {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        JsonNode coordinates = node.path("coordinates");
        try {
            return switch (node.path("type").asText()) {
                case "Point" -> coordinates.isEmpty() ? GEOMETRY.createPoint() : GEOMETRY.createPoint(coordinate(coordinates));
                case "MultiPoint" -> GEOMETRY.createMultiPointFromCoords(coordinates(coordinates));
                case "LineString" -> GEOMETRY.createLineString(coordinates(coordinates));
                case "MultiLineString" -> {
                    LineString[] parts = new LineString[coordinates.size()];
                    for (int i = 0; i < parts.length; i++) parts[i] = GEOMETRY.createLineString(coordinates(coordinates.get(i)));
                    yield GEOMETRY.createMultiLineString(parts);
                }
                case "Polygon" -> polygon(coordinates);
                case "MultiPolygon" -> {
                    Polygon[] parts = new Polygon[coordinates.size()];
                    for (int i = 0; i < parts.length; i++) parts[i] = polygon(coordinates.get(i));
                    yield GEOMETRY.createMultiPolygon(parts);
                }
                case "GeometryCollection" -> {
                    List<Geometry> parts = new ArrayList<>();
                    for (JsonNode child : node.path("geometries")) { Geometry part = geometry(child); if (part != null) parts.add(part); }
                    yield GEOMETRY.createGeometryCollection(parts.toArray(Geometry[]::new));
                }
                default -> throw new IOException("Unsupported or malformed GeoJSON geometry: " + node.path("type").asText());
            };
        } catch (IllegalArgumentException ex) { throw new IOException("Invalid GeoJSON coordinates", ex); }
    }

    private static Polygon polygon(JsonNode rings) {
        if (rings.isEmpty()) return GEOMETRY.createPolygon();
        LinearRing outer = GEOMETRY.createLinearRing(coordinates(rings.get(0)));
        LinearRing[] inner = new LinearRing[rings.size() - 1];
        for (int i = 0; i < inner.length; i++) inner[i] = GEOMETRY.createLinearRing(coordinates(rings.get(i + 1)));
        return GEOMETRY.createPolygon(outer, inner);
    }
    private static Coordinate coordinate(JsonNode node) {
        if (!node.isArray() || node.size() < 2 || !node.get(0).isNumber() || !node.get(1).isNumber()) throw new IllegalArgumentException("Invalid coordinate");
        double x = node.get(0).asDouble(), y = node.get(1).asDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Non-finite coordinate");
        return new Coordinate(x, y);
    }
    private static Coordinate[] coordinates(JsonNode nodes) {
        Coordinate[] result = new Coordinate[nodes.size()];
        for (int i = 0; i < result.length; i++) result[i] = coordinate(nodes.get(i));
        return result;
    }

    static void validateImage(Envelope bounds, int width, int height) {
        if (bounds == null || bounds.isNull() || !Double.isFinite(bounds.getMinX()) || !Double.isFinite(bounds.getMaxX())
                || !Double.isFinite(bounds.getMinY()) || !Double.isFinite(bounds.getMaxY()) || !Double.isFinite(bounds.getWidth())
                || !Double.isFinite(bounds.getHeight()) || bounds.getWidth() <= 0 || bounds.getHeight() <= 0)
            throw new IllegalArgumentException("A finite non-empty EPSG:3857 bbox is required");
        if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > 16_777_216)
            throw new IllegalArgumentException("Image dimensions must be 1..4096 pixels");
    }

    static final class View {
        final Envelope bounds;
        final int width, height;
        final double scaleX, scaleY, metresPerPixel;
        View(Envelope bounds, int width, int height) {
            this.bounds = new Envelope(bounds); this.width = width; this.height = height;
            scaleX = width / bounds.getWidth(); scaleY = height / bounds.getHeight();
            metresPerPixel = Math.max(1 / scaleX, 1 / scaleY);
        }
        double x(double x) { return (x - bounds.getMinX()) * scaleX; }
        double y(double y) { return (bounds.getMaxY() - y) * scaleY; }
    }

    static Shape shape(Geometry geometry, View view) {
        Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD); append(path, geometry, view); return path;
    }
    private static void append(Path2D path, Geometry geometry, View view) {
        if (geometry == null || geometry.isEmpty()) return;
        if (geometry instanceof Polygon polygon) {
            ring(path, polygon.getExteriorRing(), view, true);
            for (int i = 0; i < polygon.getNumInteriorRing(); i++) ring(path, polygon.getInteriorRingN(i), view, true);
        } else if (geometry instanceof LineString line) ring(path, line, view, false);
        else if (geometry instanceof Point point) {
            Coordinate p = point.getCoordinate(); path.append(new Ellipse2D.Double(view.x(p.x) - 1, view.y(p.y) - 1, 2, 2), false);
        } else for (int i = 0; i < geometry.getNumGeometries(); i++) append(path, geometry.getGeometryN(i), view);
    }
    private static void ring(Path2D path, LineString line, View view, boolean close) {
        for (int i = 0; i < line.getNumPoints(); i++) {
            Coordinate p = line.getCoordinateN(i);
            if (i == 0) path.moveTo(view.x(p.x), view.y(p.y)); else path.lineTo(view.x(p.x), view.y(p.y));
        }
        if (close) path.closePath();
    }

    static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }
    static byte[] png(BufferedImage image) throws IOException {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", bytes)) throw new IOException("PNG encoder unavailable");
            return bytes.toByteArray();
        } finally { image.flush(); }
    }
    static Font font(int size, boolean bold) { return new Font("DejaVu Sans", bold ? Font.BOLD : Font.PLAIN, size); }
    static void haloText(Graphics2D g, String text, double x, double y, int size, Color color) {
        g.setFont(font(size, false)); g.setColor(new Color(255, 255, 253, 225));
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(text, (float) x + dx, (float) y + dy);
        g.setColor(color); g.drawString(text, (float) x, (float) y);
    }
    static void badge(Graphics2D g, String text, int x, int y, int size, Color foreground, Color background) {
        g.setFont(font(size, false)); int width = g.getFontMetrics().stringWidth(text) + 8;
        g.setColor(background); g.fillRect(x, y, width, size + 7);
        g.setColor(foreground); g.drawString(text, x + 4, y + size + 1);
    }
    static void wrappedBadge(Graphics2D g, String text, int x, int y, int width, int size, Color foreground, Color background) {
        g.setFont(font(size, false));
        List<String> lines = new ArrayList<>(); String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && g.getFontMetrics().stringWidth(next) > width - 8) { lines.add(line); line = word; }
            else line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        int lineHeight = size + 4;
        g.setColor(background); g.fillRect(x, y, width, lines.size() * lineHeight + 4);
        g.setColor(foreground);
        for (String value : lines) { g.drawString(value, x + 4, y + size + 2); y += lineHeight; }
    }
}
