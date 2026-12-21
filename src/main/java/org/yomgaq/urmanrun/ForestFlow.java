package org.yomgaq.urmanrun;

import com.fasterxml.jackson.databind.node.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.yomgaq.graph.*;
import org.yomgaq.osm.*;
import org.yomgaq.geo.Geo;
import java.util.*;

/** Outward, distance-attenuated, branch-conserving potential flow on the clipped WALK network. */
final class ForestFlow {
 static final double MIN_VISIBLE=1.0, REFERENCE_WEIGHT=4000, REFERENCE_DEPTH_M=2000;
 static final double ENTRY_MIN_DISPLACEMENT_M=100, ENTRY_MIN_INTERIOR_M=30;
 static final double LOG2=Math.log(2);
 static final Set<String> TRAILS=Set.of("path","footway","track","pedestrian","steps","bridleway","cycleway","service","living_street","residential","unclassified");
 static final Set<String> MAPPED_TRAILS=Set.of("path","footway","track","pedestrian","steps","bridleway","cycleway");
 record Node(double x,double y){}
 record Arc(int from,int to,double len,int segment){}
 record Segment(Node a,Node b){}
 record Q(int v,double d){}
 record Network(List<Node> nodes,List<Arc> arcs,List<List<Integer>> out,List<Segment> segments,Map<String,List<Integer>> byCoord,Map<String,Integer> topologyIds,BitSet trailArcs,BitSet trailReachable,Map<Integer,List<Node>> coreWitness,Map<Integer,Boolean> entranceCache,BitSet gapSegments,BitSet underpassSegments){}
 record Spread(double[][] segmentMid,double[][] start,double[][] end,double[][] low,double[][] high,double[] absorbed,double[] terminal,double[] reachableDepth,int forks,int unequalForks){}
 record BranchPlan(double[] capacity,double[] edgeWeight,int forks,int unequalForks){}
 // On an unbranched trail the visible range (one apartment-equivalent) is proportional to the initial weight.
 static double halfLife(double weight){return weight<=MIN_VISIBLE?0:REFERENCE_DEPTH_M*weight/REFERENCE_WEIGHT*LOG2/Math.log(weight/MIN_VISIBLE);}
 static double surviving(double distance,double half){return distance==0?1:half==0?0:Math.exp(-LOG2*distance/half);}
 static double visibleFraction(double sent,double length,double half){return sent<=MIN_VISIBLE||half==0?0:Math.min(1,half*Math.log(sent/MIN_VISIBLE)/(LOG2*length));}
 static double visibleDepth(double weight){return weight<=1?0:halfLife(weight)*Math.log(weight)/LOG2;}
 static String coordinate(double x,double y){return Math.round(x*1e8)+"/"+Math.round(y*1e8);}
 static String segmentKey(Node a,Node b){String x=coordinate(a.x,a.y),y=coordinate(b.x,b.y);return x.compareTo(y)<=0?x+"|"+y:y+"|"+x;}
 static class Builder {
  List<Node> nodes=new ArrayList<>();List<Arc> arcs=new ArrayList<>();List<List<Integer>> out=new ArrayList<>();List<Segment> segments=new ArrayList<>();
  Map<String,Integer> ids=new HashMap<>(),segmentIds=new HashMap<>();Map<String,List<Integer>> byCoord=new HashMap<>();Map<Long,Integer> directed=new HashMap<>();BitSet trailArcs=new BitSet();
  int node(String id,Coordinate p){return ids.computeIfAbsent(id,k->{int i=nodes.size();nodes.add(new Node(p.x,p.y));out.add(new ArrayList<>());byCoord.computeIfAbsent(coordinate(p.x,p.y),z->new ArrayList<>()).add(i);return i;});}
  void arc(int a,int b,double length){arc(a,b,length,false);}
  void arc(int a,int b,double length,boolean mappedTrail){
   if(a==b)return;long key=((long)a<<32)|(b&0xffffffffL);Integer existing=directed.get(key);
   if(existing!=null){if(mappedTrail&&arcs.get(existing).segment>=0)trailArcs.set(existing);return;}
   Node x=nodes.get(a),y=nodes.get(b);int segment=-1;
   if(!coordinate(x.x,x.y).equals(coordinate(y.x,y.y)))segment=segmentIds.computeIfAbsent(segmentKey(x,y),k->{segments.add(new Segment(x,y));return segments.size()-1;});
   directed.put(key,arcs.size());if(mappedTrail&&segment>=0)trailArcs.set(arcs.size());
   out.get(a).add(arcs.size());arcs.add(new Arc(a,b,Math.max(.01,length),segment));
  }
  Network build(){
   // Reverse reachability from actual mapped interior trail arcs. No coordinate-based snapping.
   List<List<Integer>> incoming=new ArrayList<>();for(int i=0;i<nodes.size();i++)incoming.add(new ArrayList<>());
   for(Arc a:arcs)incoming.get(a.to).add(a.from);
   BitSet reachable=new BitSet();ArrayDeque<Integer> queue=new ArrayDeque<>();
   for(int i=trailArcs.nextSetBit(0);i>=0;i=trailArcs.nextSetBit(i+1)){int v=arcs.get(i).from;if(!reachable.get(v)){reachable.set(v);queue.add(v);}}
   while(!queue.isEmpty())for(int v:incoming.get(queue.remove()))if(!reachable.get(v)){reachable.set(v);queue.add(v);}
   return new Network(nodes,arcs,out,segments,byCoord,ids,trailArcs,reachable,new HashMap<>(),new HashMap<>(),new BitSet(),new BitSet());
  }
 }
 static boolean eligible(Graph.Edge e,OsmData osm){if(!e.osmType().equals("way")||e.osmId()<0)return false;var w=osm.ways.get(e.osmId());return w==null||TRAILS.contains(w.tags().getOrDefault("highway",""));}
 static final double NEAR_UNDERPASS_M=150, APPROACH_LIMIT_M=350, ROAD_PROXIMITY_M=40;
 record Crossings(List<Long> ways,Set<Integer> edges,Set<Integer> internalDetours){}
 record Approach(List<Integer> edges,double length){}
 // Follow real links, not a spatial snap: portal -> nearest vertex inside the forest.
 static Approach approach(Graph g,OsmData osm,int start,long tunnel,org.locationtech.jts.geom.prep.PreparedGeometry forest){
  Map<Integer,Double> d=new HashMap<>();Map<Integer,Integer> via=new HashMap<>(),prev=new HashMap<>();
  PriorityQueue<Q> q=new PriorityQueue<>(Comparator.comparingDouble(Q::d).thenComparingInt(Q::v));d.put(start,0.);q.add(new Q(start,0));
  while(!q.isEmpty()){
   Q item=q.poll();if(item.d!=d.get(item.v))continue;var p=g.vertices.get(item.v);
   if(forest.covers(Geo.point(p.lon(),p.lat()))){List<Integer> path=new ArrayList<>();for(int v=item.v;v!=start;v=prev.get(v))path.add(via.get(v));return new Approach(path,item.d);}
   for(var a:g.outgoing.get(item.v)){var e=g.edges.get(a.edge());if(e.osmId()==tunnel||!LebyazhyeRun.allowed(g,e)||!eligible(e,osm))continue;double nd=item.d+e.lengthM();if(nd<=APPROACH_LIMIT_M&&nd<d.getOrDefault(a.target(),Double.POSITIVE_INFINITY)){d.put(a.target(),nd);via.put(a.target(),e.id());prev.put(a.target(),item.v);q.add(new Q(a.target(),nd));}}
  }return null;
 }
 static Crossings crossings(Graph g,OsmData osm,Geometry forest){
  Geometry mf=LebyazhyeRun.metric(forest);List<Geometry> roads=new ArrayList<>();for(var w:osm.ways.values()){
   String name=w.tags().getOrDefault("name","").toLowerCase(Locale.ROOT);if(!name.contains("горьковское шоссе"))continue;
   LineString l=Geo.line(osm,w);if(l!=null)roads.add(LebyazhyeRun.metric(l));
  }
  Geometry highway=Geo.GF.buildGeometry(roads);Set<Long> candidates=new TreeSet<>();
  if(!highway.isEmpty())for(var w:osm.ways.values()){
   var t=w.tags();if(!TRAILS.contains(t.getOrDefault("highway",""))||!Walk.allowed(t)||!Set.of("yes","building_passage").contains(t.getOrDefault("tunnel","")))continue;
   // Motor-only underground roads and private passages are not pedestrian underpasses.
   if(!Set.of("footway","path","cycleway","steps","pedestrian","track").contains(t.getOrDefault("highway","")))continue;
   LineString line=Geo.line(osm,w);if(line==null)continue;Geometry m=LebyazhyeRun.metric(line);
   if(m.isWithinDistance(mf,NEAR_UNDERPASS_M)&&m.isWithinDistance(highway,ROAD_PROXIMITY_M))candidates.add(w.id());
  }
  Map<Long,List<Graph.Edge>> links=new HashMap<>();for(var e:g.edges)if(candidates.contains(e.osmId())&&LebyazhyeRun.allowed(g,e)&&eligible(e,osm))links.computeIfAbsent(e.osmId(),k->new ArrayList<>()).add(e);
  Set<Integer> all=new HashSet<>(),internal=new HashSet<>();List<Long> included=new ArrayList<>();var prepared=PreparedGeometryFactory.prepare(forest);
  for(long way:candidates){List<Graph.Edge> es=links.getOrDefault(way,List.of());if(es.isEmpty())continue;
   Map<Integer,Set<Integer>> neighbors=new TreeMap<>();Set<Integer> corridor=new HashSet<>();for(var e:es){neighbors.computeIfAbsent(e.from(),k->new HashSet<>()).add(e.to());neighbors.computeIfAbsent(e.to(),k->new HashSet<>()).add(e.from());corridor.add(e.id());}
   List<Integer> portals=neighbors.entrySet().stream().filter(e->e.getValue().size()==1).map(Map.Entry::getKey).toList();
   int connected=0;for(int portal:portals){Approach a=approach(g,osm,portal,way,prepared);if(a!=null){connected++;corridor.addAll(a.edges);}}
   if(connected==0)continue;
   // Add the reverse graph links as well (YOMGAQ stores directed arcs separately).
   Set<Long> pairs=new HashSet<>();for(int id:corridor){var e=g.edges.get(id);pairs.add(((long)e.from()<<32)|(e.to()&0xffffffffL));pairs.add(((long)e.to()<<32)|(e.from()&0xffffffffL));}
   for(int id:new ArrayList<>(corridor)){var e=g.edges.get(id);for(var a:g.outgoing.get(e.to())){var rev=g.edges.get(a.edge());if(rev.osmId()==e.osmId()&&LebyazhyeRun.allowed(g,rev)&&pairs.contains(((long)rev.from()<<32)|(rev.to()&0xffffffffL)))corridor.add(rev.id());}}
   all.addAll(corridor);included.add(way);
   // Record forest-to-forest detours; real external boundary crossings remain possible entrances.
   if(portals.size()>=2&&connected==portals.size())internal.addAll(corridor);
   System.out.printf("Gorky underpass %d: %d/%d portals connected, %d graph links%n",way,connected,portals.size(),corridor.size());
  }
  return new Crossings(List.copyOf(included),Set.copyOf(all),Set.copyOf(internal));
 }
 static String clipKey(Coordinate p,Coordinate a,Coordinate z,int from,int to){if(p.distance(a)<1e-9)return "v"+from;if(p.distance(z)<1e-9)return "v"+to;return "b"+Math.min(from,to)+"/"+Math.max(from,to)+"/"+coordinate(p.x,p.y);}
 static int clipNode(Builder b,Coordinate p,Coordinate a,Coordinate z,int from,int to){return b.node(clipKey(p,a,z,from,to),p);}
 static boolean validEntrance(Network n,String key){
  Integer v=n.topologyIds.get(key);if(v==null||!n.trailReachable.get(v))return false;
  return n.entranceCache.computeIfAbsent(v,root->{
   Node origin=n.nodes.get(root);BitSet visited=new BitSet();ArrayDeque<Integer> q=new ArrayDeque<>();visited.set(root);q.add(root);
   while(!q.isEmpty()){
    int from=q.remove();
    for(int i:n.out.get(from)){
     Arc a=n.arcs.get(i);
     for(Node w:n.coreWitness.getOrDefault(i,List.of()))if(Math.hypot((w.x-origin.x)*LebyazhyeRun.SX,(w.y-origin.y)*LebyazhyeRun.SY)>=ENTRY_MIN_DISPLACEMENT_M)return true;
     if(!visited.get(a.to)&&n.trailReachable.get(a.to)){visited.set(a.to);q.add(a.to);}
    }
   }return false;
  });
 }
 static void addClipped(Builder b,Geometry part,Coordinate a,Coordinate z,int from,int to,double len,double geomLen,boolean fw,boolean bw,boolean mappedTrail,org.locationtech.jts.geom.prep.PreparedGeometry interior){
  if(part instanceof LineString l){if(l.getLength()<1e-12)return;Coordinate p=l.getCoordinateN(0),q=l.getCoordinateN(l.getNumPoints()-1);if(p.distance(a)>q.distance(a)){Coordinate temp=p;p=q;q=temp;}
   int u=clipNode(b,p,a,z,from,to),v=clipNode(b,q,a,z,from,to);double d=len*l.getLength()/geomLen;
   boolean witness=mappedTrail&&interior.contains(Geo.point((p.x+q.x)/2,(p.y+q.y)/2));
   if(fw)b.arc(u,v,d,witness);if(bw)b.arc(v,u,d,witness);
  }else if(part instanceof GeometryCollection gc){for(int i=0;i<gc.getNumGeometries();i++)addClipped(b,gc.getGeometryN(i),a,z,from,to,len,geomLen,fw,bw,mappedTrail,interior);}
 }
 static Network build(Graph g,OsmData osm,Geometry forest,Geometry original,Geometry closed,Crossings crossings){
  Builder b=new Builder();var prepared=PreparedGeometryFactory.prepare(forest);Geometry gaps=forest.difference(original),roadGaps=closed.difference(original);var gapPrepared=PreparedGeometryFactory.prepare(gaps);var roadGapPrepared=PreparedGeometryFactory.prepare(roadGaps);Set<String> tunnelSegments=new HashSet<>();Envelope env=forest.getEnvelopeInternal();
  for(Graph.Edge e:g.edges){if(!LebyazhyeRun.allowed(g,e)||!e.osmType().equals("way"))continue;boolean trail=eligible(e,osm);var u=g.vertices.get(e.from());var v=g.vertices.get(e.to());Coordinate a=new Coordinate(u.lon(),u.lat()),z=new Coordinate(v.lon(),v.lat());boolean extended=crossings.edges.contains(e.id());if(!extended&&!env.intersects(new Envelope(a,z)))continue;
   if(a.distance(z)<1e-12){if(extended||(trail?prepared:roadGapPrepared).covers(Geo.point(a.x,a.y))){int x=b.node("v"+e.from(),a),y=b.node("v"+e.to(),z);if(e.forward())b.arc(x,y,e.lengthM());if(e.backward())b.arc(y,x,e.lengthM());}continue;}
   LineString line=Geo.line(a,z);if(!extended&&!(trail?prepared:roadGapPrepared).intersects(line))continue;
   Geometry inside=extended?(prepared.covers(line)?line:forest.intersection(line)):trail?(prepared.covers(line)?line:forest.intersection(line)):(roadGapPrepared.covers(line)?line:roadGaps.intersection(line));
   var way=osm.ways.get(e.osmId());boolean mappedTrail=way!=null&&MAPPED_TRAILS.contains(way.tags().getOrDefault("highway",""));
   int before=b.segments.size();
   addClipped(b,inside,a,z,e.from(),e.to(),e.lengthM(),line.getLength(),e.forward(),e.backward(),mappedTrail,prepared);
   if(extended&&!prepared.covers(line))addClipped(b,line.difference(forest),a,z,e.from(),e.to(),e.lengthM(),line.getLength(),e.forward(),e.backward(),false,prepared);
   if(crossings.ways.contains(e.osmId()))for(int i=before;i<b.segments.size();i++){Segment seg=b.segments.get(i);tunnelSegments.add(segmentKey(seg.a,seg.b));}
  }
  Network n=b.build();
  // A mapped trail must reach the forest core, not merely graze the outer boundary.
  var core=PreparedGeometryFactory.prepare(LebyazhyeRun.geographic(LebyazhyeRun.metric(forest).buffer(-ENTRY_MIN_INTERIOR_M)));
  for(int i=n.trailArcs.nextSetBit(0);i>=0;i=n.trailArcs.nextSetBit(i+1)){
   Arc a=n.arcs.get(i);Node u=n.nodes.get(a.from),v=n.nodes.get(a.to);List<Node> evidence=new ArrayList<>();
   for(Node w:List.of(u,new Node((u.x+v.x)/2,(u.y+v.y)/2),v))if(core.covers(Geo.point(w.x,w.y)))evidence.add(w);
   if(!evidence.isEmpty())n.coreWitness.put(i,evidence);
  }
  if(n.segments.isEmpty())throw new IllegalStateException("Empty forest trail network");for(int i=0;i<n.segments.size();i++){Segment s=n.segments.get(i);if(gapPrepared.covers(Geo.point((s.a.x+s.b.x)/2,(s.a.y+s.b.y)/2)))n.gapSegments.set(i);if(tunnelSegments.contains(segmentKey(s.a,s.b)))n.underpassSegments.set(i);}return n;
 }
 // The outward DAG contains all reachable graph arcs, not only a shortest-path tree.
 // At reconvergence the downstream capacity is shared between incoming outward arcs.
 // Consequently the total length is conserved, rather than counted once per possible route.
 static boolean outward(Arc a,double[] d){return d[a.to]>d[a.from]+1e-9;}
 static BranchPlan branches(Network n,double[] d,int[] order,int count){
  int[] in=new int[n.nodes.size()];double[] cap=new double[n.nodes.size()],edgeWeight=new double[n.arcs.size()];
  for(int j=0;j<count;j++)for(int i:n.out.get(order[j])){Arc a=n.arcs.get(i);if(outward(a,d))in[a.to]++;}
  int forks=0,unequal=0;
  for(int j=count-1;j>=0;j--){int v=order[j],num=0;double low=Double.POSITIVE_INFINITY,high=0;
   for(int i:n.out.get(v)){Arc a=n.arcs.get(i);if(!outward(a,d))continue;double w=a.len+cap[a.to]/in[a.to];edgeWeight[i]=w;cap[v]+=w;num++;low=Math.min(low,w);high=Math.max(high,w);}
   if(num>1){forks++;if(high-low>1e-8*Math.max(1,high))unequal++;}
  }
  return new BranchPlan(cap,edgeWeight,forks,unequal);
 }
 static Spread spread(Network n,List<Integer> seeds,double[] weights){
  int size=n.nodes.size(),bands=weights.length;double[] d=new double[size];double[][] mass=new double[size][bands],flow=new double[n.segments.size()][bands],start=new double[n.segments.size()][bands],end=new double[n.segments.size()][bands],low=new double[n.segments.size()][bands],high=new double[n.segments.size()][bands];for(double[] a:low)Arrays.fill(a,1);Arrays.fill(d,Double.POSITIVE_INFINITY);int[] order=new int[size];int count=0;
  double[] absorbed=new double[bands],terminal=new double[bands],half=new double[bands],reach=new double[bands];for(int k=0;k<bands;k++)half[k]=halfLife(weights[k]);
  PriorityQueue<Q> pq=new PriorityQueue<>(Comparator.comparingDouble(Q::d).thenComparingInt(Q::v));
  for(int v:seeds){d[v]=0;pq.add(new Q(v,0));}
  while(!pq.isEmpty()){Q q=pq.poll();if(q.d!=d[q.v])continue;order[count++]=q.v;for(int i:n.out.get(q.v)){Arc a=n.arcs.get(i);double nd=q.d+a.len;if(nd<d[a.to]){d[a.to]=nd;pq.add(new Q(a.to,nd));}}}
  BranchPlan plan=branches(n,d,order,count);double seedCapacity=0;for(int v:seeds)seedCapacity+=plan.capacity[v];
  for(int v:seeds){double share=seedCapacity>0?plan.capacity[v]/seedCapacity:1.0/seeds.size();for(int k=0;k<bands;k++)mass[v][k]=weights[k]*share;}
  for(int j=0;j<count;j++){int v=order[j];double capacity=plan.capacity[v];
   if(capacity==0){for(int k=0;k<bands;k++)terminal[k]+=mass[v][k];continue;}
   for(int i:n.out.get(v)){Arc a=n.arcs.get(i);double branch=plan.edgeWeight[i];if(branch<=0)continue;double share=branch/capacity;
    for(int k=0;k<bands;k++){double sent=mass[v][k]*share;if(sent==0)continue;double survival=surviving(a.len,half[k]),arrived=sent*survival,mid=sent*surviving(a.len/2,half[k]);mass[a.to][k]+=arrived;absorbed[k]+=sent-arrived;if(a.segment>=0){int sid=a.segment;boolean forward=n.segments.get(sid).a.equals(n.nodes.get(v));flow[sid][k]+=mid;start[sid][k]+=forward?sent:arrived;end[sid][k]+=forward?arrived:sent;double f=visibleFraction(sent,a.len,half[k]);if(f>0){low[sid][k]=Math.min(low[sid][k],forward?0:1-f);high[sid][k]=Math.max(high[sid][k],forward?f:1);reach[k]=Math.max(reach[k],d[v]+a.len*f);}}}
   }
  }
  for(int k=0;k<bands;k++)if(Math.abs(weights[k]-absorbed[k]-terminal[k])>1e-8*Math.max(1,weights[k]))throw new IllegalStateException("Forest mass balance "+absorbed[k]+" "+terminal[k]+" initial "+weights[k]);return new Spread(flow,start,end,low,high,absorbed,terminal,reach,plan.forks,plan.unequalForks);
 }
 // 55 fields: geometry/root, midpoint, start/end flow, exact root visible interval per band.
 static ArrayNode row(Segment s,int root,double[] mid,double[] start,double[] end,double[] low,double[] high){ArrayNode a=LebyazhyeRun.J.createArrayNode();a.add(Geo.round(s.a.x,7));a.add(Geo.round(s.a.y,7));a.add(Geo.round(s.b.x,7));a.add(Geo.round(s.b.y,7));a.add(root);for(double[] band:new double[][]{mid,start,end,low,high})for(double w:band)a.add(w);return a;}
 static boolean visible(double[] a,double[] b){for(int k=0;k<a.length;k++)if(b[k]>a[k])return true;return false;}
 static boolean aggregateVisible(double[] a,double[] b,double[] c,int k){return Math.max(a[k],Math.max(b[k],c[k]))>MIN_VISIBLE;}
 static ObjectNode export(Network n,ArrayNode entries,List<LebyazhyeRun.Entrance> candidates,ObjectNode data){
  double[][] total=new double[n.segments.size()][10],totalStart=new double[n.segments.size()][10],totalEnd=new double[n.segments.size()][10],totalLow=new double[n.segments.size()][10],totalHigh=new double[n.segments.size()][10];for(double[] a:totalLow)Arrays.fill(a,1);double[] matched=new double[10],unmatched=new double[10],stopped=new double[10],terminal=new double[10];ArrayNode roots=data.putArray("forestFlow"),totals=data.putArray("forestFlowTotal");
  int[] rootMasks=new int[entries.size()];double[][] rootDepth=new double[entries.size()][10];int mapped=0,weightedForks=0,unequalForks=0;for(int root=0;root<entries.size();root++){var e=entries.get(root);double[] w=new double[10];for(int k=0;k<10;k++)w[k]=e.get(k+2).asDouble();if(w[9]<=0)continue;
   List<Integer> seeds=candidates.get(root).topologyKeys().stream().filter(k->validEntrance(n,k)).map(n.topologyIds::get).distinct().sorted().toList();
   if(seeds.isEmpty()){for(int k=0;k<10;k++)unmatched[k]+=w[k];continue;}mapped++;Spread spread=spread(n,seeds,w);rootDepth[root]=spread.reachableDepth;weightedForks+=spread.forks;unequalForks+=spread.unequalForks;
   for(int k=0;k<10;k++){matched[k]+=w[k];stopped[k]+=spread.absorbed[k];terminal[k]+=spread.terminal[k];}
   for(int i=0;i<n.segments.size();i++){double[] a=spread.segmentMid[i],b=spread.start[i],c=spread.end[i],lo=spread.low[i],hi=spread.high[i];for(int k=0;k<10;k++){total[i][k]+=a[k];totalStart[i][k]+=b[k];totalEnd[i][k]+=c[k];if(hi[k]>lo[k]){totalLow[i][k]=Math.min(totalLow[i][k],lo[k]);totalHigh[i][k]=Math.max(totalHigh[i][k],hi[k]);}}if(visible(lo,hi)){roots.add(row(n.segments.get(i),root,a,b,c,lo,hi));for(int k=0;k<10;k++)if(hi[k]>lo[k])rootMasks[root]|=1<<k;}}
  }
  int mask=0,visibleGapSegments=0,visibleUnderpassSegments=0;for(int i=0;i<total.length;i++){boolean visible=false;for(int k=0;k<10;k++)if(aggregateVisible(total[i],totalStart[i],totalEnd[i],k)){visible=true;mask|=1<<k;}if(visible){if(n.gapSegments.get(i))visibleGapSegments++;if(n.underpassSegments.get(i))visibleUnderpassSegments++;totals.add(row(n.segments.get(i),-1,total[i],totalStart[i],totalEnd[i],totalLow[i],totalHigh[i]));}}
  ObjectNode summary=LebyazhyeRun.J.createObjectNode();summary.put("attenuation","entrance-weight-linear-visible-depth");summary.put("branchPolicy","downstream-length-shared-at-merges");summary.put("weightedForks",weightedForks);summary.put("unequalForks",unequalForks);summary.put("depthMultiplier",1);summary.put("initialSegmentWeight","continuous-endpoint-flow");summary.put("referenceWeight",REFERENCE_WEIGHT);summary.put("referenceDepthM",REFERENCE_DEPTH_M);summary.put("minHalfLifeM",0);summary.put("flowRowFields",55);summary.put("rootClipping","exact-one-equivalent");summary.put("depth2M",visibleDepth(2));summary.put("depth10M",visibleDepth(10));summary.put("depth1000M",visibleDepth(1000));summary.put("depth4000M",visibleDepth(4000));summary.put("depth40000M",visibleDepth(40000));summary.set("entryVisibleDepthM",LebyazhyeRun.J.valueToTree(rootDepth));summary.put("minVisible",MIN_VISIBLE);summary.put("networkSegments",n.segments.size());summary.put("networkNodes",n.nodes.size());summary.put("mappedInteriorTrailArcs",n.trailArcs.cardinality());summary.put("coreTrailWitnessArcs",n.coreWitness.size());summary.put("trailReachableNodes",n.trailReachable.cardinality());summary.put("mappedEntrances",mapped);summary.put("visibleSegments",totals.size());summary.put("gapSegments",n.gapSegments.cardinality());summary.put("visibleGapSegments",visibleGapSegments);summary.put("underpassSegments",n.underpassSegments.cardinality());summary.put("visibleUnderpassSegments",visibleUnderpassSegments);summary.put("entrySegmentRows",roots.size());summary.put("visibleMask",mask);summary.set("entryMasks",LebyazhyeRun.J.valueToTree(rootMasks));summary.set("matchedWeight",LebyazhyeRun.numbers(matched));summary.set("unmatchedWeight",LebyazhyeRun.numbers(unmatched));summary.set("stoppedWeight",LebyazhyeRun.numbers(stopped));summary.set("terminalWeight",LebyazhyeRun.numbers(terminal));return summary;
 }
 static void selfTest(){
  Builder gate=new Builder();
  for(int i=0;i<9;i++)gate.node("v"+i,new Coordinate(49+i*.0001,55.8));
  int far=gate.node("far",new Coordinate(49.003,55.8));
  gate.arc(0,1,23);gate.arc(1,0,23); // residential dead end
  gate.arc(2,3,20);gate.arc(3,far,180,true); // street reaches deep mapped path
  gate.arc(5,6,30,true);gate.arc(6,5,30,true); // mapped micro-stub
  gate.arc(7,8,10,true); // boundary-parallel path, no core witness
  Network validated=gate.build();
  for(int i=validated.trailArcs.nextSetBit(0);i>=0;i=validated.trailArcs.nextSetBit(i+1)){
   Arc a=validated.arcs.get(i);if(a.from==3||a.from==5||a.from==6)validated.coreWitness.put(i,List.of(validated.nodes.get(a.to)));
  }
  if(validEntrance(validated,"v0")||validEntrance(validated,"v5")||validEntrance(validated,"v7")||!validEntrance(validated,"v2")||!validEntrance(validated,"v3")||validEntrance(validated,"missing"))throw new AssertionError("Real trail entrance and minimum penetration validation");

  Builder b=new Builder();for(int i=0;i<4;i++)b.node("v"+i,new Coordinate(i,i));double len=halfLife(4000);b.arc(0,1,len);b.arc(1,2,len);b.arc(1,3,3*len);b.arc(2,1,len);Network n=b.build();Spread s=spread(n,List.of(0),new double[]{4000,40000});
  // 2000 reaches the fork; one quarter takes the short branch, three quarters the long branch.
  if(Math.abs(s.segmentMid[0][0]-4000*Math.sqrt(.5))>1e-8||Math.abs(s.segmentMid[1][0]-500*Math.sqrt(.5))>1e-8||Math.abs(s.segmentMid[2][0]-1500*Math.sqrt(.125))>1e-8||Math.abs(s.terminal[0]-437.5)>1e-8||s.unequalForks!=1)throw new AssertionError("Forest weighted split/attenuation");
  if(Math.abs(visibleDepth(40000)/visibleDepth(4000)-10)>1e-8||Math.abs(visibleDepth(4000)-2000)>1e-8||Math.abs(visibleDepth(40000)-20000)>1e-8)throw new AssertionError("Depth must scale 10x and match original attenuation");
  for(double w:new double[]{2,10,20,100,1000,1258,4000,40000})if(Math.abs(visibleDepth(w)-.5*w)>1e-8)throw new AssertionError("Linear depth at weight "+w);
  Builder line=new Builder();line.node("a",new Coordinate(49,55));line.node("b",new Coordinate(49.1,55));line.arc(0,1,30000);
  Spread check=spread(line.build(),List.of(0),new double[]{1,2,10,1258,40000});
  for(int k=0;k<5;k++){double want=new double[]{0,1,5,629,20000}[k];if(Math.abs(check.reachableDepth[k]-want)>1e-8||Math.abs(check.high[0][k]-(want/30000))>1e-8)throw new AssertionError("Exact cut inside long edge "+k);}
  // Diamond: both branches lead to the same 100 m tail. Each gets half of that tail.
  Builder c=new Builder();for(int i=0;i<5;i++)c.node("v"+i,new Coordinate(i,i));c.arc(0,1,10);c.arc(0,2,12);c.arc(1,3,10);c.arc(2,3,20);c.arc(3,4,100);
  BranchPlan diamond=branches(c.build(),new double[]{0,10,12,20,120},new int[]{0,1,2,3,4},5);
  if(Math.abs(diamond.capacity[0]-152)>1e-9||Math.abs(diamond.edgeWeight[0]-70)>1e-9||Math.abs(diamond.edgeWeight[1]-82)>1e-9)throw new AssertionError("Shared branch length double counted");
 }
}

