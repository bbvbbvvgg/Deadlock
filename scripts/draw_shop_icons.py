#!/usr/bin/env python3
"""Draw our own 16px die-struck emblems; no imported images or tracing."""
from pathlib import Path
import struct,zlib,hashlib
R=Path(__file__).resolve().parents[1]
# Monochrome die engraving; x is metal, + is highlight. 11px motifs.
DIES={
'rounds':["xx        ","x+x  xx   ","x+x  x+x  ","x+x  x+x  ","x+x  x+x  ","xxx  x+x  ","xxx  xxx  "," +   xxx  "],
'mag':[" XXXXX   "," X+++X   "," X+  X   "," XX++X   "," XX  X   "," XXX X   ","  XXXX   ","  XXXX   "],
'heart':[" XX   XX ","X++X X++X","X+++X+++X","X+++++++X"," X+++++X ","  X+++X  ","   X+X   ","    X    "],
'shield':["XXXXXXXXX","X++X++++X","X+ X+  XX","X+ X+ XXX"," XX+XXXX ","  XX+XX  ","   XXX   ","    X    "],
'plus':["   XXX   ","   X+X   ","XXXX+XXXX","X+++++++X","XXXX+XXXX","   X+X   ","   XXX   ","         "],
'boot':["  XXXXX  ","  X++XX  ","  X  XX  ","  X+XXX  "," XX+XXXX ","X++X  XXX","XXXXXXXXX"," XX   XX "],
'coil':["   X++XX ","  X+XXX X"," X+X   XX"," X+X XX X"," X+XX+X X","  X++X X ","   XXX X ","      XX "],
'hex':["  XXXXX  "," X++  XX ","X+ XXX  X","X X   X X","X X   X X","X  XXX  X"," XX  ++X ","  XXXXX  "],
'orb':["   XXX   "," XX++ XX "," X++   X ","X+    + X","X   +++ X"," X +++ X "," XX   XX ","   XXX   "],
'diamond':["    X    ","   X+X   ","  X+X X  "," X+XX  X ","X++XX   X"," X+XX  X ","  X+X X  ","   X+X   ","    X    "],
'bolt':["    XXXXX","   X++XX ","  X++XX  "," X++XXX  "," XX+++X  ","    X+X  ","   X+X   ","  X+X    "," XX      "],
'shot':["   XXX   "," XX + XX "," X  +  X ","X   +   X","X++XXX++X","X   +   X"," X  +  X "," XX + XX ","   XXX   "],
'flame':["     X   ","   X+X   ","   X++X X"," XX+++X+X","X+++++++X","X++X+X++X"," X+   +X ","  XXXXX  "],
'skull':["  XXXXX  "," XX+++XX ","X+++++++X","X  X X  X","X  X X  X","XX++X++XX","  X+++X  ","  X X X  "],
'wing':["      XXX","    XX++X","  XX+++X ","XX+++XXX ","X+++++X  "," XXX+X   ","   XX    ","  XX     "],
'fist':["  XX XX  ","XXXXXX+X ","X+X++X+XX","X+X++X+XX","X+++++++X","XX+++++X "," XX+++X  ","  XXXX   "],
'eye':["    X    ","  XXXXX  "," X++X++X ","X++X+X++X","X++X+X++X"," X++X++X ","  XXXXX  ","    X    "],
'watch':["   XXX   "," XXXXXXX "," X++X++X ","X+++X+++X","X+++XXX+X","X+++++++X"," X+++++X ","  XXXXX  ","   XXX   "],
'chain':["  XXX    "," X++XX   ","X+  ++X  ","XX  X+X  "," XX+XX+X ","  XXX + X","   X  + X","    XX+X ","     XX  "],
'ice':[" +  X  + ","  X X X  ","   XXX   ","    X    ","XXXXXXXXX","    X    ","   XXX   ","  X X X  "," +  X  + "],
'vial':["   XXX   ","   X+X   ","   X X   ","  X+  X  "," X++  +X ","X+++++++X","X+++++++X"," XXXXXXX "],
'horn':["      XX ","     X+X ","   XX+X  ","  X++X   "," X++X  X "," X+XXXX+X","  X++++X ","   XXXX  "],
'book':["XXXX XXXX","X+++X+++X","X+  X  +X","X++ X ++X","X+  X  +X","X+++X+++X","XXXX XXXX","    X    "],
'boots2':["XX    XX ","X+X   X+X","X+X   X+X","X+XX  XXX","X+++X X+X","XXXXX X+X","      XXX","         "]}
PAL={'weapon':[(39,31,35),(159,87,53),(240,164,92),(255,229,169)],'vitality':[(26,43,44),(58,112,91),(126,192,132),(222,244,184)],'spirit':[(36,32,49),(102,78,133),(180,142,204),(250,215,247)]}
RULES=[('ice','arctic frost cold freeze'),('mag','magazine reload ammo roundsplit'),('rounds','rounds bullets cartridge high_velocity'),('shield','shield armor barrier ward aegis metal resist'),('plus','heal restorative regen rite locket'),('heart','health lifesteal life bane heart vital'),('boot','boot sprint dash fleet speed stamina run leap'),('fist','melee fist punch strike charge rebuttal'),('shot','headshot hunter shot aim range sharp point'),('bolt','lightning tesla surge kinetic spark capacitor power'),('flame','burn fire infern radiant'),('eye','focus lens mystic vision stalker'),('watch','duration cooldown cooldowns tempo quicksilver time'),('hex','hex curse suppress slow debuff silence curse'),('chain','web tether leech siphon shred chain'),('vial','toxic sap alchemical tonic booster infus'),('wing','flight carpet warp rescue return'),('skull','death sacrifice decay ruin cultist'),('book','spirit arcane spell magic'),('orb','pulse echo burst nova vortex orb')]
def motif(n,h):
 n=n.lower().replace(' ','_')
 for k,words in RULES:
  if any(w in n for w in words.split()):return k
 return sorted(DIES)[h[0]%len(DIES)]
rows=[r.split('\t') for r in (R/'src/main/resources/assets/deadlockmc/items/catalog.tsv').read_text().splitlines() if not r.startswith('#')]
W,H=256,160;out=bytearray(W*H*4)
for idx,(id,name,cat,tier,*_) in enumerate(rows):
 seed=hashlib.sha256(id.encode()).digest();bg,rim,metal,light=PAL[cat];x0=idx%16*16;y0=idx//16*16
 def dot(x,y,c):i=((y0+y)*W+x+x0)*4;out[i:i+4]=bytes((*c,255))
 for y in range(1,15):
  for x in range(1,15):
   if x in (1,14) and y in (1,14):continue
   dot(x,y,rim if x in (1,14) or y in (1,14) else bg)
 for j,line in enumerate(DIES[motif(name,seed)]):
  for k,ch in enumerate(line.upper()):
   if ch in ('X','+'):dot(3+k,3+j,light if ch=='+' else metal)
 for k in range(int(tier)):dot(3+2*k,13,light)
 # Engraver's serial, eight bits; distinguish even pieces from same die and tier.
 for k in range(8):
  if seed[1] & (1<<k):dot(13,3+k,rim)
def chunk(t,data):return struct.pack('>I',len(data))+t+data+struct.pack('>I',zlib.crc32(t+data)&0xffffffff)
raw=b''.join(b'\0'+out[y*W*4:(y+1)*W*4] for y in range(H))
png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',W,H,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
p=R/'src/main/resources/assets/deadlockmc/textures/items/emblems.png';p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(png)
