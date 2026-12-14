package org.yomgaq.analysis;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryCollection;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.yomgaq.geo.Geo;

/** Exact, reproducible report maps. Geometry comes only from report GeoJSON. */
public final class MapRenderer {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Locale RU = Locale.forLanguageTag("ru-RU");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", RU)
            .withZone(ZoneId.of("Europe/Moscow"));
    private static final int WIDTH = 2200, HEIGHT = 1700;
    private static final Rectangle2D.Double MAP = new Rectangle2D.Double(56, 205, 1400, 1288);
    private static final int SIDE_X = 1512, SIDE_W = 632;
    private static final Color INK = new Color(30, 48, 59), MUTED = new Color(87, 107, 116);
    private static final Color PAPER = new Color(250, 251, 250), PANEL = new Color(237, 242, 242);
    private static final Color NO_DATA = new Color(207, 213, 214);
    private static final Color CONFIRMED = new Color(0, 123, 111), UNKNOWN = new Color(202, 139, 15);
    private static final Color LIMITED = new Color(128, 88, 164), BLOCKED = new Color(180, 54, 74);
    private static final Color[] PAIR_COLORS = {
        new Color(235, 240, 246), new Color(204, 225, 234), new Color(157, 206, 215),
        new Color(101, 181, 186), new Color(40, 143, 153), new Color(0, 98, 115)
    };
    private static final Color[] DETOUR_COLORS = {
        new Color(103, 180, 167), new Color(179, 212, 171), new Color(236, 226, 170),
        new Color(236, 181, 117), new Color(218, 125, 89), new Color(175, 64, 70)
    };
    private static final String[] PAIR_LABELS = {"0–<1 %", "1–<5 %", "5–<15 %", "15–<35 %", "35–<65 %", "65–100 %"};
    private static final String[] DETOUR_LABELS = {"<1,25×", "1,25–<1,5×", "1,5–<2×", "2–<3×", "3–<5×", "5× и больше"};
    private static final List<String> INPUTS = List.of("summary.json", "city.geojson", "districts.geojson",
            "roads.geojson", "buildings.geojson", "network.geojson", "entrances.geojson", "detour-samples.json");

    private MapRenderer() {}

