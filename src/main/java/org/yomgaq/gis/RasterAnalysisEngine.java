package org.yomgaq.gis;

import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;
import org.yomgaq.graph.Status.Profile;

import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Exact directed connectivity and entrance-pair statistics for XYZ raster cells.
 * The constructor snapshots the finished graph: later graph mutations are not observed.
 * Routes use the complete graph, even when they leave the requested cell or tile.
 */
public final class RasterAnalysisEngine {
    public static final int TILE_SIZE = 256;
    public static final int DEFAULT_CELL_PIXELS = 64;
    public static final double DISTANCE_EPSILON_M = 1e-6;
    private static final double EARTH_RADIUS_M = 6_371_008.8;
    private static final double MAX_MERCATOR_LAT = 85.0511287798066;
    private static final Set<String> CONNECTION_KINDS = Set.of(
            "transit", "entrance_connection", "platform_connection");

    /** componentByVertex is a read-only snapshot; IDs also cover non-catalogued SCCs. */
    public record Network(int[] componentByVertex, Map<Integer, Island> islands,
                          Map<String, Object> summary) {}
    public record Island(int id, int vertices, int entrances, double physicalLengthM,
                         int walkingComponents, boolean hasPhysicalNetwork) {}
    public record TileMetrics(int z, int x, int y, int cellPixels,
                              List<Map<String, Object>> cells, Map<String, Object> summary) {}

    private record Key(Profile profile, boolean transit) {}
    private record Entrance(String id, int vertex, double lonRadians, double latRadians,
                            double cosLat, double worldX, double worldY) {}
    private final int vertexCount;
    private final Graph.Edge[] edges;
    private final double[] edgeLengthsM;
    private final BitSet disabled;
    private final Entrance[] entrances;
    private final ConcurrentHashMap<Key, Csr> graphs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Key, Network> networks = new ConcurrentHashMap<>();

