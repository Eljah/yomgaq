package org.yomgaq.graph;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** A locally curated equipment report, not an assertion inferred from an OSM tag. */
public record EquipmentObservation(String osmType, long osmId, String status,
                                   Instant observedAt, Instant validUntil,
                                   String source, boolean authoritative, String evidenceUrl) {
    /** Even an erroneously distant validUntil cannot confirm equipment indefinitely. */
    public static final Duration MAX_AGE = Duration.ofHours(24);
    private static final Set<String> TYPES = Set.of("node", "way", "relation");
    private static final Set<String> STATUSES = Set.of("working", "out_of_service", "unknown");
    private static final Set<String> FIELDS = Set.of("osmType", "osmId", "status", "observedAt",
            "validUntil", "source", "authoritative", "evidenceUrl");

    public EquipmentObservation {
        osmType = Objects.requireNonNull(osmType, "osmType").trim().toLowerCase(Locale.ROOT);
        status = Objects.requireNonNull(status, "status").trim().toLowerCase(Locale.ROOT);
        if (!TYPES.contains(osmType) || osmId <= 0) {
            throw new IllegalArgumentException("Equipment requires node/way/relation and a positive OSM ID");
        }
        if (!STATUSES.contains(status)) throw new IllegalArgumentException("Unknown equipment status: " + status);
        Objects.requireNonNull(observedAt, "observedAt");
        Objects.requireNonNull(validUntil, "validUntil");
        if (!validUntil.isAfter(observedAt)) {
            throw new IllegalArgumentException("validUntil must be after observedAt");
        }
        if (source == null || source.isBlank()) throw new IllegalArgumentException("source must be nonempty");
        source = source.trim();
        evidenceUrl = evidenceUrl == null ? "" : evidenceUrl.trim();
    }

    public String key() { return osmType + ":" + osmId; }

    /** Validity is half-open; future reports, expired reports and reports >=24h old are not fresh. */
    public boolean isFreshAt(Instant now) {
        Objects.requireNonNull(now, "now");
        return !observedAt.isAfter(now) && now.isBefore(validUntil)
                && Duration.between(observedAt, now).compareTo(MAX_AGE) < 0;
    }

    /**
     * Loads schemaVersion=1. Duplicate IDs, misspelled fields and incomplete evidence fail explicitly.
     * An absent CLI option may pass null and means no observations; a specified missing file is an error.
     */
    public static Map<String, EquipmentObservation> load(Path path) throws IOException {
        if (path == null) return Map.of();
        ObjectMapper mapper = new ObjectMapper()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        JsonNode root = mapper.readTree(path.toFile());
        if (root == null || !root.isObject()) throw new IOException("Equipment file must be a JSON object");
        checkFields(root, Set.of("schemaVersion", "description", "observations"), "root");
        if (!root.path("schemaVersion").isIntegralNumber() || root.path("schemaVersion").asInt() != 1) {
            throw new IOException("Equipment schemaVersion must be 1");
        }
        JsonNode rows = root.get("observations");
        if (rows == null || !rows.isArray()) throw new IOException("observations must be an array");
        Map<String, EquipmentObservation> result = new LinkedHashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            String context = "observations[" + i + "]";
            if (!row.isObject()) throw new IOException(context + " must be an object");
            checkFields(row, FIELDS, context);
            JsonNode id = row.get("osmId");
            if (id == null || !id.isIntegralNumber() || !id.canConvertToLong()) {
                throw new IOException(context + ".osmId must be an integer");
            }
            if (!row.path("authoritative").isBoolean()) {
                throw new IOException(context + ".authoritative must be an explicit boolean");
            }
            try {
                EquipmentObservation observation = new EquipmentObservation(
                        requiredText(row, "osmType", context), id.longValue(),
                        requiredText(row, "status", context),
                        Instant.parse(requiredText(row, "observedAt", context)),
                        Instant.parse(requiredText(row, "validUntil", context)),
                        requiredText(row, "source", context), row.get("authoritative").booleanValue(),
                        optionalText(row, "evidenceUrl", context));
                if (result.putIfAbsent(observation.key(), observation) != null) {
                    throw new IOException("Duplicate equipment observation for " + observation.key()
                            + "; select one current report explicitly");
                }
            } catch (DateTimeParseException e) {
                throw new IOException(context + " requires ISO-8601 timestamps with UTC/offset", e);
            } catch (IllegalArgumentException e) {
                throw new IOException(context + ": " + e.getMessage(), e);
            }
        }
        return Map.copyOf(result);
    }

    private static String requiredText(JsonNode row, String name, String context) throws IOException {
        JsonNode value = row.get(name);
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            throw new IOException(context + "." + name + " must be nonempty text");
        }
        return value.textValue();
    }

    private static String optionalText(JsonNode row, String name, String context) throws IOException {
        if (!row.has(name) || row.get(name).isNull()) return "";
        if (!row.get(name).isTextual()) throw new IOException(context + "." + name + " must be text");
        return row.get(name).textValue();
    }

    private static void checkFields(JsonNode node, Set<String> allowed, String context) throws IOException {
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowed.contains(name)) throw new IOException("Unknown equipment field " + context + "." + name);
        }
    }
}
