package org.yomgaq.web;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResidentPriorityTest {
  @Test void sharesConserveEvenWithSharedEntrance() {
    var a = new ResidentPriority.House(101,2,"building:flats");
    var b = new ResidentPriority.House(10,1,"building:flats");
    var result = ResidentPriority.split(Map.of("1",Set.of("a"),"2",Set.of("a","b"),
        "3",Set.of()),Map.of("a",a,"b",b));
    assertEquals(Map.of("1",50.5,"2",60.5),result);
  }

  @Test void weightOnlyOrigins() {
    var t=new ResidentPriority.Totals();
    t.add(30,1,0,2,1.25);
    t.add(0,1,2,2,1.25);
    t.add(4,0,3,0,0);
    assertEquals(4.5,t.gain/5);
    assertEquals(12,t.restored);
    assertEquals(30,t.weights);
    assertEquals(2,t.count);
  }

  @Test void codificatorRejectsConflictsAndOutsidePoints(@TempDir Path dir) throws Exception {
    var geo=Files.writeString(dir.resolve("houses.json"),"""
      {"features":[{"properties":{"id":"a"},"geometry":{"type":"Polygon",
       "coordinates":[[[0,0],[0,2],[2,2],[2,0],[0,0]]]}}]}
      """);
    String row="{\"lat\":1,\"lon\":1,\"flats\":10}";
    var file=Files.writeString(dir.resolve("cache.json"),"["+row+","+row+",{\"lat\":3,\"lon\":1,\"flats\":9}]");
    assertEquals(Map.of("a",10),ResidentPriority.importCache(file,geo));
    Files.writeString(file,"["+row+","+row.replace("10","20")+"]");
    assertTrue(ResidentPriority.importCache(file,geo).isEmpty());
  }
}
