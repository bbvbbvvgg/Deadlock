"""Generate our own item-model cuboids, no input assets or source game files."""
from pathlib import Path
import json
out=Path(__file__).resolve().parents[2]/'src/main/resources/assets/deadlockmc/models/item/world'
out.mkdir(parents=True,exist_ok=True)
def write(kind,team):
    amber=team=='amber'
    tex=dict(shell='polished_blackstone_bricks',trim='exposed_cut_copper' if amber else 'oxidized_cut_copper',metal='polished_andesite',body='deepslate_tiles',light='shroomlight' if amber else 'sea_lantern',robe='red_nether_bricks' if amber else 'dark_prismarine',ivory='smooth_quartz',dark='black_concrete',stone='tuff',jewel='amethyst_block')
    elements=[]
    def box(x,y,z,X,Y,Z,m,angle=0,axis='z',pivot=None):
        d={'from':[x,y,z],'to':[X,Y,Z],'faces':{f:{'texture':'#'+m} for f in ('north','south','east','west','up','down')}}
        if angle:d['rotation']={'origin':pivot or [(x+X)/2,(y+Y)/2,(z+Z)/2],'axis':axis,'angle':angle}
        elements.append(d)
    if kind in ('guardian','gatekeeper'):
        # Resolute stone sleeves cradle a burning lantern, above a three-tier robe.
        box(2,0,3,14,2,13,'trim');box(3,2,4,13,6,12,'robe');box(4,6,4,12,12,12,'robe')
        box(4,12,5,12,19,12,'body');box(2,17,5,14,19,12,'trim');box(5,19,6,11,24,12,'shell')
        box(5.5,20,5.6,10.5,23,6.2,'dark');box(6,21,5.3,10,22,6,'light');box(4.5,23,5,11.5,25,11,'metal')
        for s in (-1,1):
            x=8+s*5
            box(x-2,15,4,x+2,20,11,'metal',s*22.5)
            box(x-1.6,10,2,x+1.6,16,6,'shell',-s*22.5)
            box(x-2,10,1,x+2,12,5,'trim')
        box(7,11,2,9,16,4,'trim');box(5,15,0,11,17,6,'metal');box(6,17,1,10,20,5,'light')
        if kind=='gatekeeper':
            box(2,22,7,5,26,10,'trim',-22.5);box(11,22,7,14,26,10,'trim',22.5)
    elif kind=='walker':
        # Wide mantis chassis and four bent mechanical legs with separate feet and glacis.
        for sx in (-1,1):
            for sz in (-1,1):
                hip=8+sx*4;z=8+sz*3
                box(hip-1.8,11,z-1.8,hip+1.8,15,z+1.8,'trim')
                x=8+sx*7;zz=8+sz*5
                box(x-1.3,6,zz-1.4,x+1.3,13,zz+1.4,'shell',-sx*22.5)
                x=8+sx*9
                box(x-1.4,1,zz-1.3,x+1.4,7,zz+1.3,'metal',sx*22.5)
                box(x-2,0,zz-2.2,x+2,1.8,zz+2.2,'body')
        box(1,12,3,15,16,13,'metal');box(3,16,4,13,19,12,'shell');box(4,12,1,12,16,5,'body')
        box(5,13,0,11,15,1.5,'light');box(5,17,5,11,22,10,'trim');box(6,22,6,10,24,9,'light')
        for x in (2,12):box(x,15,-2,x+2,17,5,'body');box(x-.4,14.7,-2.5,x+2.4,17.4,-1,'trim')
    elif kind=='shrine':
        box(1,0,1,15,2,15,'shell');box(2,2,2,14,4,14,'trim');box(4,4,4,12,6,12,'stone')
        box(6,6,6,10,18,10,'metal');box(5,10,5,11,14,11,'light',45,'y')
        for s in (-1,1):
            x=8+5*s;box(x-1,4,6,x+1,15,10,'robe',s*22.5);box(x-1.5,14,6.5,x+1.5,19,9.5,'trim',-s*22.5)
        box(6,18,6,10,20,10,'trim');box(7,20,7,9,24,9,'light')
    elif kind in ('patron','weakened'):
        weak=kind=='weakened'
        # Crown and tapering mask of a sovereign vs lattice halo / hanging mantle of a matriarch.
        box(4,2,4,12,4,12,'trim');box(5,4,5,11,9,11,'body',45,'y')
        box(4,9,4,12,16,12,'robe',22.5,'y');box(5.5,9,3.8,10.5,14,6,'light' if weak else 'metal')
        if not weak:
            box(3,15,5,13,19,12,'trim');box(5,18,5,11,22,11,'ivory');box(6,19,4.6,10,20.2,5.2,'light')
            if amber:
                for x in (4,7,10):box(x,21,6,x+1.7,25+(x==7)*2,9,'trim')
            else:
                for s in (-1,1):box(8+s*7-1,18,8,8+s*7+1,25,11,'metal',s*22.5);box(8+s*4-1,23,8,8+s*4+1,28,11,'trim',-s*45)
            for s in (-1,1):
                x=8+s*6;box(x-2,13,6,x+2,18,12,'metal',s*22.5);box(x-1.6,6,7,x+1.6,14,11,'robe',-s*22.5)
        else:
            box(5,14,5,11,18,11,'light',45,'y')
            for x in (1,12):box(x,3,5,x+2,10,11,'shell',22.5 if x==1 else -22.5)
    elif kind=='midboss':
        # Heavy blind crustacean bearing a luminous central eye and paired hooked forearms.
        box(2,8,4,14,16,15,'dark');box(1,14,3,15,20,14,'stone');box(4,16,0,12,20,4,'metal')
        box(4,14,-1,12,17,1,'dark');box(6,15,-1.2,10,16.5,.4,'light')
        for s in (-1,1):
            x=8+s*6;box(x-2,7,5,x+2,15,11,'stone',s*22.5);box(x-3,3,2,x+2,8,6,'metal')
            box(x-2,0,7,x+1,8,11,'body');box(x-2,0,5,x+2,2,12,'shell')
            box(x-1,19,7,x+1,24,11,'jewel',s*22.5)
    else:
        box(4,3,4,12,11,12,'jewel',45,'y');box(6,0,6,10,13,10,'light',45,'y');box(7,13,7,9,16,9,'jewel')
    key=kind+'_'+team if team else kind
    model={'credit':'original Minecraft-scale model for DeadlockMC','ambientocclusion':True,
           'textures':{k:'minecraft:block/'+v for k,v in tex.items()}|{'particle':'minecraft:block/polished_deepslate'},
           'elements':elements}
    (out/(key+'.json')).write_text(json.dumps(model,separators=(',',':'))+'\n')
for kind in ['guardian','gatekeeper','walker','shrine','patron','weakened']:
    for team in ['amber','sapphire']:write(kind,team)
for kind in ['midboss','crystal']:write(kind,'')
