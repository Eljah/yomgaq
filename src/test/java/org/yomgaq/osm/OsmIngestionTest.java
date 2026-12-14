package org.yomgaq.osm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yomgaq.geo.Boundary;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OsmIngestionTest {
    @TempDir Path temp;

    @Test void xmlAndGzipRoundTripPreserveTagsRelationOrderAndHoles() throws Exception {
        Path source = temp.resolve("fixture.osm");
        Files.writeString(source, fixture());
        OsmData data = DataLoader.load(source);
        Boundary region = Boundary.build(data, 500);
        assertEquals(96, region.geometry().getArea(), 1e-10);
        assertTrue(region.contains(1, 1));
        assertTrue(region.contains(0, 5));
        assertFalse(region.contains(4, 4), "An inner OSM ring must remain a hole");
        assertEquals("Подъезд & дверь", data.nodes.get(10).tags().get("name"));
        Path target = temp.resolve("roundtrip.osm.gz");
        CityExtractor.writeOsmGz(data, target);
        OsmData reloaded = DataLoader.load(target);
        assertEquals(data.nodes.size(), reloaded.nodes.size());
        assertEquals(data.nodes.get(10), reloaded.nodes.get(10));
        assertArrayEquals(data.ways.get(100).nodes(), reloaded.ways.get(100).nodes());
        assertEquals(data.relations.get(500), reloaded.relations.get(500));
        assertEquals(96, Boundary.build(reloaded, 500).geometry().getArea(), 1e-10);
    }

    @Test void extractCompletesTransitDependenciesWithoutImportingAdministrativeParents() throws Exception {
        Path source = temp.resolve("fixture.osm"); Files.writeString(source, fixture());
        OsmData data = DataLoader.load(source);
        data.nodes.put(900, new OsmData.Node(900, 20, 20, Map.of("public_transport", "platform")));
        data.nodes.put(901, new OsmData.Node(901, 21, 20, Map.of()));
        data.ways.put(200, new OsmData.Way(200, new long[]{900, 901}, Map.of("highway", "service")));
        data.relations.put(600, new OsmData.Relation(600, List.of(
                new OsmData.Member("node", 10, "platform_entry_only"),
                new OsmData.Member("node", 900, "platform_exit_only"),
                new OsmData.Member("way", 200, "")), Map.of("type", "route", "route", "bus")));
        data.relations.put(700, new OsmData.Relation(700, List.of(new OsmData.Member("relation", 500, "subarea")),
                Map.of("type", "boundary", "boundary", "administrative", "admin_level", "4")));
        OsmData city = CityExtractor.extract(data, Boundary.build(data, 500));
        assertTrue(city.nodes.containsKey(900), "Remote stop dependency must remain available");
        assertTrue(city.nodes.containsKey(901), "Way nodes must be completed");
        assertTrue(city.ways.containsKey(200));
        assertEquals(data.relations.get(600), city.relations.get(600));
        assertFalse(city.relations.containsKey(700), "A parent administrative relation must not expand the extract");
        assertEquals(Boolean.TRUE, CityExtractor.checkReferences(city).get("complete"));
        data.relations.put(601, new OsmData.Relation(601, List.of(new OsmData.Member("node", 10, "platform"),
                new OsmData.Member("way", 999999, "")), Map.of("type", "route", "route", "bus")));
        city = CityExtractor.extract(data, Boundary.build(data, 500));
        assertEquals(Boolean.FALSE, CityExtractor.checkReferences(city).get("complete"));
        assertEquals(1, CityExtractor.checkReferences(city).get("missingWays"));
    }

    @Test void incompleteBoundaryIsRejected() throws Exception {
        Path source = temp.resolve("fixture.osm"); Files.writeString(source, fixture());
        OsmData data = DataLoader.load(source);
        data.nodes.remove(4);
        assertThrows(IllegalArgumentException.class, () -> Boundary.build(data, 500));
    }

    @Test void checksumFailureNeverReplacesCachedDownload() throws Exception {
        byte[] body = "OSM fixture bytes".getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/snapshot", exchange -> {
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        server.start();
        try {
            Path target = temp.resolve("cached.pbf"); Files.writeString(target, "previous valid snapshot");
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/snapshot");
            assertThrows(java.io.IOException.class, () -> Fetcher.download(uri, target, "00000000000000000000000000000000"));
            assertEquals("previous valid snapshot", Files.readString(target));
            assertFalse(Files.exists(temp.resolve("cached.pbf.part")));
            Fetcher.download(uri, target);
            assertArrayEquals(body, Files.readAllBytes(target));
        } finally { server.stop(0); }
    }

    private static String fixture() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <osm version="0.6">
                  <node id="1" lat="0" lon="0"/><node id="2" lat="0" lon="10"/>
                  <node id="3" lat="10" lon="10"/><node id="4" lat="10" lon="0"/>
                  <node id="5" lat="3" lon="3"/><node id="6" lat="3" lon="5"/>
                  <node id="7" lat="5" lon="5"/><node id="8" lat="5" lon="3"/>
                  <node id="10" lat="1" lon="1"><tag k="entrance" v="main"/><tag k="name" v="Подъезд &amp; дверь"/></node>
                  <way id="100"><nd ref="1"/><nd ref="2"/><nd ref="3"/></way>
                  <way id="101"><nd ref="1"/><nd ref="4"/><nd ref="3"/></way>
                  <way id="102"><nd ref="5"/><nd ref="6"/><nd ref="7"/><nd ref="8"/><nd ref="5"/></way>
                  <relation id="500">
                    <member type="way" ref="100" role="outer"/><member type="way" ref="101" role="outer"/>
                    <member type="way" ref="102" role="inner"/>
                    <tag k="type" v="boundary"/><tag k="boundary" v="administrative"/><tag k="name" v="Тест"/>
                  </relation>
                </osm>
                """;
    }
}
