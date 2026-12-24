#!/usr/bin/env python3
"""Seven original articulated voxel studies, units 1/16 m. No reference pixels are inputs."""
from pathlib import Path
import math,json
root=Path(__file__).resolve().parents[2];out=root/'src/main/resources/assets/deadlockmc/heroes'
models={}
def create(id,skin,hair,shirt,legs,shoes,*,wide=1,face=1,tall=1):
 global B,P,skinC,hairC,shirtC,legC,shoeC,W,F,model
 skinC,hairC,shirtC,legC,shoeC=skin,hair,shirt,legs,shoes;W,F=wide,face; B=[];P={'root':[0,0,0],'head':[0,25,0],'arm_l':[5.3*wide,22.5,0],'arm_r':[-5.3*wide,22.5,0],'leg_l':[2.05*wide,12,0],'leg_r':[-2.05*wide,12,0]};model={'nominalHeight':tall,'pivots':P,'boxes':B};models[id]=model
 box('root',0,17.4,0,8.0*W,10.6,4.4,shirt);box('root',0,22.1,.12,9.3*W,3.8,4.75,shirt);box('root',0,12.7,-.02,7.6*W,2.1,4.6,legs);box('root',0,12.9,-2.36,1.8,.85,.3,'b59868')
 for k,n in [(-1,'r'),(1,'l')]:
  a='arm_'+n; l='leg_'+n;x=k*5.6*W
  box(a,x,20,.05,3.7*W,5,4.0,shirt,rz=-k*4)
  box(a,x+k*.2,15.9,-.22,3.15*W,4.6,3.35,skin)
  box(a,x+k*.2,13.4,-.5,3.3*W,2.3,3.55,skin)
  box(l,k*2.08*W,8.2,.06,3.7*W,7.8,4.0,legs,rz=-k*2);box(l,k*2.18*W,3.4,-.06,3.4*W,4.3,3.5,legs);box(l,k*2.20*W,1.15,-.6,3.75*W,2.3,5,shoes)
 box('head',0,25.25,.04,3.7*F,2.0,3.55,skin)
 box('head',0,28.5,.1,5.75*F,5.25,4.85,skin);box('head',0,26.8,-.25,4.9*F,1.95,4.35,skin)
 box('head',0,30.85,.30,5.9*F,1.55,4.75,hair);box('head',0,29.3,2.0,5.45*F,3.25,1.5,hair)
 for k in (-1,1):
  box('head',k*3*F,28.4,.15,1.0,1.7,1.2,skin)
def box(b,x,y,z,w,h,d,c,rx=0,ry=0,rz=0):
 B.append([b,*[round(v,3) for v in (x,y,z,w,h,d,rx,ry,rz)],c.lstrip('#')])
def face(eye,*,brow=None,beard=None):
 for s in (-1,1):
  box('head',s*1.35*F,29,-2.36,1.24,.54,.32,eye)
  box('head',s*1.38*F,29.5,-2.37,1.62,.38,.38,brow or hairC,rz=s*8)
 box('head',0,28.37,-2.65,.88,1.0,.65,skinC);box('head',0,27.34,-2.50,1.65,.26,.18,'57404a')
 if beard:
  box('head',0,26.92,-2.08,4.75*F,1.65,1.46,beard)
  for s in (-1,1): box('head',s*2.36*F,27.6,-1.16,.83,2.3,2.62,beard)
def lapels(a,b,length=6):
 for s in (-1,1):box('root',s*2.05*W,21.5,-2.37,1.65,length,.73,a,rz=-s*17)
 box('root',0,20.3,-2.37,1.22,3.9,.45,b)
def belt(c='463934'):
 box('root',0,13.35,-.06,7.82*W,1.15,4.72,c);box('root',0,13.4,-2.51,1.48,.93,.35,'c7a674')
def cap(c,brim):
 box('head',0,31.25,.20,6.53*F,1.47,5.7,c);box('head',0,32.13,.37,5.05*F,.72,4.72,c);box('head',0,30.5,-2.24,6.12*F,.55,2.38,brim)
def fingers(s,a,c):
 for j in range(3):box(a,s*5.65*W+(j-1)*.92,12.15,-1.31,.64,2.6,.67,c,rx=-11+(j-1)*3)
