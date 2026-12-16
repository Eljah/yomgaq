package org.yomgaq.web;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.index.strtree.STRtree;
import org.yomgaq.osm.DataLoader;

/** Aggregate the exact effects of a single repair by origin, without rounding door weights. */
public final class ResidentPriority {
  static final ObjectMapper JSON = new ObjectMapper();
  record House(int flats, int doors, String source) {}
  record Rank(String id, int networkRank, double cost, double score, double restored, double improved,
              double before, double after) {}
  static class Totals {
    long count, links;
    double weights, restored, before, after, gain, raw;
    void add(double w, long n, long m, double a, double b) {
      count += n;
      links += m;
      raw += a-b;
      weights += w*n;
      restored += w*m;
      before += w*a;
      after += w*b;
      gain += w*(a-b);
    }
  }

  static Map<String,Double> split(Map<String,Set<String>> doors, Map<String,House> houses) {
    var weights = new TreeMap<String,Double>();
    doors.forEach((id, buildings) -> {
      double w = 0;
      for (var key : buildings) {
        House h = houses.get(key);
        if (h != null) w += (double)h.flats / h.doors;
      }
      if (w > 0) weights.put(id,w);
    });
    double sum = weights.values().stream().mapToDouble(Double::doubleValue).sum();
    long total = houses.values().stream().mapToLong(House::flats).sum();
    if (Math.abs(sum-total)>1e-6) throw new IllegalStateException("Apartment conservation");
    return weights;
  }

  private static final GeometryFactory GEOM = new GeometryFactory();
  static LinearRing ring(JsonNode points) {
    Coordinate[] coords = new Coordinate[points.size()];
    int i=0;
    for (var xy : points) coords[i++] = new Coordinate(xy.get(0).asDouble(),xy.get(1).asDouble());
    return GEOM.createLinearRing(coords);
  }

  // Keep street type, house letters, slash numbers and building suffixes distinct.
  static String address(String value) {
    String s = value.toLowerCase(Locale.ROOT).replace('ё','е')
        .replaceFirst("^.*казань, *","").replace(", дом "," ").strip();
    for (String pair : List.of("ул улица","пр-кт проспект","пер переулок","пр-д проезд")) {
      String[] names=pair.split(" ");
      if (s.startsWith(names[0]+" ")) s=names[1]+s.substring(names[0].length());
      if (s.matches(".*(?:^| )"+names[1]+" .*")) {
        s=names[1]+" "+s.replaceFirst("(^| )"+names[1]+" "," ");
        break;
      }
    }
    return s.replaceAll("\\s+"," ").strip();
  }

  // Local codificator-geo.json. Do not snap to nearest houses or multiply duplicate records.
  static Map<String,Integer> importCache(Path cache, Path geo) throws IOException {
    return importCache(cache,geo, new TreeMap<>());
  }

  static Map<String,Integer> importCache(Path cache, Path geo, Map<String,Integer> audit) throws IOException {
    var index = new STRtree();
    var addresses = new HashMap<String,Set<String>>();
    var shapes = new HashMap<String,List<Polygon>>();
    var names = new HashMap<String,String>();
    for (var f : JSON.readTree(geo.toFile()).required("features")) {
      var g = f.required("geometry");
      var coords = g.required("coordinates");
      var parts = g.path("type").asText().equals("Polygon") ? List.of(coords) : coords;
      for (JsonNode poly : parts) {
        var holes = new LinearRing[poly.size()-1];
        for (int i=1;i<poly.size();i++) holes[i-1] = ring(poly.get(i));
        var polygon = GEOM.createPolygon(ring(poly.get(0)),holes);
        var props=f.required("properties");
        String id=props.required("id").asText();
        String name=address(props.path("address").asText(""));
        names.put(id,name);
        if (!name.isEmpty()) addresses.computeIfAbsent(name,k->new HashSet<>()).add(id);
        polygon.setUserData(id);
        shapes.computeIfAbsent(id,k->new ArrayList<>()).add(polygon);
        if (polygon.isValid()) index.insert(polygon.getEnvelopeInternal(),polygon);
      }
    }
    var rows = JSON.readTree(cache.toFile());
    if (!rows.isArray()) throw new IOException("Expected [{lat,lon,flats}, ...]");
    audit.put("rows",rows.size());
    var out = new HashMap<String,Integer>();
    for (var row : rows) {
      double lon=row.path("lon").asDouble(Double.NaN), lat=row.path("lat").asDouble(Double.NaN);
      double flats=row.path("flats").asDouble(0);
      if (!(flats>0 && flats<=Integer.MAX_VALUE && flats==(int)flats)) {
        audit.merge("missingFlats",1,Integer::sum);
        continue;
      }
      audit.merge("rawFlats",(int)flats,Integer::sum);
      if (!(Math.abs(lat)<=90 && Math.abs(lon)<=180)) {
        audit.merge("invalidCoordinates",1,Integer::sum);
        continue;
      }
      var pt = GEOM.createPoint(new Coordinate(lon,lat));
      var ids = new HashSet<String>();
      for (Object hit : index.query(pt.getEnvelopeInternal())) {
        var poly = (Polygon)hit;
        if (poly.covers(pt)) ids.add((String)poly.getUserData());
      }
      String name=address(row.path("address").asText(""));
      var candidates=addresses.getOrDefault(name,Set.of());
      String method="inside";
      if (!name.isEmpty()) {
        if (!candidates.isEmpty()) {
          ids.retainAll(candidates);
          // A centroid can lie in a courtyard or outside a concave footprint.
          if (ids.isEmpty() && candidates.size()==1) {
            String id=candidates.iterator().next();
            if (shapes.get(id).stream().anyMatch(p->p.getEnvelopeInternal().covers(pt.getCoordinate()))) {
              ids.add(id);
              method="addressAndBounds";
            }
          }
        } else {
          ids.removeIf(id->!names.get(id).isEmpty());
          method="unlabelledPolygon";
        }
      }
      if (ids.size()!=1) {
        audit.merge("unresolved",1,Integer::sum);
        continue;
      }
      String id=ids.iterator().next();
      audit.merge(method,1,Integer::sum);
      out.merge(id,(int)flats,(a,b)->a.equals(b)?a:0);
    }
    audit.put("conflictingBuildings",(int)out.values().stream().filter(v->v<=0).count());
    out.values().removeIf(v->v<=0);
    audit.put("matchedBuildings",out.size());
    return out;
  }

