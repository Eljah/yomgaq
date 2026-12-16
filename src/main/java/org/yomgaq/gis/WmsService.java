package org.yomgaq.gis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Local, read-only WMS GetCapabilities/GetMap subset. No upstream tile requests. */
public final class WmsService {
    public record Response(int status, String contentType, byte[] body, boolean cacheable) { }
    public record MapRequest(String version, String crs, Envelope bounds, Envelope mercatorBounds,
                             int width, int height, boolean repairs, boolean transparent, boolean flats) { }
    private final JsonNode priorities, weighted;
    public JsonNode weighted(){return weighted;}
    public JsonNode priorities(){return priorities;}
    private final Path directory;
    private final Envelope geographicBounds;
    private volatile TechnicalMapRenderer renderer;
    private final LinkedHashMap<MapRequest, byte[]> maps = new LinkedHashMap<>(32, .75f, true);

    public WmsService(Path directory) throws IOException {
        this.directory = directory;
        priorities = RepairLayer.read(directory);
        JsonNode extra = null;
        try { extra = RepairLayer.weighted(priorities,RepairLayer.residents(directory,priorities)); }
        catch (IOException | IllegalArgumentException ex) { System.err.println("Cannot load apartment ranking: "+ex); }
        weighted = extra;
        geographicBounds = new Envelope();
        Path city = directory.resolve("city.geojson");
        if (Files.isRegularFile(city)) extend(new ObjectMapper().readTree(city.toFile()), geographicBounds);
        if (geographicBounds.isNull()) geographicBounds.expandToInclude(new Envelope(48.7, 49.5, 55.5, 56.1));
    }

    public Response request(Map<String, String> raw, String serviceUrl) throws IOException {
        String version = "1.3.0";
        try {
            Map<String, String> query = normalize(raw);
            version = query.getOrDefault("VERSION", "1.3.0");
            validateVersion(version);
            if (!query.getOrDefault("SERVICE", "WMS").equalsIgnoreCase("WMS")) throw new IllegalArgumentException("SERVICE must be WMS");
            String request = query.getOrDefault("REQUEST", "GetCapabilities");
            if (request.equalsIgnoreCase("GetCapabilities")) return xml(200, capabilities(version, serviceUrl), false);
            if (!request.equalsIgnoreCase("GetMap")) throw new IllegalArgumentException("Supported requests: GetCapabilities and GetMap");
            MapRequest spec = parseMap(query);
            byte[] result;
            synchronized (maps) { result = maps.get(spec); }
            if (result == null) {
                JsonNode selected = spec.flats() ? weighted : priorities;
                if(spec.repairs() && selected == null) throw new IllegalArgumentException("Run priorities for this report first");
                result = spec.repairs() ? RepairLayer.render(selected,spec.mercatorBounds(),spec.width(),spec.height(),spec.transparent()) : renderer().render(spec.mercatorBounds(), spec.width(), spec.height());
                if (!spec.crs().equals("EPSG:3857")) result = geographicImage(result, spec);
                synchronized (maps) {
                    maps.put(spec, result);
                    while (maps.size() > 128) maps.remove(maps.keySet().iterator().next());
                }
            }
            return new Response(200, "image/png", result, true);
        } catch (IllegalArgumentException error) {
            String code = error.getMessage() != null && error.getMessage().startsWith("Unsupported CRS") ? "InvalidCRS" : "InvalidParameterValue";
            String namespace = version.equals("1.1.1") ? "" : " xmlns=\"http://www.opengis.net/ogc\"";
            return xml(400, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><ServiceExceptionReport version=\"" + (version.equals("1.1.1") ? "1.1.1" : "1.3.0") + "\"" + namespace + "><ServiceException code=\"" + code + "\">" + escape(error.getMessage()) + "</ServiceException></ServiceExceptionReport>", false);
        }
    }