def gun(a,x,y,z,c='434e55',length=5):
 box(a,x,y,z,1.36,1.49,length,c);box(a,x,y-.90,z+.37,1.04,1.63,1.42,'704d38',rx=11);box(a,x,y,z-length/2-.65,1.11,1.16,1.8,'545b63')
# Blue investigator: primary mass is coat, divided hem and elevated shoulders; book/tail read at a distance.
create('abrams','73b2c9','213751','254765','353943','4f4239',wide=1.27,face=1.07,tall=1.06);face('d4d7b8',brow='253850');lapels('356184','9c6a8c',5.8)
box('root',0,19.5,-2.3,4.4,7.15,.42,'d9d4c8');box('root',0,19.65,-2.68,.92,6.7,.35,'826080')
for s in (-1,1):
 box('root',s*3.12,12.5,.82,4.55,10.4,4.9,'294e70',rz=-s*5);box('head',s*2.09,31.5,-.74,1.12,2.0,1.28,'a8c1ad',rz=-s*25);box('head',s*2.69,32.43,-.91,.73,1.49,.86,'bfc6ab',rz=-s*30)
 box('root',s*4.85,22.85,-.03,2.6,1.45,4.9,'365c79');box('root',s*2.75,21.18,-2.69,.55,.55,.26,'b89b63')
box('root',3.65,18.55,-2.56,2.2,2.42,.84,'70513c');box('root',0,14.4,2.4,2,2,2.1,'48556e')
for i in range(4):box('root',.65+i*.65,12.85-i*1.3,3.25+i*.28,1.45-i*.12,2.1,1.33-i*.1,'757397',rz=23)
a='arm_l';box(a,7.08,14,-2.2,3.1,4.9,1.15,'6c4a34');box(a,7.08,14,-2.81,2.5,4.15,.17,'ad8856');box(a,7.08,14,-2.93,1.68,3.45,.15,'76573e');gun('arm_r',-7.35,13.48,-3.15,length=4)
# Fire bartender: red brim, dark vest over red shirt, long pale towel and flaming trigger fingers.
create('infernus','38415a','252431','a83833','34313c','2f252c',wide=.90,face=.96);face('eda052');box('root',0,18.1,-.28,7.03,8.9,4.52,'3d3540')
for s in (-1,1):box('root',s*2.65,20.1,-2.42,.62,6.35,.35,'ba9765');box('arm_'+('r' if s<0 else 'l'),s*5.28,14.92,-1.92,.52,3.65,.26,'ec8344',rz=s*12)
box('head',0,31.1,.16,8.4,.58,7.04,'9b332f',rz=6);box('head',0,32.28,.25,5.71,2.22,4.53,'b63b31',rz=6);box('head',0,31.62,.23,5.84,.62,4.7,'382a30',rz=6);belt()
box('root',-3.54,19.9,.23,1.15,7.3,4.97,'d7c7ad');box('root',-3.47,16.3,2.43,1.17,4.35,.59,'baac99');box('arm_r',-5.22,12.9,-2.83,.87,.91,2.35,'f59c4e');box('arm_r',-5.22,13.1,-4.07,.6,1.1,.78,'e75a2d')
# Punk goat: swept segmented horns, long muzzle, split hooves, black leather over mustard, club.
create('billy','d7c9a8','332d2d','312e33','353039','49382d',wide=.92,face=.94,tall=1.04);face('ffeaa1');box('head',0,27.65,-3.07,3.2,2.15,2.65,'d4c9ad');box('head',0,27.72,-4.38,2.3,.77,.42,'54463c');box('head',0,25.95,-3.37,1.29,1.63,.93,'b7aa8b')
for s in (-1,1):
 for i,(y,z,ang) in enumerate([(31.9,0,9),(33.15,.66,26),(34.23,1.74,46),(34.90,2.83,65)]):box('head',s*(1.72+i*.26),y,z,1.32-i*.19,1.78,1.35-i*.17,'80694f' if i<2 else 'b6976e',rx=ang,rz=-s*11)
 box('head',s*3.18,29.98,.31,2.3,.9,1.38,'b8aa91',rz=s*21);box('root',s*2.49,18.9,-2.56,2.26,7.25,.70,'28282c',rz=-s*4)
 for j in range(3):box('arm_'+('l' if s>0 else 'r'),s*(4.68+j*.52),23.07,0,.38,.93,.55,'a7a39c',rz=-s*18)
 box('leg_'+('l' if s>0 else 'r'),s*2.18,7.35,-1.98,.47,7.9,.25,'946847');box('leg_'+('l' if s>0 else 'r'),s*2.25,1.22,-3.01,.36,1.7,.26,'262328')
