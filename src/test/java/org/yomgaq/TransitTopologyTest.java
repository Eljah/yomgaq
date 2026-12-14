package org.yomgaq;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Envelope;
import org.yomgaq.analysis.Transit;
import org.yomgaq.geo.*;
import org.yomgaq.graph.*;
import org.yomgaq.osm.OsmData;
import static org.junit.jupiter.api.Assertions.*;
import static org.yomgaq.graph.Status.Profile;

class TransitTopologyTest {
    private static Graph graph(String vehicleWheelchair,String firstRole,boolean secondIsStopPosition,boolean blockedApproach){
        OsmData d=new OsmData();
        d.nodes.put(1,new OsmData.Node(1,55.8,49.1,Map.of()));
        d.nodes.put(2,new OsmData.Node(2,55.8,49.101,Map.of("public_transport","platform","wheelchair","yes")));
        d.nodes.put(3,new OsmData.Node(3,55.8,49.2,Map.of("public_transport",secondIsStopPosition?"stop_position":"platform","wheelchair","yes")));
        d.nodes.put(4,new OsmData.Node(4,55.8,49.201,Map.of()));
        d.ways.put(10,new OsmData.Way(10,new long[]{1,2},blockedApproach?Map.of("highway","steps"):Map.of("highway","footway","wheelchair","yes")));
        d.ways.put(11,new OsmData.Way(11,new long[]{3,4},Map.of("highway","footway","wheelchair","yes")));
        Map<String,String> tags=new HashMap<>(Map.of("type","route","route","bus","public_transport:version","2"));if(vehicleWheelchair!=null)tags.put("wheelchair",vehicleWheelchair);
        d.relations.put(50,new OsmData.Relation(50,List.of(new OsmData.Member("node",2,firstRole),new OsmData.Member("node",3,"platform")),tags));
        Boundary city=new Boundary(1,"Test",Geo.GF.toGeometry(new Envelope(49,49.3,55.7,55.9)));
        AccessibilityPolicy policy=new AccessibilityPolicy(new PolicyConfig(),Map.of(),Instant.parse("2026-12-14T00:00:00Z"));GraphBuilder builder=new GraphBuilder(d,city.geometry(),policy,new PolicyConfig());builder.build(List.of());
        Transit transit=new Transit(d,city,builder,policy);transit.prepare();builder.finishAttachments();transit.finish();return builder.graph;
    }
    @Test void accessibleBusConnectsIslandsOnlyInItsDirectionAndWhenOptedIn(){
        Graph g=graph("yes","platform",false,false);int a=g.find(1,"0"),b=g.find(4,"0");
        assertNull(g.route(a,b,Profile.STRICT,false,1e6));assertNotNull(g.route(a,b,Profile.STRICT,true,1e6));assertNull(g.route(b,a,Profile.STRICT,true,1e6));
        assertNotEquals(g.components(Profile.STRICT,true)[a],g.components(Profile.STRICT,true)[b],"A one-way service is not a mutual inclusive connection");
    }
    @Test void unknownVehicleDoesNotBecomeConfirmedBecauseStopsAreAccessible(){
        Graph g=graph(null,"platform",false,false);assertNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.STRICT,true,1e6));assertNotNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.POTENTIAL,true,1e6));
    }
    @Test void accessibleVehicleCannotOvercomeInaccessibleApproach(){
        Graph g=graph("yes","platform",false,true);assertNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.POTENTIAL,true,1e6));assertNotNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.WALK,true,1e6));
    }
    @Test void stopPositionOnRoadIsNeverUsedAsBoardingPlatform(){
        Graph g=graph("yes","platform",true,false);assertNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.POTENTIAL,true,1e6));
    }
    @Test void exitOnlyPlatformDoesNotPermitBoarding(){
        Graph g=graph("yes","platform_exit_only",false,false);assertNull(g.route(g.find(1,"0"),g.find(4,"0"),Profile.STRICT,true,1e6));
    }
}
