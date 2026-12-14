package org.yomgaq.analysis;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;
import java.util.zip.GZIPOutputStream;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.index.strtree.STRtree;
import org.yomgaq.osm.*;
import org.yomgaq.geo.*;
import org.yomgaq.graph.*;
import static org.yomgaq.graph.Status.Profile;

/** Reproducible city-wide topology, entrance coverage, districts and sampled detours. */
public final class Analyzer {
    public static final ObjectMapper JSON=new ObjectMapper();
    public final Map<String,Object> summary=new LinkedHashMap<>();
    public final Map<String,List<Map<String,Object>>> layers=new LinkedHashMap<>();
    public final Map<String,Place.Entrance> entranceIndex=new LinkedHashMap<>();
    public final Map<String,Long> warnings=new TreeMap<>();
    public Graph graph;
    public Buildings places;
    private final OsmData data;
    private final Boundary city;
    private final List<Boundary> districts;
    private final PolicyConfig config;
    private final AccessibilityPolicy policy;
    private int[] strict,potential,assisted,multimodal;
    private Set<Integer> strictNetwork,potentialNetwork,assistedNetwork;
    private final List<Map<String,Object>> samples=new ArrayList<>();
    public Analyzer(OsmData data,Boundary city,PolicyConfig config,AccessibilityPolicy policy){
        this.data=data;this.city=city;this.config=config;this.policy=policy;this.districts=city.districts(data);
        for(String name:List.of("city","districts","cells","buildings","entrances","network","roads","transit","gaps"))layers.put(name,new ArrayList<>());
    }
    public void run(){
        long started=System.nanoTime();log("Building footprints and entrance objects");places=new Buildings(data,city);merge(places.diagnostics);
        log("Pedestrian graph, node barriers and separate elevator levels");GraphBuilder builder=new GraphBuilder(data,city.geometry(),policy,config);graph=builder.build(places.buildings);
        for(Place.Entrance e:places.entrances){
            AccessibilityPolicy.Decision decision=policy.entrance(e.node.tags());e.status=decision.status();e.reasons.addAll(decision.reasons());
            GraphBuilder.Attachment a=builder.attach(e.node.id(),e.node.lon(),e.node.lat(),GraphBuilder.level(e.node.tags()),e.status,"entrance_connection","node",e.node.id(),e.reasons);
            e.vertex=a.vertex();e.connection=a.connection();e.connectionDistanceM=a.distanceM();e.reasons.addAll(a.reasons());
            for(Boundary district:districts)if(district.contains(e.node.lon(),e.node.lat())){e.district=district.name();break;}
            entranceIndex.put(e.id,e);
        }
        log("Public transport boarding, vehicle accessibility and directions");Transit transit=new Transit(data,city,builder,policy);transit.prepare();builder.finishAttachments();transit.finish();
        merge(builder.diagnostics);merge(transit.diagnostics);layers.get("transit").addAll(transit.features);
        log("Strong components and city-wide entrance connectivity");
        strict=graph.components(Profile.STRICT,false);potential=graph.components(Profile.POTENTIAL,false);assisted=graph.components(Profile.ASSISTED,false);multimodal=graph.components(Profile.STRICT,true);
        strictNetwork=networkComponents(Profile.STRICT,strict);potentialNetwork=networkComponents(Profile.POTENTIAL,potential);assistedNetwork=networkComponents(Profile.ASSISTED,assisted);
        Map<String,Object> global=stats(places.entrances,places.buildings);
        int largest=largest(places.entrances,strict,strictNetwork),coreVertex=-1;
        for(Place.Entrance e:places.entrances)if(largest>=0&&strict[e.vertex]==largest&&connected(e,strict,strictNetwork)){coreVertex=e.vertex;break;}
        int transitCore=coreVertex>=0?multimodal[coreVertex]:-1;
        long walkingCore=0,transportCore=0,noLink=0;
        for(Place.Entrance e:places.entrances){
            boolean connectedStrict=connected(e,strict,strictNetwork),connectedPotential=connected(e,potential,potentialNetwork);
            String reach;
            if(connectedStrict&&largest>=0&&strict[e.vertex]==largest){reach="WALKING_CORE";walkingCore++;}
            else if(transitCore>=0&&multimodal[e.vertex]==transitCore){reach="TRANSIT_LINKED_TO_WALKING_CORE";transportCore++;}
            else{reach="NO_CONFIRMED_LINK_INDIVIDUAL_TRANSFER_UNCONFIRMED";noLink++;}
            Map<String,Object> p=new LinkedHashMap<>();p.put("id",e.id);p.put("osmId",e.node.id());p.put("status",e.status.name());p.put("connection",e.connection);p.put("connectionDistanceM",Geo.round(e.connectionDistanceM,2));
            p.put("name",e.node.tags().getOrDefault("name",e.node.tags().getOrDefault("ref","Вход")));p.put("address",e.address);p.put("buildingIds",e.buildingIds);p.put("buildingAssociation",e.buildingAssociation);p.put("district",e.district);
            p.put("connected",connectedStrict);p.put("connectedStrict",connectedStrict);p.put("connectedPotential",connectedPotential);p.put("connectedAssisted",connected(e,assisted,assistedNetwork));
            p.put("componentStrict",connectedStrict?strict[e.vertex]:null);p.put("componentPotential",connectedPotential?potential[e.vertex]:null);p.put("reach",reach);p.put("reasons",e.reasons);
            layers.get("entrances").add(Geo.feature(Geo.point(e.node.lon(),e.node.lat()),p));
        }
        warnings.put("NO_CONFIRMED_WALKING_OR_TRANSIT_LINK_TO_CORE",noLink);
        warnings.put("ENTRANCE_CONNECTION_UNMAPPED",places.entrances.stream().filter(e->e.connection.equals("UNCONNECTED")).count());
        buildGeometryLayers();
        log("Reproducible local entrance-pair detours");sampleDetours();
        List<Map<String,Object>> districtStats=new ArrayList<>();
        Map<String,double[]> networkEvidence=networkEvidence();
        addNetworkEvidence(global,networkEvidence.getOrDefault("",new double[2]));
        for(Boundary d:districts){
            List<Place.Entrance> es=places.entrances.stream().filter(e->e.district.equals(d.name())).toList();
            List<Place.Building> bs=places.buildings.stream().filter(b->{Point p=b.geometry.getInteriorPoint();return d.contains(p.getX(),p.getY());}).toList();
            Map<String,Object> s=stats(es,bs);s.put("name",d.name());s.put("relationId",d.relationId());addDetours(s,samples.stream().filter(p->p.get("district").equals(d.name())).toList());addNetworkEvidence(s,networkEvidence.getOrDefault(d.name(),new double[2]));
            districtStats.add(s);layers.get("districts").add(Geo.feature(d.geometry(),s));
        }
        buildCells();
        Map<String,Object> counts=new LinkedHashMap<>();counts.put("nodes",data.nodes.size());counts.put("ways",data.ways.size());counts.put("relations",data.relations.size());
        counts.put("buildings",places.buildings.size());counts.put("entrances",places.entrances.size());counts.put("buildingsWithoutEntrances",places.buildings.stream().filter(b->b.entrances.isEmpty()).count());
        counts.put("graphVertices",graph.vertices.size());counts.put("graphEdges",graph.edges.size()-graph.disabled.cardinality());counts.put("strictComponents",strictNetwork.size());counts.put("potentialComponents",potentialNetwork.size());
        counts.put("strictConnectedEntrances",global.get("strictConnected"));counts.put("potentialConnectedEntrances",global.get("potentialConnected"));counts.put("transitRoutes",transit.routes);counts.put("vehicleConfirmedTransitRoutes",transit.vehicleConfirmedRoutes);counts.put("boardingPlatforms",transit.stops.size());
        counts.put("entrancesInWalkingCore",walkingCore);counts.put("entrancesLinkedToCoreByTransit",transportCore);counts.put("entrancesWithoutConfirmedLinkToCore",noLink);
        Map<String,Long> edgeStatus=new LinkedHashMap<>(),entryStatus=new LinkedHashMap<>();
        for(Status s:Status.values()){edgeStatus.put(s.name(),graph.edges.stream().filter(e->!graph.disabled.get(e.id())&&!e.kind().equals("transit")&&e.status()==s).count());entryStatus.put(s.name(),places.entrances.stream().filter(e->e.status==s).count());}
        counts.put("edgeStatuses",edgeStatus);counts.put("entranceStatuses",entryStatus);
        summary.put("application","yomgaq");summary.put("version","0.2.0");summary.put("city",city.name());summary.put("boundaryRelation",city.relationId());summary.put("generatedAt",Instant.now().toString());summary.put("snapshot",data.metadata.getOrDefault("osmTimestamp","unknown"));summary.put("source",source());
        Envelope envelope=city.envelope();summary.put("bounds",List.of(envelope.getMinX(),envelope.getMinY(),envelope.getMaxX(),envelope.getMaxY()));
        summary.put("counts",counts);summary.put("metrics",global);summary.put("districts",districtStats);summary.put("policy",config);summary.put("extraction",data.metadata);
        summary.put("rejectedBuildingRelations",places.rejectedRelations);
        summary.put("warnings",warnings.entrySet().stream().filter(e->e.getValue()>0).map(e->Map.of("code",e.getKey(),"count",e.getValue(),"message",warningText(e.getKey()))).toList());
        Map<String,Object> detours=new LinkedHashMap<>();addDetours(detours,samples);detours.put("seed",config.randomSeed);detours.put("radiusM",config.sampleRadiusM);detours.put("maxPairs",config.maxSamplePairs);detours.put("method","Equal source-district quotas; deterministic shuffle; one target in each distance band 10–100/100–350/350–750m where available; directed routes; ratio compares physical walking, circuity compares straight distance; no transit. This is a stratified diagnostic sample, not a population estimate.");summary.put("detours",detours);
        summary.put("limits",List.of("Профиль самостоятельного передвижения на коляске; это не оценка всех видов инвалидности.","Подтверждено означает наличие подходящих данных, а не гарантию фактического состояния улицы.","Нет входа в OSM — нет вымышленной входной группы: пробел учитывается отдельно.","Геометрические привязки до "+config.maxSnapM+" м являются гипотезами и исключены из строгого графа.","Тротуары, заданные только тегом sidewalk на оси дороги, не образуют виртуальных переходов через улицу.","Для лифтов требуется свежее наблюдение работы; статического тега недостаточно.","Общественный транспорт моделируется по порядку платформ OSM без расписаний и GTFS-RT. Длина поездки между платформами приближённая.","Наличие доступного такси и места посадки не установлено; универсальные связи такси не создаются.","Граф ограничен муниципальной границей: внешние обходы за ней не рассчитываются.","Внутреннее перемещение по площадям и сложным многоэтажным зданиям требует более подробной модели."));
        summary.put("runtimeSeconds",(System.nanoTime()-started)/1e9);log("Analysis complete: "+places.entrances.size()+" entrances, "+graph.edges.size()+" edges");
    }
    private Map<String,Object> source(){Map<String,Object> m=new LinkedHashMap<>();Object raw=data.metadata.get("sourceProvenance");if(raw instanceof Map<?,?> p)p.forEach((k,v)->m.put(String.valueOf(k),v));m.put("url",m.getOrDefault("source","local OSM file"));m.put("timestamp",data.metadata.getOrDefault("osmTimestamp","unknown"));return m;}
    private void merge(Map<String,Long> map){map.forEach((k,v)->warnings.merge(k,v,Long::sum));}
    private static void log(String s){System.out.println("[yomgaq] "+s);}
    private static boolean physical(Graph.Edge e){return !Set.of("transit","entrance_connection","platform_connection").contains(e.kind());}
    private Set<Integer> networkComponents(Profile profile,int[] comps){Set<Integer>s=new HashSet<>();for(Graph.Edge e:graph.edges)if(physical(e)&&graph.allowed(e,profile,false)){s.add(comps[e.from()]);s.add(comps[e.to()]);}return s;}
    private boolean connected(Place.Entrance e,int[] comps,Set<Integer> net){return e.vertex>=0&&!e.connection.equals("UNCONNECTED")&&net.contains(comps[e.vertex]);}
    private int largest(List<Place.Entrance> es,int[] comp,Set<Integer> net){Map<Integer,Integer> sizes=new TreeMap<>();for(Place.Entrance e:es)if(connected(e,comp,net))sizes.merge(comp[e.vertex],1,Integer::sum);return sizes.entrySet().stream().max(Comparator.<Map.Entry<Integer,Integer>>comparingInt(Map.Entry::getValue).thenComparing(e->-e.getKey())).map(Map.Entry::getKey).orElse(-1);}
    private Map<String,Object> stats(List<Place.Entrance> entrances,List<Place.Building> buildings){
        Map<String,Object> s=new LinkedHashMap<>();int n=entrances.size();s.put("entrances",n);s.put("buildings",buildings.size());
        int sc=0,pc=0,ac=0;Map<Integer,Integer> ns=new HashMap<>(),np=new HashMap<>();
        for(Place.Entrance e:entrances){if(connected(e,strict,strictNetwork)){sc++;ns.merge(strict[e.vertex],1,Integer::sum);}if(connected(e,potential,potentialNetwork)){pc++;np.merge(potential[e.vertex],1,Integer::sum);}if(connected(e,assisted,assistedNetwork))ac++;}
        Double sp=pairShare(n,ns),pp=pairShare(n,np);
        s.put("strictConnected",sc);s.put("potentialConnected",pc);s.put("assistedConnected",ac);s.put("unknown",entrances.stream().filter(e->e.status==Status.UNKNOWN).count());s.put("blocked",entrances.stream().filter(e->e.status==Status.BLOCKED).count());
        s.put("strictPairConnectivity",sp);s.put("potentialPairConnectivity",pp);s.put("strictEntranceComponents",ns.size());s.put("potentialEntranceComponents",np.size());
        s.put("strictLargestIslandShare",n>0?ns.values().stream().mapToInt(Integer::intValue).max().orElse(0)/(double)n:null);
        s.put("potentialLargestIslandShare",n>0?np.values().stream().mapToInt(Integer::intValue).max().orElse(0)/(double)n:null);
        double coverage=n>0?entrances.stream().filter(e->e.status!=Status.UNKNOWN).count()/(double)n:0;
        s.put("entranceEvidenceCoverage",coverage);s.put("approachMappingCoverage",n>0?entrances.stream().filter(e->e.connection.equals("DIRECT")).count()/(double)n:null);s.put("entranceMappingCoverage",buildings.isEmpty()?null:buildings.stream().filter(b->!b.entrances.isEmpty()).count()/(double)buildings.size());
        s.put("scoreStrict",sp==null?null:100*sp);s.put("scorePotential",pp==null?null:100*pp);s.put("score",sp==null?null:100*sp);s.put("connected",sc);s.put("components",ns.size());return s;
    }
    private static Double pairShare(int total,Map<Integer,Integer> components){if(total<2)return null;return components.values().stream().mapToDouble(n->(double)n*(n-1)).sum()/((double)total*(total-1));}
    private Map<String,double[]> networkEvidence(){
        Map<String,double[]> result=new HashMap<>();result.put("",new double[2]);
        for(Graph.Edge edge:graph.edges)if(!graph.disabled.get(edge.id())&&physical(edge)){
            double[] global=result.get("");global[0]+=edge.lengthM();if(edge.status()!=Status.UNKNOWN)global[1]+=edge.lengthM();
            Graph.Vertex a=graph.vertices.get(edge.from()),b=graph.vertices.get(edge.to());
            for(Boundary district:districts)if(district.contains((a.lon()+b.lon())/2,(a.lat()+b.lat())/2)){double[] s=result.computeIfAbsent(district.name(),x->new double[2]);s[0]+=edge.lengthM();if(edge.status()!=Status.UNKNOWN)s[1]+=edge.lengthM();break;}
        }return result;
    }
    private static void addNetworkEvidence(Map<String,Object> target,double[] values){target.put("pedestrianLengthM",values[0]);target.put("networkEvidenceCoverage",values[0]>0?values[1]/values[0]:null);}
    private void buildGeometryLayers(){
        layers.get("city").add(Geo.feature(city.geometry(),Map.of("name",city.name(),"relationId",city.relationId())));
        for(Place.Building b:places.buildings){Map<String,Object> p=new LinkedHashMap<>();p.put("id",b.id);p.put("osmId",b.id);p.put("name",b.tags.getOrDefault("name",Buildings.address(b.tags)));p.put("address",Buildings.address(b.tags));p.put("building",b.tags.get("building"));p.put("entrances",b.entrances.size());p.put("missingEntrances",b.entrances.isEmpty());p.put("areaM2",Geo.round(b.metric.getArea(),1));layers.get("buildings").add(Geo.feature(b.geometry,p));}
        for(Graph.Edge e:graph.edges){if(graph.disabled.get(e.id())||e.kind().equals("transit"))continue;
            Graph.Vertex a=graph.vertices.get(e.from()),b=graph.vertices.get(e.to());
            Map<String,Object> p=new LinkedHashMap<>();p.put("id",e.id());p.put("osmId",e.osmId());p.put("osmType",e.osmType());p.put("status",e.status().name());p.put("kind",e.kind());p.put("lengthM",Geo.round(e.lengthM(),2));p.put("level",a.level());p.put("reasons",e.reasons());p.put("componentStrict",strict[e.from()]);p.put("componentPotential",potential[e.from()]);p.put("component",strict[e.from()]);
            Geometry geom=a.lon()==b.lon()&&a.lat()==b.lat()?Geo.point(a.lon(),a.lat()):Geo.line(new Coordinate(a.lon(),a.lat()),new Coordinate(b.lon(),b.lat()));
            Map<String,Object> feature=Geo.feature(geom,p);layers.get("network").add(feature);
            if(e.kind().endsWith("connection")&&e.reasons().contains("INFERRED_CONNECTION_REQUIRES_SURVEY"))layers.get("gaps").add(feature);
        }
        for(OsmData.Way w:data.ways.values())if(w.tags().containsKey("highway")&&!GraphBuilder.isPedestrianWay(w.tags())){
            LineString l=Geo.line(data,w);if(l==null||!city.intersects(l))continue;
            layers.get("roads").add(Geo.feature(l.intersection(city.geometry()),Map.of("osmId",w.id(),"name",w.tags().getOrDefault("name",""),"kind",w.tags().get("highway"))));
        }
    }
    private void buildCells(){
        double size=1000;Map<String,List<Place.Entrance>> es=new TreeMap<>();Map<String,List<Place.Building>> bs=new TreeMap<>();
        for(Place.Entrance e:places.entrances){Coordinate c=Geo.xy(e.node.lon(),e.node.lat());es.computeIfAbsent(cellKey(c,size),x->new ArrayList<>()).add(e);}
        for(Place.Building b:places.buildings)bs.computeIfAbsent(cellKey(b.metric.getInteriorPoint().getCoordinate(),size),x->new ArrayList<>()).add(b);
        Set<String> keys=new TreeSet<>(es.keySet());keys.addAll(bs.keySet());
        Geometry metricCity=Geo.project(city.geometry());
        for(String key:keys){String[] xy=key.split(":");double x=Integer.parseInt(xy[0])*size,y=Integer.parseInt(xy[1])*size;
            Geometry cell=Geo.GF.toGeometry(new Envelope(x,x+size,y,y+size)).intersection(metricCity);if(cell.isEmpty())continue;
            Map<String,Object> props=stats(es.getOrDefault(key,List.of()),bs.getOrDefault(key,List.of()));props.put("id",key);props.put("name","Клетка 1 км · "+key);props.put("cellSizeM",size);
            layers.get("cells").add(Geo.feature(Geo.unproject(cell),props));
        }
    }
    private static String cellKey(Coordinate c,double size){return (int)Math.floor(c.x/size)+":"+(int)Math.floor(c.y/size);}
    private void sampleDetours(){
        if(config.maxSamplePairs<=0)return;
        STRtree index=new STRtree();for(Place.Entrance e:places.entrances){Coordinate c=Geo.xy(e.node.lon(),e.node.lat());index.insert(new Envelope(c),e);}index.build();
        Map<String,List<Place.Entrance>> groups=new TreeMap<>();for(Place.Entrance e:places.entrances)groups.computeIfAbsent(e.district,x->new ArrayList<>()).add(e);
        Random random=new Random(config.randomSeed);Set<String> selected=new HashSet<>();int gi=0;
        for(var group:groups.entrySet()){
        List<Place.Entrance> shuffled=new ArrayList<>(group.getValue());Collections.shuffle(shuffled,random);
        int quota=config.maxSamplePairs/groups.size()+(gi++<config.maxSamplePairs%groups.size()?1:0),used=0;if(quota==0)continue;
        groupLoop:for(Place.Entrance from:shuffled){
            Coordinate c=Geo.xy(from.node.lon(),from.node.lat());Envelope env=new Envelope(c);env.expandBy(config.sampleRadiusM);
            List<Place.Entrance> near=new ArrayList<>();for(Object raw:index.query(env)){Place.Entrance e=(Place.Entrance)raw;double d=Geo.distance(from.node.lon(),from.node.lat(),e.node.lon(),e.node.lat());if(!from.id.equals(e.id)&&d>=10&&d<=config.sampleRadiusM)near.add(e);}
            near.sort(Comparator.comparing(e->e.id));Collections.shuffle(near,random);
            List<Place.Entrance> chosen=new ArrayList<>();boolean[] bands=new boolean[3];
            for(Place.Entrance e:near){double d=Geo.distance(from.node.lon(),from.node.lat(),e.node.lon(),e.node.lat());int band=d<100?0:d<350?1:2;
                String key=from.id.compareTo(e.id)<0?from.id+"|"+e.id:e.id+"|"+from.id;if(!bands[band]&&!selected.contains(key)){chosen.add(e);bands[band]=true;}}
            for(Place.Entrance to:chosen){
                String key=from.id.compareTo(to.id)<0?from.id+"|"+to.id:to.id+"|"+from.id;if(!selected.add(key))continue;
                Map<String,Object> sample=new LinkedHashMap<>();sample.put("from",from.id);sample.put("to",to.id);sample.put("district",from.district);sample.put("airM",Geo.distance(from.node.lon(),from.node.lat(),to.node.lon(),to.node.lat()));
                Graph.Route walk=graph.route(from.vertex,to.vertex,Profile.WALK,false,Double.POSITIVE_INFINITY);
                Graph.Route strictRoute=walk==null?null:graph.route(from.vertex,to.vertex,Profile.STRICT,false,Double.POSITIVE_INFINITY);
                Graph.Route potentialRoute=walk==null?null:graph.route(from.vertex,to.vertex,Profile.POTENTIAL,false,Double.POSITIVE_INFINITY);
                sample.put("walkingM",walk==null?null:Geo.round(walk.distanceM(),2));sample.put("strictM",strictRoute==null?null:Geo.round(strictRoute.distanceM(),2));sample.put("potentialM",potentialRoute==null?null:Geo.round(potentialRoute.distanceM(),2));
                sample.put("strictRatio",walk==null||strictRoute==null||walk.distanceM()==0?null:strictRoute.distanceM()/walk.distanceM());sample.put("potentialRatio",walk==null||potentialRoute==null||walk.distanceM()==0?null:potentialRoute.distanceM()/walk.distanceM());
                sample.put("potentialExtraM",walk==null||potentialRoute==null?null:potentialRoute.distanceM()-walk.distanceM());
                double air=((Number)sample.get("airM")).doubleValue();sample.put("strictCircuity",strictRoute==null?null:strictRoute.distanceM()/air);sample.put("potentialCircuity",potentialRoute==null?null:potentialRoute.distanceM()/air);sample.put("potentialAirExtraM",potentialRoute==null?null:potentialRoute.distanceM()-air);
                sample.put("longDetour",walk!=null&&potentialRoute!=null&&potentialRoute.distanceM()>config.longDetourRatio*walk.distanceM()&&potentialRoute.distanceM()-walk.distanceM()>config.longDetourExtraM);
                samples.add(sample);used++;if(samples.size()%100==0)log("Evaluated "+samples.size()+" entrance pairs");if(used>=quota)break groupLoop;
            }
        }
        }
    }
    private static void addDetours(Map<String,Object> target,List<Map<String,Object>> rows){
        target.put("sampledPairs",rows.size());target.put("walkingReachablePairs",rows.stream().filter(p->p.get("walkingM")!=null).count());target.put("strictReachablePairs",rows.stream().filter(p->p.get("strictM")!=null).count());target.put("potentialReachablePairs",rows.stream().filter(p->p.get("potentialM")!=null).count());target.put("longDetourPairs",rows.stream().filter(p->Boolean.TRUE.equals(p.get("longDetour"))).count());
        for(String key:List.of("strictRatio","potentialRatio","potentialExtraM","strictCircuity","potentialCircuity","potentialAirExtraM")){
            double[] values=rows.stream().map(p->p.get(key)).filter(Objects::nonNull).mapToDouble(v->((Number)v).doubleValue()).sorted().toArray();target.put(key+"P50",quantile(values,.5));target.put(key+"P90",quantile(values,.9));
        }
    }
    private static Double quantile(double[] values,double q){if(values.length==0)return null;double at=(values.length-1)*q;int low=(int)at,high=(int)Math.ceil(at);return values[low]+(at-low)*(values[high]-values[low]);}
    public void write(Path directory)throws IOException{
        Files.createDirectories(directory);JSON.writerWithDefaultPrettyPrinter().writeValue(directory.resolve("summary.json").toFile(),summary);
        for(var layer:layers.entrySet())JSON.writeValue(directory.resolve(layer.getKey()+".geojson").toFile(),Map.of("type","FeatureCollection","features",layer.getValue(),"attribution","© OpenStreetMap contributors, ODbL 1.0"));
        JSON.writerWithDefaultPrettyPrinter().writeValue(directory.resolve("detour-samples.json").toFile(),samples);
        Map<String,Integer> index=new TreeMap<>();entranceIndex.forEach((key,e)->index.put(key,e.vertex));JSON.writeValue(directory.resolve("entrance-index.json").toFile(),index);
        try(OutputStream out=new GZIPOutputStream(Files.newOutputStream(directory.resolve("graph.json.gz")))){
            var generator=JSON.getFactory().createGenerator(out);generator.writeStartObject();generator.writeFieldName("vertices");generator.writeObject(graph.vertices);generator.writeFieldName("edges");generator.writeStartArray();for(Graph.Edge edge:graph.edges)if(!graph.disabled.get(edge.id()))generator.writeObject(edge);generator.writeEndArray();generator.writeEndObject();generator.close();
        }
        writeCsv(directory.resolve("districts.csv"));
        writeComponents(directory);
    }
    /** Island IDs are meaningful within this report only; no spatial proximity creates a link. */
    private void writeComponents(Path directory)throws IOException{
        List<Map<String,Object>> rows=new ArrayList<>();
        rows.addAll(componentRows(Profile.STRICT,strict,strictNetwork));
        rows.addAll(componentRows(Profile.POTENTIAL,potential,potentialNetwork));
        Map<String,Object> document=new LinkedHashMap<>();
        document.put("definition","Strongly connected components incident to at least one usable physical pedestrian edge. IDs are scoped to this report and profile; outgoingComponents are directed links, not mutual reachability.");
        document.put("components",rows);JSON.writerWithDefaultPrettyPrinter().writeValue(directory.resolve("components.json").toFile(),document);
        StringBuilder csv=new StringBuilder("profile,component,vertices,entrances,internal_physical_length_m,incident_physical_edges,min_lon,min_lat,max_lon,max_lat\n");
        for(Map<String,Object> row:rows){for(String key:List.of("profile","component","vertices","entrances","internalPhysicalLengthM","incidentPhysicalEdges")){if(!key.equals("profile"))csv.append(',');csv.append(row.get(key));}for(Object coordinate:(List<?>)row.get("bbox"))csv.append(',').append(coordinate);csv.append('\n');}
        Files.writeString(directory.resolve("components.csv"),csv);
    }
    private List<Map<String,Object>> componentRows(Profile profile,int[] membership,Set<Integer> network){
        class Island {int vertices,incidentEdges;double length;Envelope bounds=new Envelope();List<String> entrances=new ArrayList<>();Set<Integer> outgoing=new TreeSet<>();}
        Map<Integer,Island> islands=new TreeMap<>();for(int id:network)islands.put(id,new Island());
        for(Graph.Vertex vertex:graph.vertices){Island island=islands.get(membership[vertex.id()]);if(island!=null){island.vertices++;island.bounds.expandToInclude(vertex.lon(),vertex.lat());}}
        for(Place.Entrance entrance:places.entrances)if(connected(entrance,membership,network))islands.get(membership[entrance.vertex]).entrances.add(entrance.id);
        for(Graph.Edge edge:graph.edges)if(physical(edge)&&graph.allowed(edge,profile,false)){
            int from=membership[edge.from()],to=membership[edge.to()];Island a=islands.get(from),b=islands.get(to);a.incidentEdges++;
            if(from==to)a.length+=edge.lengthM();else{b.incidentEdges++;if(edge.forward())a.outgoing.add(to);if(edge.backward())b.outgoing.add(from);}
        }
        List<Map<String,Object>> rows=new ArrayList<>();
        for(var entry:islands.entrySet()){Island i=entry.getValue();Map<String,Object> row=new LinkedHashMap<>();row.put("profile",profile.name());row.put("component",entry.getKey());row.put("vertices",i.vertices);row.put("entrances",i.entrances.size());row.put("entranceIds",i.entrances);row.put("internalPhysicalLengthM",Geo.round(i.length,2));row.put("incidentPhysicalEdges",i.incidentEdges);row.put("outgoingComponents",i.outgoing);row.put("bbox",List.of(i.bounds.getMinX(),i.bounds.getMinY(),i.bounds.getMaxX(),i.bounds.getMaxY()));rows.add(row);}
        rows.sort(Comparator.<Map<String,Object>>comparingInt(r->((Number)r.get("entrances")).intValue()).reversed().thenComparingInt(r->((Number)r.get("component")).intValue()));return rows;
    }
    private void writeCsv(Path path)throws IOException{
        StringBuilder b=new StringBuilder("district,entrances,strict_connected,potential_connected,strict_pair_share,potential_pair_share,entrance_mapping_coverage\n");
        for(Object row:(List<?>)summary.get("districts")){Map<?,?> s=(Map<?,?>)row;b.append('"').append(String.valueOf(s.get("name")).replace("\"","\"\"")).append('"');for(String k:List.of("entrances","strictConnected","potentialConnected","strictPairConnectivity","potentialPairConnectivity","entranceMappingCoverage"))b.append(',').append(s.get(k)==null?"":s.get(k));b.append('\n');}Files.writeString(path,b);
    }
    private static String warningText(String key){return switch(key){
        case "BUILDINGS_WITHOUT_MAPPED_ENTRANCES"->"У зданий не нанесены входы; подключение не выдумывается.";
        case "BUILDING_RELATION_GEOMETRY_REJECTED"->"Геометрия отношения здания отклонена: причины и OSM-ID перечислены в rejectedBuildingRelations. Полнота ссылок и валидность геометрии проверяются отдельно.";
        case "AMBIGUOUS_PRIVATE_ENTRANCE_TOPOLOGY"->"Частный вход имеет несколько физических подходов. Право жильца на терминальный вход не используется для разрешения сквозного прохода; требуется уточнить наружный подход и внутреннюю топологию.";
        case "NO_CONFIRMED_WALKING_OR_TRANSIT_LINK_TO_CORE"->"Нет подтверждённой связи с крупнейшим пешеходным островом. Нужна проверка данных/подходов либо индивидуальная перевозка; доступное такси не подтверждено.";
        case "ENTRANCE_CONNECTION_UNMAPPED"->"Для входа не найден нанесённый или допустимый предполагаемый подход.";
        case "SIDEWALK_WITHOUT_SEPARATE_GEOMETRY"->"Тротуар указан тегом дороги; точная геометрия сторон и переходов не построена.";
        case "INFERRED_CONNECTION"->"Предполагаемое соединение по близости исключено из строгого графа.";
        case "TRANSIT_ROUTE_WITHOUT_ORDERED_BOARDING_PLATFORMS"->"Нет достаточной последовательности мест посадки для построения транспортной связи.";
        default->key;
    };}
}