box('root',0,17.68,-2.31,4.22,8.52,.38,'cb9b48');box('root',0,21.46,-2.66,1.12,1.02,.37,'bdb9ac')
box('arm_r',-5.53,14.65,-3.83,1.1,1.2,4.9,'695039',rx=-11);box('arm_r',-5.53,15.68,-7.68,1.68,1.85,5.1,'884f3e',rx=-11)
for k in range(4):box('arm_r',-5.53+(-1 if k%2 else 1)*.84,16+k*.18,-6.0-k*.9,.62,.86,.46,'bdb7ad',rz=(-1 if k%2 else 1)*26)
# Arctic surveyor: ruff, copper beard, rucksack and snow cannon.
create('kelvin','88aaa9','824c39','4c6471','414953','5b4b42',wide=1.13,face=1.05);face('c4d6c6',beard='945a3e');box('head',0,26.11,-2.34,3.77,1.74,1.75,'985d42');box('head',0,31.5,.03,4.65,1.13,4.52,'9b5b3e',rx=-8)
for s in (-1,1):
 box('root',s*3.5,23.48,.3,3.96,2.14,5.18,'c9c6af',rz=-s*11);box('root',s*3.08,18.95,-2.42,.92,7.7,.50,'826b54')
 box('arm_'+('l' if s>0 else 'r'),s*6.28,15.31,-.27,3.85,2.75,3.98,'879b9d');box('leg_'+('l' if s>0 else 'r'),s*2.43,3.32,0,4,.9,4.2,'cbc7b0')
box('root',0,19.45,3.56,6.78,7.69,3.31,'6c776e');box('root',0,23.8,4.1,7.55,2.29,2.76,'a7b5ab');belt();gun('arm_r',-6.57,14.6,-4.71,'718b9b',7);box('arm_r',-6.57,14.67,-7.6,2.99,2.76,3.22,'506279');box('arm_r',-6.57,14.67,-9.17,2.11,1.92,.49,'89d5df')
# Spectral marksman: braid with ties, double breasted coat, long dark skirt, bare feet, slender scope.
create('vindicta','8faec4','d0dbe0','893f4f','444052','94a7b8',wide=.85,face=.91,tall=.94);face('dbe5e1',brow='899baa');box('head',0,29.25,2.18,5.3,4.8,1.74,'cad5dc')
for s in (-1,1):
 box('head',s*2.51,28.62,.1,.86,4.65,3.68,'c0cfd7');box('root',s*2.0,14.68,-.08,3.84,5.49,4.54,'80404e',rz=-s*5);box('root',s*1.85,10.05,.05,4.12,6.5,4.60,'403644',rz=-s*6)
