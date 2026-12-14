package org.yomgaq.gis;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.operation.overlayng.OverlayNG;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;
import org.yomgaq.geo.Boundary;
import org.yomgaq.geo.Geo;
import org.yomgaq.osm.OsmData;

/** Source OSM context, independent of pedestrian routing permissions and graph filtering. */
public final class ContextExporter {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> TAGS = List.of("name", "name:ru", "name:tt", "name:tt-Cyrl", "addr:housenumber", "ref", "highway", "railway", "waterway", "water",
            "landuse", "natural", "earth_bank", "access", "foot", "area", "layer", "bridge", "tunnel");
    private static final List<String> LINE_KINDS = List.of("highway", "railway", "waterway");
    private static final Set<String> WATER_LANDUSE = Set.of("reservoir", "basin");
    private static final Set<String> WATER_NATURAL = Set.of("water", "bay", "strait");
    private static final Set<String> WATER_WATERWAY = Set.of("riverbank", "dock");
    // Linear relief features are not malformed polygons merely because their ways are open.
    // https://wiki.openstreetmap.org/wiki/Tag:natural%3Dearth_bank
    // https://wiki.openstreetmap.org/wiki/Tag:natural%3Dgully
    // https://wiki.openstreetmap.org/wiki/Tag:natural%3Dvalley
    private static final Set<String> LINEAR_NATURAL = Set.of("cliff", "coastline", "tree_row", "ridge", "arete", "earth_bank", "gully", "valley");

    private ContextExporter() {}