    /** Writes three PNG files, checking that the report did not change during rendering. */
    public static void render(Path reportDir) throws IOException {
        Map<String, String> before = inputState(reportDir);
        Context context = readContext(reportDir);
        Map<String, BufferedImage> images = new LinkedHashMap<>();
        images.put("overview-potential.png", renderDistricts(context, false));
        images.put("detours-potential.png", renderDistricts(context, true));
        images.put("central-network.png", renderCentral(context));
        if (!before.equals(inputState(reportDir))) {
            throw new IOException("Report changed during PNG rendering; retry after analysis completes: " + reportDir);
        }
        for (Map.Entry<String, BufferedImage> image : images.entrySet()) {
            Path destination = reportDir.resolve(image.getKey());
            Path temporary = Files.createTempFile(reportDir, image.getKey() + ".", ".part");
            try {
                if (!ImageIO.write(image.getValue(), "png", temporary.toFile())) throw new IOException("PNG writer unavailable");
                try {
                    Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
                image.getValue().flush();
            }
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Usage: MapRenderer <report-directory>");
        System.setProperty("java.awt.headless", "true");
        render(Path.of(args[0]));
        System.out.println("[yomgaq] Rendered overview-potential.png, detours-potential.png, central-network.png");
    }

    private record District(int number, String name, Geometry geometry, JsonNode properties, Detour detour) {}
    private record Detour(int sampled, int reachable, Double p90) {}
    private record Context(Path directory, JsonNode summary, Geometry city, List<District> districts,
                           Envelope center, String focus, Detour detours) {}
    private record RoadLabel(String text, Coordinate position, double length) {}
    private record Feature(Geometry geometry, JsonNode properties) {}
    private static final class LocalCounts {
        long buildings, edges, entrances, connected;
        final Map<String, Long> statuses = new LinkedHashMap<>();
    }

    private static Map<String, String> inputState(Path directory) throws IOException {
        Map<String, String> state = new LinkedHashMap<>();
        for (String name : INPUTS) {
            Path file = directory.resolve(name);
            state.put(name, Files.exists(file) ? Files.size(file) + ":" + Files.getLastModifiedTime(file) : "absent");
        }
        return state;
    }

    private static Context readContext(Path directory) throws IOException {
        JsonNode summary = JSON.readTree(directory.resolve("summary.json").toFile());
        List<Geometry> cities = new ArrayList<>();
        features(directory.resolve("city.geojson"), f -> {
            Geometry g = geometry(f.path("geometry"));
            if (g != null && !g.isEmpty()) cities.add(Geo.project(g));
        });
        if (cities.isEmpty()) throw new IOException("city.geojson contains no city geometry");
        Geometry city = Geo.GF.buildGeometry(cities);
        Map<String, List<Double>> ratios = new LinkedHashMap<>();
        Map<String, Integer> sampleCounts = new LinkedHashMap<>();
        Path sampleFile = directory.resolve("detour-samples.json");
        if (Files.exists(sampleFile)) {
            for (JsonNode row : JSON.readTree(sampleFile.toFile())) {
                String district = row.path("district").asText("");
                sampleCounts.merge(district, 1, Integer::sum);
                Double circuity = finite(row.get("potentialCircuity"));
                Double route = finite(row.get("potentialM")), air = finite(row.get("airM"));
                if (circuity == null && route != null && air != null && air > 0) circuity = route / air;
                if (circuity != null && circuity >= 0) ratios.computeIfAbsent(district, x -> new ArrayList<>()).add(circuity);
            }
        }
        List<District> districts = new ArrayList<>();
        features(directory.resolve("districts.geojson"), f -> {
            JsonNode p = f.path("properties");
            String name = p.path("name").asText("Без названия");
            Geometry g = geometry(f.path("geometry"));
            if (g != null && !g.isEmpty()) districts.add(new District(districts.size() + 1, name, Geo.project(g), p,
                    detour(p, ratios.getOrDefault(name, List.of()), sampleCounts.getOrDefault(name, 0))));
        });
        List<Double> allRatios = new ArrayList<>();
        ratios.values().forEach(allRatios::addAll);
        Detour allDetours = detour(summary.path("detours"), allRatios, sampleCounts.values().stream().mapToInt(x -> x).sum());

        // Select the displayed fragment by a street actually present in this report, without an invented landmark.
        double[] focus = {0, 0, 0};
        Path roads = directory.resolve("roads.geojson");
        if (Files.exists(roads)) features(roads, f -> {
            String name = f.path("properties").path("name").asText("").toLowerCase(RU).replace('ё', 'е');
            if (!name.contains("кремлевск") || !name.contains("улица")) return;
            Geometry g = geometry(f.path("geometry"));
            if (g == null || g.isEmpty()) return;
            Geometry projected = Geo.project(g);
            double weight = Math.max(1, projected.getLength());
            Coordinate c = projected.getCentroid().getCoordinate();
            focus[0] += c.x * weight; focus[1] += c.y * weight; focus[2] += weight;
        });
        Coordinate c = focus[2] > 0 ? new Coordinate(focus[0] / focus[2], focus[1] / focus[2])
                : largestPolygon(city).getInteriorPoint().getCoordinate();
        double centerWidth = 3200, centerHeight = centerWidth * MAP.height / MAP.width;
        Envelope center = new Envelope(c.x - centerWidth / 2, c.x + centerWidth / 2,
                c.y - centerHeight / 2, c.y + centerHeight / 2);
        return new Context(directory, summary, city, districts, center,
                focus[2] > 0 ? "Кремлёвская улица и окрестности" : "Центральный фрагмент границы OSM", allDetours);
    }

    private static Detour detour(JsonNode properties, List<Double> fallback, int sampleCount) {
        int reachable = properties.path("potentialReachablePairs").isNumber()
                ? properties.path("potentialReachablePairs").asInt() : fallback.size();
        int sampled = properties.path("sampledPairs").isNumber() ? properties.path("sampledPairs").asInt() : sampleCount;
        Double p90 = finite(properties.get("potentialCircuityP90"));
        if (p90 == null && !fallback.isEmpty()) p90 = quantile(fallback, .9);
        return new Detour(sampled, reachable, p90);
    }

    private static double quantile(List<Double> values, double q) {
        List<Double> sorted = new ArrayList<>(values);
        sorted.sort(Double::compare);
        double at = (sorted.size() - 1) * q;
        int i = (int) Math.floor(at);
        return sorted.get(i) + (sorted.get(Math.min(i + 1, sorted.size() - 1)) - sorted.get(i)) * (at - i);
    }

    private static BufferedImage renderDistricts(Context context, boolean detours) throws IOException {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        try {
            header(g, context, detours ? "Казань · насколько длиннее пешеходный путь" : "Казань · связность входов по районам",
                    detours ? "P90 отношения длины пути по сети к расстоянию по прямой · только достижимые пары"
                            : "Доля нанесённых пар входов, соединённых в обе стороны в потенциальном графе");
            View view = new View(context.city.getEnvelopeInternal(), MAP, 44);
            Shape cityShape = shape(context.city, view);
            g.setColor(PANEL); g.fill(MAP);
            Shape previousClip = g.getClip();
            g.clip(MAP); g.clip(cityShape);
            g.setColor(NO_DATA); g.fill(cityShape);
            for (District district : context.districts) {
                Color color = detours ? detourColor(district.detour) : pairColor(finite(district.properties.get("potentialPairConnectivity")));
                g.setColor(color); g.fill(shape(district.geometry, view));
            }
            Path roadFile = context.directory.resolve("roads.geojson");
            if (Files.exists(roadFile)) features(roadFile, f -> {
                String kind = f.path("properties").path("kind").asText("");
                if (!List.of("motorway", "trunk", "primary", "secondary", "tertiary").contains(kind)) return;
                Geometry road = geometry(f.path("geometry"));
                if (road == null) return;
                g.setColor(new Color(255, 255, 255, 116));
                g.setStroke(new BasicStroke(kind.equals("tertiary") ? .65f : 1.05f));
                g.draw(shape(Geo.project(road), view));
            });
            for (District district : context.districts) {
                g.setColor(new Color(44, 78, 89, 160)); g.setStroke(new BasicStroke(1.65f));
                g.draw(shape(district.geometry, view));
            }
            g.setClip(previousClip);
            g.setColor(new Color(50, 74, 84)); g.setStroke(new BasicStroke(2.0f)); g.draw(cityShape);
            for (District district : context.districts) {
                Coordinate p = largestPolygon(district.geometry).getInteriorPoint().getCoordinate();
                marker(g, Integer.toString(district.number), view.x(p.x), view.y(p.y));
            }
            Rectangle2D focus = view.rectangle(context.center);
            g.setColor(INK); g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{9, 6}, 0));
            g.draw(focus);
            label(g, "Фрагмент сети", focus.getMaxX() + 10, focus.getCenterY(), 20);
            mapFurniture(g, view);
            sidebarDistricts(g, context, detours);
            footer(g, context, detours
                    ? "Серый цвет: меньше 5 достижимых пар или нет оценки. P90 описывает диагностическую выборку, а не всё население района."
                    : "Цвет относится к известным входам OSM. Отсутствующие входы не становятся доступными автоматически; полнота картирования указана справа.");
        } finally { g.dispose(); }
        return image;
    }

