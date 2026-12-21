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
 static final double MIN_VISIBLE=1.0, MIN_HALF_LIFE_M=75, REFERENCE_WEIGHT=4000, REFERENCE_DEPTH_M=6000;
 static final double LOG2=Math.log(2);
 static final Set<String> TRAILS=Set.of("path","footway","track","pedestrian","steps","bridleway","cycleway","service","living_street","residential","unclassified");
 record Node(double x,double y){}
 record Arc(int from,int to,double len,int segment){}
 record Segment(Node a,Node b){}
 record Q(int v,double d){}
 record Network(List<Node> nodes,List<Arc> arcs,List<List<Integer>> out,List<Segment> segments,Map<String,List<Integer>> byCoord,BitSet gapSegments){}
 record Spread(double[][] segmentMid,double[] absorbed,double[] terminal,double[] reachableDepth,int forks,int unequalForks){}
 record BranchPlan(double[] capacity,double[] edgeWeight,int forks,int unequalForks){}
 // On an unbranched trail the visible range (one apartment-equivalent) is proportional to the initial weight.
 static double halfLife(double weight){return weight<=1?MIN_HALF_LIFE_M:Math.max(MIN_HALF_LIFE_M,REFERENCE_DEPTH_M*weight/REFERENCE_WEIGHT*LOG2/Math.log(weight));}
 static double visibleDepth(double weight){return weight<=1?0:halfLife(weight)*Math.log(weight)/LOG2;}
 static String coordinate(double x,double y){return Math.round(x*1e8)+"/"+Math.round(y*1e8);}
 static String segmentKey(Node a,Node b){String x=coordinate(a.x,a.y),y=coordinate(b.x,b.y);return x.compareTo(y)<=0?x+"|"+y:y+"|"+x;}
 static class Builder {
  List<Node> nodes=new ArrayList<>();List<Arc> arcs=new ArrayList<>();List<List<Integer>> out=new ArrayList<>();List<Segment> segments=new ArrayList<>();
  Map<String,Integer> ids=new HashMap<>(),segmentIds=new HashMap<>();Map<String,List<Integer>> byCoord=new HashMap<>();Set<Long> directed=new HashSet<>();
  int node(String id,Coordinate p){return ids.computeIfAbsent(id,k->{int i=nodes.size();nodes.add(new Node(p.x,p.y));out.add(new ArrayList<>());byCoord.computeIfAbsent(coordinate(p.x,p.y),z->new ArrayList<>()).add(i);return i;});}
  void arc(int a,int b,double length){if(a==b)return;long key=((long)a<<32)|(b&0xffffffffL);if(!directed.add(key))return;Node x=nodes.get(a),y=nodes.get(b);int segment=-1;if(!coordinate(x.x,x.y).equals(coordinate(y.x,y.y)))segment=segmentIds.computeIfAbsent(segmentKey(x,y),k->{segments.add(new Segment(x,y));return segments.size()-1;});out.get(a).add(arcs.size());arcs.add(new Arc(a,b,Math.max(.01,length),segment));}
  Network build(){return new Network(nodes,arcs,out,segments,byCoord,new BitSet());}
 }
 static boolean eligible(Graph.Edge e,OsmData osm){if(!e.osmType().equals("way")||e.osmId()<0)return false;var w=osm.ways.get(e.osmId());return w==null||TRAILS.contains(w.tags().getOrDefault("highway",""));}
 static int clipNode(Builder b,Coordinate p,Coordinate a,Coordinate z,int from,int to){if(p.distance(a)<1e-9)return b.node("v"+from,a);if(p.distance(z)<1e-9)return b.node("v"+to,z);return b.node("b"+coordinate(p.x,p.y),p);}
 static void addClipped(Builder b,Geometry part,Coordinate a,Coordinate z,int from,int to,double len,double geomLen,boolean fw,boolean bw){
  if(part instanceof LineString l){if(l.getLength()<1e-12)return;Coordinate p=l.getCoordinateN(0),q=l.getCoordinateN(l.getNumPoints()-1);if(p.distance(a)>q.distance(a)){Coordinate temp=p;p=q;q=temp;}
   int u=clipNode(b,p,a,z,from,to),v=clipNode(b,q,a,z,from,to);double d=len*l.getLength()/geomLen;if(fw)b.arc(u,v,d);if(bw)b.arc(v,u,d);
  }else if(part instanceof GeometryCollection gc){for(int i=0;i<gc.getNumGeometries();i++)addClipped(b,gc.getGeometryN(i),a,z,from,to,len,geomLen,fw,bw);}
 }
 static Network build(Graph g,OsmData osm,Geometry forest,Geometry original){
  Builder b=new Builder();var prepared=PreparedGeometryFactory.prepare(forest);Geometry gaps=forest.difference(original);var gapPrepared=PreparedGeometryFactory.prepare(gaps);Envelope env=forest.getEnvelopeInternal();
  for(Graph.Edge e:g.edges){if(!LebyazhyeRun.allowed(g,e)||!e.osmType().equals("way"))continue;boolean trail=eligible(e,osm);var u=g.vertices.get(e.from());var v=g.vertices.get(e.to());Coordinate a=new Coordinate(u.lon(),u.lat()),z=new Coordinate(v.lon(),v.lat());if(!env.intersects(new Envelope(a,z)))continue;
   if(a.distance(z)<1e-12){if((trail?prepared:gapPrepared).covers(Geo.point(a.x,a.y))){int x=b.node("v"+e.from(),a),y=b.node("v"+e.to(),z);if(e.forward())b.arc(x,y,e.lengthM());if(e.backward())b.arc(y,x,e.lengthM());}continue;}
   LineString line=Geo.line(a,z);if(!(trail?prepared:gapPrepared).intersects(line))continue;
   Geometry inside=trail?(prepared.covers(line)?line:forest.intersection(line)):(gapPrepared.covers(line)?line:gaps.intersection(line));addClipped(b,inside,a,z,e.from(),e.to(),e.lengthM(),line.getLength(),e.forward(),e.backward());
  }
  Network n=b.build();if(n.segments.isEmpty())throw new IllegalStateException("Empty forest trail network");for(int i=0;i<n.segments.size();i++){Segment s=n.segments.get(i);if(gapPrepared.covers(Geo.point((s.a.x+s.b.x)/2,(s.a.y+s.b.y)/2)))n.gapSegments.set(i);}return n;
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
  int size=n.nodes.size(),bands=weights.length;double[] d=new double[size];double[][] mass=new double[size][bands],flow=new double[n.segments.size()][bands];Arrays.fill(d,Double.POSITIVE_INFINITY);int[] order=new int[size];int count=0;
  double[] absorbed=new double[bands],terminal=new double[bands],half=new double[bands],reach=new double[bands];for(int k=0;k<bands;k++)half[k]=halfLife(weights[k]);
  PriorityQueue<Q> pq=new PriorityQueue<>(Comparator.comparingDouble(Q::d).thenComparingInt(Q::v));
  for(int v:seeds){d[v]=0;pq.add(new Q(v,0));}
  while(!pq.isEmpty()){Q q=pq.poll();if(q.d!=d[q.v])continue;order[count++]=q.v;for(int i:n.out.get(q.v)){Arc a=n.arcs.get(i);double nd=q.d+a.len;if(nd<d[a.to]){d[a.to]=nd;pq.add(new Q(a.to,nd));}}}
  BranchPlan plan=branches(n,d,order,count);double seedCapacity=0;for(int v:seeds)seedCapacity+=plan.capacity[v];
  for(int v:seeds){double share=seedCapacity>0?plan.capacity[v]/seedCapacity:1.0/seeds.size();for(int k=0;k<bands;k++)mass[v][k]=weights[k]*share;}
  for(int j=0;j<count;j++){int v=order[j];double capacity=plan.capacity[v];
   if(capacity==0){for(int k=0;k<bands;k++)terminal[k]+=mass[v][k];continue;}
   for(int i:n.out.get(v)){Arc a=n.arcs.get(i);double branch=plan.edgeWeight[i];if(branch<=0)continue;double share=branch/capacity;
    for(int k=0;k<bands;k++){double sent=mass[v][k]*share;if(sent==0)continue;double survival=Math.exp(-LOG2*a.len/half[k]),arrived=sent*survival,mid=sent*Math.sqrt(survival);mass[a.to][k]+=arrived;absorbed[k]+=sent-arrived;if(a.segment>=0){flow[a.segment][k]+=mid;if(mid>=MIN_VISIBLE)reach[k]=Math.max(reach[k],d[v]+a.len/2);}}
   }
  }
  for(int k=0;k<bands;k++)if(Math.abs(weights[k]-absorbed[k]-terminal[k])>1e-8*Math.max(1,weights[k]))throw new IllegalStateException("Forest mass balance "+absorbed[k]+" "+terminal[k]+" initial "+weights[k]);return new Spread(flow,absorbed,terminal,reach,plan.forks,plan.unequalForks);
 }
 static ArrayNode row(Segment s,int root,double[] weights){ArrayNode a=LebyazhyeRun.J.createArrayNode();a.add(Geo.round(s.a.x,7));a.add(Geo.round(s.a.y,7));a.add(Geo.round(s.b.x,7));a.add(Geo.round(s.b.y,7));a.add(root);for(double w:weights)a.add(LebyazhyeRun.round(w));return a;}
 static boolean visible(double[] a){for(double w:a)if(w>=MIN_VISIBLE)return true;return false;}
 static ObjectNode export(Network n,ArrayNode entries,ObjectNode data){
  double[][] total=new double[n.segments.size()][10];double[] matched=new double[10],unmatched=new double[10],stopped=new double[10],terminal=new double[10];ArrayNode roots=data.putArray("forestFlow"),totals=data.putArray("forestFlowTotal");
  int[] rootMasks=new int[entries.size()];double[][] rootDepth=new double[entries.size()][10];int mapped=0,weightedForks=0,unequalForks=0;for(int root=0;root<entries.size();root++){var e=entries.get(root);double[] w=new double[10];for(int k=0;k<10;k++)w[k]=e.get(k+2).asDouble();if(w[9]<=0)continue;
   String key=coordinate(e.get(0).asDouble(),e.get(1).asDouble()); // exported entry coords rounded to 7 decimals
   List<Integer> seeds=new ArrayList<>();double best=Double.POSITIVE_INFINITY;
   // match only an actual clipped boundary vertex very close to the original entry; no artificial straight-line connection.
   for(int v=0;v<n.nodes.size();v++){if(n.out.get(v).isEmpty())continue;Node p=n.nodes.get(v);double dx=(p.x-e.get(0).asDouble())*62500,dy=(p.y-e.get(1).asDouble())*111320,d=Math.hypot(dx,dy);if(d>.25)continue;if(d<best-.01){best=d;seeds.clear();seeds.add(v);}else if(d<=best+.01)seeds.add(v);}
   if(seeds.isEmpty()){for(int k=0;k<10;k++)unmatched[k]+=w[k];continue;}mapped++;Spread spread=spread(n,seeds,w);rootDepth[root]=spread.reachableDepth;weightedForks+=spread.forks;unequalForks+=spread.unequalForks;
   for(int k=0;k<10;k++){matched[k]+=w[k];stopped[k]+=spread.absorbed[k];terminal[k]+=spread.terminal[k];}
   for(int i=0;i<n.segments.size();i++){double[] a=spread.segmentMid[i];for(int k=0;k<10;k++)total[i][k]+=a[k];if(visible(a)){roots.add(row(n.segments.get(i),root,a));for(int k=0;k<10;k++)if(a[k]>=MIN_VISIBLE)rootMasks[root]|=1<<k;}}
  }
  int mask=0,visibleGapSegments=0;for(int i=0;i<total.length;i++)if(visible(total[i])){if(n.gapSegments.get(i))visibleGapSegments++;totals.add(row(n.segments.get(i),-1,total[i]));for(int k=0;k<10;k++)if(total[i][k]>=MIN_VISIBLE)mask|=1<<k;}
  ObjectNode summary=LebyazhyeRun.J.createObjectNode();summary.put("attenuation","entrance-weight-linear-visible-depth");summary.put("branchPolicy","downstream-length-shared-at-merges");summary.put("weightedForks",weightedForks);summary.put("unequalForks",unequalForks);summary.put("depthMultiplier",3);summary.put("referenceWeight",REFERENCE_WEIGHT);summary.put("referenceDepthM",REFERENCE_DEPTH_M);summary.put("minHalfLifeM",MIN_HALF_LIFE_M);summary.put("depth4000M",visibleDepth(4000));summary.put("depth40000M",visibleDepth(40000));summary.set("entryVisibleDepthM",LebyazhyeRun.J.valueToTree(rootDepth));summary.put("minVisible",MIN_VISIBLE);summary.put("networkSegments",n.segments.size());summary.put("networkNodes",n.nodes.size());summary.put("mappedEntrances",mapped);summary.put("visibleSegments",totals.size());summary.put("gapSegments",n.gapSegments.cardinality());summary.put("visibleGapSegments",visibleGapSegments);summary.put("entrySegmentRows",roots.size());summary.put("visibleMask",mask);summary.set("entryMasks",LebyazhyeRun.J.valueToTree(rootMasks));summary.set("matchedWeight",LebyazhyeRun.numbers(matched));summary.set("unmatchedWeight",LebyazhyeRun.numbers(unmatched));summary.set("stoppedWeight",LebyazhyeRun.numbers(stopped));summary.set("terminalWeight",LebyazhyeRun.numbers(terminal));return summary;
 }
 static void selfTest(){
  Builder b=new Builder();for(int i=0;i<4;i++)b.node("v"+i,new Coordinate(i,i));double len=halfLife(4000);b.arc(0,1,len);b.arc(1,2,len);b.arc(1,3,3*len);b.arc(2,1,len);Network n=b.build();Spread s=spread(n,List.of(0),new double[]{4000,40000});
  // 2000 reaches the fork; one quarter takes the short branch, three quarters the long branch.
  if(Math.abs(s.segmentMid[0][0]-4000*Math.sqrt(.5))>1e-8||Math.abs(s.segmentMid[1][0]-500*Math.sqrt(.5))>1e-8||Math.abs(s.segmentMid[2][0]-1500*Math.sqrt(.125))>1e-8||Math.abs(s.terminal[0]-437.5)>1e-8||s.unequalForks!=1)throw new AssertionError("Forest weighted split/attenuation");
  if(Math.abs(visibleDepth(40000)/visibleDepth(4000)-10)>1e-8||Math.abs(visibleDepth(4000)-6000)>1e-8||Math.abs(visibleDepth(40000)-60000)>1e-8)throw new AssertionError("Depth must scale 10x and 3x versus v5");
  // Diamond: both branches lead to the same 100 m tail. Each gets half of that tail.
  Builder c=new Builder();for(int i=0;i<5;i++)c.node("v"+i,new Coordinate(i,i));c.arc(0,1,10);c.arc(0,2,12);c.arc(1,3,10);c.arc(2,3,20);c.arc(3,4,100);
  BranchPlan diamond=branches(c.build(),new double[]{0,10,12,20,120},new int[]{0,1,2,3,4},5);
  if(Math.abs(diamond.capacity[0]-152)>1e-9||Math.abs(diamond.edgeWeight[0]-70)>1e-9||Math.abs(diamond.edgeWeight[1]-82)>1e-9)throw new AssertionError("Shared branch length double counted");
 }
}