    private TechnicalMapRenderer renderer() throws IOException {
        TechnicalMapRenderer value = renderer;
        if (value == null) synchronized (this) {
            value = renderer;
            if (value == null) renderer = value = new TechnicalMapRenderer(directory);
        }
        return value;
    }

    public static Map<String, String> normalize(Map<String, String> raw) {
        Map<String, String> query = new LinkedHashMap<>();
        raw.forEach((key, value) -> {
            if (query.putIfAbsent(key.toUpperCase(Locale.ROOT), value) != null) throw new IllegalArgumentException("Duplicate WMS parameter: " + key);
        });
        return query;
    }

    /** 1.3.0 EPSG:4326 uses latitude,longitude; 1.1.1 and CRS:84 use longitude,latitude. */
    public static MapRequest parseMap(Map<String, String> query) {
        String version = query.getOrDefault("VERSION", "1.3.0"); validateVersion(version);
        boolean flats="repair_priority_flats".equals(query.get("LAYERS"));
        boolean repairs=flats || "repair_priority".equals(query.get("LAYERS"));
        if (!repairs && !"osm_technical".equals(query.get("LAYERS"))) throw new IllegalArgumentException("Unknown WMS layer");
        if (!query.getOrDefault("STYLES", "").isEmpty() && !query.get("STYLES").equals(repairs?"priority":"technical")) throw new IllegalArgumentException("Unknown map style");
        if (!query.getOrDefault("FORMAT", "image/png").equalsIgnoreCase("image/png")) throw new IllegalArgumentException("FORMAT must be image/png");
        boolean transparent="TRUE".equalsIgnoreCase(query.get("TRANSPARENT"));
        if (!transparent && !"FALSE".equalsIgnoreCase(query.getOrDefault("TRANSPARENT","FALSE"))) throw new IllegalArgumentException("Invalid TRANSPARENT");
        if (!repairs && transparent) throw new IllegalArgumentException("The technical base layer is opaque; TRANSPARENT must be FALSE");
        if (query.containsKey("BGCOLOR") && !query.get("BGCOLOR").equalsIgnoreCase("0xFFFFFF")) throw new IllegalArgumentException("Only the default BGCOLOR is supported");
        if (query.containsKey("EXCEPTIONS") && !query.get("EXCEPTIONS").equalsIgnoreCase("XML") && !query.get("EXCEPTIONS").equalsIgnoreCase("application/vnd.ogc.se_xml")) throw new IllegalArgumentException("Only XML exceptions are supported");
        String crs = query.getOrDefault(version.equals("1.3.0") ? "CRS" : "SRS", "").toUpperCase(Locale.ROOT);
        if (!crs.equals("EPSG:3857") && !crs.equals("EPSG:4326") && !crs.equals("CRS:84")) throw new IllegalArgumentException("Unsupported CRS: " + crs);
        int width = integer(query.get("WIDTH")), height = integer(query.get("HEIGHT"));
        if (width < 1 || height < 1 || width > 2048 || height > 2048 || (long) width * height > 4_194_304) throw new IllegalArgumentException("Image dimensions must be 1..2048 pixels");
        String[] parts = query.getOrDefault("BBOX", "").split(",", -1);
        if (parts.length != 4) throw new IllegalArgumentException("BBOX must contain four coordinates");
        double[] b = new double[4];
        try { for (int i = 0; i < 4; i++) { b[i] = Double.parseDouble(parts[i]); if (!Double.isFinite(b[i])) throw new NumberFormatException(); } }
        catch (NumberFormatException error) { throw new IllegalArgumentException("BBOX must contain finite numbers"); }
        if (b[0] >= b[2] || b[1] >= b[3]) throw new IllegalArgumentException("BBOX must have positive width and height");
        boolean latLon = version.equals("1.3.0") && crs.equals("EPSG:4326");
        Envelope bounds = latLon ? new Envelope(b[1], b[3], b[0], b[2]) : new Envelope(b[0], b[2], b[1], b[3]);
        Envelope projected;
        if (crs.equals("EPSG:3857")) {
            if (Math.max(Math.max(Math.abs(b[0]), Math.abs(b[2])), Math.max(Math.abs(b[1]), Math.abs(b[3]))) > WebMercator.ORIGIN + 1) throw new IllegalArgumentException("BBOX is outside EPSG:3857");
            projected = new Envelope(bounds);
        } else {
            if (bounds.getMinX() < -180 || bounds.getMaxX() > 180 || bounds.getMinY() < -WebMercator.MAX_LATITUDE || bounds.getMaxY() > WebMercator.MAX_LATITUDE) throw new IllegalArgumentException("Geographic BBOX exceeds the OSM Web Mercator coverage");
            Coordinate low = WebMercator.project(bounds.getMinX(), bounds.getMinY()), high = WebMercator.project(bounds.getMaxX(), bounds.getMaxY());
            projected = new Envelope(low.x, high.x, low.y, high.y);
        }
        return new MapRequest(version, crs, bounds, projected, width, height, repairs, transparent, flats);
    }