    private static void sidebarDistricts(Graphics2D g, Context context, boolean detours) {
        JsonNode metrics = context.summary.path("metrics"), counts = context.summary.path("counts");
        int x = SIDE_X, y = 239;
        text(g, detours ? "Обходы в выборке города" : "Связность нанесённых входов", x, y, 25, true, INK);
        String value = detours ? (context.detours.reachable >= 5 ? displayRatio(context.detours.p90) : "нет оценки")
                : percent(finite(metrics.get("potentialPairConnectivity")));
        text(g, value, x, y + 75, 66, true, INK);
        if (detours) {
            text(g, number(context.detours.reachable) + " достижимых / " + number(context.detours.sampled) + " пар", x, y + 119, 23, false, MUTED);
            text(g, "P90 — 90-й процентиль отношения", x, y + 157, 21, false, MUTED);
            text(g, "длины пути к расстоянию по прямой.", x, y + 188, 21, false, MUTED);
        } else {
            text(g, number(counts.path("entrances").asLong()) + " входов · " + number(counts.path("buildings").asLong()) + " зданий", x, y + 119, 23, false, MUTED);
            text(g, "Зданий с нанесёнными входами: " + percent(finite(metrics.get("entranceMappingCoverage"))), x, y + 157, 22, false, MUTED);
            text(g, "Островов с входами: " + number(metrics.path("potentialEntranceComponents").asLong()), x, y + 188, 22, false, MUTED);
        }
        separator(g, y + 213);
        text(g, detours ? "Длина пути / прямая · P90" : "Доля пар входов со связью", x, y + 253, 24, true, INK);
        Color[] palette = detours ? DETOUR_COLORS : PAIR_COLORS;
        String[] labels = detours ? DETOUR_LABELS : PAIR_LABELS;
        int legendY = y + 288;
        for (int i = 0; i < palette.length; i++) {
            int column = i / 3, row = i % 3;
            int lx = x + column * 302, ly = legendY + row * 37;
            g.setColor(palette[i]); g.fillRoundRect(lx, ly - 19, 35, 24, 3, 3);
            text(g, labels[i], lx + 48, ly, 22, false, INK);
        }
        g.setColor(NO_DATA); g.fillRoundRect(x, legendY + 97, 35, 24, 3, 3);
        text(g, detours ? "мало пар / нет оценки" : "нет оценки", x + 48, legendY + 116, 21, false, MUTED);
        int listY = legendY + 172;
        text(g, "Районы", x, listY, 26, true, INK);
        for (District district : context.districts) {
            listY += 79;
            marker(g, Integer.toString(district.number), x + 17, listY - 12);
            String name = district.name.replace(" район", "");
            text(g, name, x + 47, listY - 16, 23, true, INK);
            String detail;
            if (detours) {
                String ratio = district.detour.reachable >= 5 ? displayRatio(district.detour.p90) : "нет оценки";
                detail = ratio + " · достижимы " + number(district.detour.reachable) + " / " + number(district.detour.sampled) + " пар";
            } else {
                detail = percent(finite(district.properties.get("potentialPairConnectivity"))) + " · "
                        + number(district.properties.path("potentialConnected").asLong()) + " / "
                        + number(district.properties.path("entrances").asLong()) + " входов у сети";
            }
            text(g, detail, x + 47, listY + 15, 21, false, MUTED);
        }
        int notesY = listY + 66;
        wrap(g, detours
                ? "Недостижимые пары не входят в P90. Доля достижимых указана отдельно. Пары и направления заданы алгоритмом выборки отчёта."
                : "«У сети» означает подключение к одному из её островов. Это не гарантирует маршрут к любому другому входу.",
                x, notesY, SIDE_W, 21, 31, MUTED);
    }

