#!/usr/bin/env python3
"""Regenerate the normal shop's minimal numeric projection; intentionally no original art, prose, audio, or assets are downloaded."""
import argparse, json, pathlib, re, urllib.request, collections
ROOT=pathlib.Path(__file__).resolve().parents[1]
OUT=ROOT/'src/main/resources/assets/deadlockmc/items/catalog.tsv'
VERSION=6956
URL=f'https://api.deadlock-api.com/v1/assets/items/by-type/upgrade?language=english&client_version={VERSION}'
def number(v):
    if isinstance(v,(float,int)):return float(v)
    m=re.fullmatch(r'([-+]?\d+(?:\.\d+)?)(?:m|s|%)?',str(v).strip())
    return float(m[1]) if m else None
def gen(rows):
    # Festival records in this pinned English snapshot lack localized names;
    # all 156 named, purchasable, non-disabled T1..4 entries match the normal shop.
    items=[x for x in rows if x.get('shopable') and not x.get('disabled') and 1<=x['item_tier']<=4 and not x['name'].startswith('upgrade_')]
    assert len(items)==156, 'review normal/event/brawl classification before updating'
    ids={x['class_name'] for x in items}
    out=['# build=6956 normal-shop; id\tname\tcategory\ttier\tcost\tactive\tcooldown_seconds\tcomponents\tinnate numeric tooltip fields\tnumeric action/proc parameters']
    def packed(props):return ';'.join(k+'='+format(v,'.8g') for k,v in sorted(props.items()))
    for i in sorted(items,key=lambda q:(q['item_slot_type'],q['item_tier'],q['name'])):
        native={k:number(v.get('value')) for k,v in i.get('properties',{}).items()}
        native={k:v for k,v in native.items() if v is not None and v!=0 and not k.startswith('AbilityUnitTarget') and k!='AbilityCooldownBetweenCharge'}
        innate={}
        for sec in i['tooltip_sections']:
            if sec.get('section_type')!='innate': continue
            for attr in sec.get('section_attributes',[]):
                for group in ('properties','elevated_properties','important_properties'):
                    for k in attr.get(group,[]):
                        if k in native: innate[k]=native[k]
        comps=i.get('component_items',[]);assert set(comps)<=ids
        assert all('\t' not in str(f) and '\n' not in str(f) for f in [i['class_name'],i['name']])
        out.append('\t'.join(map(str,[i['class_name'],i['name'],i['item_slot_type'],i['item_tier'],i['cost'],int(i['is_active_item']),format(native.get('AbilityCooldown',0),'.8g'),','.join(comps),packed(innate),packed({k:v for k,v in native.items() if k not in innate and v!=-1})])))
    return '\n'.join(out)+'\n'
if __name__=='__main__':
    a=argparse.ArgumentParser();a.add_argument('--json',help='optional previously retrieved version-pinned response');args=a.parse_args()
    with (open(args.json,'rb') if args.json else urllib.request.urlopen(URL,timeout=60)) as f: rows=json.load(f)
    OUT.parent.mkdir(parents=True,exist_ok=True);OUT.write_text(gen(rows),encoding='utf-8')
