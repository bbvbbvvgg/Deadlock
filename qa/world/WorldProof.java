package dev.deadlockmc.world;
import static dev.deadlockmc.world.CityLayout.*;
import java.util.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
public class WorldProof {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args)throws Exception{
    var a=new CityBlocks();check(a.count()>40000,"missing city");var palette=new HashSet<CityBlocks.M>();
    for(int i=0;i<CityBlocks.N;i++){var m=a.get(i);if(m!=CityBlocks.M.AIR){palette.add(m);check(a.index(a.x(i),a.y(i),a.z(i))==i,"coord inverse");}}
    var bad=new ArrayList<String>();int cells=0;
    for(var l:Lane.values())for(int z=-98;z<=98;z++){
        var p=l.ground(z);if(a.at(p.x(),80,z)==CityBlocks.M.AIR||a.at(p.x(),81,z)!=CityBlocks.M.AIR||a.at(p.x(),82,z)!=CityBlocks.M.AIR)bad.add(l+":"+z);cells++;
    }
    check(bad.isEmpty(),"lanes blocked "+bad);
    for(var p:PORTALS)check(a.at(p.x(),80,p.z())!=CityBlocks.M.AIR&&a.at(p.x(),81,p.z())==CityBlocks.M.AIR,"portal");
    // All shop pads, camps and spawn connect on walkable cells on the main level without any dash.
    var visit=new HashSet<Integer>();var q=new ArrayDeque<int[]>();q.add(new int[]{0,-100});
    while(!q.isEmpty()){var p=q.remove();int x=p[0],z=p[1];if(!inside(x,z)||a.at(x,80,z)==CityBlocks.M.AIR||a.at(x,81,z)!=CityBlocks.M.AIR||a.at(x,82,z)!=CityBlocks.M.AIR||!visit.add((x+W)*512+z+D))continue;
        q.add(new int[]{x+1,z});q.add(new int[]{x-1,z});q.add(new int[]{x,z+1});q.add(new int[]{x,z-1});}
    for(var p:SHOPS)check(visit.contains((p.p().x()+W)*512+p.p().z()+D),"unreachable shop: "+p);
    for(var p:CAMPS)check(visit.contains((p.p().x()+W)*512+p.p().z()+D),"unreachable camp: "+p);
    check(visit.contains((W)*512+100+D),"bases disconnected");
    var graph=new StreetGraph(a);int paths=0;
    for(var camp:CAMPS)for(var shop:SHOPS){var route=graph.path(camp.p().x(),camp.p().z(),shop.p().x(),shop.p().z());check(!route.isEmpty(),"no bot nav path "+camp+"->"+shop);paths++;}
    for(var l:Lane.values())for(int zz=-96;zz<=96;zz++)for(int y=87;y<=88;y++)
        check(a.at(l.x(zz),y,zz)==CityBlocks.M.AIR,"rail clearance "+l+" "+zz+" y"+y);
    for(int i=0;i<=11;i++)check(a.at(-6,80-i,-8+i)!=CityBlocks.M.AIR&&a.at(-6,81-i,-8+i)==CityBlocks.M.AIR,"mid stairs "+i);
    System.out.println("PASS bot macro paths="+paths+" rail body-clear cells="+(3*193*2)+" stair treads=12");
    for(int team=0;team<2;team++){
        var s=new Siege();var lane=Lane.YORK;int defendingTeam=team;var objs=s.objectives();check(objs.size()==32,"objective count");
        var weak=objs.stream().filter(o->o.team()==defendingTeam&&o.kind()==Siege.Kind.WEAKENED).findFirst().orElseThrow();
        check(!s.destroy(weak),"early victory");for(var k:List.of(Siege.Kind.GUARDIAN,Siege.Kind.WALKER,Siege.Kind.BASE_GUARDIAN,Siege.Kind.SHRINE,Siege.Kind.PATRON)){
            for(var obj:objs)if(obj.team()==team&&obj.kind()==k&&(obj.lane()==lane||k.ordinal()>=3)){check(s.destroy(obj),"failed "+obj);check(!s.destroy(obj),"double payout");}
        }
        check(s.walkersFallen(team)==1&&s.supers(1-team,Lane.BROADWAY),"progress");
        var restored=new Siege();restored.restore(s.snapshot());check(restored.snapshot().equals(s.snapshot()),"resume mismatch");
        check(restored.destroy(weak)&&restored.winner()==1-team,"match didn't end");
    }
    System.out.printf("PASS authored voxels=%d palette=%d clear lane anchors=%d connected walkable floor cells=%d sides tested=2 progression+reload=ok%n",a.count(),palette.size(),cells,visit.size());
    if(args.length>0){
        BufferedImage im=new BufferedImage((W*2+1)*3,(D*2+1)*3,BufferedImage.TYPE_INT_RGB);
        for(int x=-W;x<=W;x++)for(int z=-D;z<=D;z++){int y=CityBlocks.HIGH;while(y>CityBlocks.LOW&&a.at(x,y,z)==CityBlocks.M.AIR)y--;int c=color(a.at(x,y,z));float mul=Math.min(1.16f,(float)(.86+(y-80)*.007));int rgb=shade(c,mul);int px=(x+W)*3,pz=(z+D)*3;for(int u=0;u<3;u++)for(int v=0;v<3;v++)im.setRGB(px+u,pz+v,rgb);}
        ImageIO.write(im,"png",new File(args[0]));
    }
 }
 static int shade(int col,float f){int a=((col>>16)&255),b=((col>>8)&255),c=col&255;return Math.min(255,(int)(a*f))<<16|Math.min(255,(int)(b*f))<<8|Math.min(255,(int)(c*f));}
 static int color(CityBlocks.M m){String n=m.name();if(n.contains("YELLOW")||n.contains("GOLD"))return 0xe9b341;if(n.contains("MOSS")||n.contains("LEAVES")||n.contains("LIME")||n.contains("GRASS"))return 0x507748;if(n.contains("BLUE_CONCRETE")||n.startsWith("CYAN"))return 0x388cb8;if(n.contains("AMETHYST")||n.contains("PURPLE")||n.contains("MAGENTA"))return 0xb570ca;if(n.contains("COPPER"))return n.contains("OXIDIZED")?0x587f75:0xba7957;if(n.contains("QUARTZ")||n.contains("LANTERN")||n.contains("WHITE"))return 0xdcd9c9;if(n.contains("PLANK")||n.contains("LOG")||n.contains("BROWN"))return 0x78553c;if(n.contains("SANDSTONE")||n.contains("MUD"))return 0xba9d76;if(n.contains("RED")||n.equals("BRICKS"))return 0x9b5b51;if(n.contains("PRISM"))return 0x467c78;if(n.contains("DEEPSLATE")||n.contains("BLACK"))return 0x383949;if(n.contains("IRON")||n.contains("CHAIN"))return 0x747c86;if(n.equals("GRAY_CONCRETE"))return 0x454954;return 0x82858a;}
}