    /** Writes WGS84 GeoJSON; metadata declares any skipped incomplete or invalid source geometry. */
    public static void write(OsmData data, Boundary city, Path reportDir) throws IOException {
        Files.createDirectories(reportDir);
        Path destination = reportDir.resolve("osm-context.geojson");
        Path temporary = Files.createTempFile(reportDir, "osm-context.", ".part");
        Path metadataDestination = reportDir.resolve("context-metadata.json");
        Path metadataTemporary = Files.createTempFile(reportDir, "context-metadata.", ".part");
        Map<String, Object> metadata = new LinkedHashMap<>();
        PreparedGeometry prepared = PreparedGeometryFactory.prepare(city.geometry());
        Envelope cityEnvelope = city.envelope();
        Stats stats = new Stats();
        LongOpenHashSet representedAreaWays = new LongOpenHashSet();
        try {
            try (JsonGenerator json = JSON.getFactory().createGenerator(new BufferedOutputStream(Files.newOutputStream(temporary), 262144))) {
                json.setCodec(JSON);
                json.writeStartObject();
                json.writeStringField("type", "FeatureCollection");
                json.writeObjectField("bbox", List.of(cityEnvelope.getMinX(), cityEnvelope.getMinY(), cityEnvelope.getMaxX(), cityEnvelope.getMaxY()));
                json.writeArrayFieldStart("features");
                long[] relationIds = data.relations.keySet().toLongArray();
                Arrays.sort(relationIds);
                for (long relationId : relationIds) {
                    OsmData.Relation relation = data.relations.get(relationId);
                    String kind = areaKind(relation.tags());
                    if (kind == null || !Set.of("multipolygon", "boundary").contains(relation.tags().getOrDefault("type", ""))) continue;
                    stats.candidateRelations++;
                    Geometry polygon;
                    try { polygon = Boundary.relationGeometry(data, relationId); }
                    catch (IllegalArgumentException ex) { stats.failure("relation", relationId, "incomplete_or_invalid_polygon", ex.getMessage()); continue; }
                    // Suppress members of a valid source MP even when the city lies entirely in a hole.
                    // Otherwise an independently tagged inner/outer ring could refill that excluded area.
                    collectAreaWays(data, relation, representedAreaWays, new LongOpenHashSet());
                    Geometry clipped;
                    try { clipped = clip(polygon, city, prepared, cityEnvelope); }
                    catch (RuntimeException ex) { stats.failure("relation", relationId, "clipping_failed", ex.getMessage()); continue; }
                    if (clipped == null || clipped.isEmpty() || clipped.getDimension() < 2) { stats.outsideRelations++; continue; }
                    feature(json, "relation", relationId, kind, relation.tags(), clipped);
                    stats.exportedRelations++; stats.feature(kind);
                }
                long[] wayIds = data.ways.keySet().toLongArray();
                Arrays.sort(wayIds);
                for (long wayId : wayIds) {
                    OsmData.Way way = data.ways.get(wayId);
                    Map<String, String> tags = way.tags();
                    List<String> lineKinds = new ArrayList<>(4);
                    for (String kind : LINE_KINDS) if (present(tags, kind)) lineKinds.add(kind);
                    if (linearNatural(tags)) lineKinds.add("natural");
                    String areaKind = areaKind(tags);
                    boolean suppressed = areaKind != null && representedAreaWays.contains(wayId);
                    if (suppressed) stats.suppressedMemberAreas++;
                    if (lineKinds.isEmpty() && (areaKind == null || suppressed)) continue;
                    stats.candidateWays++;
                    Coordinate[] coordinates;
                    try { coordinates = Boundary.coordinates(data, way); }
                    catch (IllegalArgumentException ex) { stats.failure("way", wayId, "missing_nodes", ex.getMessage()); continue; }
                    if (coordinates.length < 2) { stats.failure("way", wayId, "degenerate_geometry", "Fewer than two distinct coordinates"); continue; }
                    boolean written = false;
                    if (!lineKinds.isEmpty()) {
                        try {
                            Geometry clipped = clip(Boundary.WGS84.createLineString(coordinates), city, prepared, cityEnvelope);
                            if (clipped != null && !clipped.isEmpty()) for (String kind : lineKinds) {
                                feature(json, "way", wayId, kind, tags, clipped); stats.feature(kind); written = true;
                            }
                        } catch (RuntimeException ex) { stats.failure("way", wayId, "line_clipping_failed", ex.getMessage()); }
                    }
                    if (areaKind != null && !suppressed) {
                        // An open area way is never silently closed into an invented polygon.
                        if (coordinates.length < 4 || !coordinates[0].equals2D(coordinates[coordinates.length - 1])) {
                            stats.failure("way", wayId, "open_area_way", "Area geometry is not a closed ring");
                        } else {
                            try {
                                Geometry polygon = Boundary.WGS84.createPolygon(coordinates);
                                if (!polygon.isValid()) throw new IllegalArgumentException("Invalid polygon ring");
                                Geometry clipped = clip(polygon, city, prepared, cityEnvelope);
                                if (clipped != null && !clipped.isEmpty() && clipped.getDimension() == 2) {
                                    feature(json, "way", wayId, areaKind, tags, clipped); stats.feature(areaKind); written = true;
                                }
                            } catch (RuntimeException ex) { stats.failure("way", wayId, "invalid_or_unclippable_area", ex.getMessage()); }
                        }
                    }
                    if (written) stats.exportedWays++; else stats.unwrittenWays++;
                }
                json.writeEndArray();
                metadata.put("source", "OpenStreetMap");
                metadata.put("attribution", "© OpenStreetMap contributors");
                metadata.put("license", "ODbL-1.0");
                metadata.put("copyrightUrl", "https://www.openstreetmap.org/copyright");
                metadata.put("snapshot", data.metadata.getOrDefault("osmTimestamp", "unknown"));
                metadata.put("generatedAt", Instant.now().toString());
                metadata.put("boundaryRelation", city.relationId());
                metadata.put("boundaryName", city.name());
                metadata.put("contextGeometryComplete", stats.failures.isEmpty());
                metadata.put("warnings", stats.failures.isEmpty() ? List.of() : List.of("OSM_CONTEXT_INCOMPLETE_GEOMETRY"));
                metadata.put("selection", "Original highway, railway and waterway ways regardless of access; linear natural features, closed water, landuse and natural areas and complete area relations. Buildings are supplied separately. Geometry is clipped to the city boundary.");
                metadata.put("counts", stats.counts());
                metadata.put("skippedGeometryByReason", stats.failures);
                metadata.put("skippedGeometryExamples", stats.examples);
                json.writeObjectField("metadata", metadata);
                json.writeEndObject();
            }
            JSON.writerWithDefaultPrettyPrinter().writeValue(metadataTemporary.toFile(), metadata);
            try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING); }
            try { Files.move(metadataTemporary, metadataDestination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(metadataTemporary, metadataDestination, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); Files.deleteIfExists(metadataTemporary); }
    }

    private static Geometry clip(Geometry geometry, Boundary city, PreparedGeometry prepared, Envelope cityEnvelope) {
        if (!cityEnvelope.intersects(geometry.getEnvelopeInternal()) || !prepared.intersects(geometry)) return null;
        if (prepared.covers(geometry)) return geometry;
        return OverlayNGRobust.overlay(geometry, city.geometry(), OverlayNG.INTERSECTION);
    }

