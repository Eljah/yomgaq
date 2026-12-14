package org.yomgaq.gis;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;
import org.yomgaq.graph.Graph;
import org.yomgaq.graph.Status;

/** Transparent XYZ overlays; blank pixels never stand for a calculated zero detour. */
public final class AnalysisTileRenderer {
    public static final double MIN_PHYSICAL_LENGTH_M = 20;
    public static final double MAX_PHYSICAL_LENGTH_M = 5_000_000;
    private static final int SIZE = WebMercator.TILE_SIZE;
    private static final Color RED = new Color(199, 55, 52), YELLOW = new Color(235, 194, 48), GREEN = new Color(37, 151, 92);
    private static final Color UNKNOWN = new Color(140, 148, 150, 113);
    private final Graph graph;
    private final STRtree edgeIndex = new STRtree(), entranceIndex = new STRtree();
    private final double[] xs, ys;
    private final int unlocatedEntrances;
    private record Entrance(String id, int vertex) {}

    public AnalysisTileRenderer(Graph graph, Map<String, Integer> entrances) {
        this.graph = java.util.Objects.requireNonNull(graph);
        xs = new double[graph.vertices.size()]; ys = new double[graph.vertices.size()];
        for (Graph.Vertex vertex : graph.vertices) {
            Coordinate p = WebMercator.project(vertex.lon(), vertex.lat());
            xs[vertex.id()] = p.x; ys[vertex.id()] = p.y;
        }
        for (Graph.Edge edge : graph.edges) {
            edgeIndex.insert(new Envelope(xs[edge.from()], xs[edge.to()], ys[edge.from()], ys[edge.to()]), edge);
        }
        int unknown = 0;
        for (Map.Entry<String, Integer> entry : entrances.entrySet()) {
            Integer vertex = entry.getValue();
            if (vertex == null || vertex < 0 || vertex >= xs.length) { unknown++; continue; }
            entranceIndex.insert(new Envelope(xs[vertex], xs[vertex], ys[vertex], ys[vertex]), new Entrance(entry.getKey(), vertex));
        }
        unlocatedEntrances = unknown;
        edgeIndex.build(); entranceIndex.build();
    }

    /** An entrance with no saved graph vertex has no location in this constructor's contract. */
    public int unlocatedEntrances() { return unlocatedEntrances; }

    /** Stable scales apply to both walking-only and transit-enabled connectivity maps. */
    public static Map<String, Object> legend() {
        return Map.of(
                "connectivity", Map.of("measure", "SCC internal physical edge length in metres", "transform", "log10",
                        "minimumM", MIN_PHYSICAL_LENGTH_M, "maximumM", MAX_PHYSICAL_LENGTH_M,
                        "lowColor", "#c73734", "middleColor", "#ebc230", "highColor", "#25975c",
                        "zeroOrIsolated", "red", "directionBoundary", "split line and direction arrow; no polygon interpolation"),
                "elbow", Map.of("statistic", "mean of defined ordered-pair ratios", "goodRatio", 1, "middleRatio", 2, "badRatio", 3,
                        "missingAccessibleRoute", "red diagonal hatch", "undefinedBaseline", "gray bottom band; entirely gray if no ratio is defined",
                        "incomplete", "gray cross-hatch", "noPairs", "transparent"),
                "transit", "thin dashed links only within an SCC containing physical network and at least one mapped entrance",
                "attribution", "© OpenStreetMap contributors · ODbL 1.0");
    }

    public byte[] connectivity(RasterAnalysisEngine.Network network, Status.Profile profile, boolean transit,
                               int z, int x, int y) throws IOException {
        return RasterDrawing.png(connectivityImage(network, profile, transit, z, x, y));
    }

