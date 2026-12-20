"""Validate all seven priority sequences against a single road graph."""
import json
import math
import re
import sys
from pathlib import Path

folder = Path(sys.argv[1] if len(sys.argv) > 1 else '.')
base = json.loads((folder / 'crossings.geojson').read_text())
edges = {f['properties']['id']: f['properties'] for f in base['features']}
assert base['model'] == 'crossing-route-graph-v10'
service_exclusions = base['serviceExclusions']
excluded_ids = {x['way'] for x in service_exclusions}
assessed_ids = {w for e in edges.values() for w in e['ways']}
assert len(excluded_ids)==len(service_exclusions) and not excluded_ids.intersection(assessed_ids)
for x in service_exclusions:
    assert 0 < x['lengthInBox'] <= x['sourceWayLength'] + .02
    if x['reason']=='access_only_service':
        assert x['service'] in ('parking_aisle','driveway','drive-through','emergency_access')
        assert x['sharedMetres']==0 and not x['sidewalkWays'] and not x['higherRoadWays']
    elif x['reason']=='explicit_shared_service':
        assert x['livingStreet']=='yes' or 'living_street' in x['trafficZone'] or re.fullmatch(r'RU:living_street|[0-9]|1[0-9]|20',x['maxspeed'])
        assert x['footAccess'] not in ('no','private') and x['sharedMetres']==0 and not x['sidewalkWays'] and not x['higherRoadWays']
    else:
        assert x['reason']=='shared_sidewalk_with_higher_road'
        assert x['sidewalkWays'] and x['higherRoadWays']
        assert x['sharedMetres'] >= .60*x['sourceWayLength']-.02
        assert min(20,.60*x['sourceWayLength'])-.02 <= x['longestSharedMetres'] <= x['sharedMetres']+.02
if base['osmTimestamp']=='2026-12-19T00:03:01Z':
    assert any(x['way']==396039910 and x['reason']=='access_only_service' for x in service_exclusions), 'Barudi parking aisle must be excluded'
    assert {189631235,399676715}.issubset(assessed_ids), 'Keep Barudi main street'
    assert {413160720,104975270}.issubset(excluded_ids), 'Low-speed service regressions'

for e in edges.values():
    if e['class'] != 'residential':
        continue
    evidence = e['residentialEvidence']
    assert isinstance(evidence, list)
    sw = e.get('longitudinalSidewalk')
    if sw is None:
        assert not {'sidewalk_geometry_tagged','sidewalk_geometry_inferred'}.intersection(evidence)
        continue
    length, tagged, tagged_run, supported, run = [sw[k] for k in ('sourceWayLength','taggedMetres','taggedLongest','supportedMetres','longest')]
    assert length > 0 and 0 <= tagged_run <= tagged + .02 <= supported + .04 <= length + .06
    assert 0 <= run <= supported + .02
    assert sw['ways'] and all(w > 0 for w in sw['ways'])
    if 'sidewalk_geometry_tagged' in evidence:
        threshold = max(5,min(20,.30*length))
        assert min(tagged,tagged_run) >= threshold-.03
    else:
        assert 'sidewalk_geometry_inferred' in evidence
        assert supported >= max(25,.30*length)-.03 and run>=25-.03
        assert sw['crossingCorroboration'] or (supported>=.60*length-.03 and run>=30-.03)
