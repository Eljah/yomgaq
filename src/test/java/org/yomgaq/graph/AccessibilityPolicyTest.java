package org.yomgaq.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AccessibilityPolicyTest {
    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");
    private final AccessibilityPolicy policy = new AccessibilityPolicy(new PolicyConfig(), Map.of(), NOW);

    @Test void untaggedGeometryIsNeutralButWaysAndEntrancesNeedEvidence() {
        assertEquals(Status.CONFIRMED, policy.node(Map.of()).status());
        assertEquals(Status.UNKNOWN, policy.way(Map.of()).status());
        assertEquals(Status.UNKNOWN, policy.entrance(Map.of("entrance", "main")).status());
        assertEquals(Status.CONFIRMED, policy.way(Map.of("highway", "footway", "wheelchair", "yes")).status());
    }

    @Test void conflictsAreNotOverriddenByPositiveWheelchairTag() {
        assertEquals(Status.BLOCKED, policy.way(yes("foot", "no")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("access", "private")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("barrier", "stile")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("locked", "yes")).status());
        assertEquals(Status.BLOCKED, policy.way(Map.of("wheelchair", "yes;no")).status());
        assertEquals(Status.LIMITED, policy.way(Map.of("wheelchair", "yes;limited")).status());
    }

    @Test void specificFootAccessOverridesGeneralAccessButVehicleRestrictionsAreSeparate() {
        assertEquals(Status.CONFIRMED, policy.way(yes("access", "no", "foot", "yes")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("access", "yes", "foot", "private")).status());
        assertEquals(Status.CONFIRMED, policy.way(yes("vehicle", "no", "motor_vehicle", "private")).status());
        assertEquals(Status.UNKNOWN, policy.way(yes("foot:conditional", "no @ (Mo-Fr 07:00-09:00)")).status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"private", "residents", "customers", "destination"})
    void authorizedDestinationAccessAppliesOnlyToTerminalEntrances(String access) {
        for (String key : new String[]{"access", "foot"}) {
            Map<String, String> tags = yes("entrance", "main", key, access);
            AccessibilityPolicy.Decision entrance = policy.entrance(tags);
            assertEquals(Status.CONFIRMED, entrance.status());
            assertTrue(entrance.reasons().contains("destination_permission_assumed"));
            assertEquals(Status.CONFIRMED, policy.node(tags).status());
            assertEquals(Status.BLOCKED, policy.way(tags).status());
            assertEquals(Status.BLOCKED, policy.platform(tags).status());
            assertEquals(Status.BLOCKED, policy.node(yes(key, access)).status());
        }
    }

    @Test void destinationPermissionDoesNotInventWheelchairEvidenceOrCancelObstacles() {
        assertEquals(Status.UNKNOWN, policy.entrance(Map.of("entrance", "main", "access", "private")).status());
        assertEquals(Status.CONFIRMED, policy.node(Map.of("entrance", "main", "access", "private")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("access", "no")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("access", "private", "foot", "no")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("access", "private;no")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("access", "private", "locked", "yes")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("access", "private", "width", "0.8")).status());
        assertEquals(Status.BLOCKED, policy.entrance(Map.of("access", "private", "wheelchair", "no")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("entrance", "no", "access", "private")).status());
    }

    @Test void destinationPermissionCanBeDisabledAndIsSnapshotted() {
        PolicyConfig config = new PolicyConfig();
        config.destinationAccessAuthorized = false;
        AccessibilityPolicy publicOnly = new AccessibilityPolicy(config, Map.of(), NOW);
        config.destinationAccessAuthorized = true;
        Map<String, String> tags = yes("entrance", "main", "access", "private");
        assertEquals(Status.BLOCKED, publicOnly.entrance(tags).status());
        assertEquals(Status.BLOCKED, publicOnly.node(tags).status());
        assertFalse(publicOnly.entrance(tags).reasons().contains("destination_permission_assumed"));
    }

    @Test void raisedBoardingKerbDoesNotInvalidateMappedPlatformAccess() {
        Map<String, String> platform = yes("public_transport", "platform", "kerb", "raised", "kerb:height", "0.18");
        assertEquals(Status.CONFIRMED, policy.platform(platform).status());
        assertEquals(Status.CONFIRMED, policy.node(platform).status());
        assertEquals(Status.CONFIRMED, policy.way(platform).status());
        assertTrue(policy.platform(platform).reasons().contains("boarding_kerb_not_a_path_barrier"));
        Map<String, String> busStop = yes("highway", "bus_stop", "kerb", "raised", "kerb:height", "0.21");
        assertEquals(Status.CONFIRMED, policy.node(busStop).status());
        assertEquals(Status.UNKNOWN, policy.platform(Map.of("kerb", "raised", "kerb:height", "0.18")).status());
    }

    @Test void explicitlyMappedPathKerbAtPlatformAndOtherConstraintsStillApply() {
        assertEquals(Status.BLOCKED, policy.platform(yes("public_transport", "platform", "kerb", "raised", "barrier", "kerb")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("highway", "bus_stop", "barrier", "kerb", "kerb:height", "0.18")).status());
        assertEquals(Status.BLOCKED, policy.platform(yes("kerb", "raised", "width", "0.8")).status());
        assertEquals(Status.BLOCKED, policy.platform(Map.of("wheelchair", "no", "kerb", "raised")).status());
        assertEquals(Status.BLOCKED, policy.platform(yes("kerb", "raised", "entrance:kerb:height", "0.18")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("kerb", "raised", "kerb:height", "0.18")).status());
    }

    @ParameterizedTest
    @CsvSource({"0.90,CONFIRMED", "90 cm,CONFIRMED", "900 mm,CONFIRMED", "0.899,BLOCKED",
            "89 cm,BLOCKED", "3 ft,CONFIRMED", "35 in,BLOCKED", "36 in,CONFIRMED"})
    void widthUnitsAndInclusiveThreshold(String width, Status expected) {
        assertEquals(expected, policy.way(yes("width", width)).status());
    }

    @Test void compoundImperialWidthsAndNarrowDoorsAreRespected() {
        assertEquals(Status.CONFIRMED, policy.way(yes("width", "3'0\"")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("width", "2'11\"")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("width", "2", "door:width", "80 cm")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("width", "4", "width:effective", "0.8")).status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "narrow", "1;0.5", "<1", "-1", "NaN", "Infinity", "3'12\""})
    void ambiguousOrInvalidWidthNeverConfirms(String width) {
        assertEquals(Status.UNKNOWN, policy.way(yes("width", width)).status());
    }

    @Test void degreesAreConvertedToPercentAndDirectionDoesNotHideSteepness() {
        assertEquals(Status.CONFIRMED, policy.way(yes("incline", "8%")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("incline", "-8.1%")).status());
        assertEquals(Status.CONFIRMED, policy.way(yes("incline", "4°")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("incline", "5°")).status());
        assertEquals(100.0, AccessibilityPolicy.parseInclinePercent("45°"), 1e-9);
        assertEquals(Status.UNKNOWN, policy.way(yes("incline", "up")).status());
        assertEquals(Status.UNKNOWN, policy.way(yes("incline", "180°")).status());
    }

    @Test void kerbTypeAndMeasuredHeightHaveIndependentConstraints() {
        assertEquals(Status.CONFIRMED, policy.node(yes("kerb:height", "3 cm")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("kerb:height", "31 mm")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("kerb", "flush", "kerb:height", "0.1")).status());
        assertEquals(Status.BLOCKED, policy.node(yes("kerb", "raised")).status());
        assertEquals(Status.UNKNOWN, policy.node(Map.of("barrier", "kerb")).status());
        assertEquals(Status.UNKNOWN, policy.node(Map.of("highway", "crossing")).status());
        assertEquals(Status.CONFIRMED, policy.node(Map.of("highway", "crossing", "kerb", "flush")).status());
        assertEquals(Status.UNKNOWN, policy.node(yes("kerb", "lowered")).status());
    }

    @Test void stairsNeedAnInlineWheelchairRampAndExplicitSuitability() {
        assertEquals(Status.BLOCKED, policy.way(yes("highway", "steps")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("highway", "steps", "ramp", "yes")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("highway", "steps", "ramp:wheelchair", "separate")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("highway", "steps", "ramp:wheelchair", "yes", "ramp", "separate")).status());
        assertEquals(Status.BLOCKED, policy.way(Map.of("highway", "steps", "ramp:wheelchair", "yes")).status());
        assertEquals(Status.CONFIRMED, policy.way(yes("highway", "steps", "ramp:wheelchair", "yes", "incline", "up")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("highway", "steps", "ramp:wheelchair", "yes", "ramp:incline", "10%")).status());
        assertEquals(Status.BLOCKED, policy.entrance(yes("entrance:step_count", "2")).status());
    }

    @Test void roughSurfaceAndMappedPartialAccessStayOutsideStrictNetwork() {
        assertEquals(Status.LIMITED, policy.way(yes("surface", "sand")).status());
        assertEquals(Status.BLOCKED, policy.way(yes("smoothness", "very_bad")).status());
        assertFalse(policy.way(Map.of("wheelchair", "limited")).status().permits(Status.Profile.STRICT));
    }

    @Test void elevatorIsConfirmedOnlyWithFreshTrustedWorkingReportAndSuitableTags() {
        EquipmentObservation working = observation("working", true, NOW.minusSeconds(300), NOW.plusSeconds(300));
        AccessibilityPolicy p = with(working);
        assertEquals(Status.CONFIRMED, p.elevator("node", 123, yes("highway", "elevator")).status());
        assertEquals(Status.UNKNOWN, p.elevator("node", 124, yes("highway", "elevator")).status());
        assertEquals(Status.UNKNOWN, p.elevator("node", 123, Map.of("highway", "elevator")).status());
        assertEquals(Status.BLOCKED, p.elevator("node", 123, yes("door:width", "0.7")).status());
        assertEquals(Status.UNKNOWN, p.node(yes("highway", "elevator")).status());
        assertEquals(Status.UNKNOWN, p.way(yes("highway", "elevator")).status());
        assertEquals(Status.UNKNOWN, with(observation("working", false, NOW.minusSeconds(1), NOW.plusSeconds(60)))
                .elevator("node", 123, yes()).status());
        assertEquals(Status.BLOCKED, with(observation("out_of_service", true, NOW.minusSeconds(1), NOW.plusSeconds(60)))
                .elevator("node", 123, yes()).status());
    }

    @Test void staleFutureAndExpiredWorkingReportsDoNotEnableElevator() {
        for (EquipmentObservation o : new EquipmentObservation[]{
                observation("working", true, NOW.minusSeconds(300), NOW),
                observation("working", true, NOW.plusSeconds(1), NOW.plusSeconds(300)),
                observation("working", true, NOW.minusSeconds(86400), NOW.plusSeconds(86400))}) {
            assertEquals(Status.UNKNOWN, with(o).elevator("node", 123, yes()).status());
        }
    }

    @Test void decisionsAreImmutableAndConfigurationIsSnapshotted() {
        PolicyConfig config = new PolicyConfig();
        AccessibilityPolicy p = new AccessibilityPolicy(config, Map.of(), NOW);
        config.minWidthM = 0.1;
        assertEquals(Status.BLOCKED, p.way(yes("width", "0.8")).status());
        assertThrows(UnsupportedOperationException.class, () -> p.way(Map.of()).reasons().add("fake"));
    }

    private AccessibilityPolicy with(EquipmentObservation o) {
        return new AccessibilityPolicy(new PolicyConfig(), Map.of(o.key(), o), NOW);
    }

    private static EquipmentObservation observation(String status, boolean trusted, Instant observed, Instant until) {
        return new EquipmentObservation("node", 123, status, observed, until, "test operator", trusted, "");
    }

    private static Map<String, String> yes(String... pairs) {
        Map<String, String> tags = new HashMap<>();
        tags.put("wheelchair", "yes");
        for (int i = 0; i < pairs.length; i += 2) tags.put(pairs[i], pairs[i + 1]);
        return tags;
    }
}
