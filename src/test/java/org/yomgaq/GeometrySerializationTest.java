package org.yomgaq;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.io.WKTReader;
import org.yomgaq.geo.Geo;
import static org.junit.jupiter.api.Assertions.*;

class GeometrySerializationTest {
    @Test void boundaryTangencyAndCrossingSerializeAsGeometryObjects() throws Exception {
        // The city clip can return a line plus a disconnected point touching its boundary.
        WKTReader reader=new WKTReader(Geo.GF);
        Geometry boundary=reader.read("POLYGON ((0 0, 10 0, 10 10, 0 10, 0 0))");
        Geometry road=reader.read("LINESTRING (-1 1, 0 0, -1 -1, 5 -1, 5 11)");
        Geometry clipped=road.intersection(boundary);
        assertEquals("GeometryCollection",clipped.getGeometryType());
        Map<String,Object> json=Geo.json(clipped);
        List<?> geometries=(List<?>)json.get("geometries");
        assertEquals(2,geometries.size());
        Set<String> types=new HashSet<>();
        for(Object child:geometries){assertInstanceOf(Map.class,child,"GeoJSON GeometryCollection children must be geometry objects");Map<?,?> object=(Map<?,?>)child;types.add((String)object.get("type"));assertTrue(object.containsKey("coordinates"));}
        assertEquals(Set.of("Point","LineString"),types);
    }
}
