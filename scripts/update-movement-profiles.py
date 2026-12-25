#!/usr/bin/env python3
"""Regenerate the numeric traversal table from hero metadata only; never fetch model/texture/audio URLs."""
import argparse, csv, io, json, pathlib, sys
from urllib.request import urlopen, Request

root = pathlib.Path(__file__).resolve().parents[1]
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--json", type=pathlib.Path, help="already obtained metadata JSON")
    source.add_argument("--fetch", action="store_true", help="request the public hero metadata endpoint once")
    parser.add_argument("--roster", type=pathlib.Path, default=root / "src/main/resources/data/deadlockmc/heroes/roster.json")
    parser.add_argument("--output", type=pathlib.Path, default=root / "src/main/resources/data/deadlockmc/movement/hero-motion.csv")
    parser.add_argument("--check", action="store_true", help="compare without writing")
    a = parser.parse_args()
    if a.fetch:
        req = Request("https://api.deadlock-api.com/v1/assets/heroes?only_active=true", headers={"User-Agent":"deadlockmc-metadata-tool/1"})
        with urlopen(req, timeout=30) as resp:
            raw = resp.read(16 * 1024 * 1024 + 1)
        if len(raw) > 16 * 1024 * 1024: raise SystemExit("response too large")
        data = json.loads(raw)
    else:
        data = json.loads(a.json.read_text())
    ids = {int(r["id"]): r["slug"] for r in json.loads(a.roster.read_text())}
    actual = {int(x["id"]) for x in data}
    if set(ids) != actual or len(actual) != len(data): raise SystemExit("roster mismatch or duplicate numerical ids")
    keys = ("max_move_speed","sprint_speed","stamina","stamina_regen_per_second",
            "ground_dash_distance_in_meters","ground_dash_duration","air_dash_distance_in_meters","air_dash_duration")
    body = io.StringIO(); w = csv.writer(body, lineterminator="\n"); w.writerow(("slug",*keys))
    for hero in sorted(data,key=lambda x:ids[int(x["id"])]):
        values = [hero["starting_stats"][key]["value"] for key in keys]
        if not all(type(v) in (float,int) for v in values): raise SystemExit("non-numeric stat")
        w.writerow((ids[int(hero["id"])],*values))
    text = body.getvalue()
    if a.check:
        if a.output.read_text() != text: raise SystemExit("motion table differs")
    else:
        a.output.parent.mkdir(parents=True,exist_ok=True)
        a.output.write_text(text,encoding="utf-8")
    print(f"{len(data)} hero profiles {'match' if a.check else 'written'}")
if __name__ == "__main__": main()
