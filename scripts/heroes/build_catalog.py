#!/usr/bin/env python3
"""Regenerate the narrow factual hero snapshot. Does not download any graphics, sounds or game files.
Usage: build_catalog.py [local_json_directory] (default: public API)."""
from pathlib import Path
import urllib.request,json,re,sys,datetime
root=Path(__file__).resolve().parents[2]
base="https://api.deadlock-api.com/v1/assets/"
def load(file,url):
    if len(sys.argv)>1: return json.loads((Path(sys.argv[1])/file).read_text())
    with urllib.request.urlopen(base+url,timeout=60) as response:return json.load(response)
heroes=load("heroes.json","heroes?only_active=true");skills={a["class_name"]:a for a in load("abilities.json","items/by-type/ability")}
def num(a):
    if isinstance(a,(int,float)):return float(a)
    m=re.fullmatch(r'\s*(-?\d+(?:\.\d+)?)\s*(?:m|s|%)?\s*',str(a))
    return float(m.group(1)) if m else None
def slug(s):return re.sub(r'[^a-z0-9]+','_',s.lower()).strip('_')
out=[]
for h in sorted(heroes,key=lambda h:h["id"]):
    if h.get("disabled") or not h.get("player_selectable") or h.get("development_state")!="release": continue
    rec={"id":h["id"],"slug":slug(h["name"]),"class":h["class_name"],"name":h["name"],"health":h["starting_stats"]["max_health"]["value"],"stamina":h["starting_stats"]["stamina"]["value"],"color":h["colors"]["style_hex"],"weaponId":h["items"]["weapon_primary"],"abilities":[]}
    for ix in range(1,5):
        skill=skills[h["items"]["signature"+str(ix)]]
        raw=skill["properties"]; props={k:num(v.get("value")) for k,v in raw.items() if isinstance(v,dict)}
        # Keep only tuning metadata actually used or potentially needed by a downstream kit; no prose, media, or Valve code.
        keys=('AbilityCooldown','AbilityCharges','AbilityChargeCooldown','AbilityCooldownBetweenCharge','AbilityDuration','AbilityCastRange','AbilityCastDelay','Damage','DPS','Radius','ImpactDamage','StunDuration','TickRate','DebuffDuration','ChannelTime','HealAmount')
        focus=rec["slug"] in {"abrams","infernus","billy","kelvin","vindicta","shiv","drifter"}
        p={k:v for k,v in props.items() if v is not None and (focus or k in keys)}
        scaling={k:v["scale_function"]["stat_scale"] for k,v in raw.items() if k in p and isinstance(v.get("scale_function"),dict) and v["scale_function"].get("specific_stat_scale_type")=="ETechPower" and isinstance(v["scale_function"].get("stat_scale"),(int,float))}
        tiers=[]
        for u in (skill.get("upgrades") or [])[:3]:
            t={}
            for v in u.get("property_upgrades",[]):
                k=v["name"]; b=num(v.get("bonus"))
                if k not in p or b is None:continue
                if v.get("upgrade_type","")=="EAddToScale":
                    if v.get("scale_stat_filter")=="ETechPower": t["scale:"+k]=b
                elif v.get("upgrade_type","") in ("","EAdd"):t[k]=b
            tiers.append(t)
        rec["abilities"].append({"slot":ix-1,"id":skill["id"],"name":skill["name"],"params":p,"tiers":tiers,"scaling":scaling})
    out.append(rec)
dest=root/"src/main/resources/data/deadlockmc/heroes/roster.json"
dest.parent.mkdir(parents=True,exist_ok=True)
dest.write_text(json.dumps(out,ensure_ascii=False,indent=2)+"\n")
print(f"{len(out)} heroes; {sum(len(x['abilities']) for x in out)} signature slots")
