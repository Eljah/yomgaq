# КИЧҮ / KİÇÜ — graph of crossing-free road routes

Independent Java 17/Maven analysis and three-language map. No dependency on, or modification to, the legacy sidewalk page.

## Reproduce

```
mvn -B package
java -jar target/crossing-gaps-1.0.0.jar --self-test
java -jar target/crossing-gaps-1.0.0.jar --download fresh.osm
java -Xmx2g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson
```

Coverage exactly matches the existing sidewalk map: south 55.5569494, west 48.7235616, north 55.9538704, east 49.4521040. Extracted from the daily Tatarstan PBF container, or Overpass for exactly that box. No Volga-wide download or calculation. Complete way geometry is clipped to this rectangle before graph analysis. Fresh snapshot validation and scope/model checks precede publication.

## Graph model

- Ordinary two-way service, residential, living_street roads are shared space in the existing sidewalk model and normally excluded. Other motor-road classes (including unclassified, links, motorways, one-way local roads and explicitly walking-restricted local roads) are included, even if unnamed. Private/closed roads and area=yes are excluded.
- Split every selected road at real shared OSM vertices, crossing events, and clipped area limits. A graph edge is a unique physical road fragment. Roads with different names can connect at a genuine shared node. Geometry intersections at different levels do not create a connection.
- Crossing identification: explicitly tagged nodes, topology first; otherwise nearest within 3 m, or explicitly tagged transverse crossing ways. Potential grade-separated links are distinguished. Events within 5 m along one road are merged.
- Enumerate simple crossing-free routes in each connected component, including turns between streets. A crossing is a terminal; a junction without a crossing is transit. A dead end of the selected network is a measurable terminal even without a crossing. Clipped map-boundary ends are identified explicitly. A 300 m side street followed by 500 m on the main street is an 800 m route on both physical edges, unless a crossing interrupts it.
- Do not revisit a vertex or re-enter an OSM way after leaving it (as in the original crossing-chain approach). Crossings are split into separate terminal ports so a path cannot go through one. The same physical edge can belong to multiple route chains.
- Each physical edge receives the maximum **found** crossing-free route length. The selected witness route is stored as ordered edge IDs. Click an edge to highlight its entire route and list its streets. Total affected physical length sums each physical edge once, not every overlapping route.
- The search is exhaustive for small uncomplicated components; bounded for complex components (150,000 search states per component, 350-edge depth limit, exploration stops after reaching 5 km in cyclic components). Route lengths are valid witnessed lower bounds, not necessarily absolute longest simple paths where the search was limited. Remaining uncovered edges get a non-repeating approach-based witness. Long routes can exceed 5 km, especially non-cyclic routes; the limit is on exploration, not on deleting long observations.
- Green: found route at or below the threshold; yellow/orange/red: route above the threshold. Grey only when an observed short route reaches the cut-off map boundary, not for ordinary network ends. Dashed indicates boundary, bounded search, potential grade-separated crossing or special high-speed-road review. Explicitly distinguish the physical edge length from the full route length.
- Thresholds (200/300/400/600/800 m) are comparison scenarios, not legal limits. Estimated crossing deficit is geometric only; assessment of motorway/grade-separated situations and field verification are required.

## Snapshot and result

OSM France Tatarstan PBF snapshot 2026-12-19T00:03:01Z. 73,235 input highway ways and 12,033 unique graph edges totaling 2,039.78 km. 2,457 crossing-stopped components, 277 cyclic; 33 components had bounded search. 5,564 distinct witness routes are retained.

At 400 m: 7,593 unique physical edges totaling 1,743.98 km exceed the threshold in at least one found route. Two short edges are grey because their witness reaches the map boundary. Lengths must not be interpreted as certified regulatory violations.

OSM data © OpenStreetMap contributors, ODbL.
Map: https://eljah.github.io/yomgaq/kicu/
