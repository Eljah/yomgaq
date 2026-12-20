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
- v6 includes public two-way residential streets if OSM shows two or more lanes, an urban speed limit of at least 30 km/h (including direction-specific limits and RU:urban), or a tagged sidewalk. For named streets, propagate this evidence along connected residential ways of the same name and level to avoid gaps caused by incomplete tagging. Explicit living zones and residential roads tagged with a speed limit of 20 km/h or less are excluded from this extension; ordinary two-way service and living_street roads remain shared space. Residential ways with no street evidence and no qualifying connected continuation remain excluded unless one of the pre-existing exceptions applies. Other motor-road classes (including unclassified, links, motorways, one-way local roads and explicitly walking-restricted local roads) are included, even unnamed. Private/closed roads and areas are excluded. This is a screening heuristic, not a legal determination of walking access.
- **v8: longitudinal mapped sidewalk evidence for residential.** In addition to v6 tag-based evidence and same-street propagation, public ordinary residential ways can qualify through separately mapped same-level public `highway=footway` geometry (`footway=sidewalk` or no subtype). Sample at <=5 m intervals; project onto the interior of an eligible footway segment with 1.5–20 m separation and alignment <=30°. Reject explicitly marked crossing ways, paths of other types, area perimeters, restricted/grade-separated/station-interior footways, and samples where another public parallel motor axis is >2 m closer to the footway. Explicit `sidewalk=no`, explicit residential living zones/low speeds, and ordinary service-road exclusion remain in force. Tagged sidewalk: aggregate and longest continuous supported length must both be >= max(5,min(20,0.30L)). Untagged footway: aggregate supported length >= max(25,0.30L), continuous run >=25 m, plus either a recognized crossing node on the road itself or >=60% supported length and a >=30 m continuous run. These are geometric screening conditions, not legal standards. No named-way exceptions are used. Export `residentialEvidence` and (when qualified) `longitudinalSidewalk` with measured metres, source way length, longest continuous length, crossing corroboration and matched OSM ways. Raster basemap road width is not a physical width measurement.
- Split roads at shared OSM vertices, crossing events and clipped map boundaries. An unmarked junction is transit, not a crossing; routes can turn into another street. Railways, metro platforms and station interiors are not road axes or pedestrian evidence. The grey dotted metro tunnel on the standard OSM basemap is not an analysis feature.
- Crossings: tagged nodes (topology first, otherwise nearest within 3 m), explicitly tagged transverse footways; possible grade-separated footways are labelled separately. Events within 5 m are merged. Crossings and boundary points are split into terminal ports: a route cannot pass through a crossing.
- Paths do not revisit graph vertices or re-enter an OSM way after leaving it. A route may return to a different port of the same physical crossing; that is labelled as a loop, not two independent crossings. From terminal-free components start at all vertices. If the no-reentry rule makes an edge unreachable from the terminals, start at the uncovered edge endpoints as well.
- The search has no arbitrary distance/state/depth cutoffs. Decompose cyclic components into biconnected blocks, enumerate local simple paths, and use dynamic programming on the block-cut tree. State records cross-block OSM way IDs, including whether a shared way continues consecutively across a block boundary. Per state retain both the longest route and the longest containing each edge. This is necessary for exact per-edge maxima rather than only a component diameter. Validated against direct exhaustive enumeration on 400 random graphs (200 with ring guards).
- v5 suppresses roundabout detours, not ordinary road turns. Form local crossing-stopped groups of OSM junction=roundabout/circular edges (including direct connections between their nodes). Between any two visited vertices belonging to the same group, prohibit a subroute longer than its local shortest crossing-free connection. This also catches leaving and re-entering the ring; do not replace the entire road network with shortest paths. The block local search applies this rule exactly: any connection between vertices in different blocks must pass through their common articulation(s), and ring connectivity implies those articulations are ring vertices. If a physical edge itself is longer than a ring shortcut, split the edge at its midpoint to preserve coverage of both real road halves. The same Way ID and correct geometric and sidewalk lengths are preserved. The graph remains undirected for this crossing-frequency analysis, independent of motor vehicle direction.
- **v7: no double-counting opposing carriageways.** For two physical edges in the same crossing-stopped component, match the same non-empty street name or road reference, explicit opposing one-way traffic, the same level, parallel local tangents (opposing cosine at least 0.85), and longitudinal overlap within 35 m lateral separation. Require at least 8 m overlap and up to 24 m (60% of the shorter edge, capped at 24 m). Mere proximity of endpoints does not qualify. Do not permit both matching edges in one witness, even if they are connected by a U-turn, roundabout or a different side street. Non-overlapping sections of the same street, different streets, same-direction roads and different levels remain eligible. The graph is NOT merged across the median; both physical carriageways, their crossing cuts and connector geometries are retained. The exact block search retains conflict compatibility in the cross-block state; no arbitrary search cutoff. Each physical edge exports symmetric `oppositeEdges` IDs listing its incompatible edges. CI asserts every route avoids all such pairs. This geometry/tag-based heuristic cannot detect untagged or more widely separated opposing carriageways.
- Each edge carries its maximum route length, component, witness route ID, length, OSM way ID, endpoint types and flags. Each route stores ordered edge IDs, endpoint types and OSM crossing IDs. Sum physical edge length once, not the lengths of overlapping routes. The interactive popup and bright highlighted route correspond to the entire stored witness, from its first to last edge, regardless of the clicked fragment. The popup gives the fragment count and the full route length. Yellow dots are graph cuts at mapped crossing nodes/ways; hollow yellow circles are potential grade-separated crossings. Coincident cuts are deduplicated, ordinary junctions and boundary endpoints are not marked. Global crossing markers appear from zoom 12, and crossing endpoints of the selected route remain visible at every zoom when the crossing layer is enabled.
- Binary visualization: green means observed maximum route length <= chosen threshold; dark red means > threshold. The selected problem route uses bright red, with the clicked edge thicker; selected compliant routes are bright green. Map-boundary lower bounds and possible grade-separated crossing evidence remain in the metadata. A green edge is not a legal certification, especially at the boundary.

