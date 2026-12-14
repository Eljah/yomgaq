package org.yomgaq.gis;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status.Profile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Exact on-demand cell calculations, a bounded job queue and persistent raster cache. */
public final class RasterTileService implements AutoCloseable {
    public static final String ANALYSIS_VERSION = "yomgaq-raster-2";
    public static final int MIN_INDEX_ZOOM = 12, MAX_ZOOM = 19, DEFAULT_CELL_PIXELS = 64;
    public static final Set<String> LAYERS = Set.of("connectivity", "connectivity_transit", "elbow_walk", "elbow_air");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int JOB_MEMORY_LIMIT = 192;
    private final RasterAnalysisEngine engine;
    private final AnalysisTileRenderer renderer;
    private final Path cacheDirectory;
    private final String datasetId;
    private final PackedTiles packed;
    private final int unlocatedEntrances;
    private final Object contextMetadata;
    private final ThreadPoolExecutor workers;
    private final LinkedHashMap<Key, Job> jobs = new LinkedHashMap<>(64, .75f, true);
    private final byte[] pendingImage, failedImage;

    public record ImageResponse(int status, byte[] body, String datasetId, boolean ready) { }
    public record ApiResponse(int status, Map<String, Object> body) { }
    private record Key(Profile profile, int z, int x, int y, int cellPixels) { }
    private static final class Job {
        final Key key;
        volatile String status = "queued";
        volatile int doneSources, totalSources;
        volatile RasterAnalysisEngine.TileMetrics metrics;
        volatile String error;
        Job(Key key) { this.key = key; }
    }

    public RasterTileService(Path reportDirectory, Graph graph, Map<String, Integer> entranceIndex) throws IOException {
        this(reportDirectory, graph, entranceIndex, 2, 48);
    }

    RasterTileService(Path reportDirectory, Graph graph, Map<String, Integer> entranceIndex, int parallelism, int queueSize) throws IOException {
        Map<String, Integer> located = new LinkedHashMap<>();
        entranceIndex.forEach((id, vertex) -> { if (vertex != null && vertex >= 0 && vertex < graph.vertices.size()) located.put(id, vertex); });
        unlocatedEntrances = entranceIndex.size() - located.size();
        Path contextFile = reportDirectory.resolve("context-metadata.json");
        contextMetadata = Files.isRegularFile(contextFile) ? JSON.readTree(contextFile.toFile()) : Map.of("fallback", true, "contextGeometryComplete", false);
        engine = new RasterAnalysisEngine(graph, located);
        renderer = new AnalysisTileRenderer(graph, located);
        datasetId = fingerprint(reportDirectory);
        Path packRoot = Path.of(System.getProperty("yomgaq.tiles","tiles")).resolve(datasetId);
        packed = Files.isRegularFile(packRoot.resolve("COMPLETE")) ? new PackedTiles(packRoot) : null;
        cacheDirectory = reportDirectory.resolve("tiles").resolve(datasetId);
        Files.createDirectories(cacheDirectory);
        AtomicInteger sequence = new AtomicInteger();
        workers = new ThreadPoolExecutor(parallelism, parallelism, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(queueSize), task -> {
            Thread worker = new Thread(task, "yomgaq-tile-" + sequence.incrementAndGet()); worker.setDaemon(true); return worker;
        }, new ThreadPoolExecutor.AbortPolicy());
        workers.allowCoreThreadTimeOut(true);
        pendingImage = stateImage(false); failedImage = stateImage(true);
    }

    public Map<String, Object> summary(Profile profile) {
        RasterAnalysisEngine.Network walking = engine.network(profile, false), transit = engine.network(profile, true);
        long remaining = transit.islands().values().stream().filter(island -> island.entrances() > 0).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("profile", profile.name()); result.put("datasetId", datasetId); result.put("analysisVersion", ANALYSIS_VERSION);
        result.put("walking", walking.summary()); result.put("transit", transit.summary());
        result.put("comparison", Map.of("walkingIslands", walking.islands().size(), "transitIslands", transit.islands().size(),
                "mergedWalkingIslands", transit.summary().get("mergedWalkingIslands"), "remainingEntranceIslands", remaining,
                "individualTransportNotModelled", true));
        result.put("palette", Map.of("connectivity", Map.of("measure", "internal physical pedestrian length in metres", "scale", "logarithmic", "redAtM", 20, "greenAtM", 5_000_000),
                "elbow", Map.of("greenAt", 1, "yellowAt", 2, "redAt", 3, "missingRoute", "red diagonal hatch", "noPairs", "gray/transparent")));
        result.put("cellPixels", DEFAULT_CELL_PIXELS); result.put("cellPixelsOptions", List.of(32, 64, 128));
        result.put("minIndexZoom", MIN_INDEX_ZOOM); result.put("maxZoom", MAX_ZOOM);
        result.put("pairDefinition", "All ordered pairs of different entrance IDs in each square cell; full-city paths; no public transport in either elbow index");
        result.put("sampling", false); result.put("unlocatedEntrances", unlocatedEntrances);
        result.put("context", contextMetadata);
        result.put("notice", "Remaining gaps mean no modelled pedestrian/public-transport connection. Car access and available accessible taxis are not verified. POTENTIAL includes unknown accessibility evidence.");
        return result;
    }

