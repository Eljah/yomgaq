package org.yomgaq.web;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yomgaq.gis.*;
import org.yomgaq.graph.Status.Profile;

class TileExportTest {
  @TempDir Path report;

  @Test
  void packedProfilesMatchDirectRendering() throws Exception {
    Files.writeString(report.resolve("summary.json"), "{}");
    Files.writeString(report.resolve("entrance-index.json"), "{\"a\":0,\"b\":1}");
    try (var gzip = new GZIPOutputStream(Files.newOutputStream(report.resolve("graph.json.gz")))) {
      gzip.write(
          """
          {"vertices":[
          {"id":0,"osmNodeId":1,"lon":49.111,"lat":55.791,"level":"0"},
          {"id":1,"osmNodeId":2,"lon":49.1111,"lat":55.791,"level":"0"}],
          "edges":[{"id":0,"from":0,"to":1,"lengthM":6,"status":"UNKNOWN","walkAllowed":true,
          "forward":true,"backward":true,"kind":"footway","osmType":"way","osmId":3,"reasons":[]}]}
          """
              .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    Path output = report.resolve("generated");
    TileExport.main(new String[] {report.toString(), output.toString()});
    var server = new ReportServer(report);
    var engine = new RasterAnalysisEngine(server.graph, server.entrances);
    var renderer = new AnalysisTileRenderer(server.graph, server.entrances);
    Path dir = output.resolve(RasterTileService.fingerprint(report));
    var pixel = WebMercator.pixel(49.111, 55.791, 16);
    int x = (int) pixel.x / 256, y = (int) pixel.y / 256;
    try (var pack = new PackedTiles(dir)) {
      for (Profile profile : Profile.values()) {
        for (boolean transit : new boolean[] {false, true}) {
          var original =
              renderer.connectivity(engine.network(profile, transit), profile, transit, 16, x, y);
          assertArrayEquals(
              original,
              pack.png(transit ? "connectivity_transit" : "connectivity", profile, 16, x, y, 64));
        }
        if (profile != Profile.WALK)
          for (int size : new int[] {32, 64, 128}) {
            var metrics = engine.computeTile(profile, 16, x, y, size, null);
            for (String layer : new String[] {"elbow_walk", "elbow_air"}) {
              assertArrayEquals(
                  renderer.elbow(metrics, layer), pack.png(layer, profile, 16, x, y, size));
            }
          }
      }
      assertArrayEquals(
          Files.readAllBytes(dir.resolve("blank.png")),
          pack.png("connectivity", Profile.WALK, 16, 0, 0, 64));
    }
    Files.delete(dir.resolve("STRICT-64.zip"));
    assertThrows(java.io.IOException.class, () -> new PackedTiles(dir));
  }
}
