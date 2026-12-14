package org.yomgaq.gis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import org.yomgaq.graph.Status.Profile;

import java.util.*;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.*;

class RasterAnalysisEngineTest {
    @Test
    void movingWindowsCountBothDirectionsOfDetourBeyondRadius() {
        Fixture f = new Fixture();
        var start = MetricGrid.inverse(450, 50);
        var end = MetricGrid.inverse(550, 50);
        var via = MetricGrid.inverse(500, 2200);
        assertNotEquals(MetricGrid.key(start.x, start.y), MetricGrid.key(end.x, end.y));
        assertNotEquals(MetricGrid.key(start.x, start.y), MetricGrid.key(via.x, via.y));
        int a = f.entrance("a", start.x, start.y), b = f.entrance("b", end.x, end.y);
        int v = f.vertex(via.x, via.y);
        f.walk(a, v, 2151, Status.CONFIRMED, true);
        f.walk(v, b, 2151, Status.CONFIRMED, true);
        f.walk(a, b, 100, Status.BLOCKED, true);
        var points = f.engine().metricPoints();
        assertEquals(2, points.size());
        for (var point : points) {
            @SuppressWarnings("unchecked")
            var stats = (Map<String, Object>) point.get("STRICT");
            counts(stats, "orderedPairs", 1, "accessibleReachablePairs", 1);
            assertEquals(4302, number(stats, "meanAccessibleM"));
            assertEquals(43.02, number(stats, "meanDisabilityToWalk"), 1e-9);
        }
    }

    @Test
    void slidingRadiusOverlapsWithoutCountingPairsBetweenOtherDestinations() {
        Fixture f = new Fixture();
        for (int i = 0; i < 4; i++) {
            var pos = MetricGrid.inverse(new int[]{101, 1601, 3101, 5300}[i], 300);
            f.entrance("e" + i, pos.x, pos.y);
        }
        var byId = new TreeMap<String, Set<String>>();
        for (var w : f.engine().windows()) {
            byId.put(w.source(), Set.copyOf(w.targets()));
            assertEquals(w.targets().size(), byId.get(w.source()).size());
        }
        assertEquals(Map.of("e0", Set.of("e1"), "e1", Set.of("e0", "e2"),
                "e2", Set.of("e1"), "e3", Set.of()), byId);
    }

