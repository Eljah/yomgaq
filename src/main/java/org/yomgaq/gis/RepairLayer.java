package org.yomgaq.gis;

import com.fasterxml.jackson.databind.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import org.locationtech.jts.geom.Envelope;

final class RepairLayer {
  static JsonNode read(Path dir) throws IOException {
    Path local = dir.resolve("repair-priority.json");
    Path file = Files.isRegularFile(local) ? local : Path.of("examples/kazan/repair-priority.json");
    if (!Files.isRegularFile(file)
        || !Files.isRegularFile(dir.resolve("graph.json.gz"))
        || !Files.isRegularFile(dir.resolve("entrance-index.json"))
        || !Files.isRegularFile(dir.resolve("summary.json"))) return null;
    var data = new ObjectMapper().readTree(file.toFile());
    if (data.has("cellMeters")
        || (data.has("radiusMeters")
            && data.path("radiusMeters").asInt() != RasterAnalysisEngine.RADIUS_M)) {
      if (!file.equals(local)) return null;
      Path fallback = Path.of("examples/kazan/repair-priority.json");
      if (!Files.isRegularFile(fallback)) return null;
      data = new ObjectMapper().readTree(fallback.toFile());
      if (data.path("radiusMeters").asInt() != RasterAnalysisEngine.RADIUS_M) return null;
    }
    return data.path("dataset").asText().equals(RasterTileService.fingerprint(dir))
            && data.path("points").isArray()
        ? data
        : null;
  }

  static byte[] render(JsonNode data, Envelope bounds, int w, int h, boolean transparent)
      throws IOException {
    var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = RasterDrawing.graphics(image);
    try {
      if (!transparent) {
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
      }
      var points = data.get("points");
      for (int i = points.size() - 1; i >= 0; i--) {
        var p = points.get(i);
        var m = WebMercator.project(p.get("lon").asDouble(), p.get("lat").asDouble());
        double x = (m.x - bounds.getMinX()) * w / bounds.getWidth(),
            y = (bounds.getMaxY() - m.y) * h / bounds.getHeight();
        if (x < -15 || x > w + 15 || y < -15 || y > h + 15) continue;
        int rank = p.get("rank").asInt();
        boolean bridge = p.get("restored").asLong() > 0;
        int r = bridge ? 5 : rank <= 10 ? 11 : rank <= 50 ? 7 : 4;
        int cx = (int) Math.round(x), cy = (int) Math.round(y);
        g.setColor(new Color(0x26334a));
        g.fillOval(cx - r - 2, cy - r - 2, 2 * r + 4, 2 * r + 4);
        g.setColor(Color.WHITE);
        g.fillOval(cx - r - 1, cy - r - 1, 2 * r + 2, 2 * r + 2);
        g.setColor(
            new Color(
                bridge ? 0x2362ce : rank <= 10 ? 0xab1252 : rank <= 50 ? 0xe96219 : 0xf8be35));
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        if (rank <= 10 && !bridge) {
          g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
          g.setColor(Color.WHITE);
          String s = Integer.toString(rank);
          g.drawString(s, cx - g.getFontMetrics().stringWidth(s) / 2, cy + 4);
        }
      }
    } finally {
      g.dispose();
    }
    return RasterDrawing.png(image);
  }
}