    private static boolean present(Map<String, String> tags, String key) {
        String value = tags.get(key);
        return value != null && !value.isBlank();
    }

    private static String areaKind(Map<String, String> tags) {
        if ("no".equals(tags.get("area")) || (present(tags, "building") && !"no".equals(tags.get("building")))
                || (present(tags, "building:part") && !"no".equals(tags.get("building:part")))) return null;
        if ((present(tags, "water") && !"no".equals(tags.get("water")))
                || WATER_NATURAL.contains(tags.getOrDefault("natural", ""))
                || WATER_LANDUSE.contains(tags.getOrDefault("landuse", ""))
                || WATER_WATERWAY.contains(tags.getOrDefault("waterway", ""))) return "water";
        if (present(tags, "landuse") && !"no".equals(tags.get("landuse"))) return "landuse";
        if (present(tags, "natural") && !"no".equals(tags.get("natural"))
                && !linearNatural(tags)) return "natural";
        return null;
    }

    private static boolean linearNatural(Map<String, String> tags) {
        return LINEAR_NATURAL.contains(tags.getOrDefault("natural", "")) && !"yes".equals(tags.get("area"))
                && !Set.of("multipolygon", "boundary").contains(tags.getOrDefault("type", ""));
    }

    private static String subtype(String kind, Map<String, String> tags) {
        if (tags.containsKey(kind)) return tags.get(kind);
        for (String key : List.of("water", "natural", "landuse", "waterway")) if (present(tags, key)) return tags.get(key);
        return kind;
    }

    private static void feature(JsonGenerator json, String osmType, long id, String kind, Map<String, String> tags, Geometry geometry) throws IOException {
        json.writeStartObject();
        json.writeStringField("type", "Feature");
        json.writeStringField("id", osmType + ":" + id + ":" + kind);
        json.writeObjectField("geometry", Geo.json(geometry));
        json.writeObjectFieldStart("properties");
        json.writeStringField("id", osmType + ":" + id);
        json.writeStringField("osmType", osmType);
        json.writeNumberField("osmId", id);
        json.writeStringField("kind", kind);
        json.writeStringField("subtype", subtype(kind, tags));
        for (String tag : TAGS) if (present(tags, tag)) json.writeStringField(tag, tags.get(tag));
        json.writeEndObject();
        json.writeEndObject();
    }

    private static void collectAreaWays(OsmData data, OsmData.Relation relation, LongOpenHashSet result, LongOpenHashSet visited) {
        if (!visited.add(relation.id())) return;
        for (OsmData.Member member : relation.members()) {
            if (!member.role().isEmpty() && !member.role().equals("outer") && !member.role().equals("inner")) continue;
            if (member.type().equals("way")) result.add(member.ref());
            else if (member.type().equals("relation")) {
                OsmData.Relation nested = data.relations.get(member.ref());
                if (nested != null) collectAreaWays(data, nested, result, visited);
            }
        }
    }

    private static final class Stats {
        long candidateWays, candidateRelations, exportedWays, exportedRelations, outsideRelations, unwrittenWays, suppressedMemberAreas;
        final Map<String, Long> featuresByKind = new LinkedHashMap<>(), failures = new LinkedHashMap<>();
        final List<Map<String, Object>> examples = new ArrayList<>();
        void feature(String kind) { featuresByKind.merge(kind, 1L, Long::sum); }
        void failure(String type, long id, String reason, String detail) {
            failures.merge(type + ":" + reason, 1L, Long::sum);
            if (examples.size() < 20) examples.add(Map.of("id", type + ":" + id, "reason", reason,
                    "detail", detail == null ? reason : detail));
        }
        Map<String, Object> counts() {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("candidateWays", candidateWays); values.put("candidateRelations", candidateRelations);
            values.put("exportedWays", exportedWays); values.put("exportedRelations", exportedRelations);
            values.put("outsideRelations", outsideRelations); values.put("unwrittenWays", unwrittenWays);
            values.put("suppressedMemberAreas", suppressedMemberAreas);
            values.put("features", featuresByKind.values().stream().mapToLong(Long::longValue).sum());
            values.put("featuresByKind", featuresByKind);
            values.put("skippedGeometryEvents", failures.values().stream().mapToLong(Long::longValue).sum());
            return values;
        }
    }
}
