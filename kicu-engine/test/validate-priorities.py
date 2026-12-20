"""Validate all seven priority sequences against a single road graph."""
import json
import math
import sys
from pathlib import Path

folder = Path(sys.argv[1] if len(sys.argv) > 1 else '.')
base = json.loads((folder / 'crossings.geojson').read_text())
edges = {f['properties']['id']: f['properties'] for f in base['features']}
limits = [150, 200, 250, 300, 400, 500]
first = None
for objective in [0, *limits]:
    p = json.loads((folder / ('priorities' + ('-' + str(objective) if objective else '') + '.geojson')).read_text())
    assert p['model'] == 'crossing-priorities-v2' and p['complete'] and p['objective'] == objective
    assert p['baseModel'] == base['model'] and p['osmTimestamp'] == base['osmTimestamp'] and p['bbox'] == base['bbox']
    assert p['limits'] == limits and abs(p['networkLength'] - base['networkLength']) < .02
    signatures = []
    ranked = []
    features = p['features']
    assert [f['properties']['id'] for f in features] == list(range(1, len(features) + 1))
    for f in features:
        x = f['properties']
        e = edges[x['edgeId']]
        assert x['component'] == e['component'] and x['way'] in e['ways']
        assert x['siteVerification'] == 'not_surveyed'
        assert len(x['approachNodes']) == len(x['approachKinds'])
        assert all(k in ('terminal','street_corner','street_branch') for k in x['approachKinds'])
        assert all(29.99 <= a <= 90.01 for a in x['approachAngles'])
        assert len(x['approachMetres']) == 2 and all(m >= .49 for m in x['approachMetres'])
        if x['evidence'] == 'unmarked_path':
            assert not x['approachNodes'] and 'junction' not in x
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
        signatures.append((f['geometry'], {k:v for k,v in x.items() if k not in ('rank','redReduction','deficitReduction','cityRedAfter')}))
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
