package dev.deadlockmc.world;

import java.util.*;
import static dev.deadlockmc.world.CityLayout.*;

/** Geometry built in an empty dimension. A compact voxel buffer means the server can apply a bounded batch/tick. */
public final class CityBlocks {
    public enum M {
        AIR, DEEPSLATE_TILES,POLISHED_DEEPSLATE,DEEPSLATE_BRICKS,STONE_BRICKS,SMOOTH_STONE,TUFF,
        BLACK_CONCRETE,GRAY_CONCRETE,LIGHT_GRAY_CONCRETE,WHITE_CONCRETE,BRICKS,RED_NETHER_BRICKS,
        MUD_BRICKS,PACKED_MUD,POLISHED_BLACKSTONE_BRICKS,SMOOTH_SANDSTONE,CUT_SANDSTONE,CHISELED_SANDSTONE,
        POLISHED_ANDESITE,IRON_BLOCK,IRON_BARS,CUT_COPPER,EXPOSED_CUT_COPPER,OXIDIZED_CUT_COPPER,
        CYAN_STAINED_GLASS,LIGHT_BLUE_STAINED_GLASS,ORANGE_STAINED_GLASS,YELLOW_STAINED_GLASS,
        MAGENTA_STAINED_GLASS,PURPLE_STAINED_GLASS,LIME_STAINED_GLASS,SEA_LANTERN,GLOWSTONE,
        SHROOMLIGHT,GOLD_BLOCK,YELLOW_CONCRETE,BLUE_CONCRETE,LIME_CONCRETE,RED_CONCRETE,PURPLE_CONCRETE,
        AMETHYST_BLOCK,DARK_PRISMARINE,PRISMARINE_BRICKS,GRASS_BLOCK,MOSS_BLOCK,
        DARK_OAK_LOG,DARK_OAK_PLANKS,STRIPPED_SPRUCE_LOG,SPRUCE_PLANKS,SPRUCE_LEAVES,
        OAK_LEAVES,BOOKSHELF,PINK_TERRACOTTA,BROWN_TERRACOTTA,RED_TERRACOTTA,
        SMOOTH_QUARTZ,CHISELED_QUARTZ_BLOCK,BEACON,CRYING_OBSIDIAN,SOUL_LANTERN,CHAIN,OBSIDIAN;
        public String id(){return name().toLowerCase(Locale.ROOT);}
    }
    public static final int LOW=66,HIGH=124,NX=W*2+1,NZ=D*2+1,N=NX*NZ*(HIGH-LOW+1);
    private final byte[] b=new byte[N];
    private int count=0;
    public CityBlocks(){build();}
    public int count(){return count;}
    public int index(int x,int y,int z){return ((z+D)*NX+x+W)*(HIGH-LOW+1)+y-LOW;}
    public int x(int i){return (i/(HIGH-LOW+1))%NX-W;}
    public int z(int i){return (i/(HIGH-LOW+1))/NX-D;}
    public int y(int i){return i%(HIGH-LOW+1)+LOW;}
    private static final M[] MATERIALS=M.values();
    public M get(int i){return MATERIALS[Byte.toUnsignedInt(b[i])];}
    public M at(int x,int y,int z){return !inside(x,z)||y<LOW||y>HIGH?M.AIR:get(index(x,y,z));}
    private void set(int x,int y,int z,M m){
        if(!inside(x,z)||y<LOW||y>HIGH)return;
        int i=index(x,y,z); if(b[i]==0&&m!=M.AIR)count++;if(b[i]!=0&&m==M.AIR)count--;b[i]=(byte)m.ordinal();
    }
    private void box(int x1,int y1,int z1,int x2,int y2,int z2,M m){for(int x=x1;x<=x2;x++)for(int z=z1;z<=z2;z++)for(int y=y1;y<=y2;y++)set(x,y,z,m);}
    private void pane(int cx,int cz,int wx,int wz,int y,M m){box(cx-wx,y,cz-wz,cx+wx,y,cz+wz,m);}
    private void column(int x,int y,int z,int h,M m){box(x,y,z,x,y+h-1,z,m);}
    private void lamp(int x,int z,int h){column(x,81,z,h,M.POLISHED_BLACKSTONE_BRICKS);set(x,81+h,z,M.SEA_LANTERN);set(x,82+h,z,M.CUT_COPPER);}
    private void arch(int x,int z,int width,int h, M m){
        for(int s:new int[]{-1,1}){column(x+s*width,81,z,h,m);set(x+s*(width-1),81+h-1,z,m);}
        box(x-width,81+h,z,x+width,81+h,z,m);
    }
    private void building(int x,int z,int w,int d,int h,M facade,M trim,M window){
        pane(x,z,w,d,80,trim); // walk-in, two opposing entries and rooftop via inside rising stair
        for(int y=1;y<=h;y++)for(int dx=-w;dx<=w;dx++)for(int dz=-d;dz<=d;dz++){
            if(Math.abs(dx)!=w&&Math.abs(dz)!=d)continue;
            if(y<=3&&((Math.abs(dx)<=1&&Math.abs(dz)==d)||(Math.abs(dz)<=1&&Math.abs(dx)==w)))continue;
            int edge=Math.abs(dx)==w?dz:dx;
            M m=y%5==0||Math.abs(dx)==w&&Math.abs(dz)==d?trim:
                y>1&&(y%5==2||y%5==3)&&Math.floorMod(edge,4)!=0?window:facade;
            set(x+dx,80+y,z+dz,m);
        }
        pane(x,z,w,d,80+h,trim);pane(x,z,w-1,d-1,81+h,facade);
        int sx=x-w+2,sz=z-d+2,dx=1,dz=0,a=sx,b=sz;
        for(int n=0;n<h+2;n++){
            set(a,81+n,b,trim);set(a,82+n,b,M.AIR);set(a,83+n,b,M.AIR);
            if((dx==1&&a>=x+w-2)||(dx==-1&&a<=x-w+2)||(dz==1&&b>=z+d-2)||(dz==-1&&b<=z-d+2)){
                int t=dx;dx=-dz;dz=t;
            }a+=dx;b+=dz;
        }
    }
    private void tree(int x,int z,int h){column(x,81,z,h,M.DARK_OAK_LOG);for(int dy=-1;dy<=3;dy++)for(int a=-3;a<=3;a++)for(int c=-3;c<=3;c++)
        if(a*a+c*c+dy*dy<=12)set(x+a,80+h+dy,z+c,M.OAK_LEAVES);}
    private void build(){
        pane(0,0,W,D,80,M.STONE_BRICKS);
        for(int z=-D;z<=D;z++) for(int x=-W;x<=W;x++){
            boolean cross=Math.abs(z)%33<=2;
            if(cross)set(x,80,z,M.POLISHED_ANDESITE);
            if(Math.abs(x)==W||Math.abs(z)==D){set(x,81,z,M.DEEPSLATE_BRICKS);set(x,82,z,M.IRON_BARS);}
        }
        districtFabric();
        // District blocks feature covered passages, inhabited façades, accessible roofs and signs made of lights.
        for(int s:new int[]{-1,1})for(int z:new int[]{-64,-47,45,63}){
            int x=s*(Math.abs(z)>55?17:10);
            if(Math.abs(z)<55)x=s*10;
            building(x,z,4,5,Math.abs(z)>55?14:22, M.BRICKS,M.POLISHED_ANDESITE,M.ORANGE_STAINED_GLASS);
        }
        // Times Square stepped towers rather than a wall of window-textured boxes.
        for(int s:new int[]{-1,1})for(int z:new int[]{-12,12}){
            int x=s*13,h=z<0?27:33;
            building(x,z,4,5,h,M.POLISHED_BLACKSTONE_BRICKS,M.SMOOTH_QUARTZ,M.CYAN_STAINED_GLASS);
            pane(x,z,3,4,82+h,M.DEEPSLATE_TILES);pane(x,z,2,3,83+h,M.CUT_COPPER);
            column(x,84+h,z,4,M.IRON_BARS);set(x,88+h,z,M.SHROOMLIGHT);
            for(int t=0;t<7;t++)for(int u=0;u<4;u++)set(x-s*5,89+u,z-3+t,
                (u+t+s)%4==0?M.SEA_LANTERN:z>0?M.MAGENTA_STAINED_GLASS:M.YELLOW_CONCRETE);
        }
        // York: exchange colonnade, canal, berthed tug and iron gantries, sawtooth factories.
        building(-66,-58,7,6,12,M.CUT_SANDSTONE,M.SMOOTH_QUARTZ,M.LIGHT_BLUE_STAINED_GLASS);
        for(int n=-6;n<=6;n+=3)column(-66+n,81,-50,8,M.SMOOTH_QUARTZ);
        for(int n=0;n<4;n++)box(-73+n,89+n,-50,-59-n,89+n,-50,M.CHISELED_QUARTZ_BLOCK);
        box(-77,80,-18,-65,80,22,M.CYAN_STAINED_GLASS);
        for(int z=-16;z<=20;z+=6){pane(-65,z,2,1,80,M.SPRUCE_PLANKS);column(-67,78,z,5,M.STRIPPED_SPRUCE_LOG);}
        pane(-72,0,2,7,81,M.RED_NETHER_BRICKS);pane(-72,0,1,6,82,M.SPRUCE_PLANKS);
        box(-73,83,-4,-71,86,-2,M.SMOOTH_QUARTZ);column(-72,83,1,8,M.CUT_COPPER);
        box(-72,90,1,-65,90,1,M.CUT_COPPER);column(-65,87,1,3,M.CHAIN);
        for(int z:new int[]{44,59}){building(-64,z,7,5,9,M.BRICKS,M.IRON_BLOCK,M.ORANGE_STAINED_GLASS);
            for(int i=-5;i<5;i+=4){pane(-64+i,z,1,4,91,M.OXIDIZED_CUT_COPPER);column(-64+i,92,z+3,4,M.BRICKS);}}
        // Greenwich: collegiate cloister, brownstone rows and a park edged by pale paving.
        building(64,-53,7,7,15,M.BRICKS,M.SMOOTH_SANDSTONE,M.LIME_STAINED_GLASS);
        for(int a=-6;a<=6;a+=3)arch(64+a,-44,1,4,M.CUT_SANDSTONE);
        for(int z:new int[]{44,56,68}){building(62,z,4,4,11,M.BROWN_TERRACOTTA,M.RED_TERRACOTTA,M.YELLOW_STAINED_GLASS);building(73,z,4,4,14,M.MUD_BRICKS,M.CUT_SANDSTONE,M.ORANGE_STAINED_GLASS);}
        pane(65,0,10,19,80,M.GRASS_BLOCK);tree(68,-8,8);tree(70,13,6);tree(59,10,5);
        // Original branching crown for Hangman's Elm.
        column(67,81,1,15,M.DARK_OAK_LOG);
        for(int s:new int[]{-1,1})for(int k=1;k<=6;k++){set(67+s*k,88+k/2,1+k/2,M.DARK_OAK_LOG);set(67+s*k,90+k/2,1-k/2,M.DARK_OAK_LOG);if(k>=4)pane(67+s*k,1+k/2,2,2,91+k/2,M.OAK_LEAVES);}
        // Landmark districts between lanes.
        building(-26,-22,5,6,11,M.RED_NETHER_BRICKS,M.CUT_COPPER,M.YELLOW_STAINED_GLASS);
        for(int j=0;j<3;j++){int y=93+j*3;pane(-26,-22,6-j,6-j,y,M.DARK_PRISMARINE);
            for(int x:new int[]{-1,1})for(int z:new int[]{-1,1})set(-26+x*(6-j),y+1,-22+z*(6-j),M.GOLD_BLOCK);}
        column(-26,94,-22,3,M.CHAIN);set(-26,93,-22,M.GOLD_BLOCK);
        building(27,30,7,6,15,M.RED_TERRACOTTA,M.SMOOTH_SANDSTONE,M.PURPLE_STAINED_GLASS);
        pane(27,22,6,2,86,M.GOLD_BLOCK);for(int i=-6;i<=6;i+=2)set(27+i,86,20,M.SHROOMLIGHT);
        for(int z:new int[]{26,32,38})for(int x:new int[]{-32,-27,-22}){column(x,81,z,2,M.TUFF);set(x,83,z,M.SOUL_LANTERN);}
        pit(27,-22,6,5,5);pit(0,0,7,7,11);
        // Continuous cross streets at grade. Main bridge is a guaranteed walkable trooper path over mid.
        for(Lane l:Lane.values())for(int z=-98;z<=98;z++){
            int cx=l.x(z);M ink=switch(l){case YORK->M.YELLOW_CONCRETE;case BROADWAY->M.BLUE_CONCRETE;case GREENWICH->M.LIME_CONCRETE;};
            int width=l==Lane.BROADWAY&&Math.abs(z)<=7?2:4;
            for(int d=-width;d<=width;d++)set(cx+d,80,z,Math.abs(d)==width?ink:Math.abs(d)==0&&Math.floorMod(z,6)<2?M.LIGHT_GRAY_CONCRETE:M.GRAY_CONCRETE);
            if(z%24==0&&Math.abs(z)<76){lamp(cx-6,z,6);lamp(cx+6,z,6);}
        }
        // Safe boarding landings leave head clearance on the wire, above rather than inside the street.
        for(Lane l:Lane.values())for(int dock:new int[]{-83,-47,0,47,83}){
            for(int k=0;k<=5;k++){int zz=dock-6+k,xx=l.x(zz);box(xx+2,81+k,zz,xx+3,81+k,zz,M.POLISHED_ANDESITE);}
            int xx=l.x(dock);box(xx+1,86,dock-1,xx+3,86,dock+1,M.OXIDIZED_CUT_COPPER);
        }
        // Climb ropes differ from rail wire: vertical chain by facades leads to a reachable roof.
        for(int s:new int[]{-1,1})for(int z:new int[]{-12,12}){
            int x=s*13+s*5,h=z<0?27:33;
            column(x,81,z,h+1,M.CHAIN);set(x,81+h,z,M.CUT_COPPER);
        }
        for(Lane l:Lane.values())for(int z=-96;z<=96;z++){
            int x=l.x(z);set(x,89,z,M.CHAIN);if(z%24==0){box(x+5,81,z,x+5,89,z,M.POLISHED_DEEPSLATE);box(x,90,z,x+5,90,z,M.CUT_COPPER);}
        }
        for(int s:new int[]{-1,1}){
            pane(0,s*96,15,8,80,s<0?M.DARK_PRISMARINE:M.DEEPSLATE_TILES);
            for(int q:new int[]{-1,1}){
                column(q*14,81,s*96,12,s<0?M.OXIDIZED_CUT_COPPER:M.POLISHED_BLACKSTONE_BRICKS);
                pane(q*14,s*96,2,2,93,M.CUT_COPPER);column(q*14,94,s*96,3,M.AMETHYST_BLOCK);
            }
            arch(0,s*89,12,10,s<0?M.PRISMARINE_BRICKS:M.POLISHED_BLACKSTONE_BRICKS);
        }
        for(var p:SHOPS){int x=p.p().x(),z=p.p().z();for(int dx:new int[]{-3,3})column(x+dx,81,z,4,M.STRIPPED_SPRUCE_LOG);
            for(int dx=-3;dx<=3;dx++)for(int dz=-2;dz<=2;dz++)set(x+dx,85,z+dz,dx%2==0?M.PURPLE_CONCRETE:M.MAGENTA_STAINED_GLASS);
            box(x-2,81,z+1,x+2,81,z+1,M.SPRUCE_PLANKS);set(x,82,z+1,M.AMETHYST_BLOCK);}
        for(var p:PORTALS){pane(p.x(),p.z(),2,2,80,M.CRYING_OBSIDIAN);arch(p.x(),p.z(),2,4,M.DARK_PRISMARINE);set(p.x(),86,p.z(),M.SEA_LANTERN);}
        // Slabs at neutral pads deliberately reserve a clear 3×3 area outside buildings.
        for(var p:CAMPS){pane(p.p().x(),p.p().z(),2,2,80,M.TUFF);box(p.p().x()-1,81,p.p().z()-1,p.p().x()+1,84,p.p().z()+1,M.AIR);}
        for(var p:List.of(URN_WEST,URN_EAST)){pane(p.x(),p.z(),2,2,80,M.DARK_PRISMARINE);set(p.x(),80,p.z(),M.GOLD_BLOCK);}
    }
    /** New York blocks are contiguous street walls with traversable gaps, not isolated shoeboxes. */
    private void districtFabric(){
        // Victorian masonry along the diagonal approaches to both bases. Avoid the military lanes.
        for(int s:new int[]{-1,1})for(int zSign:new int[]{-1,1}){
            for(int[] lot:new int[][]{{69,88,7,6,12},{51,91,6,8,16},{33,93,5,7,10},
                {71,74,5,5,16},{38,70,4,4,13},{28,56,4,5,12},{28,7,5,4,13},{34,54,4,5,8},
                {58,12,3,4,7},{37,14,3,5,11},{27,79,3,5,9}}){
                int x=s*lot[0],z=zSign*lot[1],w=lot[2],d=lot[3],h=lot[4];
                // Lanes bend on approach: leave at least six blocks clearance.
                boolean hits=false;
                for(int zz=z-d-1;zz<=z+d+1;zz++)for(Lane l:Lane.values())if(Math.abs(x-l.x(zz))<w+6)hits=true;
                if(hits||s>0&&lot[0]==58)continue;
                M facade=s<0?(zSign<0?M.SMOOTH_SANDSTONE:M.BRICKS):(zSign<0?M.RED_NETHER_BRICKS:M.BROWN_TERRACOTTA);
                M trim=s<0?M.SMOOTH_STONE:M.CUT_SANDSTONE;
                building(x,z,w,d,h,facade,trim,s<0?M.CYAN_STAINED_GLASS:M.ORANGE_STAINED_GLASS);
                // Rim windows, corner chimney and roof water tank with iron legs.
                for(int xx:new int[]{-w+1,w-1})column(x+xx,82+h,z+d-1,3,M.BRICKS);
                if(h>=14){column(x,82+h,z,3,M.IRON_BARS);pane(x,z,1,1,85+h,M.SPRUCE_PLANKS);pane(x,z,1,1,86+h,M.DARK_OAK_PLANKS);set(x,87+h,z,M.CUT_COPPER);}
                // Door lintels and sidewalk, without sealing internal passages.
                box(x-1,84,z-d-1,x+1,84,z-d-1,trim);
                box(x-w,80,z-d-1,x+w,80,z-d-1,M.SMOOTH_STONE);
            }
            // Roof-level skybridges crossing side streets. Street stays open beneath.
            int bk=s*28,bz=zSign*50;
            box(bk-2,90,bz-5,bk+2,90,bz+5,M.CUT_COPPER);
            for(int xx:new int[]{bk-2,bk+2})box(xx,91,bz-5,xx,91,bz+5,M.IRON_BARS);
            for(int zz:new int[]{bz-5,bz+5})column(bk+2,81,zz,9,M.POLISHED_ANDESITE);
            // Freight crates / newspaper kiosks / playable waist-high cover pockets (never block lane center).
            for(int k=0;k<4;k++){
                int z=zSign*(11+k*13),x=s*(30+(k%2)*7);
                pane(x,z,1,1,81,M.SPRUCE_PLANKS);column(x-1,81,z-1,2,M.STRIPPED_SPRUCE_LOG);
            }
            // Access stair/landing to the overhead Broadway cross-street.
            for(int k=0;k<5;k++)box(s*8-1,81+k,zSign*(71-k),s*8+1,81+k,zSign*(71-k),M.SMOOTH_STONE);
            box(-9,85,zSign*67,9,85,zSign*67,M.POLISHED_DEEPSLATE);
        }
        // Cobblestone cross alleys/sidewalks make street decisions legible from player height.
        for(int z:new int[]{-77,-36,-3,3,36,77})for(int x=-76;x<=76;x++)if(at(x,81,z)==M.AIR){
            set(x,80,z,M.POLISHED_ANDESITE);
            if(x%7==0)set(x,80,z+1,M.SMOOTH_STONE);
        }
        for(int x:new int[]{-74,-38,-20,20,38,74})for(int z=-82;z<=82;z++)if(at(x,81,z)==M.AIR){
            set(x,80,z,M.SMOOTH_STONE);if(z%17==0&&Math.abs(z)<71&&Math.abs(x)==74)lamp(x,z,4);
        }
        // Elevated perimeter skyline silhouettes beyond the foreground buildings.
        for(int s:new int[]{-1,1})for(int k=0;k<13;k++){int z=-90+k*15,h=7+Math.floorMod(k*13+s*3,13);
            box(s<0?-79:77,81,z-3,s<0?-77:79,80+h,z+3,s<0?M.DEEPSLATE_BRICKS:M.BRICKS);
            for(int y=83;y<80+h;y+=4)for(int dz=-2;dz<=2;dz+=2)set(s*77,y,z+dz,M.ORANGE_STAINED_GLASS);
            set(s*78,81+h,z,M.CUT_COPPER);}
    }
    private void pit(int cx,int cz,int rx,int rz,int depth){
        for(int x=-rx;x<=rx;x++)for(int z=-rz;z<=rz;z++){int d=Math.min(rx-Math.abs(x),rz-Math.abs(z));
            set(cx+x,80,cz+z,M.AIR);int y=80-Math.min(depth,d*2+1);set(cx+x,y,cz+z,M.POLISHED_DEEPSLATE);
            if(x==-rx||x==rx||z==-rz||z==rz)column(cx+x,80-depth,cz+z,depth,M.DEEPSLATE_BRICKS);}
        // Two-block stairwell, exactly one block of descent per tread and 2+ blocks of clearance.
        for(int i=0;i<=depth;i++)for(int x=cx-rx+1;x<=cx-rx+2;x++){
            int z=cz-rz-1+i,y=80-i;for(int clear=y+1;clear<=80;clear++)set(x,clear,z,M.AIR);set(x,y,z,M.SMOOTH_STONE);
        }
    }
}