## Thresholds
- 150, 250 m: SP 396.1325800.2018, 7.3.3, local streets in residential and public development (range 150–250 m).
- 200, 500 m: GOST R 52766-2007, 4.5.2.1 as amended by Amendment No. 3 (2024), roads passing through settlements (range 200–500 m excluding crossings at intersections; streets refer to the SP standards).
- 300, 400 m: SP 396.1325800.2018, 7.3.3, specified urban/district arterial categories (300–400 m); 7.3.13 for specified grade-separated arterial crossings. SP 42.13330.2026, 8.105–8.106 refers to these provisions.
- The lower end of a normative range is a stricter comparison scenario, not a universal upper limit. 600/800 m are not general urban arterial thresholds; 400–800 m in SP 396.1325800.2018, 7.3.13 refers to rail/light rail, outside the present motor-road analysis.
- OSM classes are not official normative categories. Each selected threshold is applied uniformly as a comparison scenario, not a legal finding.

## Previous verified local snapshot (v5, before residential extension)
OSM timestamp 2026-12-19T00:03:01Z. 12,026 edges (3 original arcs split, no road length lost), 2,459 crossing-stopped components (276 cyclic), 0 limited components; 2,038.60 km physical road axes. 34 local ring groups in 31 graph components. At 200 m: 9,485 edges / 1,922.01 km above threshold; at 400 m: 7,544 edges / 1,741.67 km above threshold. Regression: OSM way 83808981, Kulakhmetova / Serova, now 266.79 m instead of 407.67 m; at 400 m all 13 fragments of the junction comply with the selected threshold. On the same OSM snapshot, all comparable edges outside ring-containing components retained their previous lengths; 690 comparable edges inside ring-containing components decreased; 33 went from red to green at 400 m. Exact snapshot may differ from daily GitHub Actions refresh.

