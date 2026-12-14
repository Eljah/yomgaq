package org.yomgaq.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentObservationTest {
    @TempDir Path temporary;
    private static final String ROW = """
            {"osmType":"node","osmId":123,"status":"working",
             "observedAt":"2026-12-14T10:00:00Z","validUntil":"2026-12-14T11:00:00Z",
             "source":"Example operator — test only","authoritative":true,"evidenceUrl":"https://example.org/report/1"}
            """;

    @Test void readsDocumentedSchemaWithoutJavaTimeExtension() throws Exception {
        Map<String, EquipmentObservation> data = EquipmentObservation.load(json(ROW));
        EquipmentObservation observation = data.get("node:123");
        assertNotNull(observation);
        assertEquals(Instant.parse("2026-12-14T10:00:00Z"), observation.observedAt());
        assertTrue(observation.authoritative());
        assertTrue(observation.isFreshAt(Instant.parse("2026-12-14T10:00:00Z")));
        assertFalse(observation.isFreshAt(Instant.parse("2026-12-14T11:00:00Z")));
        assertThrows(UnsupportedOperationException.class, () -> data.clear());
    }

    @Test void duplicatesFailInsteadOfSelectingAnArbitraryWorkingReport() throws Exception {
        Path file = json(ROW + "," + ROW.replace("working", "out_of_service"));
        assertThrows(IOException.class, () -> EquipmentObservation.load(file));
    }

    @Test void incompleteEvidenceAndUnknownStatusFailExplicitly() throws Exception {
        for (String row : new String[]{ROW.replace("\"authoritative\":true,", ""),
                ROW.replace("\"source\":", "\"soruce\":"),
                ROW.replace("working", "probably_working"),
                ROW.replace("2026-12-14T11:00:00Z", "2026-12-14T09:00:00Z"),
                ROW.replace("2026-12-14T10:00:00Z", "2026-12-14 10:00"),
                ROW.replace("\"osmId\":123", "\"osmId\":-1")}) {
            Path file = json(row);
            assertThrows(IOException.class, () -> EquipmentObservation.load(file));
        }
    }

    @Test void duplicateJsonFieldsAndUnknownVersionsFail() throws Exception {
        Path duplicate = json(ROW.replace("\"authoritative\":true", "\"authoritative\":false,\"authoritative\":true"));
        assertThrows(IOException.class, () -> EquipmentObservation.load(duplicate));
        Path wrongVersion = temporary.resolve("wrong-version.json");
        Files.writeString(wrongVersion, "{\"schemaVersion\":2,\"observations\":[]}");
        assertThrows(IOException.class, () -> EquipmentObservation.load(wrongVersion));
    }

    @Test void onlyOmittedOptionMeansNoReports() throws Exception {
        assertEquals(Map.of(), EquipmentObservation.load(null));
        assertEquals(Map.of(), EquipmentObservation.load(json("")));
        assertThrows(IOException.class, () -> EquipmentObservation.load(temporary.resolve("missing.json")));
    }

    private Path json(String rows) throws IOException {
        Path file = Files.createTempFile(temporary, "equipment-", ".json");
        Files.writeString(file, "{\"schemaVersion\":1,\"observations\":[" + rows + "]}");
        return file;
    }
}
