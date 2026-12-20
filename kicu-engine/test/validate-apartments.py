"""Independent validation of apartment attribution and all weighted queues."""
import collections
import hashlib
import json
import math
import re
import sys
from pathlib import Path

folder = Path(sys.argv[1] if len(sys.argv)>1 else '.')
objectives = [int(x) for x in sys.argv[2:]] or [0,150,200,250,300,400,500]
limits = [150,200,250,300,400,500]
read = lambda n: json.loads((folder/n).read_text())
base = read('crossings.geojson')
houses = read('apartment-weights.geojson')
edges = {f['properties']['id']:f['properties'] for f in base['features']}
weights = {int(k):v for k,v in houses['edgeWeights'].items()}
assert houses['model']=='apartment-access-v1' and houses['baseModel']==base['model']
assert houses['osmTimestamp']==base['osmTimestamp'] and abs(houses['networkLength']-base['networkLength'])<.02
manifest = json.loads((Path(__file__).resolve().parent.parent / 'data' / 'apartment-source.json').read_text())
assert houses['weightSourceRef']==manifest['upstream']['ref']
assert houses['weightSourceBlob']==manifest['input']['gitBlob']
assert houses['weightSourceSha256']==manifest['input']['sha256']
assert houses['knownFlats']==manifest['input']['knownFlats'] and houses['unknownFlatsRecords']==manifest['input']['unknownRecords'] and houses['sourceRecords']==manifest['input']['records']
assert set(weights)<=set(edges) and all(v>0 for v in weights.values())
acc = collections.defaultdict(float)
addresses = set()
known = 0
for f in houses['features']:
    p=f['properties']
    assert 'address' not in p and 'parcelCadastral' not in p
    assert re.fullmatch(r'KZN-\d{5}',p['buildingId']) and p['buildingId'] not in addresses
    addresses.add(p['buildingId'])
    assert 0<=p['assignedWeight']<=p['flats']+.00001
    known+=p['flats']
    assert abs(sum(a['weight'] for a in p['accesses'])-p['assignedWeight'])<.0001
    if p['knownEntrances']:
        assert len({a['entranceId'] for a in p['accesses']})==len(p['accesses'])<=p['knownEntrances']
        assert all(abs(a['weight']-p['flats']/p['knownEntrances'])<.00001 for a in p['accesses'])
    else:
        assert len(p['accesses'])<=1
    for a in p['accesses']:
        assert a['weight']>0 and a['edgeId'] in edges and a['way'] in edges[a['edgeId']]['ways']
        assert 0<=a['networkDistance']<=500.01 and a['sourceAt']>=0
        assert 0<=a['connectorMetres']<=(25 if a['entranceId'] else 30)+.01
        assert a['coordinates'] and all(len(c)==2 and all(math.isfinite(x) for x in c) for c in a['coordinates'])
        acc[a['edgeId']]+=a['weight']
assert abs(known+houses['unlocatedFlats']-houses['knownFlats'])<.001
assert set(acc)==set(weights) and all(abs(acc[k]-v)<.0001 for k,v in weights.items())
assert abs(sum(weights.values())-houses['weightTotal'])<.02
assert 0<houses['weightTotal']<=houses['knownFlats']
for objective in objectives:
    suffix=('-'+str(objective) if objective else '')+'.geojson'
    d=read('priorities-apartments'+suffix)
    assert d['model']=='crossing-priorities-apartments-v1' and d['complete'] and d['objective']==objective
    assert d['baseModel']==base['model'] and d['osmTimestamp']==base['osmTimestamp'] and d['bbox']==base['bbox']
    assert d['limits']==limits and abs(d['networkLength']-base['networkLength'])<.02
    for k in ('weightSourceRef','weightSourceBlob','weightSourceSha256','weightTotal','knownFlats','weightModel'):
        assert d[k]==houses[k]
    if (folder/('priorities'+suffix)).exists():
        plain=read('priorities'+suffix)
        sig=lambda x:[(f['properties']['id'],f['properties']['edgeId'],f['properties']['way'],f['geometry']) for f in x['features']]
        assert sig(d)==sig(plain), 'The two modes must use identical candidates'
    ranked=sorted((f['properties'] for f in d['features'] if f['properties']['rank']),key=lambda p:p['rank'])
    assert [r['rank'] for r in ranked]==list(range(1,d['ranked']+1))
    for i,T in enumerate(limits):
        expected=sum(weights.get(k,0) for k,e in edges.items() if e['routeLength']>T)
        # Published metre lengths are rounded. A label exactly on the threshold
        # may have been just above it in the unrounded model.
        boundary=sum(weights.get(k,0) for k,e in edges.items() if abs(e['routeLength']-T)<=.01)
        assert abs(expected-d['baselineRed'][i])<.02+boundary
        physical=sum(e['length'] for e in edges.values() if e['routeLength']>T)
        assert abs(physical-d['baselinePhysicalRed'][i])<10
        severity=sum(weights.get(k,0)*max(0,1-T/e['routeLength']) for k,e in edges.items())
        assert abs(severity-d['baselineDeficit'][i])<10
        a,b=d['baselineRed'][i],d['baselinePhysicalRed'][i]
        for r in ranked:
            assert r['edgeId'] in edges and r['penaltyDensity']>=0
            for field in ('redReduction','physicalRedReduction'):
                assert r[field][i]>=-.02
            assert abs(a-r['redReduction'][i]-r['cityRedAfter'][i])<.031
            assert abs(b-r['physicalRedReduction'][i]-r['cityPhysicalRedAfter'][i])<.031
            a,b=r['cityRedAfter'][i],r['cityPhysicalRedAfter'][i]
            assert abs(r['redReduction'][i]-r['splitPenalty'][i]-r['adjustedGain'][i])<.031
            penalty=(2*sum(max(0,T-v)**2 for v in r['pressureLengths'])/T*r['penaltyDensity'] if r['beforeRouteLength']>T else 0)
            if abs(r['beforeRouteLength']-T)>.01: assert abs(r['splitPenalty'][i]-penalty)<.08+.02*r['penaltyDensity']
        assert abs(a-d['finalRed'][i])<.031 and abs(b-d['finalPhysicalRed'][i])<.031
    print(f"Apartment objective {objective}: {d['ranked']} priorities, {d['weightTotal']:.2f} linked apartments")
print("Apartment weights and queues validated")