## Verified residential extension (v6)
Same OSM snapshot, 2026-12-19T00:03:01Z: 14,646 physical edges, 2,840 components (306 cyclic, zero search-limited components), 8,884 witness routes, 2,340.22 km of assessed road axes (+301.61 km over v5). 9,163 physical edges / 1,984.87 km exceed 400 m. Sabana Street (улица Сабан): 5 physical fragments, 778.94 m, longest associated witness 1,829.19 m including connected streets. Bakaleynaya Street (Бакалейная улица): 6 fragments, 672.69 m, longest witness 403.70 m. The source data and exact same calculation extent were retained. Synthetic tests also check lane/speed/sidewalk evidence, continuation with missing tags, unrelated streets, low-speed shared roads, and private access exclusions. CI additionally checks that both regression streets are represented when they exist in the downloaded OSM input.

## Verified v7 opposing-carriageway extension
Identical 2026-12-19 OSM snapshot and physical geometry (14,646 edges, 2,340.22 km). The matcher identified 1,671 incompatible edge pairs in 297 of the 2,840 components. All components completed without limits, with 8,797 witnesses. Relative to v6, 4,233 edges have smaller maxima and 10,413 have identical maxima; no edge increased. Every old witness still admissible under the new conflict rule retains its maximum length. At the 500 m threshold, 365 edges / 33.30 km changed from red to green. The Татарстан / Мазита Гафури return loop from v6 witness #220 (921.34 m, crossing IDs 7117854724 and 7117854727) is no longer admissible. The reported 126.85 m physical edge on OSM way 183484514 has a new 630.38 m witness ending at a different crossing (9855122066), without longitudinal carriageway duplication. The earlier ring restriction and residential extension remain in force. Tests cover identical parallel opposite roads, same-direction roads, other names, other levels, non-overlapping portions, a conflict across articulation blocks, and 400 randomized exhaustive-vs-block comparisons (200 with ring guards, 200 with random edge conflicts).

OSM data © OpenStreetMap contributors, ODbL.
Map: https://eljah.github.io/yomgaq/kicu/

## Verified v8 road graph, same local snapshot (2026-12-19T00:03:01Z)
- 14,800 physical edges, 2,362,123.25 m (v7: 14,646 edges, 2,340,217.15 m), 2,870 components, 8,933 witness routes. Zero search-limited components; 68 new OSM road ways and none removed.
- New way evidence: 15 tagged-sidewalk geometry, 32 inferred longitudinal footway geometry, 21 connected same-street continuations. Fevralskaya way 73899784 qualifies by 61.50 m continuous footway support (1173235911) and crossing corroboration; two physical edges of 25.26 and 151.63 m have witness lengths 222.55 and 196.35 m. No per-name exception.
- Recomputed all seven v2 sequences against v8. 39 candidates, 35 ranked in the joint queue; old Bakaleynaia bend remains absent.
  
## Crossing deficit and proposed crossings

The baseline is the unchanged v8 graph. For each scenario threshold L (150/200/250/300/400/500 m), let w(e) be the length of one physical edge and R(e) its maximum admissible crossing-free witness. The binary network-wide deficit is D(L) = sum(w(e) for R(e)>L) / sum(w(e)). The supplementary severity index is S(L) = sum(w(e)*max(0,1-L/R(e))) / sum(w(e)). Both are percentages, not counts of crossings; overlapping witness paths are not added together. The existing bbox is retained (Kazan and included outskirts); this is not a municipal administrative-boundary statistic.