  static List<Rank> score(Path file, JsonNode base, Map<String,Double> weights,
                          Set<String> doors) throws IOException {
    var totals = new HashMap<String,Totals>();
    var seen = new HashSet<String>();
    try (var in = new DataInputStream(new BufferedInputStream(
        new GZIPInputStream(Files.newInputStream(file))))) {
      if (!in.readUTF().equals("origins-v1/"+base.required("dataset").asText()))
        throw new IOException("Wrong network");
      for (String id; !(id=in.readUTF()).isEmpty();) {
        if (!doors.contains(id) || !seen.add(id)) throw new IOException("Unexpected origin "+id);
        double w = weights.getOrDefault(id,0d);
        for (int n=in.readInt();n>0;n--) {
          var t = totals.computeIfAbsent(in.readUTF(),k->new Totals());
          long restored=in.readLong(), improved=in.readLong();
          t.add(w,improved,restored,in.readDouble(),in.readDouble());
        }
      }
      if (in.read()!=-1) throw new IOException("Trailing data");
    }
    var ranks = new ArrayList<Rank>();
    var costs = new HashMap<String,Double>();
    for (var p : base.required("points")) {
      String id=p.required("id").asText();
      var t=totals.remove(id);
      double cost=p.required("cost").asDouble();
      if (t==null || t.count!=p.required("improved").asLong() || t.links!=p.required("restored").asLong()
          || Math.abs(t.raw/cost-p.required("score").asDouble())>1e-6)
        throw new IOException("Network ranking mismatch "+id);
      costs.put(id,cost);
      ranks.add(new Rank(id,p.required("rank").asInt(),cost,t.gain/cost,t.restored,t.weights,
          t.weights>0?t.before/t.weights:0,t.weights>0?t.after/t.weights:0));
    }
    if (!totals.isEmpty()) throw new IOException("Unexpected sites");
    ranks.sort(Comparator.comparingDouble(Rank::score).reversed()
        .thenComparingDouble(r->-r.restored/costs.get(r.id)).thenComparingInt(Rank::networkRank));
    return ranks;
  }

  public static void main(String[] args) throws Exception {
    Path dir=Path.of(args[0]);
    var base=JSON.readTree(Path.of(args[2]).toFile());
    if (!org.yomgaq.gis.RasterTileService.fingerprint(dir).equals(base.required("dataset").asText()))
      throw new IOException("Different report");
    var doors=new TreeMap<String,Set<String>>();
    var counts=new TreeMap<String,Integer>();
    for (var f:JSON.readTree(dir.resolve("entrances.geojson").toFile()).required("features")) {
      var p=f.required("properties");
      var ids=new TreeSet<String>();
      p.required("buildingIds").forEach(x->ids.add(x.asText()));
      doors.put(p.required("id").asText(),ids);
      ids.forEach(k->counts.merge(k,1,Integer::sum));
    }
    var audit=new TreeMap<String,Integer>();
    var cache=args.length>5?importCache(Path.of(args[5]),dir.resolve("buildings.geojson"),audit):Map.<String,Integer>of();
    var osm=DataLoader.load(Path.of(args[1]));
    var houses=new TreeMap<String,House>();
    counts.forEach((id,n)->{
      if (cache.containsKey(id)) {
        houses.put(id,new House(cache.get(id),n,"codificator"));
        return;
      }
      long key=Long.parseLong(id.split(":")[1]);
      var tags=id.startsWith("way:")?osm.ways.get(key).tags():osm.relations.get(key).tags();
      String f=tags.getOrDefault("building:flats","");
      if (f.matches("[0-9]{1,8}") && Integer.parseInt(f)>0)
        houses.put(id,new House(Integer.parseInt(f),n,"building:flats"));
    });
    var weights=split(doors,houses);
    if (weights.isEmpty()) throw new IOException("No matching apartment counts");
    var ranks=score(Path.of(args[3]),base,weights,doors.keySet());
    var result=JSON.createObjectNode();
    result.put("dataset",base.required("dataset").asText());
    result.put("attribution","© OpenStreetMap contributors, ODbL 1.0");
    result.put("buildings",counts.size()).put("doors",doors.size()).put("known",weights.size());
    result.put("flats",houses.values().stream().mapToLong(House::flats).sum());
    if (args.length>5) {
      var used=houses.values().stream().filter(h->h.source.equals("codificator")).toList();
      audit.put("usedBuildings",used.size());
      audit.put("usedFlats",used.stream().mapToInt(House::flats).sum());
      audit.put("osmBuildings",houses.size()-used.size());
      result.set("codificator",JSON.valueToTree(audit));
    }
    System.out.println(result+" houses="+houses.size()+" top="+ranks.get(0));
    result.set("houses",JSON.valueToTree(houses));
    result.set("weights",JSON.valueToTree(weights));
    result.set("points",JSON.valueToTree(ranks));
    try (var out=new GZIPOutputStream(Files.newOutputStream(Path.of(args[4])))) {
      JSON.writeValue(out,result);
    }
  }
}
