package org.yomgaq.analysis;

import java.util.*;
import org.locationtech.jts.geom.*;
import org.yomgaq.geo.*;
import org.yomgaq.graph.*;
import org.yomgaq.osm.OsmData;

/** Static route topology; does not invent timetables, low-floor vehicles or accessible taxis. */
public final class Transit {
    public record Stop(String id,double lon,double lat,int vertex,Status status,String connection,Map<String,String> tags){}
    public final Map<String,Stop> stops=new LinkedHashMap<>();
    public final List<Map<String,Object>> features=new ArrayList<>();
    public final Map<String,Long> diagnostics=new TreeMap<>();
    public int routes,vehicleConfirmedRoutes;
    private final GraphBuilder builder;
    private final AccessibilityPolicy policy;
    private final OsmData data;
    private final Boundary city;
    private final List<Runnable> deferred=new ArrayList<>();
    public Transit(OsmData data,Boundary city,GraphBuilder builder,AccessibilityPolicy policy){this.data=data;this.city=city;this.builder=builder;this.policy=policy;}
    public void prepare(){
        List<OsmData.Relation> rs=new ArrayList<>(data.relations.values());rs.sort(Comparator.comparingLong(OsmData.Relation::id));
        for(OsmData.Relation r:rs){
            if(!r.tags().getOrDefault("type","").equals("route")||!Set.of("bus","trolleybus","tram","subway","light_rail","train").contains(r.tags().getOrDefault("route","")))continue;
            List<OsmData.Member> platforms=new ArrayList<>();
            for(OsmData.Member member:r.members())if(member.role().startsWith("platform"))platforms.add(member);
            // Legacy curb-side bus_stop nodes can be legitimate boarding locations; stop_position is never used as one.
            if(platforms.isEmpty())for(OsmData.Member member:r.members())if(member.type().equals("node")){
                OsmData.Node n=data.nodes.get(member.ref());
                if(n!=null&&n.tags().getOrDefault("highway","").equals("bus_stop")&&!n.tags().getOrDefault("public_transport","").equals("stop_position"))platforms.add(member);
            }
            if(platforms.size()<2){add("TRANSIT_ROUTE_WITHOUT_ORDERED_BOARDING_PLATFORMS");continue;}
            List<Stop> ordered=new ArrayList<>();List<String> roles=new ArrayList<>();boolean hasCity=false;
            for(OsmData.Member member:platforms){Stop s=stop(member);ordered.add(s);roles.add(member.role());if(s!=null)hasCity=true;}
            if(!hasCity)continue;routes++;
            Status vehicle=switch(r.tags().getOrDefault("wheelchair","")){case "yes","designated"->Status.CONFIRMED;case "no"->Status.BLOCKED;case "limited"->Status.LIMITED;default->Status.UNKNOWN;};
            if(vehicle==Status.CONFIRMED)vehicleConfirmedRoutes++;else add("TRANSIT_VEHICLE_ACCESSIBILITY_"+vehicle);
            if(!r.tags().getOrDefault("public_transport:version","").equals("2")){vehicle=Status.worst(vehicle,Status.UNKNOWN);add("TRANSIT_PLATFORM_ORDER_UNCONFIRMED");}
            String name=r.tags().getOrDefault("name",r.tags().getOrDefault("ref","Маршрут "+r.id()));
            Status usableVehicle=vehicle;deferred.add(()->addRoute(r,ordered,roles,usableVehicle,name));
        }
    }
    public void finish(){for(Runnable task:deferred)task.run();deferred.clear();}
    private void addRoute(OsmData.Relation r,List<Stop> stops,List<String> roles,Status vehicle,String name){
        Graph graph=builder.graph;int previous=-1;Stop prior=null;
        for(int i=0;i<stops.size();i++){
            Stop s=stops.get(i);
            // A missing/out-of-city platform breaks the modeled trip; no teleport through an omitted station.
            if(s==null){previous=-1;prior=null;continue;}
            int onboard=graph.synthetic(s.lon,s.lat,"vehicle:"+r.id());
            Status boarding=Status.worst(vehicle,s.status);
            List<String> reasons=new ArrayList<>();if(vehicle!=Status.CONFIRMED)reasons.add("VEHICLE_ACCESSIBILITY_"+vehicle);if(s.status!=Status.CONFIRMED)reasons.add("BOARDING_ACCESSIBILITY_"+s.status);
            String role=roles.get(i);
            if(!role.endsWith("exit_only"))graph.edge(s.vertex,onboard,0,boarding,true,true,false,"transit","relation",r.id(),reasons);
            if(!role.endsWith("entry_only"))graph.edge(onboard,s.vertex,0,boarding,true,true,false,"transit","relation",r.id(),reasons);
            if(previous>=0){
                double length=Geo.distance(prior.lon,prior.lat,s.lon,s.lat);
                graph.edge(previous,onboard,length,vehicle,true,true,false,"transit","relation",r.id(),List.of("STATIC_TRANSIT_NO_TIMETABLE","RIDE_DISTANCE_STRAIGHT_LINE_ESTIMATE"));
                features.add(Geo.feature(Geo.line(new Coordinate(prior.lon,prior.lat),new Coordinate(s.lon,s.lat)),Map.of("name",name,"status",vehicle.name(),"osmId",r.id(),"kind","transit","direction","forward","reasons",List.of("Расписание не подключено; линия между остановками условная"))));
            }
            previous=onboard;prior=s;
        }
    }
    private Stop stop(OsmData.Member m){
        String key=m.type()+":"+m.ref();if(stops.containsKey(key))return stops.get(key);
        Map<String,String> tags;double lon,lat;long graphNode=m.ref();
        if(m.type().equals("node")){
            OsmData.Node n=data.nodes.get(m.ref());if(n==null)return null;
            if(n.tags().getOrDefault("public_transport","").equals("stop_position")){add("STOP_POSITION_IS_NOT_BOARDING_PLATFORM");return null;}
            lon=n.lon();lat=n.lat();tags=n.tags();
        }else if(m.type().equals("way")){
            OsmData.Way w=data.ways.get(m.ref());if(w==null)return null;tags=w.tags();
            OsmData.Node chosen=null;
            for(long id:w.nodes()){OsmData.Node n=data.nodes.get(id);if(n!=null){if(chosen==null)chosen=n;if(builder.graph.find(id,GraphBuilder.level(tags))!=null){chosen=n;break;}}}
            if(chosen==null)return null;lon=chosen.lon();lat=chosen.lat();graphNode=chosen.id();
        }else{add("PLATFORM_RELATION_NOT_MODELED");return null;}
        if(!city.contains(lon,lat))return null;
        AccessibilityPolicy.Decision d=policy.platform(tags);
        GraphBuilder.Attachment attachment=builder.attach(graphNode,lon,lat,GraphBuilder.level(tags),d.status(),"platform_connection",m.type(),m.ref(),d.reasons());
        Stop result=new Stop(key,lon,lat,attachment.vertex(),d.status(),attachment.connection(),tags);stops.put(key,result);
        features.add(Geo.feature(Geo.point(lon,lat),Map.of("id",key,"name",tags.getOrDefault("name","Платформа"),"status",d.status().name(),"connection",attachment.connection(),"kind","platform","reasons",attachment.reasons())));
        return result;
    }
    private void add(String s){diagnostics.merge(s,1L,Long::sum);}
}
