package org.yomgaq.graph;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conservative interpretation of mapped evidence for one wheelchair profile.
 * CONFIRMED means supported by input tags/reports, not a real-world guarantee or a legal certificate.
 * Numeric constraints and known obstacles always take precedence over wheelchair=yes.
 */
public final class AccessibilityPolicy {
    public record Decision(Status status, List<String> reasons) {
        public Decision {
            Objects.requireNonNull(status, "status");
            reasons = List.copyOf(reasons);
        }
    }

    private static final Set<String> WHEELCHAIR_YES = Set.of("yes", "designated");
    private static final Set<String> PUBLIC_ACCESS = Set.of("yes", "designated", "official", "permissive");
    private static final Set<String> RESTRICTED_ACCESS = Set.of("no", "private", "use_sidepath", "customers",
            "destination", "delivery", "agricultural", "forestry", "permit", "residents", "military", "emergency");
    private static final Set<String> DESTINATION_ACCESS = Set.of("private", "residents", "customers", "destination");
    private static final Set<String> HARD_BARRIERS = Set.of("stile", "turnstile", "full-height_turnstile",
            "wall", "fence", "retaining_wall", "hedge", "ditch", "guard_rail", "jersey_barrier");
    private static final Set<String> ROUGH_SURFACES = Set.of("unpaved", "gravel", "fine_gravel", "cobblestone",
            "unhewn_cobblestone", "sett", "pebblestone", "ground", "dirt", "earth", "grass", "grass_paver",
            "sand", "mud", "clay", "woodchips", "snow", "ice", "rock");
    private static final Set<String> KNOWN_SURFACES = Set.of("asphalt", "concrete", "concrete:lanes",
            "concrete:plates", "paved", "paving_stones", "paving_stones:30", "paving_stones:20",
            "compacted", "metal", "wood", "rubber", "tartan", "tiles", "metal_grid");
    private static final Set<String> UNUSABLE_SMOOTHNESS = Set.of("bad", "very_bad", "horrible",
            "very_horrible", "impassable");
    private static final Pattern LENGTH = Pattern.compile("^([+]?(?:\\d+(?:[.,]\\d*)?|[.,]\\d+))\\s*(m|cm|mm|ft|feet|foot|in|inch|inches|'|\")?$");
    private static final Pattern FEET_INCHES = Pattern.compile("^([+]?(?:\\d+(?:[.,]\\d*)?|[.,]\\d+))\\s*(?:'|ft|feet)\\s*(\\d+(?:[.,]\\d*)?)\\s*(?:\"|in|inches)$");
    private static final Pattern INCLINE = Pattern.compile("^([+-]?(?:\\d+(?:[.,]\\d*)?|[.,]\\d+))\\s*(%|°|deg|degrees)?$");

    private final double minWidthM;
    private final double maxInclinePercent;
    private final double maxKerbM;
    private final boolean destinationAccessAuthorized;
    private final Map<String, EquipmentObservation> observations;
    private final Instant now;

    public AccessibilityPolicy(PolicyConfig config, Map<String, EquipmentObservation> observations, Instant now) {
        Objects.requireNonNull(config, "config");
        requireFiniteNonnegative(config.minWidthM, "minWidthM");
        requireFiniteNonnegative(config.maxInclinePercent, "maxInclinePercent");
        requireFiniteNonnegative(config.maxKerbM, "maxKerbM");
        minWidthM = config.minWidthM;
        maxInclinePercent = config.maxInclinePercent;
        maxKerbM = config.maxKerbM;
        destinationAccessAuthorized = config.destinationAccessAuthorized;
        this.observations = Map.copyOf(Objects.requireNonNull(observations, "observations"));
        this.observations.forEach((key, value) -> {
            if (!key.equals(value.key())) throw new IllegalArgumentException("Equipment key mismatch: " + key);
        });
        this.now = Objects.requireNonNull(now, "now");
    }

    public Decision way(Map<String, String> tags) {
        Map<String, String> t = safe(tags);
        Acc a = common(t, true, false, isBoardingLocation(t));
        evaluateSteps(t, a);
        evaluateNodeObstacles(t, a);
        if (isElevator(t)) a.add(Status.UNKNOWN, "elevator_requires_current_equipment_observation");
        return a.finish();
    }

    /** Untagged geometry vertices are neutral; mapped barriers and crossings are assessed explicitly. */
    public Decision node(Map<String, String> tags) {
        Map<String, String> t = safe(tags);
        Acc a = common(t, false, isEntrance(t), isBoardingLocation(t));
        evaluateSteps(t, a);
        evaluateNodeObstacles(t, a);
        if (isElevator(t)) a.add(Status.UNKNOWN, "elevator_requires_current_equipment_observation");
        return a.finish();
    }