    public BufferedImage connectivityImage(RasterAnalysisEngine.Network network, Status.Profile profile,
                                            boolean transit, int z, int x, int y) {
        Envelope bounds = WebMercator.tileBounds(z, x, y);
        if (network == null || network.componentByVertex().length != graph.vertices.size())
            throw new IllegalArgumentException("Network components do not match the rendered graph");
        java.util.Objects.requireNonNull(profile, "profile");
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = RasterDrawing.graphics(image);
        RasterDrawing.View view = new RasterDrawing.View(bounds, SIZE, SIZE);
        try {
            Envelope query = new Envelope(bounds); query.expandBy(view.metresPerPixel * 7);
            List<Graph.Edge> edges = new ArrayList<>();
            for (Object item : edgeIndex.query(query)) {
                Graph.Edge edge = (Graph.Edge) item;
                if (graph.allowed(edge, profile, transit) && (edge.forward() || edge.backward())) edges.add(edge);
            }
            // Vehicle estimates stay beneath actual mapped paths. Stable order avoids tile-boundary artefacts.
            edges.sort(Comparator.comparingInt((Graph.Edge e) -> e.kind().equals("transit") ? 0 : e.kind().endsWith("_connection") ? 1 : 2)
                    .thenComparingInt(Graph.Edge::id));
            for (Graph.Edge edge : edges) drawEdge(g, edge, network, view, transit, z);
            List<Entrance> entrances = new ArrayList<>();
            for (Object item : entranceIndex.query(query)) entrances.add((Entrance) item);
            entrances.sort(Comparator.comparing(Entrance::id));
            double radius = z >= 17 ? 3.5 : z >= 15 ? 2.8 : z >= 12 ? 2.0 : 1.4;
            for (Entrance entrance : entrances) {
                RasterAnalysisEngine.Island island = island(network, entrance.vertex);
                Color color = island != null && island.hasPhysicalNetwork() ? componentColor(island.physicalLengthM()) : RED;
                double px = view.x(xs[entrance.vertex]), py = view.y(ys[entrance.vertex]);
                double r = island == null || !island.hasPhysicalNetwork() ? Math.max(2.1, radius) : radius;
                g.setColor(new Color(255, 255, 255, 220)); g.fill(new Ellipse2D.Double(px - r - .75, py - r - .75, 2 * r + 1.5, 2 * r + 1.5));
                g.setColor(alpha(color, 235)); g.fill(new Ellipse2D.Double(px - r, py - r, 2 * r, 2 * r));
            }
        } finally { g.dispose(); }
        return image;
    }

