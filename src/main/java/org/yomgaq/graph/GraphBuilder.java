package org.yomgaq.graph;

import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.prep.*;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.operation.distance.DistanceOp;
import org.yomgaq.osm.OsmData;
import org.yomgaq.geo.Geo;
import org.yomgaq.analysis.Place;

/** No coordinate-based stitching: crossing lines are not automatically connected. */
public final class GraphBuilder {
    public final Graph graph=new Graph();
    public final Map<String,Long> diagnostics=new TreeMap<>();
    public final List<Map<String,Object>> hints=new ArrayList<>();
    private final OsmData data;
    private final AccessibilityPolicy policy;
    private final PolicyConfig config;
    private final Geometry city;
    private final PreparedGeometry cityPrepared;
    private final Map<Long,Set<String>> nodeLevels=new HashMap<>();
    private final Map<Long,Set<String>> adjoiningLevels=new HashMap<>();
    private final STRtree obstacleIndex=new STRtree();
    private STRtree edgeIndex;
    private final List<Pending> pending=new ArrayList<>();
    private final Map<Integer,Evidence> evidence=new HashMap<>();
    private final Set<Integer> ambiguousPrivateEntrances=new HashSet<>();
    private record Evidence(Status base,List<String> reasons,AccessibilityPolicy.Decision from,AccessibilityPolicy.Decision to,boolean fromWalk,boolean toWalk){}
    private record Obstacle(String kind,Geometry geometry){}
    private record Segment(int edge,LineString geometry){}
    private record Pending(int edge,double fraction,int terminal,double lon,double lat,Status status,boolean walkAllowed,String osmType,long osmId,String kind,List<String> reasons){}
    public record Attachment(int vertex,String connection,double distanceM,List<String> reasons){}
    public GraphBuilder(OsmData data,Geometry city,AccessibilityPolicy policy,PolicyConfig config){this.data=data;this.city=city;this.cityPrepared=PreparedGeometryFactory.prepare(city);this.policy=policy;this.config=config;}
    public void count(String reason){diagnostics.merge(reason,1L,Long::sum);}
    public static String level(Map<String,String> tags){String l=tags.getOrDefault("level","0");return normalizeLevel(l.contains(";")?l.split(";")[0]:l);}
    public static String normalizeLevel(String level){try{return new java.math.BigDecimal(level.trim()).stripTrailingZeros().toPlainString();}catch(NumberFormatException ex){return level.trim();}}
    public static boolean footAllowed(Map<String,String> tags){
        String f=tags.getOrDefault("foot","");
        if(Set.of("no","private","use_sidepath").contains(f))return false;
        if(Set.of("yes","designated","official","permissive").contains(f))return true;
        Set<String> restricted=Set.of("no","private","customers","destination","delivery","agricultural","forestry","permit","residents","military","emergency");
        return !restricted.contains(f.isBlank()?tags.getOrDefault("access",""):f);
    }
    public static boolean isPedestrianWay(Map<String,String> t){
        String h=t.getOrDefault("highway","");
        if(Set.of("footway","pedestrian","path","steps","living_street","service","corridor","elevator").contains(h))return true;
        return Set.of("cycleway","track").contains(h)&&Set.of("yes","designated","permissive").contains(t.getOrDefault("foot",""));
    }
    public Graph build(List<Place.Building> buildings){
        for(Place.Building b:buildings)obstacleIndex.insert(b.metric.getEnvelopeInternal(),new Obstacle("BUILDING",b.metric));
        List<OsmData.Way> ways=new ArrayList<>(data.ways.values());ways.sort(Comparator.comparingLong(OsmData.Way::id));
        for(OsmData.Way w:ways)if(isPedestrianWay(w.tags())&&!Set.of("steps","elevator").contains(w.tags().get("highway"))&&!w.tags().getOrDefault("level","").contains(";"))
            for(long id:w.nodes())adjoiningLevels.computeIfAbsent(id,x->new TreeSet<>()).add(level(w.tags()));
        for(OsmData.Way w:ways){
            Map<String,String> t=w.tags();String h=t.getOrDefault("highway","");
            LineString full=Geo.line(data,w);
            if(full!=null){
                if(t.containsKey("barrier")&&!Set.of("no","entrance").contains(t.get("barrier")))addObstacle("BARRIER",full);
                if(!h.isEmpty()&&!isPedestrianWay(t)&&!Set.of("platform","construction","proposed").contains(h))addObstacle("ROAD",full);
                if(t.getOrDefault("natural","").equals("water")||t.containsKey("waterway")){Geometry water=Geo.polygon(data,w);addObstacle("WATER",water==null?full:water);}
            }
            if(!isPedestrianWay(t)){
                if(t.containsKey("sidewalk")&&Set.of("yes","both","left","right").contains(t.get("sidewalk")))count("SIDEWALK_WITHOUT_SEPARATE_GEOMETRY");
                continue;
            }
            if(h.equals("elevator")){count("ELEVATOR_WAY_REQUIRES_EXPLICIT_LEVEL_TOPOLOGY");continue;}
            if(!footAllowed(t)){count("FOOT_ACCESS_RESTRICTED");continue;}
            String lev=level(t);
            boolean transition=h.equals("steps")||t.getOrDefault("level","").contains(";");
            String startLevel=w.nodes().length>0?endpointLevel(w.nodes()[0],t,transition):lev;
            String endLevel=w.nodes().length>0?endpointLevel(w.nodes()[w.nodes().length-1],t,transition):lev;
            AccessibilityPolicy.Decision wd=policy.way(t);
            Status base=wd.status();List<String> wayReasons=new ArrayList<>(wd.reasons());
            if(t.getOrDefault("area","").equals("yes")){base=Status.worst(base,Status.UNKNOWN);wayReasons.add("PEDESTRIAN_AREA_BOUNDARY_ONLY");count("PEDESTRIAN_AREA_BOUNDARY_ONLY");}
            if(t.getOrDefault("level","").contains(";")&&startLevel.equals(endLevel)){base=Status.worst(base,Status.UNKNOWN);wayReasons.add("AMBIGUOUS_WAY_LEVEL");count("AMBIGUOUS_VERTICAL_WAY_TOPOLOGY");}
            String conveying=t.getOrDefault("conveying","");
            String one=t.getOrDefault("oneway:foot",conveying.equals("forward")?"yes":conveying.equals("backward")?"-1":"no");
            boolean forward=!one.equals("-1")&&!Set.of("no","private").contains(t.getOrDefault("foot:forward","")),backward=!Set.of("yes","1","true").contains(one)&&!Set.of("no","private").contains(t.getOrDefault("foot:backward",""));
            for(int i=1;i<w.nodes().length;i++){
                OsmData.Node a=data.nodes.get(w.nodes()[i-1]),b=data.nodes.get(w.nodes()[i]);
                if(a==null||b==null){count("MISSING_WAY_NODE");continue;}
                LineString line=Geo.line(new Coordinate(a.lon(),a.lat()),new Coordinate(b.lon(),b.lat()));
                if(!cityPrepared.intersects(line))continue;
                Geometry clipped=cityPrepared.covers(line)?line:line.intersection(city);
                AccessibilityPolicy.Decision ad=nodeDecision(a),bd=nodeDecision(b);
                for(int k=0;k<clipped.getNumGeometries();k++){
                    Geometry piece=clipped.getGeometryN(k);if(!(piece instanceof LineString ls)||ls.getLength()==0)continue;
                    Coordinate c=ls.getCoordinateN(0),d=ls.getCoordinateN(ls.getNumPoints()-1);
                    String al=explicitNodeLevel(a,startLevel),bl=explicitNodeLevel(b,i==w.nodes().length-1?endLevel:startLevel);
                    int va=vertex(a,b,c,al,bl),vb=vertex(a,b,d,al,bl);
                    double length=Geo.distance(c.x,c.y,d.x,d.y);if(length<.001)continue;
                    long leftId=graph.vertices.get(va).osmNodeId(),rightId=graph.vertices.get(vb).osmNodeId();
                    AccessibilityPolicy.Decision left=leftId==a.id()?ad:leftId==b.id()?bd:new AccessibilityPolicy.Decision(Status.CONFIRMED,List.of());
                    AccessibilityPolicy.Decision right=rightId==b.id()?bd:rightId==a.id()?ad:new AccessibilityPolicy.Decision(Status.CONFIRMED,List.of());
                    boolean leftWalk=leftId==a.id()?footNode(a.tags()):leftId==b.id()?footNode(b.tags()):true;
                    boolean rightWalk=rightId==b.id()?footNode(b.tags()):rightId==a.id()?footNode(a.tags()):true;
                    Status status=Status.worst(base,Status.worst(left.status(),right.status()));
                    LinkedHashSet<String> reasons=new LinkedHashSet<>(wayReasons);reasons.addAll(left.reasons());reasons.addAll(right.reasons());
                    boolean aligned=c.distance(new Coordinate(a.lon(),a.lat()))<=d.distance(new Coordinate(a.lon(),a.lat()));
                    Graph.Edge edge=graph.edge(va,vb,length,status,leftWalk&&rightWalk,aligned?forward:backward,aligned?backward:forward,h,"way",w.id(),new ArrayList<>(reasons));
                    evidence.put(edge.id(),new Evidence(base,List.copyOf(wayReasons),left,right,leftWalk,rightWalk));
                }
            }
        }
        // Node elevator joins floor-specific vertices ONLY through independently checked vertical edges.
        for(OsmData.Node n:data.nodes.values())if(n.tags().getOrDefault("highway","").equals("elevator")&&cityPrepared.covers(Geo.point(n.lon(),n.lat()))){
            Set<String> levels=new TreeSet<>(nodeLevels.getOrDefault(n.id(),Set.of()));
            String listed=n.tags().get("level");if(listed!=null)for(String s:listed.split(";"))if(!s.isBlank())levels.add(normalizeLevel(s));
            if(levels.size()<2){count("ELEVATOR_LEVELS_UNMAPPED");continue;}
            AccessibilityPolicy.Decision decision=policy.elevator("node",n.id(),n.tags());
            List<String> ordered=new ArrayList<>(levels);ordered.sort(Comparator.comparingDouble(GraphBuilder::levelNumber));
            for(int i=1;i<ordered.size();i++){
                String a=ordered.get(i-1),b=ordered.get(i);int va=graph.vertex(n.id(),n.lon(),n.lat(),a),vb=graph.vertex(n.id(),n.lon(),n.lat(),b);
                graph.edge(va,vb,Math.max(3,Math.abs(levelNumber(b)-levelNumber(a))*3),decision.status(),decision.status()!=Status.BLOCKED,true,true,"elevator","node",n.id(),decision.reasons());
            }
        }
        guardPrivateEntranceTransit();obstacleIndex.build();indexEdges();return graph;
    }
    /** Permission to use one's destination does not authorize transit through a private portal. */
    private void guardPrivateEntranceTransit(){
        if(!config.destinationAccessAuthorized)return;
        int[] degree=new int[graph.vertices.size()];
        for(Graph.Edge edge:graph.edges){degree[edge.from()]++;if(edge.to()!=edge.from())degree[edge.to()]++;}
        for(Graph.Vertex vertex:graph.vertices){
            OsmData.Node node=data.nodes.get(vertex.osmNodeId());if(node==null||degree[vertex.id()]<=1)continue;
            Map<String,String> tags=node.tags();String access=tags.getOrDefault("foot","");if(access.isBlank())access=tags.getOrDefault("access","");
            if(tags.containsKey("entrance")&&!tags.get("entrance").equals("no")&&Set.of("private","residents","customers","destination").contains(access)){
                ambiguousPrivateEntrances.add(vertex.id());count("AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY");
            }
        }
        for(int id=0;id<graph.edges.size();id++){
            Graph.Edge edge=graph.edges.get(id);boolean left=ambiguousPrivateEntrances.contains(edge.from()),right=ambiguousPrivateEntrances.contains(edge.to());if(!left&&!right)continue;
            List<String> reasons=new ArrayList<>(edge.reasons());reasons.add("AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY");
            graph.edges.set(id,new Graph.Edge(id,edge.from(),edge.to(),edge.lengthM(),Status.BLOCKED,false,edge.forward(),edge.backward(),edge.kind(),edge.osmType(),edge.osmId(),reasons));
            Evidence old=evidence.get(id);
            if(old!=null)evidence.put(id,new Evidence(old.base,old.reasons,left?privateBarrier(old.from):old.from,right?privateBarrier(old.to):old.to,!left&&old.fromWalk,!right&&old.toWalk));
        }
    }
    private static AccessibilityPolicy.Decision privateBarrier(AccessibilityPolicy.Decision original){
        List<String> reasons=new ArrayList<>(original.reasons());reasons.add("AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY");return new AccessibilityPolicy.Decision(Status.BLOCKED,reasons);
    }
    private static double levelNumber(String s){try{return Double.parseDouble(s);}catch(NumberFormatException e){return 0;}}
    private String endpointLevel(long id,Map<String,String> wayTags,boolean transition){
        OsmData.Node n=data.nodes.get(id);if(n!=null&&n.tags().containsKey("level")&&!n.tags().get("level").contains(";"))return level(n.tags());
        if(transition){Set<String> adjacent=adjoiningLevels.getOrDefault(id,Set.of());if(adjacent.size()==1)return adjacent.iterator().next();}
        return level(wayTags);
    }
    private static String explicitNodeLevel(OsmData.Node n,String fallback){return n.tags().containsKey("level")&&!n.tags().get("level").contains(";")?level(n.tags()):fallback;}
    private AccessibilityPolicy.Decision nodeDecision(OsmData.Node node){return node.tags().getOrDefault("highway","").equals("elevator")?policy.elevator("node",node.id(),node.tags()):policy.node(node.tags());}
    private boolean footNode(Map<String,String> tags){
        Map<String,String> permission=tags;
        if(config.destinationAccessAuthorized&&tags.containsKey("entrance")&&!tags.get("entrance").equals("no")){
            permission=new HashMap<>(tags);for(String key:List.of("access","foot"))if(Set.of("private","residents","customers","destination").contains(permission.getOrDefault(key,"")))permission.remove(key);
        }
        return footAllowed(permission)&&!tags.getOrDefault("locked","").equals("yes")&&!Set.of("no","emergency","exit").contains(tags.getOrDefault("entrance",""))&&!Set.of("wall","fence","retaining_wall","hedge","guard_rail","jersey_barrier").contains(tags.getOrDefault("barrier",""));
    }
    private void addObstacle(String kind,Geometry g){Geometry m=Geo.project(g);obstacleIndex.insert(m.getEnvelopeInternal(),new Obstacle(kind,m));}
    private int vertex(OsmData.Node a,OsmData.Node b,Coordinate c,String aLevel,String bLevel){
        OsmData.Node n=c.distance(new Coordinate(a.lon(),a.lat()))<1e-9?a:c.distance(new Coordinate(b.lon(),b.lat()))<1e-9?b:null;
        String lev=n==b?bLevel:aLevel;
        if(n==null){count("CITY_BOUNDARY_CLIPPED_VERTEX");return graph.synthetic(c.x,c.y,lev);}
        nodeLevels.computeIfAbsent(n.id(),x->new TreeSet<>()).add(lev);
        return graph.vertex(n.id(),c.x,c.y,lev);
    }
    private void indexEdges(){
        edgeIndex=new STRtree();
        for(Graph.Edge e:graph.edges){if(e.kind().equals("elevator"))continue;
            Graph.Vertex a=graph.vertices.get(e.from()),b=graph.vertices.get(e.to());
            if(!a.level().equals(b.level()))continue;
            LineString line=Geo.line(Geo.xy(a.lon(),a.lat()),Geo.xy(b.lon(),b.lat()));
            edgeIndex.insert(line.getEnvelopeInternal(),new Segment(e.id(),line));}
        edgeIndex.build();
    }
    public Attachment attach(long nodeId,double lon,double lat,String lev,Status terminalStatus,String kind,String osmType,long osmId,List<String> reasons){
        Integer direct=graph.find(nodeId,lev);
        int terminal=graph.synthetic(lon,lat,lev);
        boolean terminalWalk=!data.nodes.containsKey(nodeId)||footNode(data.nodes.get(nodeId).tags());
        if(direct!=null){
            boolean ambiguous=ambiguousPrivateEntrances.contains(direct);List<String> attachmentReasons=ambiguous?List.of("AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY"):List.of();
            List<String> edgeReasons=new ArrayList<>(reasons);edgeReasons.addAll(attachmentReasons);
            graph.edge(terminal,direct,0,ambiguous?Status.BLOCKED:terminalStatus,terminalWalk&&!ambiguous,true,true,kind,osmType,osmId,edgeReasons);return new Attachment(terminal,"DIRECT",0,attachmentReasons);
        }
        Point p=Geo.GF.createPoint(Geo.xy(lon,lat));Envelope env=new Envelope(p.getEnvelopeInternal());env.expandBy(config.maxSnapM);
        Segment best=null;Coordinate bestPoint=null;double min=Double.POSITIVE_INFINITY;boolean bestBlocked=true;String rejected="NO_NEARBY_PATH";
        for(Object item:edgeIndex.query(env)){
            Segment s=(Segment)item;Graph.Edge edge=graph.edges.get(s.edge);Graph.Vertex from=graph.vertices.get(edge.from());
            if(!from.level().equals(lev))continue;
            Coordinate q=DistanceOp.nearestPoints(s.geometry,p)[0];double d=q.distance(p.getCoordinate());
            boolean candidateBlocked=edge.status()==Status.BLOCKED;
            if(d>config.maxSnapM||(!bestBlocked&&candidateBlocked)||(candidateBlocked==bestBlocked&&d>=min))continue;
            String blocked=connectorObstacle(p.getCoordinate(),q);
            if(blocked!=null){rejected=blocked;continue;}
            best=s;bestPoint=q;min=d;bestBlocked=candidateBlocked;
        }
        if(best==null){count("UNCONNECTED_"+rejected);return new Attachment(terminal,"UNCONNECTED",0,List.of(rejected));}
        Graph.Edge e=graph.edges.get(best.edge);
        Coordinate start=best.geometry.getCoordinateN(0),end=best.geometry.getCoordinateN(1);
        double fraction=start.distance(bestPoint)/Math.max(1e-9,start.distance(end));
        Coordinate ll=Geo.lonLat(bestPoint.x,bestPoint.y);
        List<String> r=new ArrayList<>(reasons);r.add("INFERRED_CONNECTION_REQUIRES_SURVEY");
        pending.add(new Pending(e.id(),fraction,terminal,ll.x,ll.y,Status.worst(terminalStatus,Status.UNKNOWN),terminalWalk,osmType,osmId,kind,r));
        count("INFERRED_CONNECTION");return new Attachment(terminal,"INFERRED",min,List.of("INFERRED_CONNECTION_REQUIRES_SURVEY"));
    }
    private String connectorObstacle(Coordinate a,Coordinate b){
        if(a.distance(b)<.05)return null;
        LineString line=Geo.line(a,b);
        for(Object raw:obstacleIndex.query(line.getEnvelopeInternal())){
            Obstacle obstacle=(Obstacle)raw;
            if(!obstacle.geometry.intersects(line))continue;
            Geometry overlap;
            try{overlap=obstacle.geometry.intersection(line);}catch(RuntimeException ex){return "UNCERTAIN_OBSTACLE_GEOMETRY";}
            if(obstacle.geometry.getDimension()==2){if(overlap.getLength()>.2)return "CONNECTOR_CROSSES_"+obstacle.kind;}
            else for(Coordinate c:overlap.getCoordinates())if(c.distance(a)>.15&&c.distance(b)>.15)return "CONNECTOR_CROSSES_"+obstacle.kind;
        }
        return null;
    }
    /** Split each touched segment once, so two entrances on one long way have correct distances. */
    public void finishAttachments(){
        Map<Integer,List<Pending>> groups=new TreeMap<>();for(Pending p:pending)groups.computeIfAbsent(p.edge,x->new ArrayList<>()).add(p);
        for(var group:groups.entrySet()){
            Graph.Edge old=graph.edges.get(group.getKey());graph.disabled.set(old.id());List<Pending> list=group.getValue();list.sort(Comparator.comparingDouble(Pending::fraction));
            int last=old.from();double fraction=0;
            for(Pending p:list){
                int split;
                if(p.fraction<1e-8)split=old.from();else if(p.fraction>1-1e-8)split=old.to();else if(Math.abs(p.fraction-fraction)<1e-8)split=last;else split=graph.synthetic(p.lon,p.lat,graph.vertices.get(old.from()).level());
                if(split!=last)splitEdge(old,last,split,Math.max(0,p.fraction-fraction)*old.lengthM());
                Graph.Vertex term=graph.vertices.get(p.terminal);
                graph.edge(p.terminal,split,Geo.distance(term.lon(),term.lat(),p.lon,p.lat),p.status,p.walkAllowed,true,true,p.kind,p.osmType,p.osmId,p.reasons);
                last=split;fraction=p.fraction;
            }
            if(last!=old.to())splitEdge(old,last,old.to(),(1-fraction)*old.lengthM());
        }
        pending.clear();
    }
    private void splitEdge(Graph.Edge old,int from,int to,double length){
        Evidence ev=evidence.get(old.id());Status status=old.status();List<String> reasons=old.reasons();
        boolean walk=old.walkAllowed();
        if(ev!=null){status=ev.base;walk=true;LinkedHashSet<String> rs=new LinkedHashSet<>(ev.reasons);if(from==old.from()){status=Status.worst(status,ev.from.status());rs.addAll(ev.from.reasons());walk&=ev.fromWalk;}if(to==old.to()){status=Status.worst(status,ev.to.status());rs.addAll(ev.to.reasons());walk&=ev.toWalk;}reasons=new ArrayList<>(rs);}
        graph.edge(from,to,length,status,walk,old.forward(),old.backward(),old.kind(),old.osmType(),old.osmId(),reasons);
    }
}
