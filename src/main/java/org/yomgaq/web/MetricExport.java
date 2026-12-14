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
      var cells = pool.submit(engine::metricCells).get();
      var result =
          Map.of(
              "dataset",
              RasterTileService.fingerprint(dir),
              "stepMeters",
              MetricGrid.STEP,
              "cells",
              cells);
      new ObjectMapper().writeValue(Path.of(args[1]).toFile(), result);
      System.out.println(cells.size() + " cells");
    } finally {
      pool.shutdown();
    }
  }
}
