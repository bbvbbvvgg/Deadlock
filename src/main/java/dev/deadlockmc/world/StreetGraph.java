package dev.deadlockmc.world;
import static dev.deadlockmc.world.CityLayout.*;
import java.util.*;
/** Collision-aware BFS over the authored street plane; the grid, not a homing teleport, drives rotations. */
public final class StreetGraph {
    private static final int COLS=2*W+1,ROWS=2*D+1,CELLS=COLS*ROWS;
    private static final int[] DX={1,0,-1,0}, DZ={0,1,0,-1};
    private final boolean[] pass=new boolean[CELLS];private final int[] depth=new int[CELLS],prev=new int[CELLS],queue=new int[CELLS];
    private int stamp=0;
    public StreetGraph(CityBlocks city){for(int z=-D;z<=D;z++)for(int x=-W;x<=W;x++)
        pass[id(x,z)]=city.at(x,80,z)!=CityBlocks.M.AIR&&city.at(x,81,z)==CityBlocks.M.AIR&&city.at(x,82,z)==CityBlocks.M.AIR;}
    private static int id(int x,int z){return (z+D)*COLS+x+W;}
    private static int x(int i){return i%COLS-W;}private static int z(int i){return i/COLS-D;}
    private int near(int x,int z){
        for(int r=0;r<=7;r++)for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++)if(Math.max(Math.abs(dx),Math.abs(dz))==r&&inside(x+dx,z+dz)&&pass[id(x+dx,z+dz)])return id(x+dx,z+dz);
        return -1;
    }
    public List<Point> path(int sx,int sz,int tx,int tz){
        int start=near(sx,sz),goal=near(tx,tz);if(start<0||goal<0)return List.of();
        if(++stamp==0){Arrays.fill(depth,0);stamp=1;}
        int head=0,tail=0;queue[tail++]=start;depth[start]=stamp;prev[start]=-1;
        while(head<tail&&depth[goal]!=stamp){int at=queue[head++];int X=x(at),Z=z(at);
            for(int d=0;d<4;d++){int xx=X+DX[d],zz=Z+DZ[d];if(!inside(xx,zz))continue;int j=id(xx,zz);
                if(!pass[j]||depth[j]==stamp)continue;depth[j]=stamp;prev[j]=at;queue[tail++]=j;}}
        if(depth[goal]!=stamp)return List.of();var corners=new ArrayList<Point>();int i=goal,dir=-1;
        corners.add(new Point(x(i),FLOOR+1,z(i)));
        while(prev[i]>=0){int next=prev[i],delta=i-next;if(dir!=-1&&dir!=delta)corners.add(new Point(x(i),FLOOR+1,z(i)));dir=delta;i=next;}
        Collections.reverse(corners);return corners;
    }
}
