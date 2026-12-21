package org.yomgaq.urmanrun;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.util.AffineTransformation;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.operation.union.UnaryUnionOp;
import org.locationtech.jts.operation.distance.DistanceOp;
import org.yomgaq.analysis.*;
import org.yomgaq.geo.*;
import org.yomgaq.graph.*;
import org.yomgaq.osm.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.security.MessageDigest;

/** Three rail-crossing counterfactuals on one immutable YOMGAQ WALK graph. */
public final class LebyazhyeRun {
 static final ObjectMapper J=new ObjectMapper();
 static final long TUNNEL=1419107799L, OLD_A=1418664679L, OLD_B=40438252L;
 static final double MAX=10000, LAT=55.8,LON=49.1,DY=250/111320.0,DX=250/(111320.0*Math.cos(Math.toRadians(LAT)));
 static final String[] MODES={"now","old","none"};
 static record Origin(int v,double weight,boolean catalog,boolean inferred){}
 static record Catalog(int flats,Geometry geom){}
 static record Start(int vertex,int entrance,double distance){}
 static record Entrance(double lon,double lat,int edge,Set<String> topologyKeys){}
 static record Q(int v,double d,int root){}
 static record Result(double[] dist,int[] parent,int[] via,int[] root,int[] order,int count){}
 static Geometry geometry(JsonNode g){
   var c=g.path("coordinates");if(g.path("type").asText().equals("Polygon"))return poly(c);
   if(g.path("type").asText().equals("MultiPolygon")){Polygon[] p=new Polygon[c.size()];for(int i=0;i<p.length;i++)p[i]=poly(c.get(i));return Geo.GF.createMultiPolygon(p);}return null;
 }
 static Polygon poly(JsonNode rings){LinearRing[] holes=new LinearRing[rings.size()-1];for(int i=0;i<holes.length;i++)holes[i]=ring(rings.get(i+1));return Geo.GF.createPolygon(ring(rings.get(0)),holes);}
 static LinearRing ring(JsonNode p){Coordinate[] c=new Coordinate[p.size()];for(int i=0;i<c.length;i++)c[i]=new Coordinate(p.get(i).get(0).asDouble(),p.get(i).get(1).asDouble());return Geo.GF.createLinearRing(c);}
 // Closing in a local metric plane, preserving all original forest land.
 static final double FOREST_GAP_RADIUS_M=100, SX=62500, SY=111320;
 static Geometry metric(Geometry g){return new AffineTransformation(SX,0,-49*SX,0,SY,-55.8*SY).transform(g);}
 static Geometry geographic(Geometry g){return new AffineTransformation(1/SX,0,49,0,1/SY,55.8).transform(g);}
 static Geometry closedForest(Geometry original){Geometry m=metric(original);return geographic(m.union(m.buffer(FOREST_GAP_RADIUS_M).buffer(-FOREST_GAP_RADIUS_M)).buffer(0));}
 static Geometry fillWindows(Geometry closed){
   List<Geometry> shells=new ArrayList<>();
   for(int i=0;i<closed.getNumGeometries();i++){Polygon p=(Polygon)closed.getGeometryN(i);shells.add(Geo.GF.createPolygon((LinearRing)p.getExteriorRing().copy()));}
   return UnaryUnionOp.union(shells).buffer(0);
 }
 static int windows(Geometry g){int n=0;for(int i=0;i<g.getNumGeometries();i++)n+=((Polygon)g.getGeometryN(i)).getNumInteriorRing();return n;}
 static Geometry unifiedForest(Geometry original){return fillWindows(closedForest(original));}
 static ArrayNode coordinates(LineString line){ArrayNode a=J.createArrayNode();for(Coordinate c:line.getCoordinates())a.addArray().add(c.x).add(c.y);return a;}
 static ArrayNode polygonCoordinates(Polygon p){ArrayNode a=J.createArrayNode();a.add(coordinates(p.getExteriorRing()));for(int i=0;i<p.getNumInteriorRing();i++)a.add(coordinates(p.getInteriorRingN(i)));return a;}
 static void writeForest(Geometry forest,Path file)throws Exception{
   ObjectNode fc=J.createObjectNode();fc.put("type","FeatureCollection");ArrayNode features=fc.putArray("features");ObjectNode feature=features.addObject();feature.put("type","Feature");feature.putObject("properties").put("model","unified-analysis-domain");ObjectNode g=feature.putObject("geometry");
   if(forest instanceof Polygon p){g.put("type","Polygon");g.set("coordinates",polygonCoordinates(p));}else{g.put("type","MultiPolygon");ArrayNode c=g.putArray("coordinates");for(int i=0;i<forest.getNumGeometries();i++)c.add(polygonCoordinates((Polygon)forest.getGeometryN(i)));}
   J.writeValue(file.toFile(),fc);
 }
 static void geometrySelfTest(){
   Geometry a=Geo.GF.toGeometry(new Envelope(0,1000,0,1000)),b=Geo.GF.toGeometry(new Envelope(1100,2100,0,1000));
   Geometry original=geographic(a.union(b)),closed=unifiedForest(original);
   if(closed.getNumGeometries()!=1||!closed.covers(geographic(Geo.point(1050,500)))||metric(closed).getArea()<2000000-1)throw new AssertionError("Forest closure across gap");
   Geometry outer=Geo.GF.toGeometry(new Envelope(0,1000,0,1000)),hole=Geo.GF.toGeometry(new Envelope(200,800,200,800));
   Geometry windowed=geographic(outer.difference(hole)),filled=unifiedForest(windowed);
   if(windows(closedForest(windowed))!=1||windows(filled)!=0||!filled.covers(geographic(Geo.point(500,500))))throw new AssertionError("Internal window must be forest interior");
   Graph g=new Graph();Coordinate x=geographic(Geo.point(300,500)).getCoordinate(),y=geographic(Geo.point(900,500)).getCoordinate(),z=geographic(Geo.point(1100,500)).getCoordinate();
   int u=g.vertex(1,x.x,x.y,"0"),v=g.vertex(2,y.x,y.y,"0"),w=g.vertex(3,z.x,z.y,"0");
   g.edge(u,v,600,Status.UNKNOWN,true,true,true,"test","way",1,List.of());g.edge(v,w,200,Status.UNKNOWN,true,true,true,"test","way",2,List.of());
   List<Entrance> ent=new ArrayList<>();seed(g,filled,ent,new ArrayList<>(),null);if(ent.size()!=1)throw new AssertionError("Internal window created an entrance");
 }
 static boolean residential(Map<String,String> t){
   return Set.of("apartments","residential","house","detached","terrace","semidetached_house","dormitory").contains(t.getOrDefault("building",""))||t.containsKey("building:flats")||("yes".equals(t.get("building"))&&t.containsKey("addr:housenumber"));
 }
 static int oldWeight(Place.Building b){for(String k:List.of("building:flats","addr:flats","flats"))try{int n=Integer.parseInt(b.tags.getOrDefault(k,"0"));if(n>0)return n;}catch(NumberFormatException ignored){}return 1;}
 static Map<String,Integer> weights(List<Place.Building> homes,Path catalog)throws Exception{
   STRtree idx=new STRtree();for(JsonNode row:J.readTree(catalog.toFile())){
     int n=row.path("flats").asInt();if(n<=0)continue;try{Geometry g=geometry(J.readTree(row.path("houseGeomGeoJson").asText()));if(g!=null&&!g.isEmpty()&&g.isValid()){Catalog c=new Catalog(n,g);idx.insert(g.getEnvelopeInternal(),c);}}catch(Exception ignored){}
   }idx.build();
   Map<String,Catalog> match=new HashMap<>();Map<Catalog,Integer> count=new IdentityHashMap<>();
   for(var h:homes){Point p=h.geometry.getCentroid();Catalog one=null;int n=0;for(Object raw:idx.query(p.getEnvelopeInternal())){Catalog c=(Catalog)raw;if(c.geom.contains(p)){n++;one=c;}}if(n==1){match.put(h.id,one);count.merge(one,1,Integer::sum);}}
   Map<String,Integer> out=new HashMap<>();match.forEach((id,c)->{if(count.get(c)==1)out.put(id,c.flats);});return out;
 }
 static Graph fullGraph(String xml)throws Exception{
   ArchiveBox.enabled=true;Walk.parse(xml);Walk.expand();
   Graph g=new Graph();Set<Long> osmNodes=new HashSet<>();
   for(Walk.V v:Walk.vs){long id=v.osmId>0&&osmNodes.add(v.osmId)?v.osmId:-10000000000L-v.id;
      int i=g.vertex(id,v.lon,v.lat,"0");if(i!=v.id)throw new IllegalStateException("Profile vertex order");}
   for(Walk.Link e:Walk.links){if((e.bits()&1)==0)continue;for(int from:new int[]{e.a(),e.b()}){
     int dest=from==e.a()?e.b():e.a(),u=Walk.tail(e,from),v=Walk.head(e,dest);
     g.edge(u,v,e.len(),Status.UNKNOWN,true,true,false,"profile","way",e.osmWay(),List.of());}}
   Walk.vs.clear();Walk.links.clear();return g;
 }
 static int attachHome(Graph g,STRtree index,STRtree obstacles,Geometry origin,Geometry own){
   Envelope env=new Envelope(origin.getEnvelopeInternal());env.expandBy(.00055,.00030);
   double best=30.00001;Graph.Vertex target=null;Coordinate start=null;List<Integer> states=new ArrayList<>();
   for(Object raw:index.query(env)){Graph.Vertex v=(Graph.Vertex)raw;Point p=Geo.point(v.lon(),v.lat());Coordinate q=DistanceOp.nearestPoints(origin,p)[0];double d=Geo.distance(q.x,q.y,v.lon(),v.lat());if(d>best+0.00001)continue;
     if(d>0.15){LineString l=Geo.line(q,new Coordinate(v.lon(),v.lat()));boolean blocked=false;
       for(Object o:obstacles.query(l.getEnvelopeInternal())){Geometry a=(Geometry)o;if(a==own||!a.intersects(l))continue;try{Geometry cross=a.intersection(l);if(a.getDimension()==2?cross.getLength()>1e-6:!cross.isEmpty()){blocked=true;break;}}catch(Exception ex){blocked=true;break;}}if(blocked)continue;}
     if(d<best-0.00001){best=d;target=v;start=q;states.clear();states.add(v.id());}else if(target!=null&&v.lon()==target.lon()&&v.lat()==target.lat())states.add(v.id());
   }if(target==null)return -1;
   int id=g.synthetic(start.x,start.y,"0");for(int v:states)g.edge(id,v,best,Status.UNKNOWN,true,true,false,"home","synthetic",0,List.of());return id;
 }
 static int vertex(Graph g,OsmData data,long node,String preferred){
   Integer v=g.find(node,"0");if(v!=null)return v;
   OsmData.Node n=data.nodes.get(node);if(n==null)throw new IllegalStateException("Historical node absent "+node);
   return g.vertex(node,n.lon(),n.lat(),"0");
 }
 static int[] oldEndpoints(OsmData data){
   var a=data.ways.get(OLD_A);var b=data.ways.get(OLD_B);
   if(a==null||b==null||a.nodes().length<2||b.nodes().length<2)throw new IllegalStateException("Historical way missing: "+OLD_A+"/"+OLD_B);
   long[] aa={a.nodes()[0],a.nodes()[a.nodes().length-1]}, bb={b.nodes()[0],b.nodes()[b.nodes().length-1]};
   long an=0,bn=0;double best=Double.POSITIVE_INFINITY;
   for(long x:aa)for(long y:bb){var p=data.nodes.get(x);var q=data.nodes.get(y);if(p==null||q==null)continue;double d=Geo.distance(p.lon(),p.lat(),q.lon(),q.lat());if(d<best){best=d;an=x;bn=y;}}
   if(!Double.isFinite(best)||best>300)throw new IllegalStateException("Historical connector not locally identifiable: "+best);
   // Long node IDs are retained separately by caller; this method only verifies location.
   return new int[]{(int)Math.round(best)};
 }
 static long[] historicalPair(OsmData data){
   var a=data.ways.get(OLD_A);var b=data.ways.get(OLD_B);oldEndpoints(data);
   long an=0,bn=0;double best=Double.POSITIVE_INFINITY;
   for(long x:new long[]{a.nodes()[0],a.nodes()[a.nodes().length-1]})for(long y:new long[]{b.nodes()[0],b.nodes()[b.nodes().length-1]}){
     var p=data.nodes.get(x);var q=data.nodes.get(y);if(p==null||q==null)continue;double d=Geo.distance(p.lon(),p.lat(),q.lon(),q.lat());if(d<best){best=d;an=x;bn=y;}}
   return new long[]{an,bn};
 }
 // Exclude mapped grade-separated walkable infrastructure, not ordinary surface crossings.
 static boolean gradeSeparated(Map<String,String> t){
   String bridge=t.getOrDefault("bridge",""),tunnel=t.getOrDefault("tunnel","");
   return (!bridge.isBlank()&&!bridge.equals("no"))
       ||(!tunnel.isBlank()&&!Set.of("no","building_passage").contains(tunnel))
       ||"underground".equals(t.get("location"))
       ||Set.of("overpass","underpass").contains(t.getOrDefault("crossing",""))
       ||Set.of("overpass","underpass").contains(t.getOrDefault("footway",""));
 }
 // A bridge/tunnel tag alone does not identify the obstacle being crossed.
 static final Set<String> MOTOR_ROADS=Set.of("motorway","motorway_link","trunk","trunk_link","primary","primary_link","secondary","secondary_link","tertiary","tertiary_link","unclassified","residential","living_street","service","road","track");
 static boolean motorRoad(Map<String,String> t){
   return MOTOR_ROADS.contains(t.getOrDefault("highway",""))&&!"no".equals(t.getOrDefault("motor_vehicle",t.getOrDefault("vehicle","yes")));
 }
 static int level(Map<String,String> t){
   try{return Integer.parseInt(t.getOrDefault("layer",""));}catch(NumberFormatException ignored){}
   if(!Set.of("","no").contains(t.getOrDefault("bridge","")))return 1;
   if(!Set.of("","no","building_passage").contains(t.getOrDefault("tunnel",""))||"underground".equals(t.get("location")))return -1;
   if("overpass".equals(t.get("crossing"))||"overpass".equals(t.get("footway")))return 1;
   if("underpass".equals(t.get("crossing"))||"underpass".equals(t.get("footway")))return -1;
   return 0;
 }
 record Road(OsmData.Way way,LineString line){}
 static boolean crossesMotorRoad(OsmData.Way walk,LineString line,Road road){
   if(walk.id()==road.way.id()||level(walk.tags())==level(road.way.tags()))return false;
   // Shared OSM nodes mean a topological connection, not a grade-separated crossing.
   Set<Long> nodes=new HashSet<>();for(long id:walk.nodes())nodes.add(id);
   for(long id:road.way.nodes())if(nodes.contains(id))return false;
   return line.crosses(road.line);
 }
 static Map<Long,Set<Long>> roadCrossings(OsmData osm,Set<Long> walkWays){
   STRtree roads=new STRtree();
   for(var w:osm.ways.values())if(motorRoad(w.tags())){
     LineString l=Geo.line(osm,w);if(l!=null&&!l.isEmpty())roads.insert(l.getEnvelopeInternal(),new Road(w,l));
   }
   roads.build();Map<Long,Set<Long>> result=new TreeMap<>();
   for(long id:walkWays){
     var w=osm.ways.get(id);
     if(w==null||id==TUNNEL||!gradeSeparated(w.tags()))continue;
     LineString l=Geo.line(osm,w);if(l==null||l.isEmpty())continue;
     for(Object o:roads.query(l.getEnvelopeInternal())){Road r=(Road)o;if(crossesMotorRoad(w,l,r))result.computeIfAbsent(id,k->new TreeSet<>()).add(r.way.id());}
   }
   return result;
 }
 static void gradeSelfTest(){
   if(!gradeSeparated(Map.of("bridge","yes"))||!gradeSeparated(Map.of("tunnel","yes"))
       ||!gradeSeparated(Map.of("location","underground"))||gradeSeparated(Map.of("bridge","no","tunnel","no"))
       ||gradeSeparated(Map.of("footway","crossing"))||gradeSeparated(Map.of("tunnel","building_passage")))
      throw new AssertionError("Grade-separated crossing classification");
   LineString vertical=Geo.line(new Coordinate(0,-1),new Coordinate(0,1)),horizontal=Geo.line(new Coordinate(-1,0),new Coordinate(1,0));
   var pedestrian=new OsmData.Way(1,new long[]{1,2},Map.of("highway","footway","bridge","yes"));
   var street=new OsmData.Way(2,new long[]{3,4},Map.of("highway","primary"));
   var rail=new OsmData.Way(3,new long[]{3,4},Map.of("railway","rail"));
   var water=new OsmData.Way(4,new long[]{3,4},Map.of("waterway","river"));
   var shared=new OsmData.Way(5,new long[]{1,4},Map.of("highway","primary"));
   if(!motorRoad(street.tags())||motorRoad(rail.tags())||motorRoad(water.tags())||!crossesMotorRoad(pedestrian,vertical,new Road(street,horizontal))||crossesMotorRoad(pedestrian,vertical,new Road(shared,horizontal))||crossesMotorRoad(pedestrian,vertical,new Road(street,vertical)))throw new AssertionError("Only transverse motor road crossings are cut");
   var underground=new OsmData.Way(6,new long[]{1,2},Map.of("highway","footway","tunnel","yes"));
   if(!crossesMotorRoad(underground,vertical,new Road(street,horizontal)))throw new AssertionError("Road tunnel must be cut");
   Graph g=new Graph();int a=g.vertex(1,49,55.8,"0"),b=g.vertex(2,49.001,55.8,"0"),c=g.vertex(3,49.002,55.8,"0");
   g.edge(a,b,60,Status.UNKNOWN,true,true,true,"test","way",1,List.of());
   int bridge=g.edge(b,c,60,Status.UNKNOWN,true,true,true,"test","way",2,List.of()).id();
   if(g.route(a,c,Status.Profile.WALK,false,1000)==null)throw new AssertionError("Bridge absent in full graph");
   g.disabled.set(bridge);
   if(g.route(a,c,Status.Profile.WALK,false,1000)!=null||g.route(b,a,Status.Profile.WALK,false,1000)==null)throw new AssertionError("Bridge closure must break only its connection");
 }
 static boolean allowed(Graph g,Graph.Edge e){return g.allowed(e,Status.Profile.WALK,false);}
 static ArrayNode seed(Graph g,Geometry forest,List<Entrance> entries,List<Start> starts,ForestFlow.Network network){
   Geometry boundary=forest.getBoundary();var prepared=org.locationtech.jts.geom.prep.PreparedGeometryFactory.prepare(boundary);var interior=org.locationtech.jts.geom.prep.PreparedGeometryFactory.prepare(forest);
   Map<String,Integer> entryIds=new HashMap<>();Map<String,ArrayNode> rejected=new LinkedHashMap<>();
   for(var e:g.edges){if(!allowed(g,e)||e.lengthM()<=0||!e.osmType().equals("way")||e.osmId()==-OLD_A)continue;
     var a=g.vertices.get(e.from());var b=g.vertices.get(e.to());
     if(!boundary.getEnvelopeInternal().intersects(new Envelope(a.lon(),b.lon(),a.lat(),b.lat())))continue;
     LineString line=Geo.line(new Coordinate(a.lon(),a.lat()),new Coordinate(b.lon(),b.lat()));if(!prepared.intersects(line)||interior.covers(line))continue;
     Geometry cross=line.intersection(boundary);for(Coordinate q:cross.getCoordinates()){
       double f=line.getCoordinateN(0).distance(q)/Math.max(1e-15,line.getLength());
       f=Math.max(0,Math.min(1,f));String key=Math.round(q.x*1e8)+"/"+Math.round(q.y*1e8); String topologyKey=ForestFlow.clipKey(q,line.getCoordinateN(0),line.getCoordinateN(1),e.from(),e.to());
       if(network!=null&&!ForestFlow.validEntrance(network,topologyKey)){rejected.computeIfAbsent(key,k->J.createArrayNode().add(Geo.round(q.x,7)).add(Geo.round(q.y,7)).add(e.osmId()));continue;}
       int id=entryIds.computeIfAbsent(key,k->{int i=entries.size();entries.add(new Entrance(q.x,q.y,e.id(),new TreeSet<>()));return i;});entries.get(id).topologyKeys().add(topologyKey);
       if(e.forward()||f<1e-8)starts.add(new Start(e.from(),id,e.lengthM()*f));
       if(e.backward()||f>1-1e-8)starts.add(new Start(e.to(),id,e.lengthM()*(1-f)));
     }
   }if(entries.isEmpty())throw new IllegalStateException("No validated graph/forest boundary intersections");
   ArrayNode audit=J.createArrayNode();rejected.forEach((k,v)->{if(!entryIds.containsKey(k))audit.add(v);});return audit;
 }
 static Result route(Graph g,List<Start> starts){
   int n=g.vertices.size();double[] d=new double[n];Arrays.fill(d,Double.POSITIVE_INFINITY);int[] par=new int[n],via=new int[n],root=new int[n],order=new int[n];Arrays.fill(par,-1);Arrays.fill(via,-1);Arrays.fill(root,-1);
   var pq=new PriorityQueue<Q>(Comparator.comparingDouble(Q::d).thenComparingInt(Q::root).thenComparingInt(Q::v));
   for(Start s:starts)if(s.distance<d[s.vertex]){d[s.vertex]=s.distance;root[s.vertex]=s.entrance;pq.add(new Q(s.vertex,s.distance,s.entrance));}
   int count=0;boolean[] settled=new boolean[n];
   while(!pq.isEmpty()){Q q=pq.poll();int v=q.v;if(q.d!=d[v]||settled[v])continue;settled[v]=true;order[count++]=v;
     for(var arc:g.incoming.get(v)){var e=g.edges.get(arc.edge());int u=arc.target();if(!allowed(g,e)||settled[u])continue;double nd=d[v]+e.lengthM();if(nd<=MAX&&nd<d[u]){d[u]=nd;root[u]=root[v];par[u]=v;via[u]=e.id();pq.add(new Q(u,nd,root[u]));}}
   }return new Result(d,par,via,root,order,count);
 }
 static double round(double a){return Math.round(a*10000)/10000.;}
 static ArrayNode numbers(double[] w){ArrayNode a=J.createArrayNode();for(double x:w)a.add(round(x));return a;}
 static ObjectNode export(Graph g,List<Origin> origins,List<Entrance> entries,Result r,Path file,ForestFlow.Network trails)throws Exception{
   int n=g.vertices.size();double[][] load=new double[n][10],ent=new double[entries.size()][10];double[] total=new double[10],weighted=new double[10];double attached=0;
   for(Origin o:origins){attached+=o.weight;if(!Double.isFinite(r.dist[o.v])||r.root[o.v]<0||r.dist[o.v]>MAX)continue;
     int bin=Math.max(0,(int)Math.ceil(r.dist[o.v]/1000)-1);
     for(int k=bin;k<10;k++){load[o.v][k]+=o.weight;ent[r.root[o.v]][k]+=o.weight;total[k]+=o.weight;weighted[k]+=o.weight*r.dist[o.v];}
   }
   ArrayNode edges=J.createArrayNode(), points=J.createArrayNode();
   for(int j=r.count-1;j>=0;j--){int v=r.order[j];if(load[v][9]<=0)continue;var a=g.vertices.get(v);int p=r.parent[v];double lon,lat;int id=r.root[v];if(p>=0){var b=g.vertices.get(p);lon=b.lon();lat=b.lat();for(int k=0;k<10;k++)load[p][k]+=load[v][k];}else{var b=entries.get(id);lon=b.lon;lat=b.lat;}
     if(a.lon()==lon&&a.lat()==lat)continue;ArrayNode e=edges.addArray();e.add(Geo.round(a.lon(),7));e.add(Geo.round(a.lat(),7));e.add(Geo.round(lon,7));e.add(Geo.round(lat,7));e.add(id);for(double w:load[v])e.add(round(w));
   }
   for(int i=0;i<entries.size();i++){var e=entries.get(i);ArrayNode a=points.addArray();a.add(Geo.round(e.lon,7));a.add(Geo.round(e.lat,7));for(double w:ent[i])a.add(round(w));}
   for(int k=0;k<10;k++){double sum=0;for(double[] e:ent)sum+=e[k];if(Math.abs(sum-total[k])>1e-4||k>0&&total[k]+1e-4<total[k-1])throw new IllegalStateException("Weight invariant");}
   ObjectNode out=J.createObjectNode();out.set("entries",points);out.set("edges",edges);ObjectNode flow=ForestFlow.export(trails,points,entries,out);J.writeValue(file.toFile(),out);
   ObjectNode summary=J.createObjectNode();summary.set("weight",numbers(total));summary.set("weightedDistance",numbers(weighted));summary.put("attachedWeight",round(attached));summary.put("edges",edges.size());summary.put("entrances",entries.size());summary.set("forestFlow",flow);return summary;
 }
 public static void main(String[] a)throws Exception{
   if(a.length==1&&a[0].equals("--self-test")){ForestFlow.selfTest();geometrySelfTest();gradeSelfTest();System.out.println("Forest flow conservation/split/attenuation tests passed");return;}
   if(a.length!=6&&a.length!=7)throw new IllegalArgumentException("PBF forest.geojson codificator.json destination snapshot sourceCommit [full|surface]");
   String profile=a.length==7?a[6]:"full";if(!Set.of("full","surface").contains(profile))throw new IllegalArgumentException("Unknown crossing profile "+profile);boolean surface=profile.equals("surface");
   Path dest=Path.of(a[3]);Files.createDirectories(dest);
   OsmData osm=DataLoader.load(Path.of(a[0]));
   Geometry box=Geo.GF.toGeometry(new Envelope(48.7235616,49.4521040,55.5569494,55.9538704));
   Boundary city=new Boundary(0,"YOMGAQ bbox",box);Buildings buildings=new Buildings(osm,city);
   var homes=buildings.buildings.stream().filter(b->residential(b.tags)).toList();
   var weights=weights(homes,Path.of(a[2]));Map<String,Place.Entrance> doors=new HashMap<>();for(var e:buildings.entrances)doors.put(e.id,e);
   Graph g=fullGraph(a[0]+".osm.gz");
   System.out.println("Full YOMGAQ all profile: "+g.vertices.size()+" vertices "+g.edges.size()+" directed edges");
   STRtree index=new STRtree(),obstacles=new STRtree(); for(var v:g.vertices){if(g.outgoing.get(v.id()).isEmpty())continue;index.insert(new Envelope(v.lon(),v.lon(),v.lat(),v.lat()),v);}
   for(var h:buildings.buildings)obstacles.insert(h.geometry.getEnvelopeInternal(),h.geometry);
   for(var way:osm.ways.values())if(Set.of("rail","light_rail","subway","tram","narrow_gauge").contains(way.tags().getOrDefault("railway",""))&&!Set.of("yes","viaduct").contains(way.tags().getOrDefault("bridge",""))&&!"yes".equals(way.tags().get("tunnel"))){try{var line=Geo.line(osm,way);obstacles.insert(line.getEnvelopeInternal(),line);}catch(Exception ignored){}}
   index.build();obstacles.build();List<Origin> origins=new ArrayList<>();double totalResidential=0,unattached=0;int attachedHomes=0,matched=0;
   for(var h:homes){boolean cat=weights.containsKey(h.id);double w=weights.getOrDefault(h.id,oldWeight(h));totalResidential+=w;if(cat)matched++;
     if(!h.entrances.isEmpty()){
       double each=w/h.entrances.size();boolean any=false;
       for(String id:h.entrances){var e=doors.get(id);if(e==null){unattached+=each;continue;}var nd=e.node;
         int v=attachHome(g,index,obstacles,Geo.point(nd.lon(),nd.lat()),h.geometry);
         if(v<0){unattached+=each;continue;} origins.add(new Origin(v,each,cat,true));any=true;
       }if(any)attachedHomes++;
     }else{
       int v=attachHome(g,index,obstacles,h.geometry.getBoundary(),h.geometry);
       if(v<0){unattached+=w;continue;}origins.add(new Origin(v,w,cat,true));attachedHomes++;
     }
   }
   System.out.println("Residential "+homes.size()+" attached "+attachedHomes+" catalog "+matched);
   List<Geometry> areas=new ArrayList<>();for(JsonNode f:J.readTree(Path.of(a[1]).toFile()).path("features"))areas.add(geometry(f.path("geometry")));
   Geometry originalForest=UnaryUnionOp.union(areas).buffer(0);Geometry closed=closedForest(originalForest),forest=fillWindows(closed);if(forest.getNumGeometries()!=1||!forest.isValid())throw new IllegalStateException("Expected one continuous forest analysis domain, got "+forest.getNumGeometries());writeForest(forest,dest.resolve("forest.geojson"));Files.copy(Path.of(a[1]),dest.resolve("forest-original.geojson"),StandardCopyOption.REPLACE_EXISTING);
   List<Integer> tunnel=new ArrayList<>();for(var e:g.edges)if(e.osmType().equals("way")&&e.osmId()==TUNNEL&&allowed(g,e))tunnel.add(e.id());
   if(tunnel.isEmpty())throw new IllegalStateException("Current tunnel missing in current YOMGAQ WALK graph: "+TUNNEL);
   long[] pair=historicalPair(osm);var oldWay=osm.ways.get(OLD_B);List<Integer> extra=new ArrayList<>();
   // Historical code explicitly made OLD_B walkable. Add only missing graph
   // segments of that way, and only in the old scenario.
   var wayA=osm.ways.get(OLD_A);
   String levA=GraphBuilder.level(wayA.tags()),levB=GraphBuilder.level(oldWay.tags());
   int va=vertex(g,osm,pair[0],levA),vb=vertex(g,osm,pair[1],levB);
   Set<Long> existingPairs=new HashSet<>();for(var e:g.edges)if(e.osmType().equals("way")&&e.osmId()==OLD_B&&allowed(g,e)){int x=Math.min(e.from(),e.to()),y=Math.max(e.from(),e.to());existingPairs.add(((long)x<<32)|(y&0xffffffffL));}
   for(int i=1;i<oldWay.nodes().length;i++){int x=vertex(g,osm,oldWay.nodes()[i-1],levB),y=vertex(g,osm,oldWay.nodes()[i],levB);long key=((long)Math.min(x,y)<<32)|(Math.max(x,y)&0xffffffffL);if(existingPairs.contains(key))continue;var p=g.vertices.get(x);var q=g.vertices.get(y);extra.add(g.edge(x,y,Geo.distance(p.lon(),p.lat(),q.lon(),q.lat()),Status.UNKNOWN,true,true,true,"historical","way",-OLD_B,List.of("HISTORICAL_ONLY")).id());}
   var p=g.vertices.get(va);var q=g.vertices.get(vb);double oldLength=Geo.distance(p.lon(),p.lat(),q.lon(),q.lat());
   if(va==vb||oldLength<=0)throw new IllegalStateException("Historical endpoints coincide");
   int connector=g.edge(va,vb,oldLength,Status.UNKNOWN,true,true,true,"historical","way",-OLD_A,List.of("HISTORICAL_ONLY")).id();extra.add(connector);
   for(int e:extra)g.disabled.set(e);
   var side=osm.ways.get(1150503450L);var service=osm.ways.get(72571630L);
   double commonLength=0;
   if(side!=null&&service!=null){int ca=-1,cb=-1;double nearest=Double.POSITIVE_INFINITY;
     for(long x:side.nodes())for(long y:service.nodes()){Integer vx=g.find(x,"0"),vy=g.find(y,"0");if(vx==null||vy==null)continue;
       var px=g.vertices.get(vx);var py=g.vertices.get(vy);double d=Geo.distance(px.lon(),px.lat(),py.lon(),py.lat());if(d<nearest){nearest=d;ca=vx;cb=vy;}}
     if(ca>=0&&cb>=0&&ca!=cb&&nearest<=100&&g.route(ca,cb,Status.Profile.WALK,false,nearest+2)==null){g.edge(ca,cb,nearest,Status.UNKNOWN,true,true,true,"historical_common","way",-1150503450L,List.of("ORIGINAL_RAIL_SIDE_ACCESS"));commonLength=nearest;}
   }
   ForestFlow.Crossings crossings=ForestFlow.crossings(g,osm,forest);
   // Freeze the same building attachment and original graph in both profiles. Only remove links.
   BitSet gradeCut=new BitSet();Set<Long> gradeWays=new TreeSet<>(),retainedGradeWays=new TreeSet<>();
   Map<Long,Set<Long>> roadEvidence=new TreeMap<>();
   if(surface){
     Set<Long> walkWays=new TreeSet<>();
     for(var e:g.edges)if(e.osmType().equals("way")&&e.osmId()>0)walkWays.add(e.osmId());
     roadEvidence=roadCrossings(osm,walkWays);
     for(var e:g.edges){if(!e.osmType().equals("way")||e.osmId()<=0)continue;
       var way=osm.ways.get(e.osmId());
       if(roadEvidence.containsKey(e.osmId())){
         gradeCut.set(e.id());gradeWays.add(e.osmId());
       }else if(way!=null&&gradeSeparated(way.tags()))retainedGradeWays.add(e.osmId());
     }
     g.disabled.or(gradeCut);
     // Rebuild approaches on the cut graph; never invent a connection.
     crossings=ForestFlow.crossings(g,osm,forest);
     if(gradeCut.isEmpty()||gradeWays.contains(TUNNEL)||retainedGradeWays.isEmpty())throw new IllegalStateException("Invalid motor-road-only cuts");
   }
   System.out.printf("Profile %s: removed %d directed links on %d mapped ways%n",profile,gradeCut.cardinality(),gradeWays.size());
   ForestFlow.Network entryNetwork=ForestFlow.build(g,osm,forest,originalForest,closed,crossings);
   List<Entrance> entries=new ArrayList<>();List<Start> starts=new ArrayList<>();ArrayNode rejectedEntries=seed(g,forest,entries,starts,entryNetwork);
   System.out.printf("Validated entrances: %d; rejected boundary contacts: %d%n",entries.size(),rejectedEntries.size());
   ObjectNode manifest=J.createObjectNode();manifest.put("model","urmanrun-yomgaq-full-profile-v14-road-crossings");manifest.put("crossingProfile",profile);manifest.put("gradeSeparatedRemovedEdges",gradeCut.cardinality());manifest.set("gradeSeparatedRemovedWays",J.valueToTree(gradeWays));manifest.put("crossingRemovalPolicy","motor-road-grade-separated-only");manifest.set("retainedGradeSeparatedWays",J.valueToTree(retainedGradeWays));manifest.set("roadCrossingEvidence",J.valueToTree(roadEvidence));manifest.put("forestGapRadiusM",FOREST_GAP_RADIUS_M);manifest.put("filledInteriorWindows",windows(closed));manifest.put("remainingInteriorWindows",windows(forest));manifest.put("filledInteriorAreaM2",metric(forest.difference(closed)).getArea());manifest.set("gorkyUnderpasses",J.valueToTree(crossings.ways()));manifest.put("underpassNearRadiusM",ForestFlow.NEAR_UNDERPASS_M);manifest.put("underpassApproachLimitM",ForestFlow.APPROACH_LIMIT_M);manifest.put("underpassExtensionEdges",crossings.edges().size());manifest.put("internalUnderpassDetourEdges",crossings.internalDetours().size());manifest.put("externalEntryPolicy","outer-boundary-crossings-connected-to-deep-mapped-trail");manifest.put("entryMinDisplacementM",ForestFlow.ENTRY_MIN_DISPLACEMENT_M);manifest.put("entryMinInteriorM",ForestFlow.ENTRY_MIN_INTERIOR_M);manifest.put("validatedEntranceCount",entries.size());manifest.put("rejectedEntranceCount",rejectedEntries.size());manifest.set("rejectedBoundaryContacts",rejectedEntries);manifest.set("entryTrailHighwayTypes",J.valueToTree(new TreeSet<>(ForestFlow.MAPPED_TRAILS)));manifest.put("originalForestComponents",originalForest.getNumGeometries());manifest.put("unifiedForestComponents",forest.getNumGeometries());manifest.put("originalForestAreaM2",metric(originalForest).getArea());manifest.put("unifiedForestAreaM2",metric(forest).getArea());manifest.put("profileSource","dcf94ec6769228ca46f0cd75fc2ff2a01070debf");manifest.put("osmTimestamp",a[4]);manifest.put("yomgaqCommit",a[5]);manifest.put("tunnelWay",TUNNEL);manifest.put("oldFromWay",OLD_A);manifest.put("oldToWay",OLD_B);manifest.put("oldConnectorLengthM",oldLength);manifest.put("tunnelEdges",tunnel.size());manifest.put("commonRailAccessLengthM",commonLength);manifest.set("oldEndpoints",J.valueToTree(List.of(List.of(p.lon(),p.lat()),List.of(q.lon(),q.lat()))));manifest.put("residentialHomes",homes.size());manifest.put("attachedHomes",attachedHomes);manifest.put("codificatorMatched",matched);manifest.put("residentialWeight",round(totalResidential));manifest.put("unattachedWeight",round(unattached));manifest.put("lonStep",DX);manifest.put("latStep",DY);manifest.put("vertices",g.vertices.size());manifest.put("graphEdges",g.edges.size());ObjectNode scenarios=manifest.putObject("scenarios");
   double[][] previous=new double[3][]; int modeIndex=0; for(String mode:MODES){for(int e:tunnel)g.disabled.set(e,!mode.equals("now"));for(int e:extra)g.disabled.set(e,!mode.equals("old"));Result r=route(g,starts);double[] od=new double[origins.size()];for(int i=0;i<od.length;i++)od[i]=r.dist[origins.get(i).v];previous[modeIndex++]=od;scenarios.set(mode,export(g,origins,entries,r,dest.resolve(mode+".json"),mode.equals("now")?entryNetwork:ForestFlow.build(g,osm,forest,originalForest,closed,crossings)));System.out.println("Scenario "+mode+": "+scenarios.get(mode));}
   double changedOld=0,changedNone=0;for(int i=0;i<origins.size();i++){
      if(Double.compare(previous[0][i],previous[1][i])!=0)changedOld+=origins.get(i).weight;
      if(Double.compare(previous[0][i],previous[2][i])!=0)changedNone+=origins.get(i).weight;
   }manifest.put("changedOldWeight",round(changedOld));manifest.put("changedNoneWeight",round(changedNone));
   // Closure must not add accessibility relative to the current or historic scenario.
   for(int k=0;k<10;k++)for(String mode:List.of("now","old"))if(scenarios.get("none").get("weight").get(k).asDouble()>scenarios.get(mode).get("weight").get(k).asDouble()+.1)throw new IllegalStateException("Closure added reachable weight");
   if(changedNone<=1e-6)throw new IllegalStateException("Current railway tunnel must remain active in both crossing profiles");
   J.writeValue(dest.resolve("manifest.json").toFile(),manifest);
 }
}

