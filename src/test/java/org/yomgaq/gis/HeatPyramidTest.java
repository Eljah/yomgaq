package org.yomgaq.gis;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class HeatPyramidTest {
  @Test
  void transparentSamplesPreserveColourAndReduceOpacity() {
    var pixels = new int[65536];
    pixels[257] = 0xff993377;
    assertEquals(0x40993377, HeatPyramid.average(pixels, 0));
    pixels[1] = 0xff993377;
    assertEquals(0x80993377, HeatPyramid.average(pixels, 0));
  }

  @Test
  void pngPreservesAllBytes() throws Exception {
    var pixels = new java.util.Random(12345).ints(65536).toArray();
    var image = ImageIO.read(new ByteArrayInputStream(HeatPyramid.png(pixels)));
    assertArrayEquals(pixels, image.getRGB(0, 0, 256, 256, null, 0, 256));
  }

  @Test
  void influenceCrossesTileBoundaryAndGapsCoexistWithDetours() throws Exception {
    var stats =
        StaticMap.JSON.readTree(
            """
            {"POTENTIAL":{"orderedPairs":10,"walkingReachablePairs":8,"accessibilityGapPairs":2,
             "meanDisabilityToWalk":1.25,"meanDisabilityToAir":2.0,"accessibleReachablePairs":6}}
            """);
    var point = new HeatPyramid.Source(256, 10.5, stats);
    var left = new HeatPyramid.Field();
    var right = new HeatPyramid.Field();
    left.add(point, new HeatPyramid.Cell(0, 0), 5, "POTENTIAL", false);
    right.add(point, new HeatPyramid.Cell(1, 0), 5, "POTENTIAL", false);
    int i = 10 * 256;
    assertEquals(1.25, right.sum[i] / right.a[i], 1e-12);
    assertEquals(.25, right.gap[i] / right.b[i], 1e-12);
    assertEquals(left.render(0)[i + 255], right.render(0)[i]);
    assertEquals(38, right.render(1)[i] >>> 24);
    assertEquals(0, right.render(1)[i + 6]);
    assertNull(right.render(2));
    var air = new HeatPyramid.Field();
    air.add(point, new HeatPyramid.Cell(1, 0), 5, "POTENTIAL", true);
    assertEquals(.4, air.gap[i] / air.b[i], 1e-12);
  }
}