for i in range(5):box('root',.56*math.sin(i*1.15),23.2-i*2.05,3.02,2.7-i*.24,2.77,2.38-i*.22,'c9d5de' if i%2==0 else 'aabdc8',rz=(i%2*2-1)*8)
belt();lapels('532c3c','342a37');box('arm_r',-4.9,14,-4.77,1.09,1.26,8.6,'a78554');box('arm_r',-4.9,14,-10.77,.67,.67,5.37,'746653');box('arm_r',-4.9,14.9,-4.27,.83,.83,3.21,'504d49');box('arm_r',-4.9,13.24,-1.89,1.2,1.9,3.3,'4c3a32',rx=-10)
# Knife fighter: asymmetrical poncho, artificial right arm, cream shirt and an unmistakable slick pompadour.
create('shiv','bb876c','29282c','d8cbb1','913d48','d0bf9f',wide=1.0);face('c0a885');box('head',0,31.82,-.26,5.05,2.12,5.55,'2c292b',rx=-8);box('head',.28,31.63,-3.13,3.77,1.46,2.3,'262529',rx=15)
box('root',-2.27,20.24,.47,5.41,7.75,5.07,'78634e',rz=-10);box('root',-1.42,16.82,2.77,6.34,6.87,1.21,'77604d',rz=-10);box('root',.72,19.95,-2.49,1.09,9.3,.52,'826b53',rz=-39)
box('arm_r',-5.75,17.30,-.22,3.48,4.8,3.62,'a28b64');box('arm_r',-5.98,13.32,-.48,3.1,3.0,3.63,'756b5a');box('arm_r',-6.05,15.62,-2.11,1.53,4.17,.54,'b9ae88');belt();gun('arm_l',5.75,13.5,-3.47,length=6.9)
# Grinning hunter: worn cap, high crimson collar, ragged coat, elongated fingers.
create('drifter','c7aaa9','2e292b','60544b','666255','493c35',wide=1.06,face=1.01,tall=1.04);face('f1b1a3');cap('524d40','393b36');lapels('9b3c3a','b7a39c',6.9)
box('head',0,27.38,-2.66,3.27,.8,.25,'583e43');box('head',0,27.51,-2.83,2.69,.35,.17,'d9c8b6')
for s in (-1,1):
 box('root',s*3.45,24.25,.2,2.2,3.13,4.8,'9e3f40',rz=-s*26)
 box('root',s*3.17,13.14,1.3,3.25,7.6,3.32,'534a43',rz=-s*10)
 name='arm_'+('l' if s>0 else 'r');box(name,s*6.02,15.44,-.48,3.63,4.71,3.54,'9a4649');box(name,s*6.03,13.08,-.77,3.65,2.57,3.71,'aa494b');fingers(s,name,'a74449')
