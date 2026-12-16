package org.yomgaq;

import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.yomgaq.analysis.*;
import org.yomgaq.geo.Boundary;
import org.yomgaq.graph.*;
import org.yomgaq.osm.*;
import org.yomgaq.web.ReportServer;
import org.yomgaq.gis.ContextExporter;

public final class Main {
    private Main(){}
    public static void main(String[] args)throws Exception{
        if(args.length==0||Set.of("help","--help","-h").contains(args[0])){help();return;}
        String command=args[0];Map<String,String> options=parse(args);
        Path dataDir=Path.of(options.getOrDefault("data","data"));
        Path output=Path.of(options.getOrDefault("out",options.getOrDefault("report","reports/kazan")));
        long boundary=Long.parseLong(options.getOrDefault("boundary",String.valueOf(Boundary.KAZAN_RELATION)));
        if(command.equals("fetch")){System.out.println(Fetcher.fetch(dataDir));return;}
        if(command.equals("priorities")){repairs(output,options);return;}
        if(command.equals("serve")){serve(output,options);return;}
        if(command.equals("render")){MapRenderer.render(output);System.out.println("PNG maps: "+output.toAbsolutePath());return;}
        if(!Set.of("extract","analyze","run","context").contains(command))throw new IllegalArgumentException("Unknown command: "+command+"; use help");
        Path input=options.containsKey("input")?Path.of(options.get("input")):command.equals("run")?Fetcher.fetch(dataDir):dataDir.resolve(Fetcher.LOCAL_NAME);
        OsmData data=DataLoader.loadCity(input,boundary);Boundary city=Boundary.build(data,boundary);
        if(command.equals("extract")){Path extract=Path.of(options.getOrDefault("out",dataDir.resolve("kazan.osm.gz").toString()));CityExtractor.writeOsmGz(data,extract);System.out.println(extract.toAbsolutePath());return;}
        if(command.equals("context")){ContextExporter.write(data,city,output);System.out.println("WMS technical context: "+output.toAbsolutePath());return;}
        if(command.equals("run")){Files.createDirectories(dataDir);CityExtractor.writeOsmGz(data,dataDir.resolve("kazan.osm.gz"));}
        PolicyConfig config=options.containsKey("policy")?Analyzer.JSON.readValue(Path.of(options.get("policy")).toFile(),PolicyConfig.class):new PolicyConfig();
        if(options.containsKey("pairs"))config.maxSamplePairs=Integer.parseInt(options.get("pairs"));
        if(config.maxSamplePairs<0||config.maxSamplePairs>10000||config.maxSnapM<0||config.maxSnapM>30||config.sampleRadiusM<1||config.sampleRadiusM>10000)throw new IllegalArgumentException("Invalid scenario limits (pairs 0..10000, snap 0..30m, sample radius 1..10000m)");
        Map<String,EquipmentObservation> equipment=options.containsKey("equipment")?EquipmentObservation.load(Path.of(options.get("equipment"))):Map.of();
        AccessibilityPolicy policy=new AccessibilityPolicy(config,equipment,Instant.now());Analyzer analyzer=new Analyzer(data,city,config,policy);
        analyzer.run();analyzer.write(output);ContextExporter.write(data,city,output);MapRenderer.render(output);System.out.println("Report: "+output.toAbsolutePath());
        analyzer=null;data=null;
        if (Files.isRegularFile(Path.of(options.getOrDefault("costs","config/repair-costs.json")))) {
            try { repairs(output,options); }
            catch (Exception ex) { System.err.println("Repair layer unavailable: "+ex); }
        }
        if(command.equals("run")){System.gc();serve(output,options);}
    }
    private static void repairs(Path output,Map<String,String> options)throws Exception{
        String base=output.resolve("repair-priority.json").toString();
        String origins=output.resolve("repair-origins.bin.gz").toString();
        org.yomgaq.web.RepairAnalysis.main(new String[]{output.toString(),options.getOrDefault("costs","config/repair-costs.json"),base,origins});
        Path source=Path.of(options.getOrDefault("input",options.getOrDefault("data","data")+"/kazan.osm.gz"));
        if (Files.isRegularFile(source)) {
            var args=new ArrayList<>(List.of(output.toString(),source.toString(),base,origins,output.resolve("residents.json.gz").toString()));
            Path bundled=Path.of("examples/kazan/codificator-geo.json");
            if (options.containsKey("households")) {
                if (!"osm".equals(options.get("households"))) args.add(options.get("households"));
            } else if (Files.isRegularFile(bundled) && Files.isRegularFile(bundled.resolveSibling("repair-priority.json"))
                    && org.yomgaq.gis.RasterTileService.fingerprint(output).equals(Analyzer.JSON
                        .readTree(bundled.resolveSibling("repair-priority.json").toFile()).path("dataset").asText())) {
                args.add(bundled.toString());
            }
            org.yomgaq.web.ResidentPriority.main(args.toArray(String[]::new));
        }
    }
    private static void serve(Path output,Map<String,String> options)throws Exception{
        int port=Integer.parseInt(options.getOrDefault("port","8787"));String bind=options.getOrDefault("bind","127.0.0.1");
        var server=ReportServer.start(output,bind,port);Runtime.getRuntime().addShutdownHook(new Thread(()->server.stop(0),"yomgaq-shutdown"));
        System.out.println("Yomgaq: http://"+bind+":"+port+"/ (Ctrl+C to stop)");
        Thread.currentThread().join();
    }
    private static Map<String,String> parse(String[] args){Map<String,String> options=new LinkedHashMap<>();Set<String> allowed=Set.of("data","out","report","boundary","input","policy","pairs","equipment","costs","port","bind");for(int i=1;i<args.length;i++){String key=args[i];if(!key.startsWith("--")||!allowed.contains(key.substring(2))||i+1>=args.length)throw new IllegalArgumentException("Invalid option: "+key);options.put(key.substring(2),args[++i]);}return options;}
    private static void help(){System.out.println("""
        Yomgaq 0.2.0 — Kazan raster GIS, Java 17 + Maven

        java -Xmx6g -jar target/yomgaq.jar run [--data data] [--out reports/kazan] [--port 8787]
        java -Xmx6g -jar target/yomgaq.jar fetch --data data
        java -Xmx6g -jar target/yomgaq.jar extract --input data/tatarstan_republic.osm.pbf --out data/kazan.osm.gz
        java -Xmx6g -jar target/yomgaq.jar analyze --input data/kazan.osm.gz --out reports/kazan
        java -Xmx4g -jar target/yomgaq.jar serve --report reports/kazan --port 8787
        java -Xmx1g -jar target/yomgaq.jar render --report reports/kazan
        java -Xmx6g -jar target/yomgaq.jar context --input data/kazan.osm.gz --out reports/kazan

        Analysis options: --boundary 367666 --policy config/policy.json
                          --equipment config/equipment-status.json --pairs 600
        Server: --bind 127.0.0.1 (use 0.0.0.0 explicitly for LAN/container)
        java -Xmx4g -jar target/yomgaq.jar priorities --report reports/kazan --costs config/repair-costs.json
        GIS: local /wms technical OSM base; four PNG tile analyses under /tiles/.
        Exact pair indices: 32/64/128-pixel cells, zoom 12..19, asynchronous disk cache.
        Data: OSM France regional PBF; exact Kazan municipality; local caches and provenance.
        STRICT uses confirmed data; POTENTIAL permits unknowns; ASSISTED includes limitations.
        Missing entrances, unverified elevators and accessible taxi availability are never invented.
        """);}
}
