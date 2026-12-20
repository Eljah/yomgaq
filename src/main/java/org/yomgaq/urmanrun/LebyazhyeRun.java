package org.yomgaq.urmanrun;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.locationtech.jts.geom.*;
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
 static record Entrance(double lon,double lat,int edge){}
 static record Q(int v,double d,int root){}
 static record Result(double[] dist,int[] parent,int[] via,int[] root,int[] order,int count){}
 static Geometry geometry(JsonNode g){
   var c=g.path("coordinates");if(g.path("type").asText().equals("Polygon"))return poly(c);
   if(g.path("type").asText().equals("MultiPolygon")){Polygon[] p=new Polygon[c.size()];for(int i=0;i<p.length;i++)p[i]=poly(c.get(i));return Geo.GF.createMultiPolygon(p);}return null;
 }
 static Polygon poly(JsonNode rings){LinearRing[] holes=new LinearRing[rings.size()-1];for(int i=0;i<holes.length;i++)holes[i]=ring(rings.get(i+1));return Geo.GF.createPolygon(ring(rings.get(0)),holes);}
 static LinearRing ring(JsonNode p){Coordinate[] c=new Coordinate[p.size()];for(int i=0;i<c.length;i++)c[i]=new Coordinate(p.get(i).get(0).asDouble(),p.get(i).get(1).asDouble());return Geo.GF.createLinearRing(c);}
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
 static int vertex(Graph g,OsmData data,long node,String preferred){
   Integer v=g.find(node,preferred);if(v!=null)return v;
   OsmData.Node n=data.nodes.get(node);if(n==null)throw new IllegalStateException("Historical node absent "+node);
   return g.vertex(node,n.lon(),n.lat(),preferred);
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
 static boolean allowed(Graph g,Graph.Edge e){return g.allowed(e,Status.Profile.WALK,false);}
 static void seed(Graph g,Geometry forest,List<Entrance> entries,List<Start> starts){
   Geometry boundary=forest.getBoundary();var prepared=org.locationtech.jts.geom.prep.PreparedGeometryFactory.prepare(boundary);
   Map<String,Integer> entryIds=new HashMap<>();
   for(var e:g.edges){if(!allowed(g,e)||e.lengthM()<=0||!e.osmType().equals("way")||e.osmId()==-OLD_A)continue;
     var a=g.vertices.get(e.from());var b=g.vertices.get(e.to());
     LineString line=Geo.line(new Coordinate(a.lon(),a.lat()),new Coordinate(b.lon(),b.lat()));if(!prepared.intersects(line))continue;
     Geometry cross=line.intersection(boundary);for(Coordinate q:cross.getCoordinates()){
       double f=line.getCoordinateN(0).distance(q)/Math.max(1e-15,line.getLength());
       f=Math.max(0,Math.min(1,f));String key=Math.round(q.x*1e8)+"/"+Math.round(q.y*1e8); int id=entryIds.computeIfAbsent(key,k->{int i=entries.size();entries.add(new Entrance(q.x,q.y,e.id()));return i;});
       if(e.forward()||f<1e-8)starts.add(new Start(e.from(),id,e.lengthM()*f));
       if(e.backward()||f>1-1e-8)starts.add(new Start(e.to(),id,e.lengthM()*(1-f)));
     }
   }if(entries.isEmpty())throw new IllegalStateException("No graph/forest boundary intersections");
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
 static ObjectNode export(Graph g,List<Origin> origins,List<Entrance> entries,Result r,Path file)throws Exception{
   int n=g.vertices.size();double[][] load=new double[n][10],ent=new double[entries.size()][10];double[] total=new double[10],weighted=new double[10];Map<String,double[]> cells=new LinkedHashMap<>();double attached=0;
   for(Origin o:origins){attached+=o.weight;if(!Double.isFinite(r.dist[o.v])||r.root[o.v]<0||r.dist[o.v]>MAX)continue;
     var v=g.vertices.get(o.v);int x=(int)Math.floor((v.lon()-LON)/DX),y=(int)Math.floor((v.lat()-LAT)/DY);double[] cell=cells.computeIfAbsent(x+","+y,k->{double[] a=new double[22];a[0]=x;a[1]=y;return a;});
     int bin=Math.max(0,(int)Math.ceil(r.dist[o.v]/1000)-1);
     for(int k=bin;k<10;k++){load[o.v][k]+=o.weight;ent[r.root[o.v]][k]+=o.weight;total[k]+=o.weight;weighted[k]+=o.weight*r.dist[o.v];cell[2+k]+=o.weight;cell[12+k]+=o.weight*r.dist[o.v];}
   }
   ArrayNode edges=J.createArrayNode(), points=J.createArrayNode(),grid=J.createArrayNode();
   for(int j=r.count-1;j>=0;j--){int v=r.order[j];if(load[v][9]<=0)continue;var a=g.vertices.get(v);int p=r.parent[v];double lon,lat;int id=r.root[v];if(p>=0){var b=g.vertices.get(p);lon=b.lon();lat=b.lat();for(int k=0;k<10;k++)load[p][k]+=load[v][k];}else{var b=entries.get(id);lon=b.lon;lat=b.lat;}
     if(a.lon()==lon&&a.lat()==lat)continue;ArrayNode e=edges.addArray();e.add(Geo.round(a.lon(),7));e.add(Geo.round(a.lat(),7));e.add(Geo.round(lon,7));e.add(Geo.round(lat,7));e.add(id);for(double w:load[v])e.add(round(w));
   }
   for(int i=0;i<entries.size();i++){var e=entries.get(i);ArrayNode a=points.addArray();a.add(Geo.round(e.lon,7));a.add(Geo.round(e.lat,7));for(double w:ent[i])a.add(round(w));}
   for(double[] a:cells.values())grid.add(numbers(a));
   for(int k=0;k<10;k++){double sum=0;for(double[] e:ent)sum+=e[k];if(Math.abs(sum-total[k])>1e-4||k>0&&total[k]+1e-4<total[k-1])throw new IllegalStateException("Weight invariant");}
   ObjectNode out=J.createObjectNode();out.set("entries",points);out.set("edges",edges);out.set("cells",grid);J.writeValue(file.toFile(),out);
   ObjectNode summary=J.createObjectNode();summary.set("weight",numbers(total));summary.set("weightedDistance",numbers(weighted));summary.put("attachedWeight",round(attached));summary.put("edges",edges.size());summary.put("entrances",entries.size());return summary;
 }
 public static void main(String[] a)throws Exception{
   if(a.length!=6)throw new IllegalArgumentException("PBF forest.geojson codificator.json destination snapshot sourceCommit");
   Path dest=Path.of(a[3]);Files.createDirectories(dest);
   OsmData osm=DataLoader.load(Path.of(a[0]));
   Geometry box=Geo.GF.toGeometry(new Envelope(48.7235616,49.4521040,55.5569494,55.9538704));
   Boundary city=new Boundary(0,"YOMGAQ bbox",box);Buildings buildings=new Buildings(osm,city);
   var homes=buildings.buildings.stream().filter(b->residential(b.tags)).toList();
   var weights=weights(homes,Path.of(a[2]));Map<String,Place.Entrance> doors=new HashMap<>();for(var e:buildings.entrances)doors.put(e.id,e);
   PolicyConfig config=new PolicyConfig();AccessibilityPolicy policy=new AccessibilityPolicy(config,Map.of(),Instant.parse(a[4]));
   GraphBuilder builder=new GraphBuilder(osm,box,policy,config);Graph g=builder.build(buildings.buildings);
   System.out.println("YOMGAQ WALK graph before attachment: "+g.vertices.size()+" vertices "+g.edges.size()+" edges");
   // Fallback: nearest graph point to the building boundary, then the same
   // YOMGAQ obstacle-aware attachment with its standard 12m limit.
   STRtree index=new STRtree();for(var v:g.vertices){if(!v.level().equals("0"))continue;if(g.outgoing.get(v.id()).stream().noneMatch(x->allowed(g,g.edges.get(x.edge()))))continue;
     Coordinate p=Geo.xy(v.lon(),v.lat());index.insert(new Envelope(p),v);}
   index.build();List<Origin> origins=new ArrayList<>();double totalResidential=0,unattached=0;int attachedHomes=0,matched=0;long synth=-1000000000L;
   Map<String,GraphBuilder.Attachment> doorCache=new HashMap<>();
   for(var h:homes){boolean cat=weights.containsKey(h.id);double w=weights.getOrDefault(h.id,oldWeight(h));totalResidential+=w;if(cat)matched++;
     if(!h.entrances.isEmpty()){
       double each=w/h.entrances.size();boolean any=false;
       for(String id:h.entrances){var e=doors.get(id);if(e==null){unattached+=each;continue;}
         var at=doorCache.get(id);if(at==null){var nd=e.node;at=builder.attach(nd.id(),nd.lon(),nd.lat(),GraphBuilder.level(nd.tags()),policy.entrance(nd.tags()).status(),"home","node",nd.id(),List.of());doorCache.put(id,at);}
         if(at.connection().equals("UNCONNECTED")){unattached+=each;continue;}origins.add(new Origin(at.vertex(),each,cat,!at.connection().equals("DIRECT")));any=true;
       }if(any)attachedHomes++;
     }else{
       Envelope env=new Envelope(h.metric.getEnvelopeInternal());env.expandBy(config.maxSnapM);
       Coordinate best=null;double dist=Double.POSITIVE_INFINITY;Geometry boundary=h.metric.getBoundary();
       for(Object raw:index.query(env)){Graph.Vertex v=(Graph.Vertex)raw;Coordinate p=Geo.xy(v.lon(),v.lat());Coordinate q=DistanceOp.nearestPoints(boundary,Geo.GF.createPoint(p))[0];double d=q.distance(p);if(d<dist){dist=d;best=q;}}
       if(best==null||dist>config.maxSnapM){unattached+=w;continue;}
       Coordinate ll=Geo.lonLat(best.x,best.y);var at=builder.attach(synth--,ll.x,ll.y,"0",Status.UNKNOWN,"inferred_home","synthetic",0,List.of("BUILDING_BOUNDARY_INFERRED"));
       if(at.connection().equals("UNCONNECTED")){unattached+=w;continue;}origins.add(new Origin(at.vertex(),w,cat,true));attachedHomes++;
     }
   }
   builder.finishAttachments();System.out.println("Residential "+homes.size()+" attached "+attachedHomes+" catalog "+matched);
   List<Geometry> areas=new ArrayList<>();for(JsonNode f:J.readTree(Path.of(a[1]).toFile()).path("features"))areas.add(geometry(f.path("geometry")));
   Geometry forest=UnaryUnionOp.union(areas).buffer(0);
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
   List<Entrance> entries=new ArrayList<>();List<Start> starts=new ArrayList<>();seed(g,forest,entries,starts);
   ObjectNode manifest=J.createObjectNode();manifest.put("model","urmanrun-yomgaq-walk-v2");manifest.put("osmTimestamp",a[4]);manifest.put("yomgaqCommit",a[5]);manifest.put("tunnelWay",TUNNEL);manifest.put("oldFromWay",OLD_A);manifest.put("oldToWay",OLD_B);manifest.put("oldConnectorLengthM",oldLength);manifest.put("tunnelEdges",tunnel.size());manifest.set("oldEndpoints",J.valueToTree(List.of(List.of(p.lon(),p.lat()),List.of(q.lon(),q.lat()))));manifest.put("residentialHomes",homes.size());manifest.put("attachedHomes",attachedHomes);manifest.put("codificatorMatched",matched);manifest.put("residentialWeight",round(totalResidential));manifest.put("unattachedWeight",round(unattached));manifest.put("lonStep",DX);manifest.put("latStep",DY);manifest.put("vertices",g.vertices.size());manifest.put("graphEdges",g.edges.size());ObjectNode scenarios=manifest.putObject("scenarios");
   for(String mode:MODES){for(int e:tunnel)g.disabled.set(e,!mode.equals("now"));for(int e:extra)g.disabled.set(e,!mode.equals("old"));Result r=route(g,starts);scenarios.set(mode,export(g,origins,entries,r,dest.resolve(mode+".json")));System.out.println("Scenario "+mode+": "+scenarios.get(mode));}
   // Closure must not add accessibility relative to the current or historic scenario.
   for(int k=0;k<10;k++)for(String mode:List.of("now","old"))if(scenarios.get("none").get("weight").get(k).asDouble()>scenarios.get(mode).get("weight").get(k).asDouble()+.1)throw new IllegalStateException("Closure added reachable weight");
   J.writeValue(dest.resolve("manifest.json").toFile(),manifest);
 }
}
