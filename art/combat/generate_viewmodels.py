"""Generate independent stylized first-person props; dimensions are arbitrary Minecraft display units."""
from pathlib import Path
import json
models={}
class Shape:
 def __init__(self,name): self.parts=[];models[name]=self.parts
 def b(self,x,y,z,w,h,d,c,rot=(0,0,0),layer='all'):
  self.parts.append([x,y,z,w,h,d,*rot,c,layer])
def hand(s,skin,cuff,trim,fur=False):
 s.b(.3,-2.25,4.0,2.7,2.4,6.0,cuff,(-16,0,-6))
 s.b(.10,-1.15,1.35,2.73,2.38,1.35,trim,(-13,0,-6))
 s.b(0,-.8,.01,2.29,1.98,2.5,skin,(-6,0,-6))
 s.b(-.93,-.62,-.54,.75,1.0,1.5,skin,(0,10,9))
 s.b(.35,-1.49,-1.10,1.55,.62,.75,skin,(0,0,-4))
def barrel(s,x,y,start,end,w,h,col,band='51616b',layer='all'):
 s.b(x,y,(start+end)/2,w,h,abs(end-start),col,layer=layer)
 for z in [start+.26 if start<end else start-.26,end-.22 if start<end else end+.22]:
  s.b(x,y,z,w+.18,h+.16,.48,band,layer=layer)
def revolver(s):
 s.b(0,-.50,-.45,1.16,2.3,1.52,'63473b',(-17,0,-2))
 s.b(0,.40,-1.58,1.54,1.26,3.8,'37414b')
 s.b(0,.77,-1.85,1.97,1.83,1.82,'455361')
 for x in [-.94,.94]:
  s.b(x,.86,-1.85,.13,.89,1.44,'687988');s.b(x,1.29,-1.85,.11,.26,1.44,'8c989d')
 barrel(s,0,.68,-2.7,-6.0,1.12,1.05,'536472')
 s.b(0,1.32,-5.7,.26,.23,.48,'d0b77e')
 s.b(0,.99,-.01,.57,.45,.61,'8d8a7f',(12,0,0))
def longrifle(s):
 s.b(0,-.40,1.20,1.29,1.70,4.35,'6b4c39',(-6,0,0));s.b(0,.12,-2.66,1.65,1.48,5.2,'725640')
 s.b(0,.77,-2.8,1.31,.8,4.7,'4c4d48');barrel(s,0,.70,-3.3,-13.1,.71,.75,'675e50','ab8c58')
 for z in [-2.4,-5.2]:s.b(0,1.37,z,.65,.66,.55,'a18651')
 s.b(0,1.85,-3.65,1.1,1.03,4.6,'494a45');s.b(0,1.85,-5.95,1.36,1.25,1,'80725a')
 s.b(0,1.85,-6.47,.90,.86,.12,'90b1b2');s.b(0,.18,-4.8,1.52,.68,2.1,'9e8251')
def frost(s):
 s.b(0,-.45,-.12,1.22,2.25,1.63,'454e59',(-12,0,0));s.b(0,.74,-2.9,2.86,2.6,5.7,'4c6578')
 s.b(0,1.89,-3.1,2.30,.38,4.17,'7897a4');s.b(0,.62,-6.49,2.39,2.13,3.10,'597482')
 for z in [-5.62,-6.48,-7.34]:
  s.b(0,.72,z,2.76,2.66,.35,'a0b7bc')
 for x in [-1,1]:s.b(x*1.48,.67,-2.65,.18,.65,2.44,'7ce6ee')
 s.b(0,.7,-8.19,2.14,1.94,.40,'203742');s.b(0,.7,-8.41,1.23,1.20,.12,'b1f5ee')
 s.b(0,1.42,.24,1.46,1.33,1.36,'94794f')
def compact(s,tint='565a60',accent='ac9e84',layer='all'):
 s.b(0,-.70,-.35,1.0,1.77,1.32,'493d36',(-10,0,0),layer)
 s.b(0,.33,-2.47,1.55,1.55,4.7,tint,layer=layer)
 s.b(0,.60,-5.11,1.32,1.15,1.74,'3b4248',layer=layer)
 s.b(0,-.82,-2.43,.95,2.24,1.19,'485057',(12,0,0),layer)
 s.b(0,1.19,-1.80,.77,.24,2.14,accent,layer=layer)
 s.b(.8,.3,-2.29,.19,.56,1.63,accent,layer=layer)
 s.b(0,.54,-6.16,1.40,1.36,.63,'76818a',layer=layer)
