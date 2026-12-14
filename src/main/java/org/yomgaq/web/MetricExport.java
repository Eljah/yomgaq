package org.yomgaq.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.yomgaq.gis.*;

public final class MetricExport {
  public static void main(String[] args) throws Exception {
    var dir = Path.of(args[0]);
    var report = new ReportServer(dir);
    var engine = new RasterAnalysisEngine(report.graph, report.entrances);
    var pool = new ForkJoinPool(Math.min(5, Runtime.getRuntime().availableProcessors()));
    try {
      var points = pool.submit(engine::metricPoints).get();
      var result =
          Map.of(
              "dataset",
              RasterTileService.fingerprint(dir),
              "radiusMeters",
              RasterAnalysisEngine.RADIUS_M,
              "points",
              points);
      try (var out = new java.util.zip.GZIPOutputStream(Files.newOutputStream(Path.of(args[1])))) {
        new ObjectMapper().writeValue(out, result);
      }
      System.out.println(points.size() + " points");
    } finally {
      pool.shutdown();
    }
  }
}
