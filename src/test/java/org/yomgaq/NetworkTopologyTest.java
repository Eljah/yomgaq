package org.yomgaq;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.yomgaq.analysis.Place;
import org.yomgaq.geo.*;
import org.yomgaq.graph.*;
import org.yomgaq.osm.OsmData;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.yomgaq.graph.Status.Profile;

class NetworkTopologyTest {
    private static final Instant NOW=Instant.parse("2026-12-14T06:00:00Z");
    private static final Map<String,String> FOOT=Map.of("highway","footway","wheelchair","yes");
    private static final Geometry CITY=Geo.GF.toGeometry(new Envelope(49,49.3,55.7,55.9));
    private static void node(OsmData d,long id,double lon,double lat,Map<String,String>tags){d.nodes.put(id,new OsmData.Node(id,lat,lon,tags));}
    private static void way(OsmData d,long id,Map<String,String> tags,long... nodes){d.ways.put(id,new OsmData.Way(id,nodes,tags));}
    private static GraphBuilder build(OsmData d){return build(d,Map.of(),List.of());}
    private static GraphBuilder build(OsmData d,Map<String,EquipmentObservation> observations,List<Place.Building> buildings){GraphBuilder b=new GraphBuilder(d,CITY,new AccessibilityPolicy(new PolicyConfig(),observations,NOW),new PolicyConfig());b.build(buildings);return b;}
    @Test void geometricCrossingDoesNotCreateAnIntersection(){
        OsmData d=new OsmData();node(d,1,49.09,55.8,Map.of());node(d,2,49.11,55.8,Map.of());node(d,3,49.10,55.79,Map.of());node(d,4,49.10,55.81,Map.of());way(d,100,FOOT,1,2);way(d,101,FOOT,3,4);
        Graph g=build(d).graph;assertNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.STRICT,false,Double.POSITIVE_INFINITY));
    }
    @Test void originalSharedOsmIdConnectsTheWays(){
        OsmData d=new OsmData();node(d,1,49.09,55.8,Map.of());node(d,2,49.1,55.8,Map.of());node(d,3,49.1,55.81,Map.of());way(d,100,FOOT,1,2);way(d,101,FOOT,2,3);
        Graph g=build(d).graph;assertNotNull(g.route(g.find(1,"0"),g.find(3,"0"),Profile.STRICT,false,Double.POSITIVE_INFINITY));
    }
    @Test void twoInferredEntrancesSplitOneLongEdgeAndNeverBecomeConfirmed(){
        OsmData d=new OsmData();node(d,1,49.10,55.8,Map.of());node(d,2,49.104,55.8,Map.of());way(d,100,FOOT,1,2);GraphBuilder b=build(d);
        var a=b.attach(101,49.101,55.80004,"0",Status.CONFIRMED,"entrance_connection","node",101,List.of());
        var c=b.attach(102,49.103,55.80004,"0",Status.CONFIRMED,"entrance_connection","node",102,List.of());b.finishAttachments();
        assertEquals("INFERRED",a.connection());assertNull(b.graph.route(a.vertex(),c.vertex(),Profile.STRICT,false,10000));
        Graph.Route r=b.graph.route(a.vertex(),c.vertex(),Profile.POTENTIAL,false,10000);assertNotNull(r);
        double expected=Geo.distance(49.101,55.8,49.103,55.8)+2*Geo.distance(49.101,55.8,49.101,55.80004);
        assertEquals(expected,r.distanceM(),.2,"Nearest segments must be split, not rounded to endpoints");
    }
    @Test void distantLockedGateDoesNotBlockThePartBeforeTheGate(){
        OsmData d=new OsmData();node(d,1,49.10,55.8,Map.of());node(d,2,49.104,55.8,Map.of("barrier","gate","locked","yes"));way(d,100,FOOT,1,2);GraphBuilder b=build(d);
        var e=b.attach(101,49.101,55.80004,"0",Status.CONFIRMED,"entrance_connection","node",101,List.of());b.finishAttachments();
        assertNotNull(b.graph.route(b.graph.find(1,"0"),e.vertex(),Profile.POTENTIAL,false,10000));
        assertNull(b.graph.route(e.vertex(),b.graph.find(2,"0"),Profile.WALK,false,10000));
    }
    @Test void connectorCannotPassThroughBuilding(){
        OsmData d=new OsmData();node(d,1,49.1,55.80006,Map.of());node(d,2,49.104,55.80006,Map.of());way(d,100,FOOT,1,2);
        Geometry wall=Geo.GF.toGeometry(new Envelope(49.099,49.105,55.80002,55.80004));Place.Building building=new Place.Building("way:999",wall,Geo.project(wall),Map.of("building","yes"));
        GraphBuilder b=build(d,Map.of(),List.of(building));var e=b.attach(101,49.102,55.8,"0",Status.CONFIRMED,"entrance_connection","node",101,List.of());
        assertEquals("UNCONNECTED",e.connection());assertTrue(e.reasons().contains("CONNECTOR_CROSSES_BUILDING"));
    }
    @Test void elevatorNeedsFreshOperationalEvidenceAndSeparateFloorVertices(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.101,55.8,Map.of("highway","elevator","wheelchair","yes","level","0;1"));node(d,3,49.102,55.8,Map.of());
        way(d,100,Map.of("highway","footway","wheelchair","yes","level","0"),1,2);way(d,101,Map.of("highway","footway","wheelchair","yes","level","1"),2,3);
        Graph uncertain=build(d).graph;assertNotEquals(uncertain.find(2,"0"),uncertain.find(2,"1"));assertNull(uncertain.route(uncertain.find(1,"0"),uncertain.find(3,"1"),Profile.STRICT,false,10000));assertNotNull(uncertain.route(uncertain.find(1,"0"),uncertain.find(3,"1"),Profile.POTENTIAL,false,10000));
        EquipmentObservation report=new EquipmentObservation("node",2,"working",NOW.minusSeconds(60),NOW.plusSeconds(300),"Fixture inspection",true,"");
        Graph confirmed=build(d,Map.of(report.key(),report),List.of()).graph;assertNotNull(confirmed.route(confirmed.find(1,"0"),confirmed.find(3,"1"),Profile.STRICT,false,10000));
        EquipmentObservation broken=new EquipmentObservation("node",2,"out_of_service",NOW.minusSeconds(60),NOW.plusSeconds(300),"Fixture inspection",true,"");
        Graph blocked=build(d,Map.of(broken.key(),broken),List.of()).graph;assertNull(blocked.route(blocked.find(1,"0"),blocked.find(3,"1"),Profile.POTENTIAL,false,10000));
    }
    @Test void equivalentNumericLevelsHaveOneVertex(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.101,55.8,Map.of());node(d,3,49.102,55.8,Map.of());way(d,100,Map.of("highway","footway","wheelchair","yes","level","0.0"),1,2);way(d,101,FOOT,2,3);Graph g=build(d).graph;
        assertNotNull(g.route(g.find(1,"0"),g.find(3,"0"),Profile.STRICT,false,10000));
    }
    @Test void stepsConnectExplicitLevelsOnlyForWalking(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.101,55.8,Map.of());node(d,3,49.102,55.8,Map.of());node(d,4,49.103,55.8,Map.of());
        way(d,100,FOOT,1,2);way(d,101,Map.of("highway","steps","level","0;1"),2,3);way(d,102,Map.of("highway","footway","wheelchair","yes","level","1"),3,4);
        Graph g=build(d).graph;assertNotNull(g.route(g.find(1,"0"),g.find(4,"1"),Profile.WALK,false,10000));assertNull(g.route(g.find(1,"0"),g.find(4,"1"),Profile.POTENTIAL,false,10000));
    }
    @Test void explicitDirectionalFootRestrictionIsRespectedInPotentialGraph(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.101,55.8,Map.of());way(d,100,Map.of("highway","footway","wheelchair","yes","foot:backward","no"),1,2);Graph g=build(d).graph;
        assertNotNull(g.route(g.find(1,"0"),g.find(2,"0"),Profile.POTENTIAL,false,10000));assertNull(g.route(g.find(2,"0"),g.find(1,"0"),Profile.POTENTIAL,false,10000));
        int[] components=g.components(Profile.POTENTIAL,false);assertNotEquals(components[g.find(1,"0")],components[g.find(2,"0")]);
    }
    @Test void sidewalkTagDoesNotInventCrossStreetConnectivity(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.101,55.8,Map.of());way(d,100,Map.of("highway","primary","sidewalk","both"),1,2);GraphBuilder b=build(d);
        assertEquals(0,b.graph.edges.size());assertEquals(1L,b.diagnostics.get("SIDEWALK_WITHOUT_SEPARATE_GEOMETRY"));
    }
    @Test void residentCanReachPrivateDestinationWithoutOpeningPrivateThroughRoads(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of("entrance","staircase","access","private","wheelchair","yes"));node(d,2,49.101,55.8,Map.of());node(d,3,49.102,55.8,Map.of());
        way(d,100,FOOT,1,2);way(d,101,Map.of("highway","footway","access","private","wheelchair","yes"),2,3);GraphBuilder b=build(d);
        var a=b.attach(1,49.1,55.8,"0",Status.CONFIRMED,"entrance_connection","node",1,List.of());assertNotNull(b.graph.route(a.vertex(),b.graph.find(2,"0"),Profile.STRICT,false,10000));assertNull(b.graph.find(3,"0"));
    }
    @Test void lockedUnmappedEntranceIsNotUsableEvenInWalkingBaseline(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.104,55.8,Map.of());node(d,3,49.102,55.80004,Map.of("entrance","yes","locked","yes"));way(d,100,FOOT,1,2);GraphBuilder b=build(d);
        var a=b.attach(3,49.102,55.80004,"0",Status.BLOCKED,"entrance_connection","node",3,List.of());b.finishAttachments();assertNull(b.graph.route(a.vertex(),b.graph.find(1,"0"),Profile.WALK,false,10000));
    }
    @Test void privateDestinationPermissionNeverCreatesAThroughPassageEvenAfterSplitting(){
        OsmData d=new OsmData();node(d,1,49.1,55.8,Map.of());node(d,2,49.102,55.8,Map.of("entrance","yes","access","private","wheelchair","yes"));node(d,3,49.104,55.8,Map.of());way(d,100,FOOT,1,2,3);GraphBuilder b=build(d);
        assertEquals(1L,b.diagnostics.get("AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY"));
        assertNull(b.graph.route(b.graph.find(1,"0"),b.graph.find(3,"0"),Profile.WALK,false,10000));
        var near=b.attach(1001,49.101,55.80004,"0",Status.CONFIRMED,"entrance_connection","node",1001,List.of());b.finishAttachments();
        assertNotNull(b.graph.route(b.graph.find(1,"0"),near.vertex(),Profile.POTENTIAL,false,10000),"The public part before the private portal remains usable");
        assertNull(b.graph.route(near.vertex(),b.graph.find(3,"0"),Profile.POTENTIAL,false,10000));
        assertNull(b.graph.route(near.vertex(),b.graph.find(3,"0"),Profile.WALK,false,10000),"Splitting must preserve the private portal barrier");
    }
    @Test void utm39CoordinatesMatchIndependentReferenceAndRoundTrip(){
        Coordinate c=Geo.xy(51,0);assertEquals(500000,c.x,1e-7);assertEquals(0,c.y,1e-7);
        Coordinate k=Geo.xy(49.1221,55.7887),back=Geo.lonLat(k.x,k.y);assertEquals(49.1221,back.x,1e-7);assertEquals(55.7887,back.y,1e-7);
        assertTrue(k.x>380000&&k.x<390000);assertTrue(k.y>6180000&&k.y<6190000);
    }
}
