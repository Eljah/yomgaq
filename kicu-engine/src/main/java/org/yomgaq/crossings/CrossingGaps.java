package org.yomgaq.crossings;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.xml.stream.*;

/** Geometry screening, not a legal classification of roads. All distances in ground metres. */
public final class CrossingGaps {
    static final double MIN_LAT=55.5569494, MIN_LON=48.7235616, MAX_LAT=55.9538704, MAX_LON=49.4521040;
    static final String BOX=MIN_LAT+","+MIN_LON+","+MAX_LAT+","+MAX_LON;
    static final double Y=111195.08, X=Y*Math.cos(Math.toRadians((MIN_LAT+MAX_LAT)/2));
    static final Set<String> SHARED_LOCAL=Set.of("service","residential","living_street");
    static final Set<String> MOTOR=Set.of("motorway","trunk","primary","secondary","tertiary","residential","unclassified","living_street","service","primary_link","secondary_link","tertiary_link","trunk_link","motorway_link");
    static final Set<String> PED=Set.of("footway","path","pedestrian","steps");
    static final double SNAP=3, DEDUP=5, SIDEWALK=20, STEP=10;
    record P(double x,double y) {
        static P of(double lat,double lon){return new P((lon-MIN_LON)*X,(lat-MIN_LAT)*Y);}
        double lat(){return y/Y+MIN_LAT;} double lon(){return x/X+MIN_LON;}
        double dist(P p){return Math.hypot(x-p.x,y-p.y);}
        P at(P p,double t){return new P(x+(p.x-x)*t,y+(p.y-y)*t);}
    }
    record V(long id,P p) {}
    static final class Way {
        long id; List<V> v=new ArrayList<>(); Map<String,String> tags=new HashMap<>(); double[] cum;
        Way(long id){this.id=id;}
        String tag(String k){return tags.getOrDefault(k,"");}
        String name(){return tag("name").strip();}
        String klass(){return tag("highway");}
        String layer(){if(tags.containsKey("layer"))return tag("layer");if(tag("bridge").matches("yes|viaduct|movable|boardwalk"))return "1";if(tag("tunnel").equals("yes"))return "-1";return "0";}
        boolean restricted(){return Set.of("no","private").contains(tag("foot"))||(!tag("foot").matches("yes|designated|permissive")&&Set.of("no","private").contains(tag("access")));}
        boolean gradeOnly(){return klass().matches("motorway(_link)?")||tag("motorroad").equals("yes");}
        boolean major(){
            if(!MOTOR.contains(klass())||tag("area").equals("yes"))return false;
            // Reuse the sidewalk model: ordinary two-way local roads are shared space.
            // Do not discard public roads merely because walking is prohibited.
            String motorAccess=tag("motorcar");if(motorAccess.isEmpty())motorAccess=tag("motor_vehicle");if(motorAccess.isEmpty())motorAccess=tag("vehicle");if(motorAccess.isEmpty())motorAccess=tag("access");
            if(Set.of("no","private").contains(motorAccess))return false;
            boolean explicitlyRestricted=Set.of("no","private").contains(tag("foot"))||gradeOnly()||tag("expressway").equals("yes")||tag("dual_carriageway").equals("yes");
            return !SHARED_LOCAL.contains(klass())||one()||tag("junction").matches("roundabout|circular")||explicitlyRestricted;
        }
        String chainKey(){return !name().isEmpty()?"name:"+name():!tag("ref").isBlank()?"ref:"+tag("ref"):"class:"+klass();}
        boolean foot(){return PED.contains(klass())&&!restricted();}
        boolean grade(){return (!tag("bridge").isEmpty()&&!tag("bridge").equals("no"))||(!tag("tunnel").isEmpty()&&!Set.of("no","building_passage","culvert").contains(tag("tunnel")));}
        boolean explicit(){return !Set.of("no","informal").contains(tag("crossing"))&&(tag("footway").equals("crossing")||(!tag("crossing").isEmpty()));}
        boolean side(){for(String k:List.of("sidewalk","sidewalk:left","sidewalk:right","sidewalk:both"))if(tag(k).matches("yes|left|right|both|separate"))return true;return false;}
        boolean one(){return tag("oneway").matches("yes|1|-1|true");}
        void init(){cum=new double[v.size()];for(int i=1;i<v.size();i++)cum[i]=cum[i-1]+v.get(i).p.dist(v.get(i-1).p);}
        double len(){return cum[cum.length-1];}
    }
    record Crossing(long id,P p,Map<String,String> tags) {}
    record Data(List<Way> ways,List<Crossing> crossings,String stamp) {}
    static String attr(XMLStreamReader r,String name){return r.getAttributeValue(null,name);}
    static Data read(Path path) throws Exception {
        XMLInputFactory f=XMLInputFactory.newFactory();f.setProperty(XMLInputFactory.SUPPORT_DTD,false);f.setProperty("javax.xml.stream.isSupportingExternalEntities",false);
        List<Way> ways=new ArrayList<>();List<Crossing> crossings=new ArrayList<>();Map<Long,P> nodes=new HashMap<>();String stamp="";
        try(InputStream in=Files.newInputStream(path)){
            XMLStreamReader r=f.createXMLStreamReader(in);Way w=null;Crossing n=null;
            while(r.hasNext()){
                int e=r.next();
                if(e==XMLStreamConstants.START_ELEMENT){
                    switch(r.getLocalName()){
                        case "meta" -> {String s=attr(r,"osm_base");if(s!=null)stamp=s;}
                        case "remark" -> throw new IOException("Overpass error: "+r.getElementText());
                        case "way" -> w=new Way(Long.parseLong(attr(r,"id")));
                        case "node" -> {n=new Crossing(Long.parseLong(attr(r,"id")),P.of(Double.parseDouble(attr(r,"lat")),Double.parseDouble(attr(r,"lon"))),new HashMap<>());nodes.put(n.id,n.p);}
                        case "nd" -> {if(w!=null){String lat=attr(r,"lat"),lon=attr(r,"lon"),ref=attr(r,"ref");if(lat!=null&&lon!=null)w.v.add(new V(ref==null?0:Long.parseLong(ref),P.of(Double.parseDouble(lat),Double.parseDouble(lon))));else if(ref!=null&&nodes.containsKey(Long.parseLong(ref)))w.v.add(new V(Long.parseLong(ref),nodes.get(Long.parseLong(ref))));else throw new IOException("Missing way geometry");}}
                        case "tag" -> {String k=attr(r,"k"),v=attr(r,"v");if(w!=null)w.tags.put(k,v);else if(n!=null)n.tags.put(k,v);}
                    }
                }else if(e==XMLStreamConstants.END_ELEMENT){
                    if(r.getLocalName().equals("way")&&w!=null){if(w.v.size()>1&&w.tags.containsKey("highway")){w.init();if(w.len()>0.01)ways.add(w);}w=null;}
                    if(r.getLocalName().equals("node")&&n!=null){if("crossing".equals(n.tags.get("highway"))&&!Set.of("no","informal").contains(n.tags.getOrDefault("crossing",""))&&!"no".equals(n.tags.get("foot")))crossings.add(n);n=null;}
                }
            }
            r.close();
        }
        return new Data(ways,crossings,stamp);
    }
    static void validate(Data d,boolean fresh) throws IOException {
        if(d.ways.size()<10000||d.crossings.size()<1000)throw new IOException("Incomplete Kazan extract: "+d.ways.size()+" ways, "+d.crossings.size()+" crossings");
        Instant t;try{t=Instant.parse(d.stamp);}catch(Exception e){throw new IOException("Missing OSM timestamp",e);}
        if(fresh&&(t.isBefore(Instant.now().minus(Duration.ofDays(7)))||t.isAfter(Instant.now().plus(Duration.ofDays(1)))))throw new IOException("Not a fresh OSM snapshot: "+t);
    }
    static void download(Path dest) throws Exception {
        String query="[out:xml][timeout:180];(way[highway]("+BOX+");node[highway=crossing]("+BOX+"););out body geom;";
        List<String> urls=new ArrayList<>();String custom=System.getenv("OVERPASS_URL");if(custom!=null&&!custom.isBlank())urls.add(custom);
        urls.addAll(List.of("https://overpass-api.de/api/interpreter","https://overpass.kumi.systems/api/interpreter","https://overpass.private.coffee/api/interpreter"));
        HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
        Path tmp=dest.resolveSibling(dest.getFileName()+".tmp");
        for(String url:urls)for(String method:List.of("GET","POST")){try{
            System.out.println("Downloading "+method+" "+url+" bbox "+BOX);
            String encoded="data="+URLEncoder.encode(query,StandardCharsets.UTF_8);HttpRequest.Builder builder=HttpRequest.newBuilder(URI.create(method.equals("GET")?url+"?"+encoded:url)).timeout(Duration.ofMinutes(3)).header("User-Agent","KICU-crossing-gaps/1.1 (+https://github.com/Eljah/yomgaq)");HttpRequest req=(method.equals("GET")?builder.GET():builder.header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(encoded))).build();
            HttpResponse<Path> resp=http.send(req,HttpResponse.BodyHandlers.ofFile(tmp));
            if(resp.statusCode()!=200)throw new IOException("HTTP "+resp.statusCode());
            Data d=read(tmp);validate(d,true);Files.move(tmp,dest,StandardCopyOption.REPLACE_EXISTING);System.out.println("OSM "+d.stamp+" "+d.ways.size()+" ways / "+d.crossings.size()+" crossings");return;
        }catch(Exception ex){System.err.println(url+": "+ex.getMessage());Files.deleteIfExists(tmp);}}
        throw new IOException("Fresh OSM download failed on every endpoint; existing published data must be preserved");
    }
    record Projection(double distance,double t){}
    static Projection project(P p,P a,P b){double dx=b.x-a.x,dy=b.y-a.y,den=dx*dx+dy*dy;double t=den==0?0:Math.max(0,Math.min(1,((p.x-a.x)*dx+(p.y-a.y)*dy)/den));return new Projection(p.dist(a.at(b,t)),t);}
    static double sin(P a,P b,P c,P d){double x=b.x-a.x,y=b.y-a.y,u=d.x-c.x,v=d.y-c.y;return Math.abs(x*v-y*u)/(Math.hypot(x,y)*Math.hypot(u,v)+1e-15);}
    static double intersect(P a,P b,P c,P d){double x=b.x-a.x,y=b.y-a.y,u=d.x-c.x,v=d.y-c.y,den=x*v-y*u;if(Math.abs(den)<1e-8)return Double.NaN;double h=c.x-a.x,k=c.y-a.y,t=(h*v-k*u)/den,s=(h*y-k*x)/den;return t>=-1e-7&&t<=1+1e-7&&s>=-1e-7&&s<=1+1e-7?Math.max(0,Math.min(1,t)):Double.NaN;}
    static final class Grid<T> {
        final Map<Long,List<T>> map=new HashMap<>(); final double size=80;
        long key(int x,int y){return ((long)x<<32)^(y&0xffffffffL);}
        int floor(double a){return (int)Math.floor(a/size);}
        void add(T item,P a,P b){for(int x=floor(Math.min(a.x,b.x));x<=floor(Math.max(a.x,b.x));x++)for(int y=floor(Math.min(a.y,b.y));y<=floor(Math.max(a.y,b.y));y++)map.computeIfAbsent(key(x,y),k->new ArrayList<>()).add(item);}
        Set<T> query(P a,P b,double pad){Set<T> r=Collections.newSetFromMap(new IdentityHashMap<>());for(int x=floor(Math.min(a.x,b.x)-pad);x<=floor(Math.max(a.x,b.x)+pad);x++)for(int y=floor(Math.min(a.y,b.y)-pad);y<=floor(Math.max(a.y,b.y)+pad);y++)r.addAll(map.getOrDefault(key(x,y),List.of()));return r;}
    }
    record Seg(Way w,P a,P b,int i){}
    record Event(double at,String kind,long id){}
    record Sample(double at,double metres,boolean supported){}
    static final class Road {
        final Way w; final List<Event> events=new ArrayList<>();final List<Sample> samples=new ArrayList<>(); final List<Double> junctions=new ArrayList<>();
        Road(Way w){this.w=w;}
    }
    static String vertex(V v){return v.id!=0?"n"+v.id:"p"+Math.round(v.p.x*100)+":"+Math.round(v.p.y*100);}
    static String endpoint(Way w,int rev){return w.chainKey()+"\u0000"+vertex(w.v.get(rev==0?0:w.v.size()-1));}
    static boolean sameLevel(Way a,Way b){return a.layer().equals(b.layer());}
    static final class Hit {
        final Road r;final double pos,dist;Hit(Road r,double pos,double dist){this.r=r;this.pos=pos;this.dist=dist;}
    }
    static double[] clipSegment(P a,P b){
        double dx=b.x-a.x,dy=b.y-a.y,t0=0,t1=1;
        double[] ps={-dx,dx,-dy,dy},qs={a.x,(MAX_LON-MIN_LON)*X-a.x,a.y,(MAX_LAT-MIN_LAT)*Y-a.y};
        for(int i=0;i<4;i++){if(Math.abs(ps[i])<1e-12){if(qs[i]<0)return null;}else{double r=qs[i]/ps[i];if(ps[i]<0)t0=Math.max(t0,r);else t1=Math.min(t1,r);if(t0>t1)return null;}}
        return t1-t0<1e-12?null:new double[]{t0,t1};
    }
    static List<Way> clip(Way w){
        List<Way> out=new ArrayList<>();Way cur=null;
        for(int i=1;i<w.v.size();i++){V a=w.v.get(i-1),b=w.v.get(i);double[] t=clipSegment(a.p,b.p);
            if(t==null){if(cur!=null){cur.init();out.add(cur);cur=null;}continue;}
            V u=t[0]<1e-10?a:new V(0,a.p.at(b.p,t[0]));V v=t[1]>1-1e-10?b:new V(0,a.p.at(b.p,t[1]));
            if(cur==null||cur.v.get(cur.v.size()-1).p.dist(u.p)>1e-5){if(cur!=null){cur.init();out.add(cur);}cur=new Way(w.id);cur.tags.putAll(w.tags);cur.v.add(u);}
            cur.v.add(v);
            if(t[1]<1-1e-10){cur.init();out.add(cur);cur=null;}
        }
        if(cur!=null){cur.init();out.add(cur);}return out;
    }
    static List<Road> prepare(Data d) {
        Grid<Seg> feet=new Grid<>(), roadSegments=new Grid<>();Map<String,Set<String>> streetAt=new HashMap<>();
        Map<Long,List<Hit>> exact=new HashMap<>();List<Road> roads=new ArrayList<>();Map<Way,Road> rmap=new IdentityHashMap<>();
        for(Way w:d.ways){
            if(MOTOR.contains(w.klass()))for(V v:w.v)streetAt.computeIfAbsent(vertex(v),k->new HashSet<>()).add(w.name().isEmpty()?"#"+w.id:w.name());
            if(w.foot())for(int i=1;i<w.v.size();i++)feet.add(new Seg(w,w.v.get(i-1).p,w.v.get(i).p,i),w.v.get(i-1).p,w.v.get(i).p);
            if(w.major())for(Way part:clip(w)){
                Road r=new Road(part);roads.add(r);rmap.put(part,r);
                for(int i=0;i<part.v.size();i++){V v=part.v.get(i);if(v.id!=0)exact.computeIfAbsent(v.id,k->new ArrayList<>()).add(new Hit(r,part.cum[i],0));}
                for(int i=1;i<part.v.size();i++)roadSegments.add(new Seg(part,part.v.get(i-1).p,part.v.get(i).p,i),part.v.get(i-1).p,part.v.get(i).p);
            }
        }
        for(Crossing c:d.crossings){
            List<Hit> hits=exact.get(c.id);
            if(hits!=null&&!hits.isEmpty()){for(Hit h:hits)h.r.events.add(new Event(h.pos,"node",c.id));continue;}
            // Unattached nodes: only nearest road(s) within 3 metres; no 20 m blanket projection.
            Map<Way,Hit> near=new IdentityHashMap<>();double best=SNAP+0.001;
            for(Seg seg:roadSegments.query(c.p,c.p,SNAP)){
                if(!seg.w.layer().equals(c.tags.getOrDefault("layer","0")))continue;Projection p=project(c.p,seg.a,seg.b);if(p.distance>SNAP)continue;
                double pos=seg.w.cum[seg.i-1]+p.t*(seg.w.cum[seg.i]-seg.w.cum[seg.i-1]);Hit h=new Hit(rmap.get(seg.w),pos,p.distance);
                Hit prev=near.get(seg.w);if(prev==null||h.dist<prev.dist)near.put(seg.w,h);best=Math.min(best,h.dist);
            }
            for(Hit h:near.values())if(h.dist<=best+0.25)h.r.events.add(new Event(h.pos,"snap",c.id));
        }
        for(Road r:roads){Way w=r.w;for(int i=0;i<w.v.size();i++)if(streetAt.getOrDefault(vertex(w.v.get(i)),Set.of()).size()>1)r.junctions.add(w.cum[i]);
            for(int i=1;i<w.v.size();i++){P a=w.v.get(i-1).p,b=w.v.get(i).p;double L=a.dist(b),off=w.cum[i-1];if(L<1e-6)continue;Set<Seg> nearby=feet.query(a,b,SIDEWALK);
                for(Seg f:nearby){double t=intersect(a,b,f.a,f.b);if(Double.isNaN(t)||sin(a,b,f.a,f.b)<0.5||"no".equals(f.w.tag("crossing"))||"informal".equals(f.w.tag("crossing")))continue;
                    if(f.w.explicit()&&sameLevel(w,f.w))r.events.add(new Event(off+t*L,"marked_way",f.w.id));
                    else if(f.w.grade()&&!sameLevel(w,f.w))r.events.add(new Event(off+t*L,"grade_candidate",f.w.id));
                }
                int count=Math.max(1,(int)Math.ceil(L/STEP));double piece=L/count;
                for(int j=0;j<count;j++){P p=a.at(b,(j+0.5)/count);boolean supported=w.side();
                    if(!supported&&!w.tag("sidewalk").equals("no"))for(Seg f:nearby){if(f.w.explicit()||f.w.grade()||!sameLevel(f.w,w)||sin(a,b,f.a,f.b)>0.57)continue;if(project(p,f.a,f.b).distance<=SIDEWALK){supported=true;break;}}
                    r.samples.add(new Sample(off+(j+0.5)*piece,piece,supported));
                }
            }
        }
        return roads;
    }
    record Step(Road r,boolean reverse){}
    record End(Road r,boolean reverse){}
    static List<List<Step>> chains(List<Road> roads){
        Map<String,List<End>> ends=new HashMap<>();for(Road r:roads)for(int i=0;i<2;i++)ends.computeIfAbsent(endpoint(r.w,i),k->new ArrayList<>()).add(new End(r,i==1));
        Set<Road> used=Collections.newSetFromMap(new IdentityHashMap<>());List<List<Step>> out=new ArrayList<>();
        for(Road r:roads)for(int i=0;i<2;i++)if(!used.contains(r)&&ends.get(endpoint(r.w,i)).size()!=2)walk(new End(r,i==1),ends,used,out);
        for(Road r:roads)if(!used.contains(r))walk(new End(r,false),ends,used,out);return out;
    }
    static void walk(End e,Map<String,List<End>> ends,Set<Road> used,List<List<Step>> out){List<Step> chain=new ArrayList<>();while(used.add(e.r)){
        chain.add(new Step(e.r,e.reverse));List<End> next=ends.get(endpoint(e.r.w,e.reverse?0:1));if(next.size()!=2)break;
        End current=e;e=next.stream().filter(x->x.r!=current.r).findFirst().orElse(null);if(e==null)break;
        }out.add(chain);}
    static double at(double off,double len,double x,boolean rev){return off+(rev?len-x:x);}
    record PathPoint(P p,double at){}
    static P point(List<PathPoint> p,double pos){int i=Collections.binarySearch(p,new PathPoint(null,pos),Comparator.comparingDouble(PathPoint::at));if(i>=0)return p.get(i).p;int j=-i-1;if(j==0)return p.get(0).p;if(j>=p.size())return p.get(p.size()-1).p;PathPoint a=p.get(j-1),b=p.get(j);return a.p.at(b.p,(pos-a.at)/(b.at-a.at));}
    static List<P> subline(List<PathPoint> points,double a,double b){List<P> out=new ArrayList<>();out.add(point(points,a));for(PathPoint p:points)if(p.at>a+0.001&&p.at<b-0.001)out.add(p.p);out.add(point(points,b));return out;}
    static boolean nearBoundary(P p){return Math.min(Math.min(p.x,(MAX_LON-MIN_LON)*X-p.x),Math.min(p.y,(MAX_LAT-MIN_LAT)*Y-p.y))<=25;}
    static final class Gap {
        int id,group;String name,tt,klass,begin,end,chainKey;double length,side,oneway,traffic;int junctions;boolean boundary,gradeOnly;List<P> line;Set<Long> ways;boolean closed(){return !begin.equals("unknown")&&!end.equals("unknown");}
        boolean supported(){return side>=0.5;} boolean priority(){return closed()&&supported()&&!boundary&&!gradeOnly;} 
    }
    static List<Gap> calculate(Data d,boolean grade){
        List<Gap> gaps=new ArrayList<>();
        for(List<Step> chain:chains(prepare(d))){
            List<PathPoint> points=new ArrayList<>();List<Event> events=new ArrayList<>();List<Sample> samples=new ArrayList<>();List<Double> junctions=new ArrayList<>();List<double[]> ranges=new ArrayList<>();
            double off=0;for(Step step:chain){Road r=step.r;Way w=r.w;int n=w.v.size();for(int i=0;i<n;i++){int j=step.reverse?n-1-i:i;double p=at(off,w.len(),w.cum[j],step.reverse);if(points.isEmpty()||p>points.get(points.size()-1).at+1e-6)points.add(new PathPoint(w.v.get(j).p,p));}
                for(Event e:r.events)if(grade||!e.kind.equals("grade_candidate"))events.add(new Event(at(off,w.len(),e.at,step.reverse),e.kind,e.id));
                for(Sample s:r.samples)samples.add(new Sample(at(off,w.len(),s.at,step.reverse),s.metres,s.supported));
                for(double j:r.junctions)junctions.add(at(off,w.len(),j,step.reverse));
                ranges.add(new double[]{off,off+w.len()});off+=w.len();
            }
            if(off<=0.01)continue;
            events.sort(Comparator.comparingDouble(Event::at).thenComparingInt(e->rank(e.kind)));List<Event> unique=new ArrayList<>();
            for(Event e:events){if(unique.isEmpty()||e.at-unique.get(unique.size()-1).at>DEDUP)unique.add(e);else{Event old=unique.get(unique.size()-1);if(rank(e.kind)<rank(old.kind))unique.set(unique.size()-1,e);}}
            List<Event> bounds=new ArrayList<>();bounds.add(new Event(0,"unknown",0));bounds.addAll(unique);bounds.add(new Event(off,"unknown",0));
            for(int i=1;i<bounds.size();i++){Event a=bounds.get(i-1),b=bounds.get(i);double len=b.at-a.at;if(len<0.01)continue;
                Gap g=new Gap();g.name=chain.get(0).r.w.name();if(g.name.isEmpty())g.name=chain.get(0).r.w.tag("ref");g.chainKey=chain.get(0).r.w.chainKey();g.tt=chain.get(0).r.w.tag("name:tt");g.length=len;g.begin=a.kind;g.end=b.kind;g.line=subline(points,a.at,b.at);g.boundary=nearBoundary(g.line.get(0))||nearBoundary(g.line.get(g.line.size()-1));g.ways=new LinkedHashSet<>();
                double totalSide=0,one=0,traffic=0;for(Sample s:samples)if(s.supported)totalSide+=Math.max(0,Math.min(b.at,s.at+s.metres/2)-Math.max(a.at,s.at-s.metres/2));g.side=Math.min(1,totalSide/len);
                Map<String,Double> classes=new TreeMap<>();for(int j=0;j<chain.size();j++){double[] range=ranges.get(j);double n=Math.max(0,Math.min(b.at,range[1])-Math.max(a.at,range[0]));if(n<=0)continue;Way w=chain.get(j).r.w;classes.merge(w.klass(),n,Double::sum);if(w.gradeOnly())g.gradeOnly=true;if(w.one()){one+=n;traffic+=n*(chain.get(j).reverse?-1:1)*(w.tag("oneway").equals("-1")?-1:1);}g.ways.add(w.id);}
                g.klass=classes.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();g.oneway=one/len;g.traffic=traffic/len;
                junctions.sort(Double::compare);double last=-1e9;for(double j:junctions)if(j>a.at+3&&j<b.at-3&&j-last>5){g.junctions++;last=j;}
                gaps.add(g);
            }
        }
        gaps.sort(Comparator.comparingDouble((Gap g)->g.length).reversed().thenComparing(g->g.name));for(int i=0;i<gaps.size();i++)gaps.get(i).id=i+1;
        group(gaps);return gaps;
    }
    static int rank(String k){return switch(k){case "node"->0;case "marked_way"->1;case "snap"->2;case "grade_candidate"->3;default->4;};}
    static double distance(P p,List<P> line){double best=Double.POSITIVE_INFINITY;for(int i=1;i<line.size();i++)best=Math.min(best,project(p,line.get(i-1),line.get(i)).distance);return best;}
    static boolean pair(Gap x,Gap y){
        if(x.name.isBlank()||!x.chainKey.equals(y.chainKey)||x.oneway<.8||y.oneway<.8||x.closed()!=y.closed()||Math.min(x.length,y.length)/Math.max(x.length,y.length)<.8)return false;
        P a=x.line.get(0),b=x.line.get(x.line.size()-1),c=y.line.get(0),d=y.line.get(y.line.size()-1);
        double direct=Math.max(a.dist(c),b.dist(d)),reverse=Math.max(a.dist(d),b.dist(c));if(Math.min(direct,reverse)>60||Math.abs(x.traffic)<.8||Math.abs(y.traffic)<.8)return false; if(x.traffic*y.traffic*(direct<=reverse?1:-1)>=0)return false;
        // Close, parallel traces over most of both geometries, not just nearby endpoints.
        for(List<P> line:List.of(x.line,y.line)){List<P> other=line==x.line?y.line:x.line;int near=0,n=0;for(int i=1;i<line.size();i++){P u=line.get(i-1),v=line.get(i);int pieces=Math.max(1,(int)Math.ceil(u.dist(v)/30));for(int j=0;j<pieces;j++){n++;if(distance(u.at(v,(j+.5)/pieces),other)<=35)near++;}}if(near<.85*n)return false;}
        return true;
    }
    static void group(List<Gap> gaps){int group=0;Map<String,List<Gap>> by=new HashMap<>();for(Gap g:gaps)by.computeIfAbsent(g.chainKey,k->new ArrayList<>()).add(g);for(Gap g:gaps)if(g.group==0){g.group=++group;if(g.name.isBlank())continue;for(Gap other:by.get(g.chainKey))if(other!=g&&other.group==0&&pair(g,other)){other.group=g.group;break;}}}
    static String q(String s){StringBuilder b=new StringBuilder("\"");for(char c:s.toCharArray()){switch(c){case '"'->b.append("\\\"");case '\\'->b.append("\\\\");case '\n'->b.append("\\n");case '\r'->b.append("\\r");case '\t'->b.append("\\t");default->{if(c<32)b.append(String.format("\\u%04x",(int)c));else b.append(c);}}}return b.append('"').toString();}
    static String fmt(double n){return String.format(Locale.ROOT,"%.2f",n);}
    static String coord(P p){return String.format(Locale.ROOT,"[%.7f,%.7f]",p.lon(),p.lat());}
    static void output(Data d,List<Gap> gaps,Path path) throws IOException{
        try(BufferedWriter out=Files.newBufferedWriter(path,StandardCharsets.UTF_8)){
            out.write("{\"type\":\"FeatureCollection\",\"osmTimestamp\":"+q(d.stamp)+",\"bbox\":["+MIN_LON+","+MIN_LAT+","+MAX_LON+","+MAX_LAT+"],\"ways\":"+d.ways.size()+",\"crossingNodes\":"+d.crossings.size()+",\"networkLength\":"+fmt(gaps.stream().mapToDouble(g->g.length).sum())+",\"features\":[");
            boolean first=true;for(Gap g:gaps){if(g.length<0.01)continue;if(!first)out.write(",");first=false;
                out.write("{\"type\":\"Feature\",\"properties\":{\"id\":"+g.id+",\"group\":"+g.group+",\"name\":"+q(g.name)+",\"tt\":"+q(g.tt)+",\"class\":"+q(g.klass)+",\"length\":"+fmt(g.length)+",\"sidewalk\":"+fmt(g.side*100)+",\"begin\":"+q(g.begin)+",\"end\":"+q(g.end)+",\"closed\":"+g.closed()+",\"priority\":"+g.priority()+",\"edge\":"+g.boundary+",\"gradeOnly\":"+g.gradeOnly+",\"junctions\":"+g.junctions+",\"ways\":"+g.ways+"},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[");
                for(int i=0;i<g.line.size();i++){if(i>0)out.write(",");out.write(coord(g.line.get(i)));}out.write("]}}");
            }out.write("]}\n");
        }
    }
    static void report(List<Gap> gaps){for(int limit:new int[]{200,300,400,600,800}){List<Gap> p=gaps.stream().filter(g->g.length>limit&&g.priority()).toList();Map<Integer,Double> grouped=new HashMap<>();for(Gap g:p)grouped.merge(g.group,g.length,Math::max);
        System.out.printf(Locale.ROOT,"%d m: %,d candidate axes / %.2f km; %,d approximate corridors / %.2f km%n",limit,p.size(),p.stream().mapToDouble(g->g.length).sum()/1000,grouped.size(),grouped.values().stream().mapToDouble(Double::doubleValue).sum()/1000);}}

    static Way testWay(long id,String name,String type,boolean sidewalk,V... points){
        Way w=new Way(id);w.v.addAll(List.of(points));w.tags.put("name",name);w.tags.put("highway",type);if(sidewalk)w.tags.put("sidewalk","both");w.init();return w;
    }
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static void selfTest(){
        P a=P.of(55.75,49.10),b=new P(a.x+300,a.y),c=new P(a.x+650,a.y);
        V va=new V(100,a),vb=new V(101,b),vc=new V(102,c);
        Way w1=testWay(1,"Test","primary",true,va,vb),w2=testWay(2,"Test","primary",true,vb,vc);
        Way turn=testWay(3,"Other","secondary",true,vb,new V(103,new P(b.x,b.y+150)));
        Way unmarked=testWay(4,"","footway",false,new V(104,new P(a.x+200,a.y-30)),new V(105,new P(a.x+200,a.y+30)));
        Crossing ca=new Crossing(100,a,Map.of("highway","crossing")),cc=new Crossing(102,c,Map.of("highway","crossing"));
        Data d=new Data(List.of(w1,w2,turn,unmarked),List.of(ca,cc),"2025-08-21T00:00:00Z");
        List<Gap> g=calculate(d,true);Gap longGap=g.stream().filter(x->x.name.equals("Test")&&x.closed()).findFirst().orElseThrow();
        check(Math.abs(longGap.length-650)<.01&&longGap.priority()&&longGap.junctions==1,"Connect same street, no turn or phantom crossing");
        unmarked.tags.put("footway","crossing");g=calculate(d,true);check(g.stream().filter(x->x.name.equals("Test")&&x.closed()).count()==2,"Explicit crossing splits street");
        unmarked.tags.remove("footway");unmarked.tags.put("bridge","yes");g=calculate(d,true);check(g.stream().anyMatch(x->x.begin.equals("grade_candidate")||x.end.equals("grade_candidate")),"Pedestrian bridge is explicitly labelled potential");
        check(calculate(d,false).stream().anyMatch(x->x.name.equals("Test")&&Math.abs(x.length-650)<.01),"Grade-free sensitivity");
        Way p1=testWay(6,"Dual","primary",true,new V(201,a),new V(202,c));p1.tags.put("oneway","yes");
        P d0=new P(a.x,a.y+15),d1=new P(c.x,c.y+15);Way p2=testWay(7,"Dual","primary",true,new V(203,d1),new V(204,d0));p2.tags.put("oneway","yes");
        Data dd=new Data(List.of(p1,p2),List.of(new Crossing(201,a,Map.of()),new Crossing(202,c,Map.of()),new Crossing(203,d1,Map.of()),new Crossing(204,d0,Map.of())),"");
        List<Gap> dual=calculate(dd,true);check(dual.size()==2&&dual.get(0).group==dual.get(1).group,"Opposite carriageways match");
        p2.tags.put("oneway","-1");dual=calculate(dd,true);check(dual.get(0).group!=dual.get(1).group,"Same-direction carriageways stay separate");
        Way local=testWay(8,"Local","residential",false,va,vb);
        check(!local.major(),"Two-way residential shared");local.tags.put("oneway","yes");check(local.major(),"One-way local not shared");
        Way unclassified=testWay(9,"","unclassified",false,va,vb);check(unclassified.major(),"Unnamed unclassified included");
        Way restricted=testWay(10,"","motorway",false,va,vb);restricted.tags.put("foot","no");check(restricted.major(),"Walking restriction is not a reason to drop road");
        Way boundary=testWay(11,"Boundary","primary",true,new V(301,new P(-30,100)),new V(302,new P(40,100)));
        List<Gap> clipped=calculate(new Data(List.of(boundary),List.of(),""),true);check(clipped.size()==1&&Math.abs(clipped.get(0).length-40)<.01&&clipped.get(0).boundary,"Clip to exact sidewalk box");
        System.out.println("КИЧҮ / KİÇÜ self-test passed");
    }
    public static void main(String[] args) throws Exception{
        if(args.length==1&&args[0].equals("--self-test")){selfTest();return;}
        if(args.length==2&&args[0].equals("--download")){download(Path.of(args[1]));return;}
        if(args.length<2||args.length>3)throw new IllegalArgumentException("Usage: --download extract.osm | extract.osm crossings.geojson [--archive|--test]");
        boolean test=args.length==3&&args[2].equals("--test"),archive=args.length==3&&args[2].equals("--archive");
        Data d=read(Path.of(args[0]));if(args.length==3&&args[2].startsWith("--snapshot-time=")){if(!d.stamp.isBlank())throw new IOException("Input already has a snapshot timestamp");d=new Data(d.ways,d.crossings,args[2].substring("--snapshot-time=".length()));}if(!test)validate(d,!archive);List<Gap> gaps=calculate(d,true);if(!test&&gaps.size()<100)throw new IOException("Insufficient result coverage");output(d,gaps,Path.of(args[1]));report(gaps);
    }
}
