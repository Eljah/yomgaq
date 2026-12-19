# КИЧҮ — crossing-free road routes
Independent Java 17/Maven calculation and three-language map. No dependency on or changes to the legacy sidewalk site.

## Reproduce
```
mvn -B package
java -jar target/crossing-gaps-1.0.0.jar --self-test
java -jar target/crossing-gaps-1.0.0.jar --download fresh.osm
java -Xmx5g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson
```
Coverage exactly matches the sidewalk map: south 55.5569494, west 48.7235616, north 55.9538704, east 49.4521040. Daily Tatarstan PBF clipped to the rectangle or Overpass for the rectangle only. No Volga-wide calculation. The GitHub Actions workflow validates the new data before updating only kicu/ on gh-pages.

## Graph
- Ordinary two-way service, residential and living_street roads are treated as shared space, unless an explicit restriction applies. Other motor-road classes (including unclassified, links, motorways, one-way local roads and explicitly walking-restricted local roads) are included, even unnamed. Private/closed roads and areas are excluded.
- Split roads at shared OSM vertices, crossing events and clipped map boundaries. An unmarked junction is transit, not a crossing; routes can turn into another street. Railways, metro platforms and station interiors are not road axes or pedestrian evidence. The grey dotted metro tunnel on the standard OSM basemap is not an analysis feature.
- Crossings: tagged nodes (topology first, otherwise nearest within 3 m), explicitly tagged transverse footways; possible grade-separated footways are labelled separately. Events within 5 m are merged. Crossings and boundary points are split into terminal ports: a route cannot pass through a crossing.
- Paths do not revisit graph vertices or re-enter an OSM way after leaving it. A route may return to a different port of the same physical crossing; that is labelled as a loop, not two independent crossings. From terminal-free components start at all vertices. If the no-reentry rule makes an edge unreachable from the terminals, start at the uncovered edge endpoints as well.
- The search has no arbitrary distance/state/depth cutoffs in v4. Decompose cyclic components into biconnected blocks, enumerate local simple paths, and use dynamic programming on the block-cut tree. State records cross-block OSM way IDs, including whether a shared way continues consecutively across a block boundary. Per state retain both the longest route and the longest containing each edge. This is necessary for exact per-edge maxima rather than only a component diameter. Validated against exhaustive enumeration on 200 random graphs.
- Each edge carries its maximum route length, component, witness route ID, length, OSM way ID, endpoint types and flags. Each route stores ordered edge IDs, endpoint types and OSM crossing IDs. Sum physical edge length once, not the lengths of overlapping routes. The interactive popup also shows the shortest contiguous subroute **of the stored witness** containing the clicked edge that exceeds the chosen threshold, with an option to show the full route. This is evidence of exceedance, not a claim of a globally shortest violation witness.
- Binary visualization: green means observed maximum route length <= chosen threshold; red means > threshold. Map-boundary lower bounds and possible grade-separated crossing evidence remain in the metadata. A green edge is not a legal certification, especially at the boundary.

## Thresholds
- 150, 250 m: SP 396.1325800.2018, 7.3.3, local streets in residential and public development (range 150–250 m).
- 200, 500 m: GOST R 52766-2007, 4.5.2.1 as amended by Amendment No. 3 (2024), roads passing through settlements (range 200–500 m excluding crossings at intersections; streets refer to the SP standards).
- 300, 400 m: SP 396.1325800.2018, 7.3.3, specified urban/district arterial categories (300–400 m); 7.3.13 for specified grade-separated arterial crossings. SP 42.13330.2026, 8.105–8.106 refers to these provisions.
- The lower end of a normative range is a stricter comparison scenario, not a universal upper limit. 600/800 m are not general urban arterial thresholds; 400–800 m in SP 396.1325800.2018, 7.3.13 refers to rail/light rail, outside the present motor-road analysis.
- OSM classes are not official normative categories. Each selected threshold is applied uniformly as a comparison scenario, not a legal finding.

## Verified local snapshot
OSM timestamp 2026-12-19T00:03:01Z. 12,023 edges, 2,459 crossing-stopped components (276 cyclic), 0 limited components; 2,038.60 km physical road axes. At 200 m: 9,505 edges / 1,922.54 km above threshold; at 400 m: 7,577 edges / 1,742.85 km above threshold. Exact snapshot may differ from daily GitHub Actions refresh.

OSM data © OpenStreetMap contributors, ODbL.
Map: https://eljah.github.io/yomgaq/kicu/