def scatter(s):
 s.b(0,-.5,-.35,1.18,2.0,1.43,'7c5840',(-14,0,0));s.b(0,.3,-2.5,1.85,1.39,4.55,'55524f')
 for x in [-.51,.51]:barrel(s,x,.57,-3.1,-7.54,.91,.94,'49545b','7a827f')
 s.b(0,-.06,-5.9,2.0,.62,2.15,'815e44');s.b(0,1.1,-3.4,.4,.36,3.12,'c5a77b')
def beam(s):
 s.b(0,.20,-2.32,2.52,2.20,5.35,'495e66');s.b(0,.15,-5.70,2.22,1.88,2.2,'39484f')
 for x in [-1,1]:
  s.b(1.11*x,.25,-6.16,.64,.68,2.72,'b7925c');s.b(1.11*x,.25,-7.46,.48,.45,.42,'7ec5b9')
 for z in [-1,-2.1,-3.2]:s.b(0,1.23,z,1.48,.29,.45,'728c8a')
def ember(s):
 s.b(.20,-2.4,3.40,2.72,2.52,4.93,'987455',(-16,0,0))
 s.b(.06,-1.46,1.11,2.76,2.18,1.08,'e2c99e',(-12,0,0))
 s.b(0,-.6,-.30,2.04,1.44,2.21,'84635d',(-4,0,0))
 s.b(-.51,-.24,-2.46,.74,.71,2.91,'a17b65',(-4,0,0));s.b(-.49,-.13,-4.02,.58,.55,.72,'dc9e69')
 s.b(.28,-.85,-1.66,.63,.95,.90,'89695e');s.b(.87,-.86,-1.44,.55,.93,.80,'785a55')
 s.b(-1.04,-.05,-.16,.68,1.33,.81,'a27b65',(9,0,-24));s.b(-.52,.06,-4.50,.46,.54,.48,'f5bb64')
 s.b(-.53,.61,-4.35,.27,.68,.27,'e86a2f',(0,0,-19))
def talons(s):
 s.b(.3,-2.1,3.7,2.81,2.46,4.80,'423f43',(-20,0,-8))
 s.b(0,-.95,.62,2.61,1.82,2.47,'8d4649',(-6,0,-8));s.b(0,-.45,-.3,2.99,1.28,1.69,'aa5654')
 for i in range(3):
  x=-.86+i*.85;z=-1.52-(i==1)*.52
  s.b(x,-.34,z,.65,.75,2.54,'b45e56',(-10,0,-3+i*3));s.b(x,-.79,z-1.42,.43,.70,.85,'d3ac88',(-32,0,-3+i*3))
 s.b(-1.51,-.78,-.60,.55,.80,1.26,'a45b50',(0,22,-18))
def book(s):
 # Optional second prop in Abrams’ other hand, kept below the line of sight.
 for x in [-5.4,-5.05]:s.b(x,-1.25,.78,.26,4.45,2.9,'614c40',(10,-12,-12),'off')
 s.b(-5.23,-1.26,.78,.22,4.11,2.62,'c2ab77',(10,-12,-12),'off')
 for y in [-3.1,.58]:s.b(-5.56,y,.76,.12,.43,2.42,'a88955',(10,-12,-12),'off')
def classmodel(n,kind,arm,cuff,trim):
 s=Shape(n);hand(s,arm,cuff,trim);kind(s);return s
s=classmodel('abrams',revolver,'7195a5','334c55','a58d60');book(s)
classmodel('vindicta',longrifle,'83a0af','49394c','a48766')
classmodel('kelvin',frost,'957359','475c6d','c4b38e')
s=Shape('infernus');ember(s)
s=Shape('drifter');talons(s)
classmodel('shiv',scatter,'aa7960','36464a','8a5749')
s=Shape('billy');hand(s,'b6a384','66574e','372e2d');compact(s,'755950','ac9b78','gun')
s.b(0,.05,-2.5,1.0,1.05,5.9,'69523e',(-8,0,0),'bat');s.b(0,.58,-7.0,1.68,1.73,4.8,'946349',(-8,0,0),'bat')
for n in range(3):s.b((-.84,.84,-.84)[n],.56,-6.0-n*.93,.53,.61,.43,'aeaea0',(0,0,28 if n%2 else -28),'bat')
for n,fun in [('generic_auto',compact),('generic_scatter',scatter),('generic_precision',longrifle),('generic_heavy',revolver),('generic_beam',beam)]:
 classmodel(n,fun,'8a7760','48464a','8c806a')
dest=Path(__file__).resolve().parents[2]/'src/main/resources/assets/dlcombat/viewmodels/props.json'
dest.parent.mkdir(parents=True,exist_ok=True)
dest.write_text(json.dumps(models,separators=(',',':'))+'\n')
print(f'{len(models)} loadouts, {sum(map(len,models.values()))} pieces')