limits = [150, 200, 250, 300, 400, 500]
first = None
for objective in [0, *limits]:
    p = json.loads((folder / ('priorities' + ('-' + str(objective) if objective else '') + '.geojson')).read_text())
    assert p['model'] == 'crossing-priorities-v8' and p['complete'] and p['objective'] == objective
    assert p['baseModel'] == base['model'] and p['osmTimestamp'] == base['osmTimestamp'] and p['bbox'] == base['bbox']
    assert p['limits'] == limits and abs(p['networkLength'] - base['networkLength']) < .02
    assert p['stopReason'] in ('all_candidates_ranked','plan_budget_reached','no_positive_candidate')
    if p['stopReason']=='plan_budget_reached':
        assert p['ranked']==p['budget']
    if p['stopReason']=='no_positive_candidate':
        assert p['ranked']<p['budget']

    signatures = []
    ranked = []
    features = p['features']
    assert [f['properties']['id'] for f in features] == list(range(1, len(features) + 1))
    if p['osmTimestamp']=='2026-12-19T00:03:01Z':
        saban = [f['properties'] for f in features
                 if 1710045375 in f['properties']['approachNodes'] and f['properties']['way']==73583510]
        assert len(saban)==1 and saban[0]['approachKinds']==['shared_node'], 'Snapshot transverse footway regression at Saban'
        assert 73860193 in saban[0]['approachWays']
        assert all(10783836563 not in f['properties']['approachNodes'] or f['properties']['way']!=396039910 for f in features)
    for f in features:
        x = f['properties']
        e = edges[x['edgeId']]
        assert x['component'] == e['component'] and x['way'] in e['ways']
        assert x['siteVerification'] == 'not_surveyed'
        assert len(x['approachNodes']) == len(x['approachKinds'])
        assert all(k in ('terminal','street_corner','street_branch','shared_node') for k in x['approachKinds'])
        assert all(29.99 <= a <= 90.01 for a in x['approachAngles'])
        assert len(x['approachMetres']) == 2 and all(m >= .49 for m in x['approachMetres'])
        if x['evidence'] == 'unmarked_path':
            assert 'junction' not in x
            if x['approachNodes']:
                assert x['approachKinds']==['shared_node'] and len(x['approachNodes'])==1 and len(x['approachAngles'])==2
            else:
                assert len(x['approachAngles'])==1
        else:
            assert x['evidence'] in ('paired_approaches', 'approach_to_sidewalk')
            n = 2 if x['evidence'] == 'paired_approaches' else 1
            assert len(x['approachNodes']) == len(x['approachAngles']) == n
            assert all(1 <= m <= 25.01 for m in x['approachMetres'][:n])
            j = x['junction']
            assert j['node'] > 0 and j['way'] > 0 and j['highway'] != 'service' and not j['highway'].endswith('_link')
            assert 0 <= j['distance'] <= 40.01
        if x['rank']:
            ranked.append(x)
            assert x['status']=='ranked'
            assert len(x['splitRoutes'])==2
            for j,side in enumerate(x['splitRoutes']):
                assert abs(side['length']-x['splitLengths'][j])<.02
                segs=side['segments']
                assert segs and len({e['simulationEdgeId'] for e in segs})==len(segs)
                assert abs(sum(e['length'] for e in segs)-side['length'])<.02*(len(segs)+1)
                adjacent=[e for e in segs if e['adjacent']]
                assert len(adjacent)==1 and adjacent[0]['originalEdgeId']==x['edgeId']
                assert adjacent[0]['simulationEdgeId'] in (segs[0]['simulationEdgeId'],segs[-1]['simulationEdgeId'])
                assert f['geometry']['coordinates'] in (adjacent[0]['coordinates'][0],adjacent[0]['coordinates'][-1])
                assert adjacent[0]['redAt']==side['redAt']
                for i,t in enumerate(limits):
                    assert isinstance(side['redAt'][i],bool)
                    if abs(side['length']-t)>.011:
                        assert side['redAt'][i]==(side['length']>t)
                for piece in segs:
                    assert piece['originalEdgeId'] in edges and len(piece['coordinates'])>=2
                    assert piece['routeLength']+0.02>=piece['length']>0
                    # Recheck the supplied geometry length in the model projection.
                    minlon,minlat,maxlon,maxlat=base['bbox']
                    Y=111195.08; X=Y*math.cos(math.radians((minlat+maxlat)/2))
                    measured=sum(math.hypot((b[0]-a[0])*X,(b[1]-a[1])*Y) for a,b in zip(piece['coordinates'],piece['coordinates'][1:]))
                    assert abs(measured-piece['length'])<.02*(len(piece['coordinates'])+1)
                    for i,t in enumerate(limits):
                        assert isinstance(piece['redAt'][i],bool)
                        if abs(piece['routeLength']-t)>.011:
                            assert piece['redAt'][i]==(piece['routeLength']>t)

            assert len(x['pressureLengths']) == len(x['splitLengths']) == 2
            assert all(0 < a <= b+.02 for a,b in zip(x['pressureLengths'],x['splitLengths']))
            for i,t in enumerate(limits):
                if abs(x['beforeRouteLength']-t)>.011:
                    penalty=2*sum(max(0,t-a)**2 for a in x['pressureLengths'])/t if x['beforeRouteLength']>t else 0
                    adjusted=x['redReduction'][i]-penalty if x['beforeRouteLength']>t else 0
                    assert abs(x['splitPenalty'][i]-penalty)<.08
                    assert abs(x['adjustedGain'][i]-adjusted)<.09
            expected_score=x['adjustedGain'][limits.index(objective)] if objective else sum(x['adjustedGain'])
            assert abs(x['objectiveScore']-expected_score)<.05 and x['objectiveScore']>=-.01
            if objective:
                assert e['routeLength']>objective and x['beforeRouteLength']>objective

        else:
            assert x['status'] in ('already_within_threshold','negative_score','worsens_other_threshold','no_positive_effect','plan_budget_reached')
            final=x['finalAssessment']
            if x['status']=='already_within_threshold':
                assert final['beforeRouteLength']<=(objective or limits[0])+.01
            elif x['status']=='negative_score':
                assert final['score']<=.01
            elif x['status']=='plan_budget_reached':
                assert p['stopReason']=='plan_budget_reached'

        signatures.append((f['geometry'], {k:v for k,v in x.items() if k not in ('rank','redReduction','deficitReduction','cityRedAfter','beforeRouteLength','splitLengths','pressureLengths','splitPenalty','adjustedGain','objectiveScore','splitRoutes','status','finalAssessment')}))
    if first is None:
        first = signatures
    else:
        assert signatures == first, 'Candidate geometry/evidence differs across objectives'
    ranked.sort(key=lambda x:x['rank'])
    assert [x['rank'] for x in ranked] == list(range(1,p['ranked']+1))
    for i,t in enumerate(limits):
        measured = sum(e['length'] for e in edges.values() if e['routeLength'] > t)
        assert abs(measured - p['baselineRed'][i]) < 10
        old = p['baselineRed'][i]
        for x in ranked:
            assert x['redReduction'][i] >= -.02
            assert abs(old-x['redReduction'][i]-x['cityRedAfter'][i]) < .03
            old = x['cityRedAfter'][i]
        assert abs(old-p['finalRed'][i]) < .03
    print('Validated',objective,'candidates',len(features),'ranked',len(ranked))