Candidates are generated only from same-level public walking geometry. A mapped transverse unmarked line that already straddles the road axis remains eligible independently of junction proximity. Inferred proposals require a real street-junction node within 40 m along the source road: an actually shared OSM node with a different public motor street on the same level, at an angle of at least 30°. Service/driveway/parking, link and roundabout arms, grade-separated and same-named continuations are not supporting junctions. 
- **Directed terminal:** degree 1 in the mapped same-level public pedestrian network, including crossing lines (not merely an OSM way end). Use a chord looking back up to 5 m from the terminal, minimum 2 m. The forward ray must meet the road axis at >=30°, starting 1–22 m laterally away, ray length <=25 m and longitudinal shift from orthogonal projection <=8 m. Reversed or parallel approaches fail.
- **Verified street corner/branch:** a nonterminal node can qualify only if another incident `footway=sidewalk` follows the target road (|sin θ| <=0.35), no transverse continuation heads toward the road, the same-side supporting street arm is <=22 m from the node, and the incoming branch is aligned with the arm (|sin θ| <=0.5) and points from the side street toward the target road. Thus arbitrary bends and OSM way splits are not automatically considered approaches. Degree 2 is a corner; degree >=3 is a branch.
- Pair opposing directed approaches with axis hits <=12 m apart and the same supporting junction node; or use one directed approach facing an actual parallel `footway=sidewalk` 1–22 m on the opposite side, longitudinal offset <=8 m. Preserve the existing filters: 25 m separation from crossings and map boundary, >=2 m from physical edge endpoints, no roundabouts, links, grade-separated roads, expressways, motorways/motorroads, mapped speed >=80 km/h, or apparent divided carriageways. Thin duplicates by 30 m on an edge or 20 m along the same street; prefer transverse paths, pairs, single-side evidence, then fewer inferred corners. This preference is only for deduplication, not an optimization weight. 
- Site evidence is separate from mathematical gain: export `siteVerification=not_surveyed`, `approachNodes`, `approachKinds`, `approachMetres`, `approachAngles` and supporting `junction` (OSM node/way, road class, along-axis distance). Actual curbs, visibility, physical barriers, traffic and pedestrian demand require survey. The strict screen is not an exhaustive inventory and can miss opportunities where OSM is incomplete. 
- Regression on the 2026-12-19T00:03:01Z dataset: previous v1 candidate 241 at 55.8296996, 49.0543290 (rank 29) is absent in v2; OSM node 11173609406 was just an interior sidewalk bend near service driveways. 430 -> 39 candidates, 200 -> 35 ranked in the joint plan. Base road graph features and witness routes are identical; only the priority selection changed.

Counterfactual: clone the original component, split precisely one physical edge at the proposed point into two independent crossing-terminal ports, keep total physical distance unchanged, and recalculate the v8 admissible maximum route for every resulting edge. The original opposing-carriageway conflicts are inherited by split pieces, so splitting does not introduce a new opposite-carriageway route. The tagged roundabout guard and no-way-reentry rule are preserved. Existing crossings and unaffected components are unchanged.

Greedy plan (v4): at each step maximize the **current** decrease in red length minus the two-sided interval-shortness penalty below, summed over six equally weighted scenarios (joint plan) or for one selected scenario (six separate plans). Break ties with decrease in severity, then deterministic candidate ID. Reject choices worsening any scenario's red length; recalculate the affected component after each selection and invalidate its cached trials. In v5 every relevant unranked candidate is evaluated exactly, with no optimistic pruning or time limit. Exact component trials are cached until that component changes. A trial simulates the whole affected component exactly according to the existing model; no independent candidate gains are added together. The budget is 200 crossings per plan or until there is no positive red/severity marginal gain under the screening constraints. Greedy selection is not a proof of global minimum cardinality; groups of candidates might have effects a single greedy choice cannot anticipate.

Each resulting FeatureCollection (`priorities.geojson`, `priorities-150.geojson`, ..., `priorities-500.geojson`) carries the matching OSM snapshot, graph model, candidate coordinates, OSM road and approach IDs, evidence, rank, marginal reductions in red length and severity for all thresholds, and cumulative citywide red lengths. Unranked geometrically plausible candidates remain in GeoJSON and are available by ID in the methodology audit; they are not advertised as priority points on the map. Road colours remain binary and refer to the original graph; blue markers and the citywide before/after table represent the counterfactual, not completed crossings. The joint plan gives equal weight to all thresholds, not to population, crash risk or official road category.

