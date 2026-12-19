# KIÇÜ — pedestrian crossing intervals

An independent Java 17/Maven analysis and three-language map for Kazan and surroundings. No dependency on the legacy sidewalk page.

## Reproduce
```
mvn -B package
java -jar target/crossing-gaps-1.0.0.jar --self-test
java -jar target/crossing-gaps-1.0.0.jar --download fresh.osm
java -Xmx2g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson
```

The fixed bounding box is south 55.6031357, west 48.8205846, north 55.930739, east 49.3812469. The refresh workflow first tries the OSM France Tatarstan Republic PBF, then Overpass, then the Geofabrik Volga Federal District PBF. The original box lies entirely inside the OSM France Tatarstan extract polygon (verified corners and no boundary intersection). PBF refresh extracts the same box with osmium complete_ways, preserves referenced nodes, validates the PBF replication timestamp, and refuses to replace a newer published snapshot. The downloader requests highway ways with full geometry and explicit crossing nodes from Overpass, validates coverage and OSM snapshot time (within seven days), retries other endpoints, and fails without replacing prior published results. Set OVERPASS_URL to try another authorized endpoint first.

## Method
- Screen named OSM trunk, primary, secondary and tertiary street axes; the OSM road class is not the official legal road category.
- Join same-name, same-level ways at shared endpoints, split ambiguous branches. No artificial crossing at junctions. Count junctions inside intervals separately.
- Locate explicitly tagged crossing nodes (topological attachment first; otherwise conservative near-axis matching within 3 m), marked transverse crossing ways, and possible grade-separated pedestrian links, distinguished in properties. Merge crossing events within 5 m.
- Measure the street axis between consecutive events along the line, not between crossing coordinates in a straight line. Open street ends and gaps near the data boundary are uncertain.
- Sidewalk evidence comes from sidewalk tags or nearby parallel pedestrian ways within 20 m, sampled every 10 m. Priority gaps have two crossing events, at least 50% sidewalk evidence and no boundary flag. Lack of OSM tagging does not establish physical absence.
- Analyze thresholds 200/300/400/600/800 m; the default 400 m is a configurable screening threshold, not a legal finding. Additional crossing count is ceil(length/threshold)-1, a geometric lower bound.
- Count axes separately. Approximate corridor grouping pairs opposite-direction, similar-length parallel one-way axes when their geometry agrees; count the longest axis in each group. Not a definitive street centreline inventory.
- Potential grade-separated links and ambiguous topology require field verification. Traffic-stop access is outside this version.

The initial map uses an archived OSM extract dated 2025-08-21T10:40:45Z from the previous crossing project. That archive lacks node references: the migration relies on exact coordinate endpoints and conservative spatial matching. It is explicitly labelled archived. The fresh workflow must validate the new extract before replacing only kicu/crossings.geojson. The map and its UI display the source timestamp. OSM data © OpenStreetMap contributors, ODbL.

Map: https://eljah.github.io/yomgaq/kicu/

## Fresh result, 19 December 2026

Source: https://download.openstreetmap.fr/extracts/russia/volga_federal_district/tatarstan_republic-latest.osm.pbf (PBF header: 2026-12-19T00:03:01Z). Extracted full highway geometry and crossing nodes for the original box using libosmium; the Java engine calculated 1,649 interval features from 66,466 highway ways. At a 400 m threshold, 86 priority axes (50.88 km), grouped as 71 approximate corridors (42.32 km). This is screening, not a legal compliance verdict.