    public Decision entrance(Map<String, String> tags) {
        Map<String, String> t = safe(tags);
        Acc a = common(t, true, true, false);
        evaluateSteps(t, a);
        evaluateNodeObstacles(t, a);
        String entrance = value(t, "entrance");
        if (Set.of("no", "emergency", "exit").contains(entrance)) {
            a.add(Status.BLOCKED, "entrance_not_available_for_regular_bidirectional_access:" + entrance);
        }
        if (value(t, "door").equals("revolving")) a.add(Status.LIMITED, "revolving_door_requires_check");
        if (isElevator(t)) a.add(Status.UNKNOWN, "elevator_requires_current_equipment_observation");
        return a.finish();
    }

    /** Boarding kerbs describe the vehicle interface unless explicitly mapped as a path barrier. */
    public Decision platform(Map<String, String> tags) {
        Map<String, String> t = safe(tags);
        Acc a = common(t, true, false, true);
        evaluateSteps(t, a);
        evaluateNodeObstacles(t, a);
        if (isElevator(t)) a.add(Status.UNKNOWN, "elevator_requires_current_equipment_observation");
        return a.finish();
    }

    /** Static elevator tags never establish current operational availability. */
    public Decision elevator(String type, long osmId, Map<String, String> tags) {
        Map<String, String> t = safe(tags);
        Acc a = common(t, true, false, false);
        evaluateNodeObstacles(t, a);
        String key = (type == null ? "" : type.trim().toLowerCase(Locale.ROOT)) + ":" + osmId;
        EquipmentObservation observation = observations.get(key);
        if (observation == null) {
            a.add(Status.UNKNOWN, "equipment_observation_missing:" + key);
        } else if (!observation.isFreshAt(now)) {
            a.add(Status.UNKNOWN, "equipment_observation_expired_or_future:" + key);
        } else if (observation.status().equals("out_of_service")) {
            a.add(Status.BLOCKED, "equipment_reported_out_of_service:" + key);
        } else if (!observation.authoritative()) {
            a.add(Status.UNKNOWN, "equipment_source_not_authoritative:" + key);
        } else if (!observation.status().equals("working")) {
            a.add(Status.UNKNOWN, "equipment_operation_unknown:" + key);
        } else {
            a.add(Status.CONFIRMED, "equipment_working_observed:" + key + ":" + observation.observedAt());
        }
        return a.finish();
    }

    private Acc common(Map<String, String> t, boolean requiresWheelchairEvidence,
                       boolean terminalEntrance, boolean boardingLocation) {
        Acc a = new Acc();
        String wheelchair = value(t, "wheelchair");
        if (wheelchair.isEmpty()) {
            if (requiresWheelchairEvidence) a.add(Status.UNKNOWN, "wheelchair_evidence_missing");
        } else {
            for (String token : tokens(wheelchair)) {
                if (token.equals("no")) a.add(Status.BLOCKED, "wheelchair_no");
                else if (token.equals("limited")) a.add(Status.LIMITED, "wheelchair_limited");
                else if (WHEELCHAIR_YES.contains(token)) a.add(Status.CONFIRMED, "wheelchair_" + token);
                else a.add(Status.UNKNOWN, "wheelchair_value_unrecognised:" + token);
            }
        }
        evaluateAccess(t, a, terminalEntrance);
        for (String key : List.of("width", "width:effective", "maxwidth:physical", "door:width",
                "entrance:width", "elevator:door:width", "ramp:width", "ramp:maxwidth:physical")) {
            checkLength(t, key, minWidthM, true, a);
        }
        if (!value(t, "est_width").isEmpty() && value(t, "width").isEmpty()) {
            a.add(Status.UNKNOWN, "width_is_estimated");
        }
        // On steps, incline describes the stairs; the inline wheelchair ramp has its own incline tag.
        if (!value(t, "highway").equals("steps")) checkIncline(t, "incline", a);
        checkIncline(t, "ramp:incline", a);
        boolean pathKerb = !boardingLocation || value(t, "barrier").equals("kerb");
        if (pathKerb) {
            checkLength(t, "kerb:height", maxKerbM, false, a);
            evaluateKerb(t, a);
        } else if (!value(t, "kerb").isEmpty() || !value(t, "kerb:height").isEmpty()) {
            a.add(Status.CONFIRMED, "boarding_kerb_not_a_path_barrier");
        }
        checkLength(t, "entrance:kerb:height", maxKerbM, false, a);
        if (value(t, "barrier").equals("kerb")) checkLength(t, "height", maxKerbM, false, a);
        for (String surface : tokens(value(t, "surface"))) {
            if (ROUGH_SURFACES.contains(surface)) a.add(Status.LIMITED, "surface_requires_assessment:" + surface);
            else if (!KNOWN_SURFACES.contains(surface)) a.add(Status.UNKNOWN, "surface_unrecognised:" + surface);
        }
        for (String smoothness : tokens(value(t, "smoothness"))) {
            if (UNUSABLE_SMOOTHNESS.contains(smoothness)) a.add(Status.BLOCKED, "smoothness_unsuitable:" + smoothness);
            else if (smoothness.equals("intermediate")) a.add(Status.LIMITED, "smoothness_intermediate");
            else if (!Set.of("excellent", "good").contains(smoothness)) a.add(Status.UNKNOWN, "smoothness_unrecognised:" + smoothness);
        }
        if (Set.of("construction", "proposed").contains(value(t, "highway"))
                || value(t, "disused").equals("yes") || value(t, "abandoned").equals("yes")
                || value(t, "operational_status").equals("out_of_service")
                || value(t, "operational_status").equals("broken")) {
            a.add(Status.BLOCKED, "facility_not_operational_in_osm");
        }
        if (value(t, "locked").equals("yes")) a.add(Status.BLOCKED, "locked");
        else if (!value(t, "locked").isEmpty() && !value(t, "locked").equals("no")) {
            a.add(Status.UNKNOWN, "lock_status_requires_check");
        }
        String conveying = value(t, "conveying");
        if (!conveying.isEmpty() && !conveying.equals("no")) a.add(Status.BLOCKED, "conveyor_or_escalator_not_wheelchair_path");
        if (value(t, "ford").equals("yes") || value(t, "highway").equals("ford")) {
            a.add(Status.LIMITED, "ford_requires_assessment");
        }
        String hours = value(t, "opening_hours");
        if (!hours.isEmpty() && !hours.equals("24/7")) a.add(Status.UNKNOWN, "opening_hours_not_evaluated");
        return a;
    }

