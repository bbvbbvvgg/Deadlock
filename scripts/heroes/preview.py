#!/usr/bin/env python3
"""Offline orthographic review of the actual ship-ready cube JSON; not an in-game screenshot."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import json,math,numpy as np
root=Path(__file__).resolve().parents[2]; dest=root/'docs/heroes';dest.mkdir(parents=True,exist_ok=True)
def R(axis, deg):
 t=np.radians(deg);c,s=np.cos(t),np.sin(t);return {'x':np.array([[1,0,0],[0,c,-s],[0,s,c]]),'y':np.array([[c,0,s],[0,1,0],[-s,0,c]]),'z':np.array([[c,-s,0],[s,c,0],[0,0,1]])}[axis]
verts=np.array([[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]])
faces=[[0,3,2,1],[4,5,6,7],[0,4,7,3],[1,2,6,5],[3,7,6,2],[0,1,5,4]]
def figure(d,path,cx,bottom,scale,yaw=-16,tilt=6):
 mesh=json.loads(path.read_text());minx=int(cx-scale*15);maxx=int(cx+scale*15);miny=int(bottom-scale*42);maxy=int(bottom+scale); tw=maxx-minx;th=maxy-miny; depth=np.full((th,tw),1e9);pix=np.zeros((th,tw,4),dtype=np.uint8);cam=R('x',tilt)@R('y',yaw);fs=[];light=np.array([-.37,.68,-.63])
 for group,x,y,z,w,h,dep,rx,ry,rz,col in mesh['boxes']:
  cr=R('z',rz)@R('y',ry)@R('x',rx)
  ps=((verts*np.array([w,h,dep])/2)@cr.T+np.array([x,y,z]))*mesh['nominalHeight'];ps=ps@cam.T
  colors=np.array([int(col[i:i+2],16) for i in [0,2,4]])
  for face in faces:
   v=ps[face];n=np.cross(v[1]-v[0],v[2]-v[0]);n/=np.linalg.norm(n)
   if n[2]>-.001:continue
   shade=.73+.31*max(0,np.dot(n,light))
   xy=np.array([(cx+p[0]*scale-minx,bottom-p[1]*scale-miny,p[2]) for p in v]);col=np.clip(colors*shade,0,255).astype(np.uint8)
   for tri in ([0,1,2],[0,2,3]):
    q=xy[tri];x0=max(0,int(np.floor(q[:,0].min())));x1=min(tw,int(np.ceil(q[:,0].max()))+1);y0=max(0,int(np.floor(q[:,1].min())));y1=min(th,int(np.ceil(q[:,1].max()))+1)
    if x0>=x1 or y0>=y1:continue
    ys,xs=np.ogrid[y0:y1,x0:x1];xs=xs+.5;ys=ys+.5;a,b,c=q
    den=(b[1]-c[1])*(a[0]-c[0])+(c[0]-b[0])*(a[1]-c[1])
    if abs(den)<1e-8:continue
    w0=((b[1]-c[1])*(xs-c[0])+(c[0]-b[0])*(ys-c[1]))/den
    w1=((c[1]-a[1])*(xs-c[0])+(a[0]-c[0])*(ys-c[1]))/den
    w2=1-w0-w1;zz=w0*a[2]+w1*b[2]+w2*c[2];dd=depth[y0:y1,x0:x1]
    mask=(w0>=-1e-8)&(w1>=-1e-8)&(w2>=-1e-8)&(zz<dd);dd[mask]=zz[mask];pp=pix[y0:y1,x0:x1];pp[mask,:3]=col;pp[mask,3]=255
 stamp=Image.fromarray(pix);im.paste(stamp,(minx,miny),stamp)
W,H=1770,595;im=Image.new('RGB',(W*2,H*2));d=ImageDraw.Draw(im);sf=2
for y in range(H*2):
 t=y/(H*2);d.line((0,y,W*2,y),fill=tuple(int(a+(b-a)*t) for a,b in zip((22,27,34),(31,39,45))))
def font(sz):return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',sz*sf)
def txt(x,y,s,sz,c):d.text((x*sf,y*sf),s,font=font(sz),fill=c)
txt(44,23,'THE CURSED APPLE   /   FIELD ROSTER',26,(231,217,190));txt(45,65,'INDEPENDENT VOXEL STUDIES     •     SEVEN PLAYABLE KITS     •     ORTHOGRAPHIC MODEL PREVIEW',12,(153,170,166))
ids=['abrams','billy','kelvin','infernus','vindicta','shiv','drifter'];rs=json.loads((root/'src/main/resources/data/deadlockmc/heroes/roster.json').read_text());m={h['slug']:h for h in rs}
for i,slug in enumerate(ids):
 x=(i+.5)*(W-54)/7+27; y=493;c=m[slug]['color'];d.ellipse(((x-53)*sf,(y-6)*sf,(x+53)*sf,(y+8)*sf),fill=(21,27,30));figure(d,root/'src/main/resources/assets/deadlockmc/heroes'/(slug+'.json'),x*sf,y*sf,9.95*sf,-28 if i%2==0 else 30)
 d.line(((x-70)*sf,521*sf,(x+70)*sf,521*sf),fill=c,width=3*sf); lab=slug.upper();d.text((x*sf,534*sf),lab,font=font(19),anchor='mt',fill=(228,224,208))
im.resize((W,H),Image.Resampling.LANCZOS).save(dest/'lineup.png',optimize=True)