    @Test
    void averagesIndividualOrderedPairRatiosRatherThanRatioOfDistanceSums() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10.0001, 10), c = f.entrance("c", 10.0002, 10);
        f.walk(a, b, 10, Status.CONFIRMED, true);
        f.walk(b, c, 20, Status.UNKNOWN, true);
        f.walk(a, c, 100, Status.CONFIRMED, true);
        Map<String, Object> cell = occupied(f.engine().computeTile(Profile.STRICT, 0, 0, 0, 64, null));
        counts(cell, "orderedPairs", 6, "walkingReachablePairs", 6, "accessibleReachablePairs", 6,
                "comparablePairs", 6, "disabilityToWalkPairs", 6, "disabilityToAirPairs", 6);
        assertEquals((1 + 100.0 / 30 + 110.0 / 20) / 3, number(cell, "meanDisabilityToWalk"), 1e-12);
        assertEquals(220.0 / 3, number(cell, "meanAccessibleM"), 1e-12);
        assertEquals(20, number(cell, "meanWalkingM"), 1e-12);
        assertEquals(160.0 / 3, number(cell, "meanExtraM"), 1e-12);
        assertNotEquals(number(cell, "meanAccessibleM") / number(cell, "meanWalkingM"),
                number(cell, "meanDisabilityToWalk"), 1e-3);
    }

    @Test
    void directionChangesReachablePairCountsAndDoesNotBecomeUndirectedConnectivity() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10.001, 10), c = f.entrance("c", 10.002, 10);
        f.walk(a, b, 7, Status.CONFIRMED, false);
        f.walk(b, c, 9, Status.CONFIRMED, false);
        RasterAnalysisEngine engine = f.engine();
        Map<String, Object> cell = occupied(engine.computeTile(Profile.STRICT, 0, 0, 0, 64, null));
        counts(cell, "orderedPairs", 6, "walkingReachablePairs", 3, "accessibleReachablePairs", 3,
                "comparablePairs", 3, "unreachableBothPairs", 3, "accessibilityGapPairs", 0);
        assertEquals(32.0 / 3, number(cell, "meanAccessibleM"), 1e-12);
        assertEquals(1, number(cell, "meanDisabilityToWalk"), 1e-12);
        RasterAnalysisEngine.Network network = engine.network(Profile.STRICT, false);
        assertEquals(3, network.islands().size());
        assertEquals(3, number(network.summary(), "networkIslandCount"));
        assertTrue(network.islands().values().stream().allMatch(RasterAnalysisEngine.Island::hasPhysicalNetwork));
        assertEquals(0, number(network.summary(), "physicalLengthM"));
        assertEquals(16, number(network.summary(), "crossComponentPhysicalLengthM"));
    }

    @Test
    void routeCanLeaveBothTheCellAndTheTileAndTransitIsExcludedFromRatios() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10.0001, 10);
        int outside = f.vertex(-90, 45);
        f.walk(a, outside, 120, Status.CONFIRMED, true);
        f.walk(outside, b, 80, Status.CONFIRMED, true);
        f.edge(a, b, 1, Status.CONFIRMED, true, true, "transit", true);
        Map<String, Object> cell = occupied(f.engine().computeTile(Profile.STRICT, 3, 4, 3, 64, null));
        counts(cell, "orderedPairs", 2, "accessibleReachablePairs", 2);
        assertEquals(200, number(cell, "meanAccessibleM"));
        assertEquals(200, number(cell, "meanWalkingM"));
    }

    @Test
    void zeroAirAndZeroWalkingDistancesHaveExplicitDifferentDenominators() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10, 10), c = f.entrance("c", 10.001, 10);
        f.entrance("disconnected", 10.002, 10);
        f.walk(a, b, 0, Status.CONFIRMED, true);
        f.walk(b, c, 20, Status.BLOCKED, true);
        f.walk(a, c, 50, Status.CONFIRMED, true);
        Map<String, Object> cell = occupied(f.engine().computeTile(Profile.STRICT, 0, 0, 0, 64, null));
        counts(cell, "orderedPairs", 12, "comparablePairs", 6, "unreachableBothPairs", 6,
                "zeroAirPairs", 2, "zeroWalkingPairs", 2, "zeroAccessiblePairs", 2,
                "disabilityToWalkPairs", 4, "disabilityToAirPairs", 4);
        assertEquals(2.5, number(cell, "meanDisabilityToWalk"), 1e-12);
        assertEquals(50 / air(f.graph.vertices.get(a), f.graph.vertices.get(c)),
                number(cell, "meanDisabilityToAir"), 1e-10);
        assertEquals(20, number(cell, "meanExtraM"), 1e-12);
        assertEquals(200.0 / 6, number(cell, "meanAccessibleM"), 1e-12);
        assertEquals(80.0 / 6, number(cell, "meanWalkingM"), 1e-12);
        assertTrue(number(cell, "meanAirM") > 0);
    }

    @Test
    void distinctEntranceIdsOnTheSameVertexRemainDistinctPairs() {
        Fixture f = new Fixture();
        int a = f.entrance("door-a", 10, 10);
        f.index.put("door-b", a);
        Map<String, Object> cell = occupied(f.engine().computeTile(Profile.STRICT, 0, 0, 0, 64, null));
        counts(cell, "orderedPairs", 2, "comparablePairs", 2, "accessibleReachablePairs", 2,
                "zeroAirPairs", 2, "disabilityToWalkPairs", 0, "disabilityToAirPairs", 0);
        assertNull(cell.get("meanDisabilityToWalk"));
        assertNull(cell.get("meanDisabilityToAir"));
        assertEquals(0, number(cell, "meanExtraM"));
        assertEquals(0, number(cell, "meanAccessibleM"));
    }

    @Test
    void missingRoutesStayMissingAndPotentialProfileDoesNotChangeTheWalkingDenominator() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10.001, 10);
        f.entrance("c", 10.002, 10);
        f.walk(a, b, 20, Status.UNKNOWN, true);
        RasterAnalysisEngine engine = f.engine();
        Map<String, Object> strict = occupied(engine.computeTile(Profile.STRICT, 0, 0, 0, 64, null));
        counts(strict, "orderedPairs", 6, "walkingReachablePairs", 2, "accessibleReachablePairs", 0,
                "accessibilityGapPairs", 2, "unreachableBothPairs", 4, "accessibleOnlyPairs", 0);
        assertNull(strict.get("meanDisabilityToWalk"));
        assertNull(strict.get("meanDisabilityToAir"));
        assertNull(strict.get("meanAccessibleM"));
        assertNull(strict.get("meanExtraM"));
        assertEquals(20, number(strict, "meanWalkingM"));
        assertEquals("ok", strict.get("status"));
        Map<String, Object> potential = occupied(engine.computeTile(Profile.POTENTIAL, 0, 0, 0, 64, null));
        counts(potential, "walkingReachablePairs", 2, "accessibleReachablePairs", 2, "accessibilityGapPairs", 0);
        assertEquals(1, number(potential, "meanDisabilityToWalk"));
    }

    @Test
    void pixelAndTileEdgesAreHalfOpenAndSingletonsAreNoData() {
        Fixture f = new Fixture();
        f.entrance("west", -0.01, 0);
        f.entrance("tile-origin", 0, 0);
        f.entrance("cell-edge", 45, 0);
        f.entrance("north", 45, 0.01);
        RasterAnalysisEngine engine = f.engine();
        List<String> progress = new ArrayList<>();
        RasterAnalysisEngine.TileMetrics tile = engine.computeTile(Profile.STRICT, 1, 1, 1,
                (done, total) -> progress.add(done + "/" + total));
        assertEquals(64, tile.cellPixels());
        assertEquals(16, tile.cells().size());
        assertEquals(1, number(tile.cells().get(0), "entrances"));
        assertEquals(1, number(tile.cells().get(1), "entrances"));
        assertEquals(2, number(tile.summary(), "entranceCount"));
        assertEquals(List.of("0/0"), progress);
        for (Map<String, Object> cell : tile.cells()) {
            assertEquals("no_data", cell.get("status"));
            assertNull(cell.get("meanDisabilityToWalk"));
            assertNull(cell.get("meanAirM"));
        }
        assertEquals(1, number(engine.computeTile(Profile.STRICT, 1, 0, 1, 64, null).summary(), "entranceCount"));
    }

    @Test
    void transitMergesOnlyStronglyConnectedWalkingIslandsAndSizeExcludesConnectorsAndVehicles() {
        Fixture f = new Fixture();
        int a = f.vertex(10, 10), a2 = f.vertex(10.001, 10);
        int b = f.vertex(10.01, 10), b2 = f.vertex(10.011, 10);
        int da = f.entrance("door-a", 10, 10), db = f.entrance("door-b", 10.01, 10);
        int detached = f.entrance("detached", 10.02, 10);
        f.walk(a, a2, 100, Status.CONFIRMED, true);
        f.walk(b, b2, 40, Status.CONFIRMED, true);
        f.edge(da, a, 7, Status.CONFIRMED, true, true, "entrance_connection", true);
        f.edge(db, b, 11, Status.CONFIRMED, true, true, "platform_connection", true);
        f.edge(a, b, 9000, Status.CONFIRMED, true, false, "transit", true);
        int onboardA = f.vertex(40, 20), onboardB = f.vertex(40.01, 20);
        f.edge(onboardA, onboardB, 3000, Status.CONFIRMED, true, true, "transit", true);
        int car = f.vertex(30, 30);
        f.edge(detached, car, 5000, Status.CONFIRMED, true, true, "road", false);
        RasterAnalysisEngine oneWay = f.engine();
        f.edge(b, a, 9000, Status.CONFIRMED, true, false, "transit", true);
        RasterAnalysisEngine twoWays = f.engine();
        // The first engine remains a stable snapshot after graph mutation.
        counts(oneWay.network(Profile.STRICT, true).summary(), "islandCount", 3, "mergedWalkingIslands", 0);
        RasterAnalysisEngine.Network base = twoWays.network(Profile.STRICT, false);
        counts(base.summary(), "islandCount", 3, "networkIslandCount", 2, "isolatedEntranceIslands", 1);
        assertEquals(140, number(base.summary(), "physicalLengthM"));
        RasterAnalysisEngine.Network transit = twoWays.network(Profile.STRICT, true);
        counts(transit.summary(), "islandCount", 2, "networkIslandCount", 1, "isolatedEntranceIslands", 1,
                "entranceCount", 3, "largestIslandEntrances", 2, "mergedWalkingIslands", 1);
        RasterAnalysisEngine.Island merged = transit.islands().get(transit.componentByVertex()[da]);
        assertEquals(transit.componentByVertex()[da], transit.componentByVertex()[db]);
        assertEquals(2, merged.walkingComponents());
        assertEquals(140, merged.physicalLengthM());
        assertTrue(merged.hasPhysicalNetwork());
        assertFalse(transit.islands().containsKey(transit.componentByVertex()[onboardA]));
        assertEquals(1, transit.islands().get(transit.componentByVertex()[detached]).entrances());
    }

    @Test
    void everyPairBeyondTheOldSamplingScaleIsEvaluatedWithOneSearchPerSourceAndProfile() {
        Fixture f = new Fixture();
        int previous = -1, n = 80;
        for (int i = 0; i < n; i++) {
            int v = f.entrance(String.format(Locale.ROOT, "%03d", i), 10 + i * 0.00001, 10);
            if (previous >= 0) f.walk(previous, v, 1, Status.CONFIRMED, true);
            previous = v;
        }
        List<Integer> progress = new ArrayList<>();
        RasterAnalysisEngine.TileMetrics tile = f.engine().computeTile(Profile.STRICT, 0, 0, 0, 64,
                (done, total) -> { assertEquals(n, total); progress.add(done); });
        Map<String, Object> cell = occupied(tile);
        counts(cell, "orderedPairs", 6320, "comparablePairs", 6320, "disabilityToWalkPairs", 6320);
        assertEquals(27, number(cell, "meanAccessibleM"), 1e-12);
        assertEquals(1, number(cell, "meanDisabilityToWalk"));
        assertEquals(160, number(tile.summary(), "dijkstraRuns"));
        assertEquals(81, progress.size());
        for (int i = 0; i <= n; i++) assertEquals(i, progress.get(i));
        assertEquals(true, tile.summary().get("exact"));
        assertEquals(false, tile.summary().get("sampling"));
    }

    @ParameterizedTest
    @EnumSource(Profile.class)
    void indexedHeapAndReachabilityPrefiltersAgreeWithIndependentFloydWarshall(Profile profile) {
        Fixture f = new Fixture();
        for (int i = 0; i < 6; i++) f.entrance("e" + i, 10 + i * 0.0001, 10);
        f.vertex(-90, 45); f.vertex(-91, 45);
        Random random = new Random(82731);
        for (int a = 0; a < 8; a++) for (int b = a + 1; b < 8; b++) {
            if (random.nextBoolean()) {
                Graph.Edge e = f.edge(a, b, random.nextInt(30), Status.values()[random.nextInt(4)],
                        random.nextBoolean(), true, "footway", random.nextInt(5) != 0);
                if (random.nextInt(7) == 0) f.graph.disabled.set(e.id());
            }
        }
        double[][] w = floyd(f.graph, Profile.WALK), a = floyd(f.graph, profile);
        long wCount = 0, aCount = 0, comparable = 0, ratioCount = 0, airCount = 0, gaps = 0, neither = 0;
        double sumW = 0, sumA = 0, sumRatio = 0, sumAirRatio = 0, sumExtra = 0;
        for (int from = 0; from < 6; from++) for (int to = 0; to < 6; to++) {
            if (from == to) continue;
            boolean wr = Double.isFinite(w[from][to]), ar = Double.isFinite(a[from][to]);
            if (wr) { wCount++; sumW += w[from][to]; }
            if (ar) {
                aCount++; sumA += a[from][to]; airCount++;
                sumAirRatio += a[from][to] / air(f.graph.vertices.get(from), f.graph.vertices.get(to));
            }
            if (wr && ar) {
                comparable++; sumExtra += a[from][to] - w[from][to];
                if (w[from][to] > 1e-6) { ratioCount++; sumRatio += a[from][to] / w[from][to]; }
            } else if (wr) gaps++;
            else if (!ar) neither++;
        }
        Map<String, Object> cell = occupied(f.engine().computeTile(profile, 0, 0, 0, 64, null));
        counts(cell, "orderedPairs", 30, "walkingReachablePairs", wCount, "accessibleReachablePairs", aCount,
                "comparablePairs", comparable, "disabilityToWalkPairs", ratioCount, "accessibilityGapPairs", gaps,
                "unreachableBothPairs", neither, "accessibleOnlyPairs", 0);
        assertMean(cell, "meanWalkingM", sumW, wCount);
        assertMean(cell, "meanAccessibleM", sumA, aCount);
        assertMean(cell, "meanExtraM", sumExtra, comparable);
        assertMean(cell, "meanDisabilityToWalk", sumRatio, ratioCount);
        assertMean(cell, "meanDisabilityToAir", sumAirRatio, airCount);
    }

    @Test
    void interruptionCancelsWithoutReturningPartialStatisticsOrPoisoningTheNextRequest() {
        Fixture f = new Fixture();
        int a = f.entrance("a", 10, 10), b = f.entrance("b", 10.001, 10);
        f.walk(a, b, 10, Status.CONFIRMED, true);
        RasterAnalysisEngine engine = f.engine();
        try {
            assertThrows(CancellationException.class, () -> engine.computeTile(Profile.STRICT, 0, 0, 0, 64,
                    (done, total) -> { if (done == 1) Thread.currentThread().interrupt(); }));
            assertTrue(Thread.currentThread().isInterrupted());
            assertThrows(CancellationException.class, () -> engine.network(Profile.STRICT, false));
        } finally { Thread.interrupted(); }
        assertEquals(2, number(occupied(engine.computeTile(Profile.STRICT, 0, 0, 0, 64, null)), "comparablePairs"));
    }

    @Test
    void emptyGraphAndInvalidTileArgumentsHaveExplicitOutcomes() {
        RasterAnalysisEngine engine = new RasterAnalysisEngine(new Graph(), Map.of());
        RasterAnalysisEngine.Network empty = engine.network(Profile.STRICT, true);
        assertEquals(0, empty.islands().size());
        assertNull(empty.summary().get("largestIslandId"));
        assertEquals(0, number(engine.computeTile(Profile.STRICT, 0, 0, 0, 64, null).summary(), "orderedPairs"));
        assertThrows(IllegalArgumentException.class, () -> engine.computeTile(Profile.STRICT, 0, 1, 0, 64, null));
        assertThrows(IllegalArgumentException.class, () -> engine.computeTile(Profile.STRICT, 0, 0, 0, 96, null));
        assertThrows(IllegalArgumentException.class, () -> engine.computeTile(Profile.STRICT, -1, 0, 0, 64, null));
    }

    private static final class Fixture {
        final Graph graph = new Graph();
        final Map<String, Integer> index = new LinkedHashMap<>();
        int vertex(double lon, double lat) { return graph.vertex(graph.vertices.size() + 1, lon, lat, "0"); }
        int entrance(String id, double lon, double lat) { int v = vertex(lon, lat); index.put(id, v); return v; }
        void walk(int a, int b, double length, Status status, boolean both) {
            edge(a, b, length, status, true, both, "footway", true);
        }
        Graph.Edge edge(int a, int b, double length, Status status, boolean forward, boolean backward, String kind, boolean walk) {
            return graph.edge(a, b, length, status, walk, forward, backward, kind, "way", graph.edges.size() + 1, List.of());
        }
        RasterAnalysisEngine engine() { return new RasterAnalysisEngine(graph, index); }
    }
    private static Map<String, Object> occupied(RasterAnalysisEngine.TileMetrics tile) {
        List<Map<String, Object>> populated = tile.cells().stream().filter(c -> number(c, "entrances") >= 2).toList();
        assertEquals(1, populated.size(), "fixture entrances must occupy exactly one cell");
        return populated.get(0);
    }
    private static double number(Map<String, Object> values, String key) { return ((Number) values.get(key)).doubleValue(); }
    private static void counts(Map<String, Object> values, Object... entries) {
        for (int i = 0; i < entries.length; i += 2) {
            assertEquals(((Number) entries[i + 1]).longValue(), ((Number) values.get(entries[i])).longValue(), entries[i].toString());
        }
    }
    private static void assertMean(Map<String, Object> values, String key, double sum, long count) {
        if (count == 0) assertNull(values.get(key), key);
        else assertEquals(sum / count, number(values, key), 1e-9, key);
    }
    private static double air(Graph.Vertex a, Graph.Vertex b) {
        double latitude = Math.toRadians(b.lat() - a.lat()), longitude = Math.toRadians(b.lon() - a.lon());
        double h = Math.pow(Math.sin(latitude / 2), 2) + Math.cos(Math.toRadians(a.lat()))
                * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(longitude / 2), 2);
        return 2 * 6_371_008.8 * Math.asin(Math.sqrt(h));
    }
    private static double[][] floyd(Graph graph, Profile profile) {
        int n = graph.vertices.size();
        double[][] d = new double[n][n];
        for (int i = 0; i < n; i++) { Arrays.fill(d[i], Double.POSITIVE_INFINITY); d[i][i] = 0; }
        for (Graph.Edge edge : graph.edges) if (graph.allowed(edge, profile, false)) {
            if (edge.forward()) d[edge.from()][edge.to()] = Math.min(d[edge.from()][edge.to()], edge.lengthM());
            if (edge.backward()) d[edge.to()][edge.from()] = Math.min(d[edge.to()][edge.from()], edge.lengthM());
        }
        for (int via = 0; via < n; via++) for (int from = 0; from < n; from++) for (int to = 0; to < n; to++) {
            d[from][to] = Math.min(d[from][to], d[from][via] + d[via][to]);
        }
        return d;
    }
}
