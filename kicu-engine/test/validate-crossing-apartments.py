"""Recompute crossing catchment/nearest totals from the exported access audit."""
import collections
import csv
import gzip
import json
import math
import sys
from pathlib import Path

folder=Path(sys.argv[1] if len(sys.argv)>1 else '.')
load=lambda name:json.loads((folder/name).read_text(encoding='utf-8'))
base=load('crossings.geojson')
weights=load('apartment-weights.geojson')
d=load('crossing-apartments.geojson')
R=[200,400,500,800]
assert d['model']=='existing-crossing-apartments-v1'
assert d['baseModel']==base['model'] and d['osmTimestamp']==base['osmTimestamp']==weights['osmTimestamp']
for key in ('weightSourceRef','weightSourceBlob','weightSourceSha256','knownFlats'):
    assert d[key]==weights[key]
assert d['radii']==R and d['defaultRadius']==500
assert 0<d['pedestrianLinkedWeight']<=d['knownFlats']+.001
assert d['crossingSnapMetres']==20 and d['entranceSnapMetres']==25 and d['buildingSnapMetres']==30
kinds={'node','snap','marked_way'}
expected=set()
for f in base['features']:
    for k,c in zip(('fromKind','toKind'),(f['geometry']['coordinates'][0],f['geometry']['coordinates'][-1])):
        if f['properties'][k] in kinds:
            # Edge endpoint coordinates are rounded to 7 decimals.
            if base['bbox'][0]-1e-7<=c[0]<=base['bbox'][2]+1e-7 and base['bbox'][1]-1e-7<=c[1]<=base['bbox'][3]+1e-7:
                expected.add(tuple(c))
features=d['features']
points={f['properties']['id']: f['properties'] for f in features}
coords={tuple(f['geometry']['coordinates']) for f in features}
assert len(coords)==len(points)==len(features) and coords==expected, 'Crossing layer must match mapped yellow cuts'
assert list(points)==list(range(1,len(points)+1))
assert d['crossingsWithApproaches']==sum(p['approaches']>0 for p in points.values())
homes={f['properties']['buildingId']:f['properties'] for f in weights['features']}
reach={k:[0.]*4 for k in points}
reach_h={k:[set() for _ in R] for k in points}
reach_p={k:[0]*4 for k in points}
near={k:[0.]*4 for k in points}
near_h={k:[set() for _ in R] for k in points}
closest={}
linked={}
seen=set()
rows=0
with gzip.open(folder/'crossing-apartment-access.csv.gz','rt',encoding='utf-8',newline='') as f:
    for item in csv.DictReader(f):
        k=int(item['crossingId']);h=item['buildingId'];e=int(item['entranceId']);w=float(item['weight']);m=float(item['networkMetres'])
        assert k in points and points[k]['approaches']>0 and h in homes
        house=homes[h]
        assert house['status'] not in ('unreliable_geocode','ambiguous_geocode')
        assert 0<w<=house['flats']+.00001 and 0<=m<=800.000011 and math.isfinite(m)
        n=house['knownEntrances']
        assert (e>0 if n else e==0) and abs(w-house['flats']/max(1,n))<.000002
        port=(h,e)
        assert (k,port) not in seen
        seen.add((k,port));rows+=1
        if port in linked:assert linked[port]==w
        linked[port]=w
        for i,r in enumerate(R):
            if m<=r+.000011:reach[k][i]+=w;reach_h[k][i].add(h);reach_p[k][i]+=1
        prev=closest.get(port)
        if prev is None or m<prev[0]-.00001 or abs(m-prev[0])<=.00001 and k<prev[1]:
            closest[port]=(m,k,w)
assert rows==d['auditRows'] and sum(linked.values())<=d['pedestrianLinkedWeight']+.05
covered=[0.]*4
ch=[set() for _ in R]
for (h,e),(m,k,w) in closest.items():
    for i,r in enumerate(R):
        if m<=r+.000011:near[k][i]+=w;near_h[k][i].add(h);covered[i]+=w;ch[i].add(h)
for k,p in points.items():
    assert set(p['kinds'])<=kinds and p['kinds'] and p['approaches']>=0
    for i,r in enumerate(R):
        assert abs(reach[k][i]-p['reachableWeight'][i])<.005
        assert abs(near[k][i]-p['nearestWeight'][i])<.005
        assert len(reach_h[k][i])==p['reachableBuildings'][i] and reach_p[k][i]==p['reachableEntrances'][i]
        assert len(near_h[k][i])==p['nearestBuildings'][i]
        assert 0<=p['nearestWeight'][i]<=p['reachableWeight'][i]+.00001
        if i:assert p['reachableWeight'][i]>=p['reachableWeight'][i-1] and p['nearestWeight'][i]>=p['nearestWeight'][i-1]
for i,r in enumerate(R):
    assert abs(covered[i]-d['coveredWeight'][i])<.05 and len(ch[i])==d['coveredBuildings'][i]
    assert abs(sum(p['nearestWeight'][i] for p in points.values())-d['coveredWeight'][i])<.02
    assert 0<=d['coveredWeight'][i]<=d['pedestrianLinkedWeight']+.001
    print(f'{r} m: {d["coveredWeight"][i]:.2f} of {d["knownFlats"]:.0f} apartment equivalents, {len(ch[i])} buildings')
print(f'Validated {len(points)} existing points and {rows} crossing-to-entrance audit records')