# Silhouette pass after the first real depth-buffered lineup review.
for id,m in models.items():
 B=m["boxes"]
 def add(*a,**kw):box(*a,**kw)
 if id=='abrams':
  for k in (-1,1):
   add('root',k*4.50,13.4,-1.30,1.9,10.15,3.10,'294b67',rz=-k*7)
   add('root',k*3.94,15.19,-2.62,1.96,.68,.48,'315674',rz=k*7)
   add('head',k*1.35,29.03,-2.55,.46,.49,.21,'25343a');add('head',k*1.52,28.98,-2.60,2.1,.22,.21,'3d4250')
   add('head',k*2.08,30.23,.09,1.25,1.2,2.95,'263b4c',rz=k*10)
  add('head',0,29.12,-2.53,.84,.19,.3,'384450');add('head',-.45,31.72,-.74,2.75,.9,2.44,'223c4e',rz=-8)
  for y in (16.1,18.3):add('root',2.93,y,-2.60,.55,.49,.29,'9d865a')
 if id=='billy':
  for k in (-1,1):
   add('head',k*1.86,29.3,-2.10,1.18,1.38,1.02,'5a4d44',rz=-k*17);add('head',k*1.69,29.18,-2.61,.91,.48,.30,'f3d982')
   add('head',k*1.98,30.41,-.04,1.94,.76,2.84,'473d34',rz=k*13)
   add('head',k*2.77,31.5,-.24,.39,1.86,.52,'bdae8f',rz=-k*16)
   add('root',k*3.1,18.6,-2.97,1.45,.42,.29,'918878',rz=k*12)
   for j in range(3):add('root',k*(1.6+.2*j),21.25-j*.46,-2.97,.55,.42,.22,'b4a893')
  add('root',0,19.5,-2.88,1.05,1.27,.45,'bbb8a9')
  # angle the club outward from the grip like a raised bat, not a second gun.
  for b in B:
   if b[0]=='arm_r' and b[3]<-3.1:
    px,py,pz=-5.53,13.85,-1.3;x,y,z=b[1]-px,b[2]-py,b[3]-pz
    t=math.radians(42);u=math.radians(22);yy=y*math.cos(t)-z*math.sin(t);zz=y*math.sin(t)+z*math.cos(t)
    b[1]=round(px+x*math.cos(u)+zz*math.sin(u),3);b[2]=round(py+yy,3);b[3]=round(pz-x*math.sin(u)+zz*math.cos(u),3);b[7]+=42;b[8]+=22
 if id=='infernus':
  for k in (-1,1):
   add('root',k*2.02,16.3,-2.67,1.18,.24,.31,'bf9a69',rz=-k*12)
   add('arm_'+('l' if k>0 else 'r'),k*5.25,17.78,-.20,3.40,.53,3.62,'bb594a')
   add('arm_'+('l' if k>0 else 'r'),k*5.25,14.18,-1.82,.38,1.26,.3,'ec925b',rz=-k*22)
  add('head',2.15,32.10,-1.15,.42,2.1,.68,'d79d61',rz=-23);add('head',2.5,32.92,-.97,.37,1.1,.48,'eaaa63',rz=-35)
  for k in range(3):add('root',0,19.1-k*1.55,-2.76,.39,.39,.28,'c3a178')
 if id=='kelvin':
  for k in (-1,1):
   for j in range(3):add('root',k*(1.2+j*1.12),22.73+j*.18,-2.72,.92,1.65-j*.14,.96,'d8d0b8',rz=-k*(14+j*3))
   add('root',k*2.30,17.32,-2.47,2.1,2.01,.60,'596871');add('root',k*2.30,18.11,-2.86,2.15,.62,.34,'8a8b7b')
   add('head',k*1.20,27.56,-2.78,1.93,.84,.70,'a66c46',rz=-k*11)
  add('head',-.41,25.30,-2.5,1.68,1.42,.97,'844f39',rz=14);add('arm_r',-6.57,14.7,-9.54,.9,.76,.14,'cae7dd')
 if id=='vindicta':
  for k in (-1,1):
   add('head',k*2.08,29.0,-2.13,1.12,3.6,.96,'c3d1db',rz=k*14)
   for j in range(3):add('root',k*1.05,20.8-j*1.4,-2.52,.40,.39,.27,'be976a')
   add('root',k*2.08,8.52,-.30,3.92,4.32,4.95,'3b3345',rz=-k*8)
   add('root',k*3.21,6.45,.56,1.40,2.21,3.0,'433849',rz=-k*12)
  add('head',-.26,30.51,-2.22,2.58,1.14,1.50,'c8d5dc',rz=-15);add('head',.43,29.67,-2.59,.48,.65,.14,'708699')
 if id=='shiv':
  for k in (-1,1):
   add('head',k*2.30,28.78,-.90,.84,2.82,1.75,'332c2c',rz=k*9)
   add('root',k*1.38,22.64,-2.50,2.05,2.55,.51,'e6d9bd',rz=-k*25)
  add('head',.90,31.22,-3.86,2.28,1.55,1.32,'2b2729',rx=-11,rz=-15);add('head',1.62,30.55,-4.04,.98,1.48,.91,'302b2d',rz=-17)
  add('arm_r',-6.24,17.46,-2.13,2.47,2.01,.68,'b5a078');add('arm_r',-5.80,13.31,-2.33,1.68,1.69,.55,'918576')
  add('root',-3.76,20.13,-2.76,2.17,4.39,.76,'78614e',rz=-5);add('root',-3.85,18.12,-2.82,2.06,.58,.84,'c6b59b',rz=-7)
 if id=='drifter':
  for k in (-1,1):
   add('head',k*2.46,27.40,-.31,1.03,3.0,2.55,'342d2e',rz=-k*12)
   add('root',k*3.74,20.94,-2.66,1.71,1.64,.52,'57493e');add('root',k*3.74,21.64,-2.95,1.83,.56,.27,'78634f')
   add('head',k*1.13,27.22,-2.97,.53,.73,.19,'e3d6c3')
   add('leg_'+('l' if k>0 else 'r'),k*2.15,5.18,-1.85,2.10,.65,.23,'aa8b7a',rz=k*14)
   add('arm_'+('l' if k>0 else 'r'),k*6.28,17.75,-.04,3.66,1.23,3.81,'312d2f',rz=k*5)
for id,m in models.items():(out/(id+'.json')).write_text(json.dumps(m,separators=(',',':'))+'\n')
print({id:len(m['boxes']) for id,m in models.items()})