Reproduction: `java -Xmx5g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson --priorities=priorities.geojson --priority-scenarios --budget=200` (supply `--snapshot-time=...` for PBF-derived XML; `--archive` for an older snapshot). CI validates each scenario against the identical road snapshot and publishes only the КИЧҮ directory. The three methodology pages document the formulas and candidate audit; bookmark IDs are scoped to the priority model, base road graph model and OSM snapshot.


### Priority model v3: served-junction and selected-threshold consistency

- Existing-crossing separation (25 m) follows the topologically connected same street axis across OSM way boundaries, not a generic Euclidean search for crossings on side streets.
- A weak single sidewalk corner/branch facing a longitudinal sidewalk is rejected when the target road already has a crossing within 25 m along its axis from the supporting junction. A real transverse desire line or paired opposing approaches retain the ordinary candidate separation rule. These are conservative model screening parameters, not engineering siting standards.
- Default priority objective is the selected map threshold. Both per-threshold and joint modes show only ranked points on initially red physical edges with positive red-length or weighted-deficit improvement for the visible threshold. The joint plan's totals include its full chosen prefix; map/list can omit irrelevant ranks. All geometrically screened candidates remain available in the scenario GeoJSON.
- Regression: former v2 joint rank 19, Serova / Blyukhera (road OSM 597187435, crossing OSM 6579528979). The 260.08 m interval is green at 400 m; its candidate had zero 400 m benefit. The proposed point was 31.7 m from an existing crossing, but the crossing was 21.0 m from the same junction. The v3 weak-approach filter excludes it without named exceptions. The v8 physical road graph is unchanged.


### Priority model v4: bilateral pressure on interval lengths

For a proposed cut, let R_left and R_right be the two admissible maximum route lengths after the cut. Let d_left and d_right be distances forward on the same connected street axis to the next existing or previously selected crossing, searched up to 500 m; if none is found, use infinity. Never count a return to the proposed crossing itself. The effective pressure lengths are a=min(R_left,d_left), b=min(R_right,d_right).

For each threshold t that the edge violates immediately before this step:

    P_t = (2/t) * (max(0,t-a)^2 + max(0,t-b)^2)
    J_t = delta_red_t - P_t

For a compliant threshold, P_t=J_t=0. The penalty is measured in equivalent metres, not physical red length. A short side is penalised quadratically; a side longer than t is not penalised because it may be split in a later step. The coefficient 2 is a modelling decision: a nearly symmetric cut just above t should remain marginally worthwhile, while a microcut should not be helpful merely because it turns a tiny portion green. Scenarios reject a negative objective; ties use the severity reduction; the joint objective is sum of J_t, not sum of raw red reductions. The optimistic red-length bound remains valid because P_t is nonnegative. The published citywide before/after metrics are still the actual binary and weighted-deficit reductions, not the penalised score.

Ranked candidate metadata include beforeRouteLength, splitLengths, pressureLengths, splitPenalty, adjustedGain, objectiveScore; the three-language method audit reports them explicitly. The map's selected-threshold overlay also hides combined-plan steps with negative threshold-specific score. This is a conservative greedy heuristic, not proof of a globally optimal crossing count or siting standard.


### Priority model v5: complete step audit and post-cut geometry