    public ImageResponse tile(String layer, Profile profile, int z, int x, int y, int cellPixels) throws IOException {
        validate(layer, profile, z, x, y, cellPixels);
        if (packed != null) {
            byte[] bytes = packed.png(layer, profile, z, x, y, cellPixels);
            if (bytes != null) return new ImageResponse(200, bytes, datasetId, true);
        }
        Key key = new Key(profile, z, x, y, cellPixels);
        if (layer.startsWith("connectivity")) {
            Path file = png(key, layer);
            byte[] bytes;
            if (Files.isRegularFile(file)) bytes = Files.readAllBytes(file);
            else {
                boolean transit = layer.equals("connectivity_transit");
                bytes = renderer.connectivity(engine.network(profile, transit), profile, transit, z, x, y);
                atomic(file, bytes);
            }
            return new ImageResponse(200, bytes, datasetId, true);
        }
        Job job = ensure(key);
        if (job.status.equals("ready")) return new ImageResponse(200, Files.readAllBytes(png(key, layer)), datasetId, true);
        boolean failed = job.status.equals("error");
        return new ImageResponse(failed ? 503 : 202, failed ? failedImage : pendingImage, datasetId, false);
    }

    public Map<String, Object> status(Profile profile, int cellPixels, String tileList) throws IOException {
        if (tileList == null || tileList.isBlank()) return Map.of("tiles", List.of(), "datasetId", datasetId);
        String[] tiles = tileList.split(",", -1);
        if (tiles.length > 64) throw new IllegalArgumentException("At most 64 tiles can be requested at once");
        List<Map<String, Object>> result = new ArrayList<>();
        for (String tile : tiles) {
            String[] parts = tile.split("/", -1);
            if (parts.length != 3) throw new IllegalArgumentException("Each tile must be z/x/y");
            int z = integer(parts[0]), x = integer(parts[1]), y = integer(parts[2]);
            validate("elbow_walk", profile, z, x, y, cellPixels);
            if (packed != null && packed.hasIndex(profile, cellPixels)) {
                result.add(Map.of("z", z, "x", x, "y", y, "status", "ready", "doneSources", 0, "totalSources", 0));
                continue;
            }
            result.add(state(ensure(new Key(profile, z, x, y, cellPixels))));
        }
        return Map.of("tiles", result, "datasetId", datasetId, "queued", workers.getQueue().size(), "running", workers.getActiveCount());
    }

    public ApiResponse cell(String layer, Profile profile, int z, int x, int y, int column, int row, int cellPixels) throws IOException {
        if (!layer.equals("elbow_walk") && !layer.equals("elbow_air")) throw new IllegalArgumentException("Cell details are available for elbow_walk and elbow_air");
        validate(layer, profile, z, x, y, cellPixels);
        int side = 256 / cellPixels;
        if (column < 0 || column >= side || row < 0 || row >= side) throw new IllegalArgumentException("Cell is outside the requested tile");
        Job job = ensure(new Key(profile, z, x, y, cellPixels));
        if (!job.status.equals("ready")) return new ApiResponse(job.status.equals("error") ? 503 : 202, state(job));
        RasterAnalysisEngine.TileMetrics metrics = metrics(job);
        Map<String, Object> values = new LinkedHashMap<>(metrics.cells().get(row * side + column));
        Envelope tile = WebMercator.tileBounds(z, x, y);
        double size = tile.getWidth() / side;
        Envelope bounds = new Envelope(tile.getMinX() + column * size, tile.getMinX() + (column + 1) * size,
                tile.getMaxY() - (row + 1) * size, tile.getMaxY() - row * size);
        Coordinate sw = WebMercator.unproject(bounds.getMinX(), bounds.getMinY()), ne = WebMercator.unproject(bounds.getMaxX(), bounds.getMaxY());
        values.put("bounds", List.of(sw.x, sw.y, ne.x, ne.y));
        return new ApiResponse(200, Map.of("status", "ready", "layer", layer, "profile", profile.name(), "z", z, "x", x, "y", y,
                "cellPixels", cellPixels, "datasetId", datasetId, "cell", values, "tileSummary", metrics.summary()));
    }

    private Job ensure(Key key) throws IOException {
        synchronized (jobs) {
            Job found = jobs.get(key);
            if (found != null) return found;
            Job job = new Job(key);
            if (Files.isRegularFile(json(key)) && Files.isRegularFile(png(key, "elbow_walk")) && Files.isRegularFile(png(key, "elbow_air"))) {
                RasterAnalysisEngine.TileMetrics saved = metrics(job);
                job.totalSources = ((Number) saved.summary().getOrDefault("totalSources", 0)).intValue();
                job.doneSources = ((Number) saved.summary().getOrDefault("completedSources", 0)).intValue();
                job.status = "ready";
            }
            jobs.put(key, job); prune();
            if (!job.status.equals("ready")) {
                try { workers.execute(() -> calculate(job)); }
                catch (RejectedExecutionException error) { jobs.remove(key); job.status = "queue_full"; }
            }
            return job;
        }
    }