    private static byte[] geographicImage(byte[] mercator, MapRequest spec) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(mercator));
        BufferedImage target = new BufferedImage(spec.width(), spec.height(), BufferedImage.TYPE_INT_ARGB);
        int[] line = new int[spec.width()];
        for (int y = 0; y < spec.height(); y++) {
            double lat = spec.bounds().getMaxY() - (y + .5) / spec.height() * spec.bounds().getHeight();
            double my = WebMercator.project(0, lat).y;
            int sourceY = Math.max(0, Math.min(spec.height() - 1, (int) ((spec.mercatorBounds().getMaxY() - my) / spec.mercatorBounds().getHeight() * spec.height())));
            source.getRGB(0, sourceY, spec.width(), 1, line, 0, spec.width());
            target.setRGB(0, y, spec.width(), 1, line, 0, spec.width());
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream(); ImageIO.write(target, "png", output); return output.toByteArray();
    }

    private String capabilities(String version, String url) {
        boolean old = version.equals("1.1.1");
        String crsTag = old ? "SRS" : "CRS";
        String start = old ? "<WMT_MS_Capabilities version=\"1.1.1\">" : "<WMS_Capabilities version=\"1.3.0\" xmlns=\"http://www.opengis.net/wms\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\"http://www.opengis.net/wms https://schemas.opengis.net/wms/1.3.0/capabilities_1_3_0.xsd\">";
        String endpoint = "<OnlineResource xmlns:xlink=\"http://www.w3.org/1999/xlink\" xlink:type=\"simple\" xlink:href=\"" + escape(url.endsWith("?") ? url : url + "?") + "\"/>";
        String dcp = "<DCPType><HTTP><Get>" + endpoint + "</Get></HTTP></DCPType>";
        String geographic = old ? "<LatLonBoundingBox minx=\"" + geographicBounds.getMinX() + "\" miny=\"" + geographicBounds.getMinY() + "\" maxx=\"" + geographicBounds.getMaxX() + "\" maxy=\"" + geographicBounds.getMaxY() + "\"/>" : "<EX_GeographicBoundingBox><westBoundLongitude>" + geographicBounds.getMinX() + "</westBoundLongitude><eastBoundLongitude>" + geographicBounds.getMaxX() + "</eastBoundLongitude><southBoundLatitude>" + geographicBounds.getMinY() + "</southBoundLatitude><northBoundLatitude>" + geographicBounds.getMaxY() + "</northBoundLatitude></EX_GeographicBoundingBox>";
        Coordinate low = WebMercator.project(geographicBounds.getMinX(), geographicBounds.getMinY()), high = WebMercator.project(geographicBounds.getMaxX(), geographicBounds.getMaxY());
        String overlay = priorities==null ? "" : "<Layer queryable=\"0\"><Name>repair_priority</Name><Title>Приоритет устранения разрывов</Title><Abstract>Казань, POTENTIAL, радиус 2 км от каждого входа. Снижение индекса к ходьбе на единицу затрат.</Abstract><Style><Name>priority</Name><Title>Рейтинг и новые связи</Title></Style></Layer>";
        if (weighted != null) overlay += overlay.replace("repair_priority","repair_priority_flats")
            .replace("устранения разрывов","с учётом квартир").replace("Снижение индекса","Взвешенное по квартирам снижение индекса");
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + start + "<Service><Name>WMS</Name><Title>Yomgaq — OSM technical map, Kazan</Title><Abstract>Local OSM snapshot. Buildings, highways, footways, rail, water and land use. OSM data © OpenStreetMap contributors, ODbL 1.0. Missing data is not proof of accessibility.</Abstract>" + endpoint + "<Fees>none</Fees><AccessConstraints>OSM data: ODbL 1.0</AccessConstraints>" + (old ? "" : "<MaxWidth>2048</MaxWidth><MaxHeight>2048</MaxHeight>") + "</Service><Capability><Request><GetCapabilities><Format>" + (old ? "application/vnd.ogc.wms_xml" : "text/xml") + "</Format>" + dcp + "</GetCapabilities><GetMap><Format>image/png</Format>" + dcp + "</GetMap></Request><Exception><Format>" + (old ? "application/vnd.ogc.se_xml" : "XML") + "</Format></Exception><Layer queryable=\"0\"><Title>Yomgaq — Казань</Title><" + crsTag + ">EPSG:3857</" + crsTag + "><" + crsTag + ">EPSG:4326</" + crsTag + "><" + crsTag + ">CRS:84</" + crsTag + ">" + geographic + "<BoundingBox " + crsTag + "=\"EPSG:3857\" minx=\"" + low.x + "\" miny=\"" + low.y + "\" maxx=\"" + high.x + "\" maxy=\"" + high.y + "\"/><Attribution><Title>© OpenStreetMap contributors — ODbL 1.0</Title><OnlineResource xmlns:xlink=\"http://www.w3.org/1999/xlink\" xlink:type=\"simple\" xlink:href=\"https://www.openstreetmap.org/copyright\"/></Attribution><Layer queryable=\"0\"><Name>osm_technical</Name><Title>OSM technical — Казань</Title><Style><Name>technical</Name><Title>Neutral technical style</Title></Style></Layer>" + overlay + "</Layer></Capability>" + (old ? "</WMT_MS_Capabilities>" : "</WMS_Capabilities>");
    }

    private static void extend(JsonNode node, Envelope bounds) {
        if (node == null) return;
        if (node.isObject()) {
            if (node.has("coordinates")) coordinates(node.get("coordinates"), bounds);
            for (String name : new String[]{"geometry", "geometries", "features"}) if (node.has(name)) extend(node.get(name), bounds);
        } else if (node.isArray()) for (JsonNode child : node) extend(child, bounds);
    }
    private static void coordinates(JsonNode node, Envelope bounds) {
        if (!node.isArray()) return;
        if (node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber()) bounds.expandToInclude(node.get(0).asDouble(), node.get(1).asDouble());
        else for (JsonNode child : node) coordinates(child, bounds);
    }
    private static int integer(String value) { try { return Integer.parseInt(value); } catch (NumberFormatException error) { throw new IllegalArgumentException("WIDTH and HEIGHT must be integers"); } }
    private static void validateVersion(String version) { if (!version.equals("1.3.0") && !version.equals("1.1.1")) throw new IllegalArgumentException("Supported WMS versions: 1.3.0 and 1.1.1"); }
    private static String escape(String text) { return text == null ? "Invalid request" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"); }
    private static Response xml(int status, String content, boolean cacheable) { return new Response(status, "text/xml; charset=utf-8", content.getBytes(java.nio.charset.StandardCharsets.UTF_8), cacheable); }
}