- The road graph and v4 objective are unchanged. Each step evaluates every eligible remaining geometric candidate with an exact trial (cached only for unchanged components); no heuristic bound or runtime cap is applied. The plan limit remains 200, not a compute-time cap.
- Each ranked feature exports two `splitRoutes`, one for each new terminal port, preserving the actual maximum witnesses from the simulation immediately after that ranked step and earlier selected steps. Each physical piece records coordinates, original edge ID, simulation edge ID, length, its own maximum witness length, and exact binary statuses for all six thresholds. This permits correct green/red preview even with overlapping alternative paths.
- Each unranked feature has `status` and `finalAssessment`; the file has `stopReason` and exact trial count. On the December snapshot at 400 m: 23 geometrically admissible locations, 12 initially red, 7 ranked, 4 negative final scores and 12 already compliant at the end (11 initially compliant and one rendered redundant by an earlier crossing).
- The map lists distinct ordered witness paths by length (reversals and exact duplicate chains counted once), not street aggregates. Clicking a row highlights that full path. Priority markers have permanent rank labels and reveal both post-cut witnesses with binary physical-piece colouring.

### Priority model v6: transverse footways sharing an ordinary road node

The earlier intersection test required both signs of the lateral offset on a **single** pedestrian segment. If the path is digitised through an ordinary node on the road axis, neither individual segment satisfies that condition although the connected pedestrian path clearly traverses it. v6 also considers two connected, same-level pedestrian segments meeting at the axis. Each must extend at least 0.5 m to its respective side and have a transverse angle of at least 30 degrees. A touch, a same-side bend, a disconnected or different-level branch, and locations excluded by the existing-crossing / carriageway screens are not new candidates. This is geometry evidence only; the site still requires verification. No road is included by name and the v8 road graph, thresholds and ranking objective are unchanged.

In the 2026-12-19T00:03:01Z snapshot the sidewalk along Vosstaniya crosses Saban (road way 73583510, footway 73860193) at ordinary shared OSM node 1710045375. The two pieces extend 10.82 m and 8.97 m to opposite sides, at angles of about 65 degrees. The formerly omitted location is now a candidate (`evidence=unmarked_path`, `approachKinds=["shared_node"]`). Across the unchanged area this corrects geometric candidate coverage from 23 to 275. A synthetic regression checks a single footway or two separate ways connected at the axis, a touch, same-side bend, existing crossing, and different-level continuation. The snapshot validator also checks the actual Saban example if that precise OSM timestamp is used.

### Road graph v9 / priority model v7: service access and duplicate sidewalk corridors

The one-way exception in the earlier road-selection rule admitted service=parking_aisle and other short access ways. These parking/access aisles are not independent streets for a crossing-spacing analysis. Exclude service=parking_aisle, driveway, drive-through and emergency_access regardless of one-way tags. This is a scope choice, not a legal claim that all service roads are walkable.

Other previously included highway=service ways are screened for a *shared longitudinal sidewalk* with an already assessed higher-status road (other than service, living_street or link). Sample the service axis every at most 5 m. For each sample, a public same-level separately mapped footway (footway=sidewalk or untyped footway, not a crossing, bridge, tunnel or area perimeter) must be within 1.5–20 m with an in-segment perpendicular projection; the same local sidewalk position must also project within the higher road segment at 1.5–20 m. All three axes must be pairwise parallel within 30 degrees. The service way is excluded as a whole if the shared samples cover >=60% of its source length L and the longest continuous shared run is >=min(20 m, 0.60 L). This conservative geometric screening is independent of street names and does not use road-stroke width. Service ways without this evidence retain previous admission criteria; a partial shared corridor on an otherwise independent way may need manual review.

The filter runs before graph construction and counterfactual priorities. Crossing nodes attached only to a removed service axis are not snapped to the neighbouring main road, and excluded parallel service axes cannot masquerade as a divided main road in the crossing-candidate screen. The top-level serviceExclusions array in crossings.geojson lists excluded, previously eligible source ways with reason, lengths, shared coverage, sidewalk way IDs and higher road way IDs; only lengths inside the existing extent are counted in its lengthInBox field. Ordinary unassessed service ways are not listed as newly excluded.