    private void calculate(Job job) {
        try {
            job.status = "running";
            Key key = job.key;
            RasterAnalysisEngine.TileMetrics metrics = engine.computeTile(key.profile, key.z, key.x, key.y, key.cellPixels, (done, total) -> {
                job.totalSources = total; job.doneSources = done;
            });
            // A JSON file is the commit marker; only complete PNG pairs can be reused after restart.
            atomic(png(key, "elbow_walk"), renderer.elbow(metrics, "elbow_walk"));
            atomic(png(key, "elbow_air"), renderer.elbow(metrics, "elbow_air"));
            atomic(json(key), JSON.writeValueAsBytes(metrics));
            job.metrics = metrics; job.status = "ready";
        } catch (Exception error) {
            job.error = error instanceof CancellationException ? "Расчёт остановлен" : "Не удалось завершить расчёт тайла";
            job.status = "error";
            System.err.println("Tile calculation " + job.key + ": " + error.getClass().getSimpleName() + ": " + error.getMessage());
        } finally { synchronized (jobs) { prune(); } }
    }

    private RasterAnalysisEngine.TileMetrics metrics(Job job) throws IOException {
        RasterAnalysisEngine.TileMetrics value = job.metrics;
        if (value == null) synchronized (job) {
            value = job.metrics;
            if (value == null) job.metrics = value = JSON.readValue(json(job.key).toFile(), RasterAnalysisEngine.TileMetrics.class);
        }
        return value;
    }

    private static Map<String, Object> state(Job job) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("z", job.key.z); state.put("x", job.key.x); state.put("y", job.key.y);
        state.put("status", job.status); state.put("doneSources", job.doneSources); state.put("totalSources", job.totalSources);
        if (job.error != null) state.put("error", job.error);
        return state;
    }

    private void prune() {
        if (jobs.size() <= JOB_MEMORY_LIMIT) return;
        Iterator<Job> iterator = jobs.values().iterator();
        while (jobs.size() > JOB_MEMORY_LIMIT && iterator.hasNext()) {
            Job job = iterator.next();
            if (job.status.equals("ready") || job.status.equals("error")) iterator.remove();
        }
    }

    private Path json(Key key) { return directory(key).resolve(key.y + ".json"); }
    private Path png(Key key, String layer) { return directory(key).resolve(key.y + "-" + layer + ".png"); }
    private Path directory(Key key) { return cacheDirectory.resolve(key.profile.name()).resolve(Integer.toString(key.cellPixels)).resolve(Integer.toString(key.z)).resolve(Integer.toString(key.x)); }

    public static void validate(String layer, Profile profile, int z, int x, int y, int cellPixels) {
        if (!LAYERS.contains(layer)) throw new IllegalArgumentException("Unknown raster layer");
        WebMercator.validateTile(z, x, y);
        if (z > MAX_ZOOM) throw new IllegalArgumentException("Maximum raster zoom is " + MAX_ZOOM);
        if (cellPixels != 32 && cellPixels != 64 && cellPixels != 128) throw new IllegalArgumentException("cellPixels must be 32, 64 or 128");
        if (layer.startsWith("elbow")) {
            if (z < MIN_INDEX_ZOOM) throw new IllegalArgumentException("Zoom in to level " + MIN_INDEX_ZOOM + " or higher for exact pair calculations");
            if (profile == Profile.WALK) throw new IllegalArgumentException("An elbow index needs a wheelchair profile: STRICT, POTENTIAL or ASSISTED");
        }
    }

    public static String fingerprint(Path directory) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(ANALYSIS_VERSION.getBytes(StandardCharsets.UTF_8));
            byte[] buffer = new byte[64 * 1024];
            for (String name : List.of("graph.json.gz", "entrance-index.json", "summary.json")) {
                digest.update(name.getBytes(StandardCharsets.UTF_8));
                try (InputStream input = Files.newInputStream(directory.resolve(name))) {
                    int count; while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
                }
            }
            return HexFormat.of().formatHex(digest.digest()).substring(0, 24);
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static void atomic(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), ".tile-", ".part");
        try {
            Files.write(temporary, content);
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException error) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    private static byte[] stateImage(boolean failed) throws IOException {
        BufferedImage image = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(failed ? new Color(181, 45, 55, 30) : new Color(71, 85, 105, 22)); g.fillRect(0, 0, 256, 256);
        g.setColor(failed ? new Color(181, 45, 55, 130) : new Color(71, 85, 105, 80));
        for (int x = -256; x < 512; x += 32) g.drawLine(x, 256, x + 256, 0);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12)); g.drawString(failed ? "Ошибка расчёта" : "Расчёт пар…", 76, 130); g.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream(); ImageIO.write(image, "png", output); return output.toByteArray();
    }

    public static int integer(String value) { try { return Integer.parseInt(value); } catch (NumberFormatException error) { throw new IllegalArgumentException("Tile coordinates must be integers"); } }
    public String datasetId() { return datasetId; }
    @Override public void close() {
        workers.shutdownNow();
        if (packed != null) try { packed.close(); }
        catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