    private static BufferedImage renderCentral(Context context) throws IOException {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        try {
            header(g, context, "Центр Казани · пешеходная сеть и входы", context.focus + " · геометрия и статусы из рассчитанного отчёта");
            View view = new View(context.center, MAP, 0);
            Envelope geographic = Geo.unproject(Geo.GF.toGeometry(context.center)).getEnvelopeInternal();
            PreparedGeometry clip = PreparedGeometryFactory.prepare(Geo.GF.toGeometry(context.center));
            LocalCounts local = new LocalCounts();
            List<RoadLabel> labels = new ArrayList<>();
            g.setColor(PANEL); g.fill(MAP);
            Shape previousClip = g.getClip(); g.clip(MAP);
            g.setColor(new Color(248, 249, 246)); g.fill(shape(context.city, view));
            visibleFeatures(context.directory.resolve("buildings.geojson"), geographic, clip, f -> {
                Shape footprint = shape(f.geometry, view);
                g.setColor(new Color(217, 221, 217)); g.fill(footprint);
                g.setColor(new Color(190, 198, 194)); g.setStroke(new BasicStroke(.7f)); g.draw(footprint);
                local.buildings++;
            });
            visibleFeatures(context.directory.resolve("roads.geojson"), geographic, clip, f -> {
                String kind = f.properties.path("kind").asText("");
                float width = List.of("motorway", "trunk", "primary").contains(kind) ? 5.5f
                        : List.of("secondary", "tertiary").contains(kind) ? 4.2f : 2.6f;
                g.setColor(new Color(189, 201, 205)); g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape(f.geometry, view));
                String name = f.properties.path("name").asText("");
                if (!name.isBlank() && f.geometry.getLength() > 180) {
                    labels.add(new RoadLabel(name, f.geometry.getCentroid().getCoordinate(), f.geometry.getLength()));
                }
            });
            visibleFeatures(context.directory.resolve("network.geojson"), geographic, clip, f -> {
                String status = f.properties.path("status").asText("UNKNOWN");
                boolean inferred = false;
                for (JsonNode reason : f.properties.path("reasons")) {
                    if (reason.asText().equals("INFERRED_CONNECTION_REQUIRES_SURVEY")) inferred = true;
                }
                float width = status.equals("CONFIRMED") ? 4.0f : 2.6f;
                g.setColor(statusColor(status));
                g.setStroke(inferred ? new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{3, 3}, 0)
                        : new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (f.geometry instanceof Point point) {
                    Coordinate p = point.getCoordinate();
                    diamond(g, view.x(p.x), view.y(p.y), 5);
                } else g.draw(shape(f.geometry, view));
                local.edges++;
            });
            roadLabels(g, labels, view);
            visibleFeatures(context.directory.resolve("entrances.geojson"), geographic, clip, f -> {
                Coordinate p = f.geometry.getCoordinate();
                double x = view.x(p.x), y = view.y(p.y);
                String status = f.properties.path("status").asText("UNKNOWN");
                boolean connected = f.properties.path("connectedPotential").asBoolean(false);
                g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
                g.setColor(statusColor(status)); g.fill(new Ellipse2D.Double(x - 4.5, y - 4.5, 9, 9));
                if (!connected) {
                    g.setColor(INK); g.setStroke(new BasicStroke(1.4f));
                    g.draw(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
                }
                local.entrances++; if (connected) local.connected++;
                local.statuses.merge(status, 1L, Long::sum);
            });
            g.setClip(previousClip);
            mapFurniture(g, view);
            sidebarCentral(g, context, local);
            footer(g, context, "Линии показывают граф, точки — нанесённые входы. Статус следует из тегов OSM; работоспособность лифтов и проходов требует проверки на месте.");
        } finally { g.dispose(); }
        return image;
    }