    private void evaluateAccess(Map<String, String> t, Acc a, boolean terminalEntrance) {
        // Specific pedestrian access overrides general access; motor_vehicle/vehicle is a different mode.
        String foot = value(t, "foot");
        String key = foot.isEmpty() ? "access" : "foot";
        for (String access : tokens(value(t, key))) {
            if (terminalEntrance && destinationAccessAuthorized && DESTINATION_ACCESS.contains(access)) {
                a.add(Status.CONFIRMED, "destination_permission_assumed");
            } else if (RESTRICTED_ACCESS.contains(access)) a.add(Status.BLOCKED, key + "_restricted:" + access);
            else if (!PUBLIC_ACCESS.contains(access)) a.add(Status.UNKNOWN, key + "_unrecognised:" + access);
        }
        for (String conditional : List.of("foot:conditional", "wheelchair:conditional")) {
            if (!value(t, conditional).isEmpty()) a.add(Status.UNKNOWN, conditional + "_not_evaluated");
        }
        if (foot.isEmpty() && !value(t, "access:conditional").isEmpty()) {
            a.add(Status.UNKNOWN, "access:conditional_not_evaluated");
        }
        for (String directional : List.of("foot:forward", "foot:backward")) {
            if (!value(t, directional).isEmpty()) a.add(Status.UNKNOWN, directional + "_requires_directional_routing");
        }
    }

    private void evaluateSteps(Map<String, String> t, Acc a) {
        boolean steps = value(t, "highway").equals("steps");
        String count = value(t, "entrance:step_count");
        if (!count.isEmpty()) {
            try {
                int n = Integer.parseInt(count);
                if (n < 0) a.add(Status.UNKNOWN, "entrance_step_count_invalid");
                else steps |= n > 0;
            } catch (NumberFormatException e) {
                a.add(Status.UNKNOWN, "entrance_step_count_invalid");
            }
        }
        if (!steps) return;
        boolean inlineRamp = value(t, "ramp:wheelchair").equals("yes")
                && !value(t, "ramp").equals("separate") && !value(t, "ramp").equals("no");
        if (!inlineRamp || !WHEELCHAIR_YES.contains(value(t, "wheelchair"))) {
            a.add(Status.BLOCKED, "steps_without_confirmed_inline_wheelchair_ramp");
        }
    }

    private void evaluateNodeObstacles(Map<String, String> t, Acc a) {
        String barrier = value(t, "barrier");
        if (HARD_BARRIERS.contains(barrier)) a.add(Status.BLOCKED, "physical_barrier:" + barrier);
        else if (!barrier.isEmpty() && !Set.of("no", "kerb").contains(barrier)
                && !WHEELCHAIR_YES.contains(value(t, "wheelchair"))) {
            a.add(Status.UNKNOWN, "barrier_clearance_not_confirmed:" + barrier);
        }
        if (barrier.equals("kerb") && value(t, "kerb").isEmpty()
                && value(t, "kerb:height").isEmpty() && value(t, "height").isEmpty()) {
            a.add(Status.UNKNOWN, "kerb_height_missing");
        }
        if (value(t, "highway").equals("crossing") && !WHEELCHAIR_YES.contains(value(t, "wheelchair"))
                && value(t, "kerb").isEmpty() && value(t, "kerb:height").isEmpty()) {
            a.add(Status.UNKNOWN, "crossing_kerbs_not_confirmed");
        }
    }

