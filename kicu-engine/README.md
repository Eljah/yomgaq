# КИЧҮ / KİÇÜ — pedestrian crossing intervals

An independent Java 17/Maven analysis with a three-language map, no dependency on the legacy sidewalk page.

## Reproduce
```
mvn -B package
java -jar target/crossing-gaps-1.0.0.jar --self-test
java -jar target/crossing-gaps-1.0.0.jar --download fresh.osm
java -Xmx2g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson
```

Coverage exactly matches the existing sidewalk map, including nearby settlements: south 55.5569494, west 48.7235616, north 55.9538704, east 49.4521040. Input ways retain complete geometry for topology; analyzed road segments are clipped to this rectangle. The daily Tatarstan PBF is a download container only: its polygon contains this entire rectangle. No Volga-wide calculation or download fallback is used. Overpass is the alternative for just this rectangle. Validate source snapshot timestamp (within seven days), coverage and exact output bounding box before publication. Do not replace newer results with older data.

## Selection and interpretation

- Like the sidewalk model, ordinary two-way service, residential and living_street roads are shared walking/car space and normally omitted. Include other motor-road classes, including unclassified, *_link, motorways, one-way local roads and explicitly walking-restricted local roads, even if unnamed. Exclude area=yes and roads closed to ordinary motor vehicle access. OSM tags are a model, not a formal legal classification.
- Join named or referenced street lines through unambiguous shared endpoints; unnamed lines continue only through unambiguous same-class endpoints. Junctions are not automatically crossings.
- Locate explicitly tagged crossing nodes (topology first; otherwise conservative matching within 3 m), explicit transverse crossing ways, and potential grade-separated links distinguished in properties. Merge events within 5 m.
- Measure the entire axis along each road. Display every interval by default. Green: both endpoints known and interval within threshold; yellow/orange/red: above threshold. A long open interval has a known minimum length above the threshold and is dashed; a short open interval is grey because the full length is unknown. Potential grade-separated links and high-speed roads need separate verification and are dashed. Color does not establish regulatory violations.
- Sidewalk evidence comes from tags or nearby parallel pedestrian paths within 20 m, sampled every 10 m. Separate priority statistics require known endpoints, at least 50% sidewalk evidence, no boundary flag, and no motorway/motorroad flag. Sidewalk evidence is not a display filter.
- Compare adjustable thresholds 200/300/400/600/800 m, not legal limits. Additional crossings = ceil(length/threshold)-1, a geometric lower bound; not a design recommendation for motorways.
- Approximate corridor grouping pairs opposing, close, similar one-way axes; use the longer member to avoid double counting. All axes remain visible on the map. Unnamed axes are not paired.
- Intervals with missing tags, unknown endpoints or potential grade crossings require field verification.

## Current snapshot

OSM France Tatarstan PBF: 2026-12-19T00:03:01Z. Extracted highway geometry and crossing nodes into the exact sidewalk rectangle, and calculated with the Java engine. 73,235 input highway ways; 6,203 interval features, 2,039.78 km of analyzed axes. At 400 m: 1,576 complete intervals within the threshold; 1,203 above the threshold (including open intervals as lower bounds); 3,424 short open intervals with unknown full lengths. Separate priority statistics: 241 axes / 154.77 km; approximately 185 grouped street sections / 121.03 km.

OSM data © OpenStreetMap contributors, ODbL.
Map: https://eljah.github.io/yomgaq/kicu/