    private static void sidebarCentral(Graphics2D g, Context context, LocalCounts local) {
        int x = SIDE_X, y = 242;
        text(g, "В показанном фрагменте", x, y, 26, true, INK);
        text(g, number(local.entrances), x, y + 78, 66, true, INK);
        text(g, "нанесённых входов", x, y + 116, 24, false, MUTED);
        text(g, number(local.connected) + " подключены к потенциальной сети", x, y + 160, 22, false, MUTED);
        text(g, number(local.buildings) + " зданий · " + number(local.edges) + " рёбер графа", x, y + 197, 22, false, MUTED);
        separator(g, y + 226);
        text(g, "Статусы линий и входов", x, y + 269, 26, true, INK);
        String[] statuses = {"CONFIRMED", "UNKNOWN", "LIMITED", "BLOCKED"};
        String[] names = {"Подтверждено тегами OSM", "Недостаточно сведений", "Нужна помощь / ограничения", "Известное препятствие"};
        int line = y + 316;
        for (int i = 0; i < statuses.length; i++) {
            g.setColor(statusColor(statuses[i])); g.setStroke(new BasicStroke(4));
            g.draw(new Line2D.Double(x, line - 7, x + 40, line - 7));
            g.fill(new Ellipse2D.Double(x + 14, line - 13, 12, 12));
            text(g, names[i], x + 57, line, 22, false, INK);
            text(g, number(local.statuses.getOrDefault(statuses[i], 0L)) + " входов во фрагменте", x + 57, line + 32, 20, false, MUTED);
            line += 82;
        }
        separator(g, line - 12);
        g.setColor(INK); g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[]{7, 5}, 0));
        g.draw(new Line2D.Double(x, line + 26, x + 40, line + 26));
        wrap(g, "Пунктир — предполагаемое подключение; нужен осмотр.", x + 57, line + 32, SIDE_W - 57, 21, 30, MUTED);
        g.setStroke(new BasicStroke(1.7f)); g.setColor(INK); g.draw(new Ellipse2D.Double(x + 11, line + 104, 18, 18));
        wrap(g, "Тёмное кольцо — вход не подключён даже в потенциальном сценарии.", x + 57, line + 121, SIDE_W - 57, 21, 30, MUTED);
        int notesY = line + 230;
        text(g, "Как читать карту", x, notesY, 26, true, INK);
        notesY = wrap(g, "Потенциальный сценарий допускает участки с неизвестными свойствами. Известные препятствия и ограниченные участки в него не включены.",
                x, notesY + 44, SIDE_W, 22, 33, MUTED);
        wrap(g, "Видимая близость линий не означает соединение: важны общие узлы, уровни и правила прохода.", x, notesY + 21, SIDE_W, 22, 33, MUTED);
        text(g, "Серые фигуры — здания; светлые линии — дороги.", x, 1428, 21, false, MUTED);
        text(g, "Размер окна: " + decimal(context.center.getWidth() / 1000, 1) + " × "
                + decimal(context.center.getHeight() / 1000, 1) + " км", x, 1476, 21, false, MUTED);
    }

    private static void roadLabels(Graphics2D g, List<RoadLabel> labels, View view) {
        labels.sort(Comparator.comparingDouble(RoadLabel::length).reversed());
        List<Rectangle2D> used = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (RoadLabel road : labels) {
            if (names.contains(road.text)) continue;
            double x = view.x(road.position.x), y = view.y(road.position.y);
            g.setFont(font(18, false));
            double width = g.getFontMetrics().stringWidth(road.text);
            Rectangle2D box = new Rectangle2D.Double(x - width / 2 - 10, y - 22, width + 20, 33);
            if (!MAP.contains(box) || used.stream().anyMatch(r -> r.intersects(box))) continue;
            label(g, road.text, x - width / 2, y, 18);
            used.add(new Rectangle2D.Double(box.getX() - 65, box.getY() - 60, box.getWidth() + 130, box.getHeight() + 120));
            names.add(road.text);
            if (names.size() >= 9) break;
        }
    }

    private static BufferedImage canvas() {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics(); g.setColor(PAPER); g.fillRect(0, 0, WIDTH, HEIGHT); g.dispose();
        return image;
    }

    private static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    private static void header(Graphics2D g, Context context, String title, String subtitle) {
        text(g, title, 56, 73, 49, true, INK);
        g.setColor(new Color(250, 236, 200)); g.fillRoundRect(56, 95, 2088, 52, 10, 10);
        text(g, "Сценарий с неизвестными участками — требуется проверка", 75, 131, 28, true, new Color(113, 78, 17));
        text(g, subtitle, 56, 180, 23, false, MUTED);
    }

    private static void footer(Graphics2D g, Context context, String note) {
        g.setColor(new Color(213, 222, 222)); g.setStroke(new BasicStroke(1)); g.drawLine(56, 1531, 2144, 1531);
        wrap(g, note, 56, 1570, 2088, 22, 30, INK);
        text(g, "© OpenStreetMap contributors · ODbL 1.0 · openstreetmap.org/copyright", 56, 1623, 22, false, MUTED);
        String sourceDate = time(context.summary.path("snapshot").asText(""));
        String reportDate = time(context.summary.path("generatedAt").asText(""));
        text(g, "Снимок OSM: " + sourceDate + " МСК · Отчёт: " + reportDate + " МСК", 56, 1663, 21, false, MUTED);
        String relation = context.summary.path("boundaryRelation").asText("—");
        rightText(g, "Граница OSM / " + relation + " · UTM 39N, EPSG:32639 · yomgaq", 2144, 1663, 20, MUTED);
    }

    private static void mapFurniture(Graphics2D g, View view) {
        g.setColor(new Color(186, 199, 203)); g.setStroke(new BasicStroke(1)); g.draw(MAP);
        double targetM = 230 / view.scale;
        double barM = 1;
        for (double candidate : new double[]{10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000}) {
            if (candidate <= targetM) barM = candidate;
        }
        double x = MAP.x + 30, y = MAP.getMaxY() - 36, length = barM * view.scale;
        g.setColor(new Color(255, 255, 255, 231)); g.fillRoundRect((int) x - 15, (int) y - 47, (int) length + 32, 65, 8, 8);
        g.setColor(INK); g.setStroke(new BasicStroke(3));
        g.draw(new Line2D.Double(x, y, x + length, y));
        g.draw(new Line2D.Double(x, y - 8, x, y + 8));
        g.draw(new Line2D.Double(x + length, y - 8, x + length, y + 8));
        text(g, barM >= 1000 ? decimal(barM / 1000, 0) + " км" : decimal(barM, 0) + " м", x, y - 19, 21, true, INK);
        double nx = MAP.getMaxX() - 53, ny = MAP.y + 81;
        Coordinate center = view.envelope.centre();
        Coordinate ll = Geo.lonLat(center.x, center.y), north = Geo.xy(ll.x, ll.y + .001);
        double dx = north.x - center.x, dy = -(north.y - center.y), lengthN = Math.hypot(dx, dy);
        dx /= lengthN; dy /= lengthN;
        g.setColor(new Color(255, 255, 255, 224)); g.fillRoundRect((int) nx - 27, (int) ny - 63, 57, 104, 12, 12);
        g.setColor(INK); g.setStroke(new BasicStroke(3));
        g.draw(new Line2D.Double(nx - dx * 22, ny - dy * 22, nx + dx * 24, ny + dy * 24));
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(nx + dx * 31, ny + dy * 31);
        arrow.lineTo(nx + dx * 12 - dy * 9, ny + dy * 12 + dx * 9);
        arrow.lineTo(nx + dx * 12 + dy * 9, ny + dy * 12 - dx * 9); arrow.closePath(); g.fill(arrow);
        text(g, "С", nx - 9, ny - 41, 21, true, INK);
    }

    private static void marker(Graphics2D g, String number, double x, double y) {
        g.setColor(new Color(255, 255, 255, 244)); g.fill(new Ellipse2D.Double(x - 17, y - 17, 34, 34));
        g.setColor(new Color(45, 74, 86)); g.setStroke(new BasicStroke(1.3f)); g.draw(new Ellipse2D.Double(x - 17, y - 17, 34, 34));
        g.setFont(font(21, true)); FontMetrics m = g.getFontMetrics();
        g.drawString(number, (float) (x - m.stringWidth(number) / 2.0), (float) (y + 7));
    }

    private static void diamond(Graphics2D g, double x, double y, double radius) {
        Path2D p = new Path2D.Double(); p.moveTo(x, y - radius); p.lineTo(x + radius, y);
        p.lineTo(x, y + radius); p.lineTo(x - radius, y); p.closePath(); g.fill(p);
    }

    private static void separator(Graphics2D g, int y) {
        g.setColor(new Color(213, 222, 222)); g.setStroke(new BasicStroke(1)); g.drawLine(SIDE_X, y, SIDE_X + SIDE_W, y);
    }

    private static void text(Graphics2D g, String text, double x, double y, int size, boolean bold, Color color) {
        g.setFont(font(size, bold)); g.setColor(color); g.drawString(text, (float) x, (float) y);
    }

    private static void rightText(Graphics2D g, String text, int right, int y, int size, Color color) {
        g.setFont(font(size, false)); text(g, text, right - g.getFontMetrics().stringWidth(text), y, size, false, color);
    }

    private static int wrap(Graphics2D g, String message, int x, int y, int width, int size, int lineHeight, Color color) {
        g.setFont(font(size, false)); FontMetrics metrics = g.getFontMetrics(); StringBuilder line = new StringBuilder();
        for (String word : message.split("\\s+")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (metrics.stringWidth(next) > width && !line.isEmpty()) {
                text(g, line.toString(), x, y, size, false, color); y += lineHeight; line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' '); line.append(word);
        }
        if (!line.isEmpty()) { text(g, line.toString(), x, y, size, false, color); y += lineHeight; }
        return y;
    }

    private static void label(Graphics2D g, String message, double x, double y, int size) {
        g.setFont(font(size, false));
        g.setColor(new Color(255, 255, 255, 238));
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) {
            g.drawString(message, (float) x + dx, (float) y + dy);
        }
        g.setColor(INK); g.drawString(message, (float) x, (float) y);
    }

    private static Font font(int size, boolean bold) { return new Font("DejaVu Sans", bold ? Font.BOLD : Font.PLAIN, size); }
    private static String number(long number) { return String.format(RU, "%,d", number); }
    private static String decimal(double value, int digits) { return String.format(RU, "%." + digits + "f", value); }
    private static String percent(Double value) { return value == null ? "нет оценки" : decimal(value * 100, 1) + " %"; }
    private static String displayRatio(Double value) { return value == null ? "нет оценки" : decimal(value, 2) + "×"; }
    private static Double finite(JsonNode n) { return n != null && n.isNumber() && Double.isFinite(n.asDouble()) ? n.asDouble() : null; }
    private static String time(String value) {
        try { return TIME.format(Instant.parse(value)); } catch (RuntimeException ex) { return value.isBlank() ? "не указан" : value; }
    }
    private static Color statusColor(String status) {
        return switch (status) { case "CONFIRMED" -> CONFIRMED; case "LIMITED" -> LIMITED; case "BLOCKED" -> BLOCKED; default -> UNKNOWN; };
    }
    private static Color pairColor(Double value) {
        if (value == null || value < 0 || value > 1) return NO_DATA;
        double[] bounds = {.01, .05, .15, .35, .65};
        for (int i = 0; i < bounds.length; i++) if (value < bounds[i]) return PAIR_COLORS[i];
        return PAIR_COLORS[5];
    }
    private static Color detourColor(Detour value) {
        if (value.reachable < 5 || value.p90 == null || value.p90 < 0) return NO_DATA;
        double[] bounds = {1.25, 1.5, 2, 3, 5};
        for (int i = 0; i < bounds.length; i++) if (value.p90 < bounds[i]) return DETOUR_COLORS[i];
        return DETOUR_COLORS[5];
    }

    private static final class View {
        final Envelope envelope;
        final double scale, offsetX, offsetY;
        View(Envelope envelope, Rectangle2D box, double padding) {
            this.envelope = new Envelope(envelope);
            scale = Math.min((box.getWidth() - 2 * padding) / envelope.getWidth(), (box.getHeight() - 2 * padding) / envelope.getHeight());
            offsetX = box.getCenterX() - envelope.centre().x * scale;
            offsetY = box.getCenterY() + envelope.centre().y * scale;
        }
        double x(double value) { return offsetX + value * scale; }
        double y(double value) { return offsetY - value * scale; }
        Rectangle2D rectangle(Envelope e) { return new Rectangle2D.Double(x(e.getMinX()), y(e.getMaxY()), e.getWidth() * scale, e.getHeight() * scale); }
    }

    private static Shape shape(Geometry geometry, View view) {
        Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        append(path, geometry, view);
        return path;
    }
    private static void append(Path2D path, Geometry g, View view) {
        if (g == null || g.isEmpty()) return;
        if (g instanceof Polygon p) {
            appendLine(path, p.getExteriorRing(), view, true);
            for (int i = 0; i < p.getNumInteriorRing(); i++) appendLine(path, p.getInteriorRingN(i), view, true);
        } else if (g instanceof LineString line) appendLine(path, line, view, false);
        else if (g instanceof Point point) {
            Coordinate p = point.getCoordinate(); path.moveTo(view.x(p.x), view.y(p.y)); path.lineTo(view.x(p.x), view.y(p.y));
        } else for (int i = 0; i < g.getNumGeometries(); i++) append(path, g.getGeometryN(i), view);
    }
    private static void appendLine(Path2D path, LineString line, View view, boolean close) {
        for (int i = 0; i < line.getNumPoints(); i++) {
            Coordinate p = line.getCoordinateN(i);
            if (i == 0) path.moveTo(view.x(p.x), view.y(p.y)); else path.lineTo(view.x(p.x), view.y(p.y));
        }
        if (close) path.closePath();
    }
    private static Geometry largestPolygon(Geometry g) {
        Geometry best = g;
        if (g instanceof GeometryCollection) {
            double area = -1;
            for (int i = 0; i < g.getNumGeometries(); i++) {
                Geometry part = largestPolygon(g.getGeometryN(i));
                if (part.getArea() > area) { best = part; area = part.getArea(); }
            }
        }
        return best;
    }

    @FunctionalInterface private interface FeatureConsumer { void accept(JsonNode feature) throws IOException; }
    @FunctionalInterface private interface GeometryConsumer { void accept(Feature feature) throws IOException; }

    /** Streams feature trees individually; buildings and graph features are never accumulated. */
    private static void features(Path file, FeatureConsumer consumer) throws IOException {
        try (JsonParser parser = JSON.getFactory().createParser(file.toFile())) {
            if (parser.nextToken() != JsonToken.START_OBJECT) throw new IOException("Expected GeoJSON FeatureCollection: " + file);
            boolean found = false;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                if (parser.currentToken() == null) throw new IOException("Truncated GeoJSON: " + file);
                String key = parser.currentName(); parser.nextToken();
                if (Objects.equals(key, "features") && parser.currentToken() == JsonToken.START_ARRAY) {
                    found = true;
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        if (parser.currentToken() == null) throw new IOException("Truncated features: " + file);
                        consumer.accept(JSON.readTree(parser));
                    }
                } else parser.skipChildren();
            }
            if (!found) throw new IOException("Missing features array: " + file);
        }
    }

    private static void visibleFeatures(Path file, Envelope geographic, PreparedGeometry clip, GeometryConsumer consumer) throws IOException {
        if (!Files.exists(file)) return;
        features(file, f -> {
            JsonNode node = f.path("geometry");
            Envelope e = new Envelope(); envelope(node, e);
            if (e.isNull() || !geographic.intersects(e)) return;
            Geometry geometry = geometry(node);
            if (geometry == null || geometry.isEmpty()) return;
            geometry = Geo.project(geometry);
            if (clip.intersects(geometry)) consumer.accept(new Feature(geometry, f.path("properties")));
        });
    }

    private static void envelope(JsonNode g, Envelope result) {
        if (g.path("type").asText("").equals("GeometryCollection")) {
            for (JsonNode child : g.path("geometries")) envelope(child, result);
        } else coordinateEnvelope(g.path("coordinates"), result);
    }
    private static void coordinateEnvelope(JsonNode n, Envelope result) {
        if (!n.isArray() || n.isEmpty()) return;
        if (n.size() >= 2 && n.get(0).isNumber() && n.get(1).isNumber()) result.expandToInclude(n.get(0).asDouble(), n.get(1).asDouble());
        else for (JsonNode child : n) coordinateEnvelope(child, result);
    }

    private static Geometry geometry(JsonNode g) throws IOException {
        if (g == null || g.isMissingNode() || g.isNull()) return null;
        JsonNode c = g.path("coordinates");
        try {
            return switch (g.path("type").asText()) {
                case "Point" -> c.isEmpty() ? Geo.GF.createPoint() : Geo.GF.createPoint(coordinate(c));
                case "MultiPoint" -> Geo.GF.createMultiPointFromCoords(coordinates(c));
                case "LineString" -> Geo.GF.createLineString(coordinates(c));
                case "MultiLineString" -> {
                    LineString[] lines = new LineString[c.size()];
                    for (int i = 0; i < lines.length; i++) lines[i] = Geo.GF.createLineString(coordinates(c.get(i)));
                    yield Geo.GF.createMultiLineString(lines);
                }
                case "Polygon" -> polygon(c);
                case "MultiPolygon" -> {
                    Polygon[] polygons = new Polygon[c.size()];
                    for (int i = 0; i < polygons.length; i++) polygons[i] = polygon(c.get(i));
                    yield Geo.GF.createMultiPolygon(polygons);
                }
                case "GeometryCollection" -> {
                    List<Geometry> parts = new ArrayList<>();
                    for (JsonNode child : g.path("geometries")) { Geometry part = geometry(child); if (part != null) parts.add(part); }
                    yield Geo.GF.createGeometryCollection(parts.toArray(Geometry[]::new));
                }
                default -> throw new IOException("Unsupported GeoJSON geometry: " + g.path("type").asText());
            };
        } catch (IllegalArgumentException ex) { throw new IOException("Invalid report GeoJSON geometry", ex); }
    }
    private static Polygon polygon(JsonNode rings) {
        if (rings.isEmpty()) return Geo.GF.createPolygon();
        LinearRing shell = Geo.GF.createLinearRing(coordinates(rings.get(0)));
        LinearRing[] holes = new LinearRing[rings.size() - 1];
        for (int i = 0; i < holes.length; i++) holes[i] = Geo.GF.createLinearRing(coordinates(rings.get(i + 1)));
        return Geo.GF.createPolygon(shell, holes);
    }
    private static Coordinate coordinate(JsonNode c) {
        if (!c.isArray() || c.size() < 2 || !c.get(0).isNumber() || !c.get(1).isNumber()) throw new IllegalArgumentException("Invalid coordinate");
        double x = c.get(0).asDouble(), y = c.get(1).asDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Non-finite coordinate");
        return new Coordinate(x, y);
    }
    private static Coordinate[] coordinates(JsonNode array) {
        Coordinate[] coordinates = new Coordinate[array.size()];
        for (int i = 0; i < coordinates.length; i++) coordinates[i] = coordinate(array.get(i));
        return coordinates;
    }
}
