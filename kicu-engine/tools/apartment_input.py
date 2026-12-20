#!/usr/bin/env python3
"""Build/verify a minimal, reproducible apartment input for public КИЧҮ CI.

Run prepare locally against the private source. Never copy the original file
or its addresses/cadastral identifiers to the public repository.
"""
import argparse
import hashlib
import json
import math
import re
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
REPOSITORY = "Eljah/kazan-parking-etl-http"
SOURCE_PATH = "osm-cache-big/codificator-geo.json"
PROJECTION = (
    "Only positive apartment counts, geocodes and building geometry used by the calculation. "
    "Stable row ordinal identifiers replace actual address strings; rows with unknown/zero "
    "counts are represented by a null count. No parcel cadastral identifiers or source addresses are retained."
)
FIELDS = {"buildingId", "flats", "lat", "lon", "houseGeomGeoJson"}


def hashes(raw):
    return {"gitBlob": hashlib.sha1(("blob %d\0" % len(raw)).encode("ascii") + raw).hexdigest(),
            "sha256": hashlib.sha256(raw).hexdigest()}


def positive(value):
    return type(value) in (int, float) and math.isfinite(value) and value > 0


def stats(rows):
    assert isinstance(rows, list) and rows, "Empty apartment input"
    known = 0
    total = 0
    for i, row in enumerate(rows, 1):
        if row.get("flats") is None:
            assert row == {"flats": None}, f"Unexpected data in unknown row {i}"
        else:
            assert set(row) == FIELDS and positive(row["flats"]), f"Unexpected data in building row {i}"
            assert row["buildingId"] == f"KZN-{i:05d}", f"Invalid anonymous building identifier at row {i}"
            assert all(row[k] is None or type(row[k]) in (int, float) for k in ("lat", "lon"))
            assert row["houseGeomGeoJson"] is None or isinstance(row["houseGeomGeoJson"], str)
            known += 1
            total += row["flats"]
    return {"records": len(rows), "knownRecords": known,
            "unknownRecords": len(rows) - known, "knownFlats": total}


def verify():
    m = json.loads((DATA / "apartment-source.json").read_text(encoding="utf-8"))
    assert m["schema"] == "kicu-apartment-input-v1"
    assert m["upstream"]["repository"] == REPOSITORY and m["upstream"]["path"] == SOURCE_PATH
    assert re.fullmatch(r"[0-9a-f]{40}", m["upstream"]["ref"]), "Expected a pinned upstream commit"
    assert m["input"]["file"] == "apartment-input.json"
    raw = (DATA / "apartment-input.json").read_bytes()
    rows = json.loads(raw)
    actual = {"file": "apartment-input.json", **hashes(raw), **stats(rows)}
    assert actual == m["input"], "Input hash or record/apartment counts differ from manifest"
    print(f"Verified {actual['records']} apartment records, {actual['knownFlats']} known apartments, "
          f"input blob {actual['gitBlob']}; private upstream {m['upstream']['ref']}")


def prepare(source, ref):
    assert re.fullmatch(r"[0-9a-f]{40}", ref), "Use the upstream 40-character Git commit SHA"
    raw = source.read_bytes()
    rows = json.loads(raw)
    out = []
    seen = set()
    for i, row in enumerate(rows, 1):
        value = row.get("flats")
        if not positive(value):
            out.append({"flats": None})
            continue
        address = row.get("address")
        assert isinstance(address, str) and address.strip() and address not in seen, f"Missing/duplicate address at source row {i}"
        seen.add(address)
        out.append({"buildingId": f"KZN-{i:05d}", "flats": value, "lat": row.get("lat"),
                    "lon": row.get("lon"), "houseGeomGeoJson": row.get("houseGeomGeoJson")})
    encoded = ("[\n" + ",\n".join(json.dumps(r, ensure_ascii=False, separators=(",", ":")) for r in out) + "\n]\n").encode("utf-8")
    manifest = {"schema": "kicu-apartment-input-v1",
                "upstream": {"repository": REPOSITORY, "ref": ref, "path": SOURCE_PATH, **hashes(raw)},
                "input": {"file": "apartment-input.json", **hashes(encoded), **stats(out)},
                "projection": PROJECTION}
    DATA.mkdir(parents=True, exist_ok=True)
    (DATA / "apartment-input.json").write_bytes(encoded)
    (DATA / "apartment-source.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    verify()


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cmds = cli.add_subparsers(dest="command", required=True)
    cmds.add_parser("verify")
    create = cmds.add_parser("prepare")
    create.add_argument("source", type=Path)
    create.add_argument("--ref", required=True)
    args = cli.parse_args()
    if args.command == "prepare":
        prepare(args.source, args.ref)
    else:
        verify()