Regression against 2026-12-19T00:03:01Z: OSM way 396039910 (service=parking_aisle, oneway=yes) accounts for 85.46 m of the former 593.38 m witness on Galimjan Barudi Street. It is removed, and the actual tertiary axes 189631235 and 399676715 remain. The formerly affected Barudi parts now have associated maximum witnesses of 193.60 m or 368.15 m and no longer violate the 400 m threshold. There are 97 formerly eligible access-only ways (9,557.75 m) and 62 shared-sidewalk service ways (5,483.08 m) removed, 159 ways / 15.04 km in total. Physical network length becomes 2,347.08 km, 14,457 edges, 2,813 components, no incomplete searches; 8,724 witness routes. Candidate geometry yields 260 locations in 158 components. The 400 m red length is 1,972.30 km; changes to scope are not infrastructure improvements. Original Saban shared-node crossing logic is retained. Automated tests cover an independent service, a longer shared corridor, insufficient overlap, private/different-level road, perpendicular road, parking aisle, crossing-node snapping and candidate screening against false divided roads.

### Road graph v10 / crossing priorities v8: explicit shared-service regimes

The v9 trial revealed another concrete legacy one-way exception: way 413160720 has living_street=yes and maxspeed=RU:living_street, yet was ranked first for the joint objective; way 104975270 is a service road with maxspeed=5. A one-way sign does not by itself make an explicitly shared area a separate crossing-spacing street. Exclude an otherwise selected service way if living_street=yes, zone:traffic includes living_street, maxspeed=RU:living_street or its numeric maxspeed is 0–20 km/h. Explicit foot=no/private, motorroad, expressway or dual_carriageway overrides the shared-regime inference, but the earlier access-only and duplicate-sidewalk screens still apply. The audit uses reason explicit_shared_service and records the relevant speed/traffic/foot tags. The filter is general, not a name-based exception. All v9 access-only and shared-sidewalk corridor rules remain; the v9 counts above document the intermediate test, not the final v10 scope.

Final v10 geometry regression on the identical 2026-12-19 snapshot: 379 excluded formerly assessed service ways, 33.67 km (97 access-only, 237 explicit shared regime, 45 shared sidewalk with a higher road; reasons are mutually exclusive, with access-only checked first). The physical network has 13,958 edges, 2,725 components, 8,320 witness routes and 2,328.45 km; no limited searches. 541 previously eligible independent/unresolved service ways remain, not a blanket service ban. 228 geometrically screened candidate locations in 139 components, including the Saban shared crossing node. Barudi's remaining tertiary witness lengths are unchanged from the v9 correction.

## Apartment-weighted crossing priorities (optional, parallel to length-based analysis)

The road graph and all seven existing length-based priority sequences are preserved.
The additional sequences use building apartment counts extracted from
`Eljah/kazan-parking-etl-http@2597391c2a88296e1ee20adff4b70de931877722/osm-cache-big/codificator-geo.json`
(Git blob `55660c485c17e383ddec509666791e5b4be12b20`).
The upstream repository is private, so an unauthenticated raw GitHub download is
not possible. The workflow uses the pinned, minimal calculation input
`data/apartment-input.json` instead. It retains apartment counts, necessary
geocodes and exact geometry strings; anonymous ordinal building identifiers
replace source addresses. Unknown-count rows contain only a null count. No
cadastral identifiers or source address strings are copied. Both upstream and
derived input hashes, counts, and provenance are recorded in
`data/apartment-source.json`. The CI verifies the derived input before calculation.
The source hashes in the calculated GeoJSON identify the actual derived input,
while the provenance file records its original private source. To refresh the
input from a locally accessible newer source, run
`python3 tools/apartment_input.py prepare /path/to/codificator-geo.json --ref NEW_COMMIT_SHA`
and commit the two new data files. Publication also includes the provenance
manifest. OSM extraction must include highway ways, crossing nodes and entrance
nodes.

Run the usual Maven-built JAR with the extra options:

```sh
java -Xmx5g -jar target/crossing-gaps-1.0.0.jar fresh.osm crossings.geojson \
  --priorities=priorities.geojson --priority-scenarios --budget=200 \
  --apartments=data/apartment-input.json \
  --apartment-source-ref=2597391c2a88296e1ee20adff4b70de931877722
```

Use `--apartment-objective=400` to calculate only one apartment-weighted queue
for diagnosis (omit it for the full publication). The original graph model and
length-based schema remain unchanged. Seven separate weighted GeoJSON sequences
are named `priorities-apartments*.geojson`. `apartment-weights.geojson` contains
house-to-graph attribution, source hashes, coverage, exact anchoring positions,
all entrance weights and access geometry. A house with multiple mapped entrances
is split equally; unavailable fractions are not reassigned. A mapped pedestrian
network shortest path to an assessed frontage within 500 m is used rather than
an arbitrary radius or nearest road across traffic. Unknown, ambiguous or
unconnected source records are excluded and reported. A cut divides attached
weight according to actual along-road positions, not road-length proportion.

The binary metric for threshold T is the weight of linked apartments on red
fragments divided by all linked apartment weight. The objective maximizes marginal
red-weight reduction minus the existing two-sided interval penalty translated
to apartment units by local witness density. Every chosen step must preserve or
improve both red length and red apartment weight for all six thresholds. This is
an apartment-equivalent proxy for residential demand, not observed pedestrian
flows or actual occupancy. Only the nearest accessible assessed frontage for
each entrance is modelled. Both modes and candidate audit are available in the
three-language interface. The Pages publisher requires matching road snapshot
and all fourteen complete sequences before switching datasets.

## Existing crossing apartment-equivalent catchments

The existing yellow crossing cuts have an independent colored-ring layer.
No road-spacing colors, candidate geometry, or priority scoring is changed.
The layer contains mapped crossing nodes, snapped nodes and explicit crossing
ways on the assessed graph, deduplicated at the same displayed coordinate.
Unconfirmed grade-separated cuts and proposed crossings are not included.

The selected network distance R can be 200, 400, 500 (default), or 800 m.
The route starts at a mapped crossing, follows OSM pedestrian geometry
(footway/path/pedestrian/steps, walking-permitted cycleways, and public
non-assessed local/shared vehicle roads), and ends at an entrance or a
building-boundary/point-geocode connector. Same-level shared OSM nodes
join edges; mere geometric overlap does not. Segments at the same level
that touch an assessed road axis without a mapped crossing within 3 m are
removed. Crossing connectors are ≤20 m; beyond 3 m their angle to an
associated road axis must be ≥30°. House connectors are ≤25 m from an
entrance or ≤30 m from a footprint/point, with no jump across an assessed
road. The model conservatively excludes private/no-access ways, stations,
unreliable or ambiguous geocodes, and unmatched entrance fractions.

A house with q apartments and n mapped entrances supplies q/n at each
entrance. Without mapped entrances, one boundary/point connector supplies
q. The shortest path includes connector lengths and exact fractions of
the first/last pedestrian edge. The overlapping catchment of c is
Q_R(c) = sum_j w_j * 1[d(c,j) <= R]. The alternative nearest-crossing
allocation N_R(c) assigns each entrance exclusively to the nearest
reachable crossing within R (stable ID breaks exact-distance ties).
The citywide sum of N_R, not Q_R, measures unique covered apartment weight.
A grey ring denotes no approach, not proven absence of demand.

Output: crossing-apartments.geojson (all four radii, both metrics, support
counts and source hashes), crossing-apartment-access.csv.gz (every
crossing–building-entrance relationship within 800 m, shortest distance
and apartment contribution). test/validate-crossing-apartments.py
independently recomputes both sets of values and verifies mass conservation.

For a layer-only diagnostic, use --crossing-apartments-only along with
--apartments and --apartment-source-ref. The full calculation also writes
the new files. These estimates are residential accessibility proxies, not
measured pedestrian flows, and do not include actual destinations or
barriers not mapped in OSM.