    private void evaluateKerb(Map<String, String> t, Acc a) {
        String kerb = value(t, "kerb");
        if (kerb.equals("raised") || kerb.equals("rolled")) a.add(Status.BLOCKED, "kerb_not_flush_or_lowered:" + kerb);
        else if (kerb.equals("lowered") || kerb.equals("yes")) {
            if (value(t, "kerb:height").isEmpty() && !(value(t, "barrier").equals("kerb") && !value(t, "height").isEmpty())) {
                a.add(Status.UNKNOWN, "kerb_height_unmeasured:" + kerb);
            }
        } else if (!kerb.isEmpty() && !Set.of("flush", "no").contains(kerb)) {
            a.add(Status.UNKNOWN, "kerb_unrecognised:" + kerb);
        }
    }

    private void checkLength(Map<String, String> tags, String key, double threshold, boolean minimum, Acc a) {
        String raw = value(tags, key);
        if (raw.isEmpty()) return;
        Double metres = parseLengthM(raw);
        if (metres == null) a.add(Status.UNKNOWN, key + "_unparseable:" + raw);
        else if (minimum ? metres + 1e-9 < threshold : metres - 1e-9 > threshold) {
            a.add(Status.BLOCKED, key + (minimum ? "_below_minimum:" : "_above_maximum:") + metres + "m");
        }
    }

    private void checkIncline(Map<String, String> tags, String key, Acc a) {
        String raw = value(tags, key);
        if (raw.isEmpty()) return;
        Double percent = parseInclinePercent(raw);
        if (percent == null) a.add(Status.UNKNOWN, key + "_unquantified:" + raw);
        else if (Math.abs(percent) - 1e-9 > maxInclinePercent) {
            a.add(Status.BLOCKED, key + "_above_maximum:" + percent + "%");
        }
    }

    static Double parseLengthM(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT).replace('\u2032', '\'').replace('\u2033', '"');
        Matcher compound = FEET_INCHES.matcher(s);
        double value;
        if (compound.matches()) {
            double inches = number(compound.group(2));
            if (inches >= 12) return null;
            value = number(compound.group(1)) * 0.3048 + inches * 0.0254;
        } else {
            Matcher m = LENGTH.matcher(s);
            if (!m.matches()) return null;
            value = number(m.group(1));
            String unit = m.group(2) == null ? "m" : m.group(2);
            value *= switch (unit) {
                case "cm" -> 0.01;
                case "mm" -> 0.001;
                case "ft", "feet", "foot", "'" -> 0.3048;
                case "in", "inch", "inches", "\"" -> 0.0254;
                default -> 1.0;
            };
        }
        return Double.isFinite(value) && value >= 0 ? value : null;
    }

    static Double parseInclinePercent(String raw) {
        Matcher m = INCLINE.matcher(raw.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        double n = number(m.group(1));
        String unit = m.group(2);
        if (unit != null && !unit.equals("%")) {
            if (Math.abs(n) >= 90) return null;
            n = Math.tan(Math.toRadians(n)) * 100;
        }
        return Double.isFinite(n) ? n : null;
    }

    private static double number(String value) { return Double.parseDouble(value.replace(',', '.')); }
    private static boolean isElevator(Map<String, String> t) { return value(t, "highway").equals("elevator"); }
    private static boolean isEntrance(Map<String, String> t) {
        return !value(t, "entrance").isEmpty() && !value(t, "entrance").equals("no");
    }
    private static boolean isBoardingLocation(Map<String, String> t) {
        return value(t, "public_transport").equals("platform") || value(t, "highway").equals("bus_stop");
    }
    private static Map<String, String> safe(Map<String, String> tags) { return tags == null ? Map.of() : tags; }
    private static String value(Map<String, String> tags, String key) {
        String v = tags.get(key);
        return v == null ? "" : v.trim().toLowerCase(Locale.ROOT);
    }
    private static List<String> tokens(String value) {
        if (value.isEmpty()) return List.of();
        return Arrays.stream(value.split(";", -1)).map(String::trim).toList();
    }
    private static void requireFiniteNonnegative(double value, String key) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException(key + " must be finite and nonnegative");
    }
    private static final class Acc {
        Status status = Status.CONFIRMED;
        final LinkedHashSet<String> reasons = new LinkedHashSet<>();
        void add(Status severity, String reason) {
            status = Status.worst(status, severity);
            reasons.add(reason);
        }
        Decision finish() { return new Decision(status, new ArrayList<>(reasons)); }
    }
}
