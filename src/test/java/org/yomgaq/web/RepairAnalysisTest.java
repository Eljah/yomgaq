package org.yomgaq.web;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yomgaq.gis.*;
import org.yomgaq.graph.*;

class RepairAnalysisTest {
  @Test
  void onlyMutualTransitBetweenDistinctEntranceGroupsCounts() {
    var g = new Graph();
    for (int i = 0; i < 3; i++) g.vertex(i, 49.0 + i * .001, 55.8, "0");
    var doors = Map.of("A", 0, "B", 1, "C", 2);
    g.edge(0, 1, 60, Status.CONFIRMED, true, true, true, "path", "way", 1, List.of());
    g.edge(1, 2, 60, Status.UNKNOWN, true, true, false, "transit", "relation", 2, List.of());
    assertEquals(0, MapDetails.unions(g, doors, Status.Profile.POTENTIAL).get("groups"));
    g.edge(2, 1, 60, Status.UNKNOWN, true, true, false, "transit", "relation", 3, List.of());
    var data = MapDetails.unions(g, doors, Status.Profile.POTENTIAL);
    assertEquals(1, data.get("groups"));
    assertEquals(2, data.get("clusters"));
    assertEquals(1, data.get("gained"));
    assertEquals(0, MapDetails.unions(g, doors, Status.Profile.STRICT).get("groups"));
  }

  @Test
  void bridgeCountsOnlyDirectedNeighboursInsideEachWindow() throws Exception {
    var g = new Graph();
    for (int x : new int[] {101, 1601, 3101}) {
      var p = MetricGrid.inverse(x, 200);
      g.vertex(x, p.x, p.y, "0");
    }
    g.edge(0, 1, 400, Status.BLOCKED, true, true, true, "steps", "way", 1, List.of());
    g.edge(1, 2, 400, Status.CONFIRMED, true, true, true, "footway", "way", 2, List.of());
    var result =
        RepairAnalysis.compute(
            g,
            Map.of("A", 0, "B", 1, "C", 2),
            RepairAnalysis.JSON.readTree("{\"steps\":[1,0]}"),
            "test");
    assertEquals(4, result.orderedPairs());
    assertEquals(2, result.comparablePairs());
    assertEquals(2, result.points().get(0).restored());
  }

  @Test
  void oneRepairAtATime() throws Exception {
    var graph = new Graph();
    for (int i = 0; i < 5; i++) graph.vertex(i, 49.111 + i * .00001, 55.791, "0");
    graph.edge(0, 1, 100, Status.CONFIRMED, true, true, true, "footway", "way", 1, List.of());
    graph.edge(
        0,
        2,
        10,
        Status.LIMITED,
        true,
        true,
        true,
        "path",
        "way",
        2,
        List.of("surface_requires_assessment:ground"));
    graph.edge(
        2,
        1,
        10,
        Status.LIMITED,
        true,
        true,
        true,
        "path",
        "way",
        2,
        List.of("surface_requires_assessment:ground"));
    graph.edge(1, 3, 20, Status.BLOCKED, true, true, true, "steps", "way", 3, List.of());
    graph.edge(0, 1, 25, Status.BLOCKED, true, true, true, "steps", "way", 4, List.of());
    graph.edge(0, 4, 1, Status.BLOCKED, false, true, true, "steps", "way", 5, List.of());
    var doors = Map.of("A", 0, "B", 1, "C", 3);
    var costs = RepairAnalysis.JSON.readTree("{\"surface\":[2,0.1],\"steps\":[20,0]}");
    var r = RepairAnalysis.compute(graph, doors, costs, "test");
    assertEquals(3, r.candidates());
    assertEquals(6, r.orderedPairs());
    assertEquals(2, r.comparablePairs());
    var top = r.points().get(0);
    assertEquals(2, top.way());
    assertEquals(2, top.edges());
    assertEquals(2, top.repairEdges().size());
    var preview = MapDetails.comparison(graph, RepairAnalysis.JSON.valueToTree(top));
    assertEquals(100L, preview.get("oldM"));
    assertEquals(20L, preview.get("newM"));
    assertEquals(
        100,
        graph.route(0, 1, Status.Profile.POTENTIAL, false, Double.POSITIVE_INFINITY).distanceM());
    assertEquals(5, top.before());
    assertEquals(1, top.after());
    assertEquals(2, top.improved());
    assertEquals(2, top.score());
    assertEquals(4, r.points().get(2).restored());
    ((com.fasterxml.jackson.databind.node.ObjectNode) costs)
        .putObject("overrides")
        .put(top.id(), 1000);
    assertEquals(4, RepairAnalysis.compute(graph, doors, costs, "test").points().get(0).way());
  }

  @Test
  void transparentWmsAndStaleData(@TempDir Path dir) throws Exception {
    for (String name : List.of("graph.json.gz", "entrance-index.json", "summary.json"))
      Files.writeString(dir.resolve(name), "test");
    Files.writeString(
        dir.resolve("repair-priority.json"),
        "{\"dataset\":\""
            + RasterTileService.fingerprint(dir)
            + "\",\"points\":[{\"rank\":1,\"lon\":49.1,\"lat\":55.8,\"restored\":0}]}");
    var service = new WmsService(dir);
    var q =
        new HashMap<>(
            Map.of(
                "REQUEST",
                "GetMap",
                "CRS",
                "EPSG:4326",
                "BBOX",
                "55.7,49,55.9,49.2",
                "LAYERS",
                "repair_priority",
                "TRANSPARENT",
                "TRUE",
                "WIDTH",
                "256",
                "HEIGHT",
                "256"));
    var image = ImageIO.read(new ByteArrayInputStream(service.request(q, "/wms").body()));
    assertEquals(0, image.getRGB(0, 0) >>> 24);
    assertEquals(255, image.getRGB(128, 128) >>> 24);
    assertTrue(new String(service.request(Map.of(), "/wms").body()).contains("repair_priority"));
    Files.writeString(dir.resolve("summary.json"), "changed");
    assertEquals(400, new WmsService(dir).request(q, "/wms").status());
  }
}
