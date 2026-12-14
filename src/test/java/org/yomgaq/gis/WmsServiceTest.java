package org.yomgaq.gis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WmsServiceTest {
    @TempDir Path directory;

    private static Map<String, String> query(String version, String crs, String bbox) {
        Map<String, String> q = new HashMap<>();
        q.put("VERSION", version); q.put("LAYERS", "osm_technical"); q.put("REQUEST", "GetMap");
        q.put(version.equals("1.3.0") ? "CRS" : "SRS", crs); q.put("BBOX", bbox);
        q.put("WIDTH", "256"); q.put("HEIGHT", "256"); return q;
    }

    @Test void honorsWmsVersionAxisOrderAndWebMercatorGrid() {
        var modern = WmsService.parseMap(query("1.3.0", "EPSG:4326", "55.7,49.0,55.9,49.3"));
        var old = WmsService.parseMap(query("1.1.1", "EPSG:4326", "49.0,55.7,49.3,55.9"));
        var crs84 = WmsService.parseMap(query("1.3.0", "CRS:84", "49.0,55.7,49.3,55.9"));
        assertEquals(new Envelope(49.0, 49.3, 55.7, 55.9), modern.bounds());
        assertEquals(modern.mercatorBounds(), old.mercatorBounds());
        assertEquals(modern.mercatorBounds(), crs84.mercatorBounds());
        Coordinate pixel = WebMercator.pixel(49.12, 55.79, 15);
        int x = (int) pixel.x / 256, y = (int) pixel.y / 256;
        assertTrue(WebMercator.tileBounds(15, x, y).covers(WebMercator.project(49.12, 55.79)));
        Coordinate restored = WebMercator.unproject(WebMercator.project(49.12, 55.79).x, WebMercator.project(49.12, 55.79).y);
        assertEquals(55.79, restored.y, 1e-10); assertEquals(49.12, restored.x, 1e-10);
        assertEquals(WebMercator.tileBounds(15, x, y).getMaxX(), WebMercator.tileBounds(15, x + 1, y).getMinX(), 1e-8);
    }

    @Test void producesXmlCapabilitiesAndXmlExceptions() throws Exception {
        WmsService service = new WmsService(directory);
        for (String version : new String[]{"1.3.0", "1.1.1"}) {
            var response = service.request(Map.of("request", "GetCapabilities", "version", version), "http://localhost:8787/wms");
            assertEquals(200, response.status());
            var factory = DocumentBuilderFactory.newInstance(); factory.setNamespaceAware(true);
            var document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(response.body()));
            assertEquals(version, document.getDocumentElement().getAttribute("version"));
            String xml = new String(response.body(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("osm_technical")); assertTrue(xml.contains("EPSG:3857"));
            assertTrue(xml.contains("http://localhost:8787/wms?"));
        }
        var duplicate = service.request(Map.of("REQUEST", "GetMap", "request", "GetCapabilities"), "http://localhost/wms");
        assertEquals(400, duplicate.status()); assertTrue(new String(duplicate.body(), StandardCharsets.UTF_8).contains("ServiceException"));
        var wrong = query("1.3.0", "EPSG:9999", "1,2,3,4");
        assertEquals(400, service.request(wrong, "http://localhost/wms").status());
        assertThrows(IllegalArgumentException.class, () -> WmsService.parseMap(query("1.3.0", "EPSG:3857", "0,0,NaN,10")));
        var huge = query("1.3.0", "EPSG:3857", "0,0,100,100"); huge.put("WIDTH", "100000");
        assertThrows(IllegalArgumentException.class, () -> WmsService.parseMap(huge));
    }

    @Test void servesActualPngInBothGeographicAndProjectedCoordinates() throws Exception {
        WmsService service = new WmsService(directory);
        var geographic = service.request(query("1.3.0", "EPSG:4326", "55.7,49.0,55.9,49.3"), "http://localhost/wms");
        assertEquals(200, geographic.status()); assertEquals("image/png", geographic.contentType());
        assertEquals(256, ImageIO.read(new ByteArrayInputStream(geographic.body())).getWidth());
        Envelope e = WmsService.parseMap(query("1.3.0", "EPSG:4326", "55.7,49.0,55.9,49.3")).mercatorBounds();
        var projectedQuery = query("1.3.0", "EPSG:3857", e.getMinX() + "," + e.getMinY() + "," + e.getMaxX() + "," + e.getMaxY());
        var projected = service.request(projectedQuery, "http://localhost/wms");
        assertEquals(256, ImageIO.read(new ByteArrayInputStream(projected.body())).getHeight());
        assertArrayEquals(projected.body(), service.request(projectedQuery, "http://localhost/wms").body());
    }
}