    public RasterAnalysisEngine(Graph graph, Map<String, Integer> entranceIndex) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(entranceIndex, "entranceIndex");
        vertexCount = graph.vertices.size();
        edges = graph.edges.toArray(Graph.Edge[]::new);
        edgeLengthsM = new double[edges.length];
        disabled = (BitSet) graph.disabled.clone();
        for (int i = 0; i < edges.length; i++) {
            checkInterruptedPeriodically(i);
            Graph.Edge e = Objects.requireNonNull(edges[i], "edge");
            if (e.id() != i || e.from() < 0 || e.to() < 0
                    || e.from() >= vertexCount || e.to() >= vertexCount
                    || !Double.isFinite(e.lengthM()) || e.lengthM() < 0) {
                throw new IllegalArgumentException("Invalid graph edge " + i);
            }
            Objects.requireNonNull(e.status(), "edge status");
            Objects.requireNonNull(e.kind(), "edge kind");
            edgeLengthsM[i] = e.lengthM();
        }
        // Preserve separate entrance IDs even if several IDs refer to one vertex.
        TreeMap<String, Integer> sorted = new TreeMap<>(entranceIndex);
        entrances = new Entrance[sorted.size()];
        int i = 0;
        for (Map.Entry<String, Integer> entry : sorted.entrySet()) {
            int v = Objects.requireNonNull(entry.getValue(), "entrance vertex");
            if (v < 0 || v >= vertexCount) throw new IllegalArgumentException("Invalid entrance vertex: " + v);
            Graph.Vertex vertex = graph.vertices.get(v);
            double lon = vertex.lon(), lat = vertex.lat();
            if (!Double.isFinite(lon) || !Double.isFinite(lat)
                    || lon < -180 || lon > 180 || lat < -90 || lat > 90) {
                throw new IllegalArgumentException("Invalid entrance coordinates: " + entry.getKey());
            }
            double radians = Math.toRadians(lat);
            double px = (lon + 180) / 360;
            if (px == 1) px = 0; // longitude +180 is the same meridian as -180.
            double sin = Math.sin(Math.toRadians(Math.max(-MAX_MERCATOR_LAT, Math.min(MAX_MERCATOR_LAT, lat))));
            double py = 0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI);
            py = Math.max(0, Math.min(Math.nextDown(1.0), py));
            entrances[i++] = new Entrance(entry.getKey(), v, Math.toRadians(lon), radians,
                    Math.cos(radians), px, py);
        }
        checkInterrupted();
    }

    public static final int RADIUS_M = 2000;
    public record Window(String source, double lon, double lat, List<String> targets) {}

    /** A latitude sweep supplies candidates across all tile boundaries. The spherical
     * distance test selects destinations only. Routing itself has no radius limit. */
    public List<Window> windows() {
        var sorted = entrances.clone();
        Arrays.sort(sorted, Comparator.comparingDouble(Entrance::latRadians));
        double span = RADIUS_M / EARTH_RADIUS_M + 1e-12;
        var windows = new ArrayList<Window>();
        int first = 0;
        for (var a : sorted) {
            while (sorted[first].latRadians < a.latRadians - span) first++;
            var ids = new ArrayList<String>();
            for (int j = first; j < sorted.length && sorted[j].latRadians <= a.latRadians + span; j++) {
                var b = sorted[j];
                if (a != b && air(a,b) <= RADIUS_M) ids.add(b.id);
            }
            windows.add(new Window(a.id, Math.toDegrees(a.lonRadians), Math.toDegrees(a.latRadians), List.copyOf(ids)));
        }
        return windows;
    }

    public List<Map<String,Object>> metricPoints() {
        var work = ThreadLocal.withInitial(CellSearch::new);
        try {
            return windows().parallelStream().map(w -> {
                var search = work.get();
                var source = entrances[search.ids.get(w.source)];
                Map<String,Object> point = new LinkedHashMap<>();
                point.put("id", w.source);
                point.put("lon", w.lon);
                point.put("lat", w.lat);
                double[] walk = search.distances(Profile.WALK, w.source, w.targets, new int[0], new double[0]);
                for (Profile p : Profile.values()) if (p != Profile.WALK) {
                    double[] accessible = search.distances(p, w.source, w.targets, new int[0], new double[0]);
                    var stats = new Accumulator();
                    for (int j = 0; j < walk.length; j++) {
                        var target = entrances[search.ids.get(w.targets.get(j))];
                        stats.add(walk[j], accessible[j], air(source, target));
                    }
                    point.put(p.name(), stats.toMap());
                }
                return point;
            }).toList();
        } finally { work.remove(); }
    }

    public Network network(Profile profile, boolean transit) {
        checkInterrupted();
        Key key = new Key(Objects.requireNonNull(profile, "profile"), transit);
        Network prior = networks.get(key);
        if (prior != null) return prior;
        Network result = buildNetwork(key);
        checkInterrupted();
        Network raced = networks.putIfAbsent(key, result);
        return raced == null ? result : raced;
    }

    public TileMetrics computeTile(Profile wheelchair, int z, int x, int y,
                                   BiConsumer<Integer, Integer> progress) {
        return computeTile(wheelchair, z, x, y, DEFAULT_CELL_PIXELS, progress);
    }

    /**
     * All ordered pairs of different entrance IDs within every cell are evaluated.
     * Progress counts sources in cells containing at least two entrances. No partial
     * result is returned after interruption; the interrupt flag is not cleared.
     */
    public TileMetrics computeTile(Profile wheelchair, int z, int x, int y, int cellPixels,
                                   BiConsumer<Integer, Integer> progress) {
        Objects.requireNonNull(wheelchair, "wheelchair");
        validateTile(z, x, y, cellPixels);
        checkInterrupted();
        int side = TILE_SIZE / cellPixels;
        IntBag[] buckets = new IntBag[side * side];
        double scale = Math.scalb((double) TILE_SIZE, z);
        double originX = (double) x * TILE_SIZE, originY = (double) y * TILE_SIZE;
        int tileEntrances = 0;
        for (int i = 0; i < entrances.length; i++) {
            checkInterruptedPeriodically(i);
            Entrance entrance = entrances[i];
            double localX = entrance.worldX * scale - originX;
            double localY = entrance.worldY * scale - originY;
            // Half-open global pixel buckets: a point on an edge belongs to the next cell.
            if (localX < 0 || localX >= TILE_SIZE || localY < 0 || localY >= TILE_SIZE) continue;
            int column = (int) (localX / cellPixels), row = (int) (localY / cellPixels);
            int cell = row * side + column;
            if (buckets[cell] == null) buckets[cell] = new IntBag();
            buckets[cell].add(i);
            tileEntrances++;
        }
        int totalSources = 0;
        for (IntBag bucket : buckets) if (bucket != null && bucket.size >= 2) totalSources += bucket.size;
        reportProgress(progress, 0, totalSources);
        Csr walking = totalSources == 0 ? null : csr(new Key(Profile.WALK, false));
        Csr accessible = totalSources == 0 ? null : csr(new Key(wheelchair, false));
        Workspace workspace = totalSources == 0 ? null : new Workspace(vertexCount);
        Accumulator total = new Accumulator();
        List<Map<String, Object>> cells = new ArrayList<>(buckets.length);
        int done = 0, populatedCells = 0;
        for (int cell = 0; cell < buckets.length; cell++) {
            checkInterruptedPeriodically(cell);
            IntBag bucket = buckets[cell];
            int count = bucket == null ? 0 : bucket.size;
            Accumulator values = new Accumulator();
            if (count >= 2) {
                populatedCells++;
                double[] walkingDistances = new double[count], accessibleDistances = new double[count];
                for (int sourceIndex = 0; sourceIndex < count; sourceIndex++) {
                    checkInterrupted();
                    Entrance source = entrances[bucket.values[sourceIndex]];
                    search(walking, source.vertex, bucket, workspace, walkingDistances);
                    if (wheelchair == Profile.WALK) {
                        System.arraycopy(walkingDistances, 0, accessibleDistances, 0, count);
                    } else {
                        search(accessible, source.vertex, bucket, workspace, accessibleDistances);
                    }
                    for (int targetIndex = 0; targetIndex < count; targetIndex++) {
                        checkInterruptedPeriodically(targetIndex);
                        if (sourceIndex == targetIndex) continue;
                        Entrance target = entrances[bucket.values[targetIndex]];
                        values.add(walkingDistances[targetIndex], accessibleDistances[targetIndex], air(source, target));
                    }
                    reportProgress(progress, ++done, totalSources);
                }
            }
            Map<String, Object> result = values.toMap();
            result.put("column", cell % side);
            result.put("row", cell / side);
            result.put("entrances", count);
            result.put("status", count < 2 ? "no_data" : "ok");
            cells.add(readOnly(result));
            total.merge(values);
        }
        checkInterrupted();
        Map<String, Object> summary = total.toMap();
        summary.put("profile", wheelchair.name());
        summary.put("walkingProfile", Profile.WALK.name());
        summary.put("transit", false);
        summary.put("exact", true);
        summary.put("sampling", false);
        summary.put("entranceCount", tileEntrances);
        summary.put("cellCount", buckets.length);
        summary.put("cellsWithPairs", populatedCells);
        summary.put("totalSources", totalSources);
        summary.put("completedSources", done);
        summary.put("dijkstraRuns", workspace == null ? 0L : workspace.searches);
        summary.put("settledVertices", workspace == null ? 0L : workspace.settledTotal);
        summary.put("distanceEpsilonM", DISTANCE_EPSILON_M);
        summary.put("pairDefinition", "All ordered pairs of distinct entrance IDs within each half-open cell; full-graph routes");
        summary.put("denominators", Map.of(
                "meanDisabilityToWalk", "disabilityToWalkPairs: both routes finite, walking distance > epsilon",
                "meanDisabilityToAir", "disabilityToAirPairs: accessible route finite, air distance > epsilon",
                "meanExtraM", "comparablePairs: both routes finite, including zero distances",
                "meanAccessibleM", "accessibleReachablePairs",
                "meanWalkingM", "walkingReachablePairs",
                "meanAirM", "orderedPairs, including zero-air pairs"));
        return new TileMetrics(z, x, y, cellPixels, List.copyOf(cells), readOnly(summary));
    }

    private Network buildNetwork(Key key) {
        Csr graph = csr(key);
        int[] sizes = new int[graph.components], entranceCounts = new int[graph.components];
        int[] walkingCounts = new int[graph.components];
        boolean[] physical = new boolean[graph.components];
        double[] lengths = new double[graph.components];
        for (int v = 0; v < vertexCount; v++) {
            checkInterruptedPeriodically(v);
            sizes[graph.component[v]]++;
        }
        for (Entrance entrance : entrances) entranceCounts[graph.component[entrance.vertex]]++;
        Sum internalLength = new Sum(), crossLength = new Sum();
        for (int i = 0; i < edges.length; i++) {
            checkInterruptedPeriodically(i);
            Graph.Edge edge = edges[i];
            if (!allowed(edge, key) || (!edge.forward() && !edge.backward()) || CONNECTION_KINDS.contains(edge.kind())) continue;
            int from = graph.component[edge.from()], to = graph.component[edge.to()];
            physical[from] = physical[to] = true;
            if (from == to) {
                lengths[from] += edge.lengthM();
                internalLength.add(edge.lengthM());
            } else crossLength.add(edge.lengthM());
        }
        if (key.transit) {
            Network walking = network(key.profile, false);
            boolean[] counted = new boolean[vertexCount];
            for (int v = 0; v < vertexCount; v++) {
                checkInterruptedPeriodically(v);
                int base = walking.componentByVertex[v];
                if (!counted[base] && walking.islands.containsKey(base)) {
                    counted[base] = true;
                    walkingCounts[graph.component[v]]++;
                }
            }
        }
        Map<Integer, Island> islands = new LinkedHashMap<>();
        Island largest = null;
        int networkIslands = 0, isolatedEntrances = 0, merged = 0;
        for (int id = 0; id < graph.components; id++) {
            checkInterruptedPeriodically(id);
            if (!physical[id] && entranceCounts[id] == 0) continue;
            int baseCount = key.transit ? walkingCounts[id] : 1;
            Island island = new Island(id, sizes[id], entranceCounts[id], lengths[id], baseCount, physical[id]);
            islands.put(id, island);
            if (physical[id]) networkIslands++;
            else isolatedEntrances++;
            merged += Math.max(0, baseCount - 1);
            if (largest == null || island.physicalLengthM > largest.physicalLengthM
                    || (island.physicalLengthM == largest.physicalLengthM && island.entrances > largest.entrances)
                    || (island.physicalLengthM == largest.physicalLengthM && island.entrances == largest.entrances
                        && island.vertices > largest.vertices)) largest = island;
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("profile", key.profile.name());
        summary.put("transit", key.transit);
        summary.put("islandCount", islands.size());
        summary.put("networkIslandCount", networkIslands);
        summary.put("isolatedEntranceIslands", isolatedEntrances);
        summary.put("entranceCount", entrances.length);
        summary.put("largestIslandId", largest == null ? null : largest.id);
        summary.put("largestIslandEntrances", largest == null ? 0 : largest.entrances);
        summary.put("largestIslandBy", "physicalLengthM, then entrances, then vertices, then ascending id");
        summary.put("mergedWalkingIslands", merged);
        summary.put("mergedWalkingIslandsDefinition", "sum(max(0, walkingComponents - 1))");
        summary.put("physicalLengthM", internalLength.value);
        summary.put("crossComponentPhysicalLengthM", crossLength.value);
        summary.put("physicalLengthDefinition", "Internal permitted pedestrian Edge lengths, counted once; excludes transit and entrance/platform connectors");
        summary.put("hasPhysicalNetworkDefinition", "At least one incident permitted physical edge, including directed edges crossing SCCs");
        return new Network(graph.component.clone(), Collections.unmodifiableMap(islands), readOnly(summary));
    }

    private boolean allowed(Graph.Edge edge, Key key) {
        return !disabled.get(edge.id()) && edge.walkAllowed() && edge.status().permits(key.profile)
                && (key.transit || !edge.kind().equals("transit"));
    }

    private Csr csr(Key key) {
        return graphs.computeIfAbsent(key, this::buildCsr);
    }

    private Csr buildCsr(Key key) {
        checkInterrupted();
        int[] offsets = new int[vertexCount + 1], reverse = new int[vertexCount + 1];
        int[] weak = new int[vertexCount], rank = new int[vertexCount];
        for (int v = 0; v < vertexCount; v++) weak[v] = v;
        for (int i = 0; i < edges.length; i++) {
            checkInterruptedPeriodically(i);
            Graph.Edge e = edges[i];
            if (!allowed(e, key)) continue;
            if (e.forward()) { offsets[e.from() + 1]++; reverse[e.to() + 1]++; }
            if (e.backward()) { offsets[e.to() + 1]++; reverse[e.from() + 1]++; }
            if (e.forward() || e.backward()) union(weak, rank, e.from(), e.to());
        }
        for (int v = 1; v <= vertexCount; v++) {
            offsets[v] = Math.addExact(offsets[v], offsets[v - 1]);
            reverse[v] = Math.addExact(reverse[v], reverse[v - 1]);
        }
        int[] targets = new int[offsets[vertexCount]], ids = new int[targets.length];
        int[] reverseTargets = new int[targets.length], cursor = offsets.clone(), reverseCursor = reverse.clone();
        for (int i = 0; i < edges.length; i++) {
            checkInterruptedPeriodically(i);
            Graph.Edge e = edges[i];
            if (!allowed(e, key)) continue;
            if (e.forward()) putArc(e.from(), e.to(), e.id(), cursor, reverseCursor, targets, ids, reverseTargets);
            if (e.backward()) putArc(e.to(), e.from(), e.id(), cursor, reverseCursor, targets, ids, reverseTargets);
        }
        for (int v = 0; v < vertexCount; v++) { checkInterruptedPeriodically(v); weak[v] = find(weak, v); }
        int[] components = strongComponents(offsets, targets, reverse, reverseTargets);
        int componentCount = 0;
        for (int value : components) componentCount = Math.max(componentCount, value + 1);
        return new Csr(offsets, targets, ids, reverse, components, weak, componentCount);
    }

    private static void putArc(int from, int to, int edge, int[] cursor, int[] reverseCursor,
                               int[] targets, int[] edges, int[] reverseTargets) {
        int at = cursor[from]++;
        targets[at] = to;
        edges[at] = edge;
        reverseTargets[reverseCursor[to]++] = from;
    }

    /** Iterative Kosaraju, producing topologically ordered SCC IDs. */
    private static int[] strongComponents(int[] offsets, int[] targets, int[] reverse, int[] reverseTargets) {
        int n = offsets.length - 1, used = 0;
        boolean[] seen = new boolean[n];
        int[] order = new int[n], stack = new int[n], next = new int[n];
        for (int root = 0; root < n; root++) {
            checkInterruptedPeriodically(root);
            if (seen[root]) continue;
            int top = 0;
            stack[0] = root; next[0] = offsets[root]; seen[root] = true;
            while (top >= 0) {
                checkInterruptedPeriodically(used + next[top]);
                int v = stack[top];
                if (next[top] == offsets[v + 1]) { order[used++] = v; top--; continue; }
                int target = targets[next[top]++];
                if (!seen[target]) {
                    seen[target] = true;
                    stack[++top] = target;
                    next[top] = offsets[target];
                }
            }
        }
        int[] component = new int[n];
        Arrays.fill(component, -1);
        int id = 0, operations = 0;
        for (int o = n - 1; o >= 0; o--) {
            checkInterruptedPeriodically(o);
            int root = order[o];
            if (component[root] >= 0) continue;
            int size = 1; stack[0] = root; component[root] = id;
            while (size > 0) {
                int v = stack[--size];
                for (int at = reverse[v]; at < reverse[v + 1]; at++) {
                    checkInterruptedPeriodically(++operations);
                    int target = reverseTargets[at];
                    if (component[target] < 0) { component[target] = id; stack[size++] = target; }
                }
            }
            id++;
        }
        return component;
    }

    // Distances beyond the farthest comparable destination cannot improve any route in this cell.
    public final class CellSearch {
        private final Workspace work = new Workspace(vertexCount);
        private final Map<String,Integer> ids = new HashMap<>();
        public CellSearch() {
            for (int i=0; i<entrances.length; i++) ids.put(entrances[i].id, i);
        }
        public double[] distances(Profile profile, String source, List<String> destinations, int[] endpoints, double[] output) {
            IntBag targets = new IntBag();
            for (String id : destinations) targets.add(ids.get(id));
            double[] result = new double[destinations.size()];
            int v = entrances[ids.get(source)].vertex;
            search(csr(new Key(profile,false)), v, targets, work, result);
            for (int i=0; i<endpoints.length; i++) {
                int u = endpoints[i];
                output[i] = u == v ? 0 : work.settledStamp[u] == work.generation ? work.distance[u] : Double.POSITIVE_INFINITY;
            }
            return result;
        }
    }

    private void search(Csr graph, int source, IntBag targets, Workspace work, double[] result) {
        checkInterrupted();
        Arrays.fill(result, Double.POSITIVE_INFINITY);
        work.begin();
        int remaining = 0;
        for (int i = 0; i < targets.size; i++) {
            int target = entrances[targets.values[i]].vertex;
            if (target == source) { result[i] = 0; continue; }
            // These tests only reject provably impossible routes. SCC IDs are topological.
            if (graph.offsets[source] == graph.offsets[source + 1]
                    || graph.reverseOffsets[target] == graph.reverseOffsets[target + 1]
                    || graph.weak[source] != graph.weak[target]
                    || graph.component[source] > graph.component[target]) continue;
            if (work.targetStamp[target] != work.generation) {
                work.targetStamp[target] = work.generation;
                remaining++;
            }
        }
        if (remaining == 0) return;
        work.searches++;
        work.offer(source, 0);
        int operations = 0;
        while (work.heapSize > 0) {
            checkInterruptedPeriodically(++operations);
            int vertex = work.poll();
            work.settledStamp[vertex] = work.generation;
            work.settledTotal++;
            if (work.targetStamp[vertex] == work.generation && --remaining == 0) break;
            double distance = work.distance[vertex];
            for (int at = graph.offsets[vertex]; at < graph.offsets[vertex + 1]; at++) {
                checkInterruptedPeriodically(++operations);
                int target = graph.targets[at];
                if (work.settledStamp[target] == work.generation) continue;
                double candidate = distance + edgeLengthsM[graph.edgeIds[at]];
                if (Double.isFinite(candidate) && (work.stamp[target] != work.generation || candidate < work.distance[target])) {
                    work.offer(target, candidate);
                }
            }
        }
        for (int i = 0; i < targets.size; i++) {
            int target = entrances[targets.values[i]].vertex;
            if (work.settledStamp[target] == work.generation) result[i] = work.distance[target];
        }
    }

    private record Csr(int[] offsets, int[] targets, int[] edgeIds, int[] reverseOffsets,
                       int[] component, int[] weak, int components) {}

    /** Reused primitive indexed min-heap and epoch-stamped distance/target arrays. */
    private static final class Workspace {
        final double[] distance;
        final int[] stamp, settledStamp, targetStamp, position, heap;
        int generation, heapSize;
        long searches, settledTotal;
        Workspace(int n) {
            distance = new double[n]; stamp = new int[n]; settledStamp = new int[n];
            targetStamp = new int[n]; position = new int[n]; heap = new int[n];
        }
        void begin() {
            if (generation == Integer.MAX_VALUE) {
                Arrays.fill(stamp, 0); Arrays.fill(settledStamp, 0); Arrays.fill(targetStamp, 0);
                generation = 0;
            }
            generation++; heapSize = 0;
        }
        void offer(int v, double d) {
            int at;
            if (stamp[v] != generation) {
                stamp[v] = generation;
                at = heapSize++; heap[at] = v; position[v] = at;
            } else at = position[v];
            distance[v] = d;
            while (at > 0) {
                int parent = (at - 1) >>> 1;
                if (!less(v, heap[parent])) break;
                heap[at] = heap[parent]; position[heap[at]] = at; at = parent;
            }
            heap[at] = v; position[v] = at;
        }
        int poll() {
            int answer = heap[0], last = heap[--heapSize];
            position[answer] = -1;
            if (heapSize == 0) return answer;
            int at = 0;
            while (true) {
                int child = at * 2 + 1;
                if (child >= heapSize) break;
                if (child + 1 < heapSize && less(heap[child + 1], heap[child])) child++;
                if (!less(heap[child], last)) break;
                heap[at] = heap[child]; position[heap[at]] = at; at = child;
            }
            heap[at] = last; position[last] = at;
            return answer;
        }
        boolean less(int a, int b) {
            int comparison = Double.compare(distance[a], distance[b]);
            return comparison < 0 || (comparison == 0 && a < b);
        }
    }

    private static final class Accumulator {
        long pairs, walking, accessible, comparable, gaps, unreachable, accessibleOnly;
        long zeroAir, zeroWalking, zeroAccessible, walkRatios, airRatios;
        final Sum ratioWalk = new Sum(), ratioAir = new Sum(), extra = new Sum();
        final Sum accessibleM = new Sum(), walkingM = new Sum(), airM = new Sum();
        void add(double dW, double dA, double air) {
            pairs++; airM.add(air);
            boolean w = Double.isFinite(dW), a = Double.isFinite(dA);
            if (air <= DISTANCE_EPSILON_M) zeroAir++;
            if (w) { walking++; walkingM.add(dW); if (dW <= DISTANCE_EPSILON_M) zeroWalking++; }
            if (a) { accessible++; accessibleM.add(dA); if (dA <= DISTANCE_EPSILON_M) zeroAccessible++; }
            if (w && a) {
                comparable++; extra.add(dA - dW);
                if (dW > DISTANCE_EPSILON_M) { walkRatios++; ratioWalk.add(dA / dW); }
            } else if (w) gaps++;
            else if (a) accessibleOnly++;
            else unreachable++;
            if (a && air > DISTANCE_EPSILON_M) { airRatios++; ratioAir.add(dA / air); }
        }
        void merge(Accumulator b) {
            pairs += b.pairs; walking += b.walking; accessible += b.accessible; comparable += b.comparable;
            gaps += b.gaps; unreachable += b.unreachable; accessibleOnly += b.accessibleOnly;
            zeroAir += b.zeroAir; zeroWalking += b.zeroWalking; zeroAccessible += b.zeroAccessible;
            walkRatios += b.walkRatios; airRatios += b.airRatios;
            ratioWalk.add(b.ratioWalk.value); ratioAir.add(b.ratioAir.value); extra.add(b.extra.value);
            accessibleM.add(b.accessibleM.value); walkingM.add(b.walkingM.value); airM.add(b.airM.value);
        }
        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderedPairs", pairs); m.put("walkingReachablePairs", walking);
            m.put("accessibleReachablePairs", accessible); m.put("comparablePairs", comparable);
            m.put("accessibilityGapPairs", gaps); m.put("unreachableBothPairs", unreachable);
            m.put("accessibleOnlyPairs", accessibleOnly); m.put("zeroAirPairs", zeroAir);
            m.put("zeroWalkingPairs", zeroWalking); m.put("zeroAccessiblePairs", zeroAccessible);
            m.put("disabilityToWalkPairs", walkRatios); m.put("disabilityToAirPairs", airRatios);
            m.put("meanDisabilityToWalk", mean(ratioWalk, walkRatios));
            m.put("meanDisabilityToAir", mean(ratioAir, airRatios));
            m.put("meanExtraM", mean(extra, comparable)); m.put("meanAccessibleM", mean(accessibleM, accessible));
            m.put("meanWalkingM", mean(walkingM, walking)); m.put("meanAirM", mean(airM, pairs));
            return m;
        }
        private static Double mean(Sum value, long count) { return count == 0 ? null : value.value / count; }
    }

    private static final class Sum {
        double value, correction;
        void add(double term) {
            double adjusted = term - correction, next = value + adjusted;
            correction = (next - value) - adjusted; value = next;
        }
    }
    private static final class IntBag {
        int[] values = new int[8]; int size;
        void add(int value) {
            if (size == values.length) values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }
    }
    private static double air(Entrance a, Entrance b) {
        double lat = Math.sin((b.latRadians - a.latRadians) * 0.5);
        double lon = Math.sin((b.lonRadians - a.lonRadians) * 0.5);
        double hav = Math.max(0, Math.min(1, lat * lat + a.cosLat * b.cosLat * lon * lon));
        return 2 * EARTH_RADIUS_M * Math.atan2(Math.sqrt(hav), Math.sqrt(1 - hav));
    }
    private static int find(int[] parent, int v) {
        while (parent[v] != v) { parent[v] = parent[parent[v]]; v = parent[v]; }
        return v;
    }
    private static void union(int[] parent, int[] rank, int a, int b) {
        a = find(parent, a); b = find(parent, b);
        if (a == b) return;
        if (rank[a] < rank[b]) parent[a] = b;
        else { parent[b] = a; if (rank[a] == rank[b]) rank[a]++; }
    }
    private static void validateTile(int z, int x, int y, int cellPixels) {
        if (z < 0 || z > 30) throw new IllegalArgumentException("Zoom must be between 0 and 30");
        long tiles = 1L << z;
        if (x < 0 || y < 0 || x >= tiles || y >= tiles) throw new IllegalArgumentException("Invalid XYZ tile");
        if (cellPixels <= 0 || cellPixels > TILE_SIZE || TILE_SIZE % cellPixels != 0) {
            throw new IllegalArgumentException("cellPixels must be a positive divisor of 256");
        }
    }
    private static Map<String, Object> readOnly(Map<String, Object> map) {
        // Map.copyOf rejects the deliberate null values for missing denominators.
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }
    private static void reportProgress(BiConsumer<Integer, Integer> progress, int done, int total) {
        checkInterrupted();
        if (progress != null) progress.accept(done, total);
        checkInterrupted();
    }
    private static void checkInterruptedPeriodically(int operations) {
        if ((operations & 1023) == 0) checkInterrupted();
    }
    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("GIS analysis interrupted");
    }
}
