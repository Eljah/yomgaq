package org.yomgaq.gis;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisTileRendererTest {
    private final int z = 16;
    private final Coordinate tilePixel = WebMercator.pixel(49.10, 55.80, z);
    private final int x = (int) (tilePixel.x / 256), y = (int) (tilePixel.y / 256);
    private final Envelope bounds = WebMercator.tileBounds(z, x, y);

    @Test void directedCrossComponentEdgeStaysSplitWithoutPaintingEmptySpace() throws Exception {
        Graph graph = new Graph();
        int a = vertex(graph, 40, 128, "0"), b = vertex(graph, 216, 128, "0");
        graph.edge(a, b, 100, Status.CONFIRMED, true, true, false, "footway", "way", 1, List.of());
        int[] components = graph.components(Status.Profile.STRICT, false);
        assertNotEquals(components[a], components[b]);
        Map<Integer, RasterAnalysisEngine.Island> islands = new LinkedHashMap<>();
        for (int id : components) islands.put(id, new RasterAnalysisEngine.Island(id, 1, 1, 0, 1, true));
        var network = new RasterAnalysisEngine.Network(components, islands, Map.of());
        AnalysisTileRenderer renderer = new AnalysisTileRenderer(graph, Map.of("a", a, "b", b));
        BufferedImage image = image(renderer.connectivity(network, Status.Profile.STRICT, false, z, x, y));
        assertTrue(alpha(image, 80, 128) > 0);
        assertTrue(alpha(image, 190, 128) > 0);
        assertEquals(0, alpha(image, 128, 128), "A one-way edge between SCCs must retain a visible break");
        assertEquals(0, alpha(image, 128, 170), "No area interpolates connectivity through empty space");
        assertEquals(0, alpha(image, 1, 1), "The overlay background remains transparent");
    }

    @Test void onboardOnlyComponentsCannotImplyAnAccessibleApproach() throws Exception {
        Graph graph = new Graph();
        int a = vertex(graph, 40, 70, "vehicle:route"), b = vertex(graph, 216, 70, "vehicle:route");
        graph.edge(a, b, 1000, Status.CONFIRMED, true, true, true, "transit", "relation", 1, List.of());
        int[] components = graph.components(Status.Profile.STRICT, true);
        var network = new RasterAnalysisEngine.Network(components,
                Map.of(components[a], new RasterAnalysisEngine.Island(components[a], 2, 0, 0, 0, false)), Map.of());
        AnalysisTileRenderer renderer = new AnalysisTileRenderer(graph, Map.of("unlocated", -1));
        BufferedImage image = image(renderer.connectivity(network, Status.Profile.STRICT, true, z, x, y));
        assertEquals(1, renderer.unlocatedEntrances());
        assertEquals(0, painted(image), "Floating vehicle topology must be absent even when transit is enabled");
    }

    @Test void usefulTransitIsOptionalAndUsesTheSamePhysicalLengthColorScale() throws Exception {
        Graph graph = new Graph();
        int a = vertex(graph, 40, 180, "0"), b = vertex(graph, 80, 180, "0");
        int busA = vertex(graph, 80, 70, "vehicle:route"), busB = vertex(graph, 210, 70, "vehicle:route");
        graph.edge(a, b, 100, Status.CONFIRMED, true, true, true, "footway", "way", 1, List.of());
        graph.edge(b, busA, 0, Status.CONFIRMED, true, true, true, "transit", "relation", 2, List.of());
        graph.edge(busA, busB, 900, Status.CONFIRMED, true, true, true, "transit", "relation", 2, List.of());
        int[] components = graph.components(Status.Profile.STRICT, true);
        var network = new RasterAnalysisEngine.Network(components,
                Map.of(components[a], new RasterAnalysisEngine.Island(components[a], 4, 1, 100, 1, true)), Map.of());
        AnalysisTileRenderer renderer = new AnalysisTileRenderer(graph, Map.of("a", a));
        BufferedImage enabled = image(renderer.connectivity(network, Status.Profile.STRICT, true, z, x, y));
        BufferedImage disabled = image(renderer.connectivity(network, Status.Profile.STRICT, false, z, x, y));
        int enabledPixels = 0, disabledPixels = 0;
        for (int px = 110; px < 190; px++) { enabledPixels += alpha(enabled, px, 70); disabledPixels += alpha(disabled, px, 70); }
        assertTrue(enabledPixels > 0); assertEquals(0, disabledPixels);
        assertEquals(new Color(199, 55, 52), AnalysisTileRenderer.componentColor(20));
        assertEquals(new Color(37, 151, 92), AnalysisTileRenderer.componentColor(5_000_000));
        assertEquals(AnalysisTileRenderer.componentColor(0), AnalysisTileRenderer.componentColor(20));
    }

    @Test void missingRoutesAndUndefinedBaselinesDoNotBecomeZeroDetours() throws Exception {
        AnalysisTileRenderer renderer = new AnalysisTileRenderer(new Graph(), Map.of());
        List<Map<String, Object>> cells = List.of(cell(0, 2, 2, 2, 0, 0, 0, 1.0, 1.2),
                cell(1, 2, 0, 0, 2, 0, 0, null, null), cell(2, 0, 0, 0, 0, 2, 0, null, null), empty(3));
        var metrics = new RasterAnalysisEngine.TileMetrics(z, x, y, 64, cells, Map.of("exact", true, "sampling", false));
        BufferedImage walk = image(renderer.elbow(metrics, "elbow_walk")), air = image(renderer.elbow(metrics, "elbow_air"));
        Color good = new Color(walk.getRGB(25, 25), true);
        assertTrue(good.getAlpha() > 0 && good.getAlpha() < 255);
        assertTrue(AnalysisTileRenderer.ratioColor(3).getAlpha() > good.getAlpha());
        for (int i = 0; i < 64; i++) for (int j = 0; j < 64; j++) {
            assertEquals(good.getRGB(), walk.getRGB(i, j));
            assertEquals(walk.getRGB(85, 25), walk.getRGB(64 + i, j));
        }
        Color gap = new Color(walk.getRGB(85, 25), true);
        assertTrue(gap.getBlue() > gap.getRed(), "A missing accessible route is violet");
        Color bothWalk = new Color(walk.getRGB(150, 25), true), bothAir = new Color(air.getRGB(150, 25), true);
        assertTrue(Math.abs(bothWalk.getRed() - bothWalk.getGreen()) < 25, "WALK unreachable means undefined baseline");
        assertTrue(bothAir.getRed() > bothAir.getGreen(), "AIR still reports a missing accessible route");
        assertEquals(0, alpha(walk, 220, 25), "A one-entrance cell has no ordered pair, not ratio zero");
        var partial = new RasterAnalysisEngine.TileMetrics(z, x, y, 64, cells, Map.of("exact", false, "sampling", true));
        Color partialColor = new Color(image(renderer.elbow(partial, "elbow_walk")).getRGB(25, 25), true);
        assertTrue(Math.abs(partialColor.getRed() - partialColor.getGreen()) < 25);
    }

    @Test void zeroAirAndAccessibleOnlyPairsRemainExplicitlyUndefinedWhereNeeded() throws Exception {
        AnalysisTileRenderer renderer = new AnalysisTileRenderer(new Graph(), Map.of());
        Map<String, Object> zeroAir = cell(0, 2, 2, 2, 0, 0, 0, 1.0, null);
        zeroAir.put("zeroAirPairs", 2); zeroAir.put("disabilityToAirPairs", 0);
        Map<String, Object> only = cell(1, 0, 2, 0, 0, 0, 2, null, 1.1);
        var metrics = new RasterAnalysisEngine.TileMetrics(z, x, y, 64, List.of(zeroAir, only), Map.of("exact", true));
        Color zero = new Color(image(renderer.elbow(metrics, "elbow_air")).getRGB(25, 25), true);
        assertTrue(Math.abs(zero.getRed() - zero.getGreen()) < 25);
        Color noWalk = new Color(image(renderer.elbow(metrics, "elbow_walk")).getRGB(90, 25), true);
        assertTrue(Math.abs(noWalk.getRed() - noWalk.getGreen()) < 25);
        Color hasAir = new Color(image(renderer.elbow(metrics, "elbow_air")).getRGB(90, 25), true);
        assertEquals(AnalysisTileRenderer.ratioColor(1.1).getAlpha(), hasAir.getAlpha());
        assertTrue(hasAir.getRed() > hasAir.getGreen());
    }

    private Map<String, Object> cell(int column, long walk, long accessible, long comparable, long gap,
                                    long both, long accessibleOnly, Double meanWalk, Double meanAir) {
        Map<String, Object> cell = new LinkedHashMap<>();
        cell.put("column", column); cell.put("row", 0); cell.put("entrances", 2); cell.put("orderedPairs", 2);
        cell.put("walkingReachablePairs", walk); cell.put("accessibleReachablePairs", accessible); cell.put("comparablePairs", comparable);
        cell.put("accessibilityGapPairs", gap); cell.put("unreachableBothPairs", both); cell.put("accessibleOnlyPairs", accessibleOnly);
        cell.put("zeroAirPairs", 0); cell.put("disabilityToWalkPairs", comparable); cell.put("disabilityToAirPairs", accessible);
        cell.put("meanDisabilityToWalk", meanWalk); cell.put("meanDisabilityToAir", meanAir);
        return cell;
    }
    private Map<String, Object> empty(int column) {
        Map<String, Object> cell = cell(column, 0, 0, 0, 0, 0, 0, null, null);
        cell.put("entrances", 1); cell.put("orderedPairs", 0); cell.put("status", "no_data"); return cell;
    }
    private int vertex(Graph graph, double px, double py, String level) {
        Coordinate lonLat = WebMercator.unproject(bounds.getMinX() + px * bounds.getWidth() / 256, bounds.getMaxY() - py * bounds.getHeight() / 256);
        return graph.vertex(graph.vertices.size() + 1, lonLat.x, lonLat.y, level);
    }
    private static BufferedImage image(byte[] png) throws Exception { return ImageIO.read(new ByteArrayInputStream(png)); }
    private static int alpha(BufferedImage image, int x, int y) { return image.getRGB(x, y) >>> 24; }
    private static int painted(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) if (alpha(image, x, y) > 0) count++;
        return count;
    }
}