    private void drawEdge(Graphics2D g, Graph.Edge edge, RasterAnalysisEngine.Network network,
                          RasterDrawing.View view, boolean transit, int z) {
        int fromComponent = network.componentByVertex()[edge.from()], toComponent = network.componentByVertex()[edge.to()];
        RasterAnalysisEngine.Island from = network.islands().get(fromComponent), to = network.islands().get(toComponent);
        double ax = view.x(xs[edge.from()]), ay = view.y(ys[edge.from()]), bx = view.x(xs[edge.to()]), by = view.y(ys[edge.to()]);
        double lengthPixels = Math.hypot(bx - ax, by - ay);
        boolean vehicle = edge.kind().equals("transit");
        boolean connector = edge.kind().endsWith("_connection");
        if (vehicle) {
            // An onboard-only SCC cannot make a platform approach accessible by being drawn on the map.
            if (!transit || fromComponent != toComponent || from == null || !from.hasPhysicalNetwork() || from.entrances() < 1 || lengthPixels < .5) return;
            g.setColor(alpha(componentColor(from.physicalLengthM()), 165));
            g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{4, 4}, 0));
            g.draw(new Line2D.Double(ax, ay, bx, by));
            if (z >= 14 && lengthPixels > 22 && edge.forward() != edge.backward()) arrow(g, ax, ay, bx, by, edge.forward(), .62, 3);
            return;
        }
        float width = connector ? 1.1f : z >= 16 ? 2.5f : z >= 13 ? 2.0f : 1.4f;
        g.setStroke(connector ? new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{2, 2}, 0)
                : new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Color fromColor = from == null || !from.hasPhysicalNetwork() ? RED : componentColor(from.physicalLengthM());
        Color toColor = to == null || !to.hasPhysicalNetwork() ? RED : componentColor(to.physicalLengthM());
        if (lengthPixels < .1) {
            g.setColor(alpha(fromColor, connector ? 130 : 230));
            g.fill(new Ellipse2D.Double(ax - width / 2, ay - width / 2, width, width));
        } else if (fromComponent == toComponent && fromComponent >= 0) {
            g.setColor(alpha(fromColor, connector ? 170 : 235)); g.draw(new Line2D.Double(ax, ay, bx, by));
            if (!connector && z >= 15 && lengthPixels > 22 && edge.forward() != edge.backward()) arrow(g, ax, ay, bx, by, edge.forward(), .65, 3.5);
        } else {
            // Strongly disconnected endpoints stay visibly split; a one-way crossing never paints a shared island.
            if (!connector) g.setStroke(new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            double halfGap = Math.min(.22, Math.max(.06, 2.1 / lengthPixels));
            double before = .5 - halfGap, after = .5 + halfGap;
            g.setColor(alpha(fromColor, 235)); g.draw(new Line2D.Double(ax, ay, ax + (bx - ax) * before, ay + (by - ay) * before));
            g.setColor(alpha(toColor, 235)); g.draw(new Line2D.Double(ax + (bx - ax) * after, ay + (by - ay) * after, bx, by));
            if (z >= 13 && lengthPixels >= 9) {
                if (edge.forward()) { g.setColor(alpha(toColor, 245)); arrow(g, ax, ay, bx, by, true, .78, Math.min(3.5, lengthPixels / 7)); }
                if (edge.backward()) { g.setColor(alpha(fromColor, 245)); arrow(g, ax, ay, bx, by, false, .22, Math.min(3.5, lengthPixels / 7)); }
            }
        }
    }

    private static RasterAnalysisEngine.Island island(RasterAnalysisEngine.Network network, int vertex) {
        int id = network.componentByVertex()[vertex]; return id < 0 ? null : network.islands().get(id);
    }

    /**
     * Green=1, yellow=2, red>=3. Ratios below one remain green (possible with transit).
     * Red hatch marks a missing accessible route, separately from a finite ratio.
     * Gray bands account for undefined denominators/baselines; partial computations are gray cross-hatched.
     */
    public byte[] elbow(RasterAnalysisEngine.TileMetrics metrics, String layer) throws IOException {
        if (!Set.of("elbow_walk", "elbow_air").contains(layer)) throw new IllegalArgumentException("Unknown elbow layer");
        WebMercator.validateTile(metrics.z(), metrics.x(), metrics.y());
        int cellPixels = metrics.cellPixels();
        if (cellPixels < 1 || cellPixels > SIZE || SIZE % cellPixels != 0) throw new IllegalArgumentException("Cell pixels must divide 256");
        boolean walk = layer.equals("elbow_walk");
        boolean partial = incomplete(metrics.summary());
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = RasterDrawing.graphics(image);
        try {
            for (Map<String, Object> cell : metrics.cells()) {
                int column = (int) count(cell, "column", -1), row = (int) count(cell, "row", -1);
                if (column < 0 || row < 0 || column >= SIZE / cellPixels || row >= SIZE / cellPixels)
                    throw new IllegalArgumentException("Cell is outside the tile");
                Rectangle2D box = new Rectangle2D.Double(column * cellPixels, row * cellPixels, cellPixels, cellPixels);
                Counts counts = Counts.read(cell);
                if (partial || incomplete(cell) || !counts.consistent()) {
                    fill(g, box, UNKNOWN); hatch(g, box, new Color(90, 101, 106, 125), 9, true); continue;
                }
                if (counts.ordered == 0 || counts.entrances < 2 || "no_data".equals(cell.get("status"))) continue;
                long defined = walk ? count(cell, "disabilityToWalkPairs", counts.comparable)
                        : count(cell, "disabilityToAirPairs", Math.max(0, counts.accessible - counts.zeroAir));
                long gaps = walk ? counts.accessibilityGap : counts.ordered - counts.accessible;
                long undefined = counts.ordered - defined - gaps;
                Double mean = finite(cell.get(walk ? "meanDisabilityToWalk" : "meanDisabilityToAir"));
                if (defined < 0 || gaps < 0 || undefined < 0 || defined > (walk ? counts.comparable : counts.accessible)
                        || (defined > 0 && (mean == null || mean < 0))) {
                    fill(g, box, UNKNOWN); hatch(g, box, new Color(90, 101, 106, 125), 9, true); continue;
                }
                if (defined > 0) fill(g, box, alpha(ratioColor(mean), 145));
                else if (gaps > 0) fill(g, box, new Color(210, 78, 77, 85));
                else fill(g, box, UNKNOWN);
                if (gaps > 0) {
                    double fraction = gaps / (double) counts.ordered;
                    int gap = (int) Math.round(14 - 9 * fraction);
                    hatch(g, box, new Color(177, 30, 49, (int) Math.round(130 + 95 * fraction)), Math.max(5, gap), false);
                }
                if (undefined > 0 && (defined > 0 || gaps > 0)) {
                    double fraction = undefined / (double) counts.ordered;
                    double bandHeight = Math.max(3, Math.min(cellPixels, cellPixels * fraction));
                    Rectangle2D band = new Rectangle2D.Double(box.getX(), box.getMaxY() - bandHeight, box.getWidth(), bandHeight);
                    fill(g, band, new Color(127, 137, 141, 145));
                }
                g.setColor(new Color(255, 255, 255, 60)); g.setStroke(new BasicStroke(.65f)); g.draw(box);
            }
        } finally { g.dispose(); }
        return RasterDrawing.png(image);
    }

    private record Counts(long entrances, long ordered, long walking, long accessible, long comparable,
                          long accessibilityGap, long unreachableBoth, long accessibleOnly, long zeroAir) {
        static Counts read(Map<String, Object> cell) {
            return new Counts(count(cell, "entrances", -1), count(cell, "orderedPairs", -1), count(cell, "walkingReachablePairs", -1),
                    count(cell, "accessibleReachablePairs", -1), count(cell, "comparablePairs", -1),
                    count(cell, "accessibilityGapPairs", -1), count(cell, "unreachableBothPairs", -1),
                    count(cell, "accessibleOnlyPairs", -1), count(cell, "zeroAirPairs", -1));
        }
        boolean consistent() {
            if (entrances < 0 || ordered < 0 || walking < 0 || accessible < 0 || comparable < 0 || accessibilityGap < 0
                    || unreachableBoth < 0 || accessibleOnly < 0 || zeroAir < 0 || zeroAir > ordered) return false;
            if (entrances > 3_000_000_000L || entrances * (entrances - 1) != ordered) return false;
            return comparable + accessibilityGap == walking && comparable + accessibleOnly == accessible
                    && comparable + accessibilityGap + unreachableBoth + accessibleOnly == ordered;
        }
    }

    private static boolean incomplete(Map<String, Object> values) {
        if (Boolean.FALSE.equals(values.get("exact")) || Boolean.FALSE.equals(values.get("complete")) || Boolean.TRUE.equals(values.get("sampling"))) return true;
        String status = String.valueOf(values.getOrDefault("status", ""));
        return Set.of("partial", "sampled", "incomplete", "cancelled", "pending", "error").contains(status);
    }
    private static long count(Map<String, Object> values, String key, long fallback) {
        Object value = values.get(key);
        if (!(value instanceof Number number)) return fallback;
        double d = number.doubleValue(); long l = number.longValue();
        return !Double.isFinite(d) || d != l ? fallback : l;
    }
    private static Double finite(Object value) {
        return value instanceof Number number && Double.isFinite(number.doubleValue()) ? number.doubleValue() : null;
    }

    static Color componentColor(double lengthM) {
        if (!Double.isFinite(lengthM) || lengthM <= MIN_PHYSICAL_LENGTH_M) return RED;
        double t = Math.log(lengthM / MIN_PHYSICAL_LENGTH_M) / Math.log(MAX_PHYSICAL_LENGTH_M / MIN_PHYSICAL_LENGTH_M);
        return ramp(Math.max(0, Math.min(1, t)));
    }
    static Color ratioColor(double mean) { return ramp(1 - Math.max(0, Math.min(1, (mean - 1) / 2))); }
    private static Color ramp(double t) { return t <= .5 ? mix(RED, YELLOW, t * 2) : mix(YELLOW, GREEN, (t - .5) * 2); }
    private static Color mix(Color a, Color b, double t) {
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
    private static Color alpha(Color color, int alpha) { return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha); }
    private static void fill(Graphics2D g, Rectangle2D box, Color color) { g.setColor(color); g.fill(box); }
    private static void hatch(Graphics2D g, Rectangle2D box, Color color, int spacing, boolean cross) {
        Shape old = g.getClip(); g.clip(box); g.setColor(color); g.setStroke(new BasicStroke(1.2f));
        for (double i = -box.getHeight(); i <= box.getWidth(); i += spacing) {
            g.draw(new Line2D.Double(box.getX() + i, box.getMaxY(), box.getX() + i + box.getHeight(), box.getY()));
            if (cross) g.draw(new Line2D.Double(box.getX() + i, box.getY(), box.getX() + i + box.getHeight(), box.getMaxY()));
        }
        g.setClip(old);
    }
    private static void arrow(Graphics2D g, double ax, double ay, double bx, double by, boolean forward, double at, double size) {
        double length = Math.hypot(bx - ax, by - ay);
        if (length == 0) return;
        double dx = (bx - ax) / length * (forward ? 1 : -1), dy = (by - ay) / length * (forward ? 1 : -1);
        double x = ax + (bx - ax) * at, y = ay + (by - ay) * at;
        Path2D path = new Path2D.Double(); path.moveTo(x + dx * size, y + dy * size);
        path.lineTo(x - dx * size - dy * size * .8, y - dy * size + dx * size * .8);
        path.lineTo(x - dx * size + dy * size * .8, y - dy * size - dx * size * .8); path.closePath(); g.fill(path);
    }
}
