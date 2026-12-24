package dev.deadlockmc.movement;

import dev.deadlockmc.movement.physics.MoveInput;
import dev.deadlockmc.movement.physics.MovementState;
import dev.deadlockmc.movement.physics.V3;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChainBlock;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

/** Small, collision-checked ledge assist and climbable vertical chains. Applies forces; never teleports through a wall. */
final class TerrainTraversal {
    record Assist(V3 impulse,MovementState.Action action){}
    private Vec3d landing;private int expiry,availableAt;private boolean climbing;
    boolean climbing(){return climbing;} boolean mantling(){return landing!=null;}
    void reset(){landing=null;climbing=false;}
    Assist visit(ServerPlayerEntity p,MoveInput in,boolean disabled){
        int now=p.age;
        if(disabled||!in.held(MoveInput.JUMP)||p.isTouchingWater()){reset();return null;}
        Vec3d rope=rope(p);
        if(rope!=null){
            boolean first=!climbing;climbing=true;landing=null;
            // Keep a gentle grip; no gravity toggle and no forced player pose survives a released key.
            double dx=rope.x-p.getX(),dz=rope.z-p.getZ();
            Vec3d v=new Vec3d(dx*.12,in.held(MoveInput.CROUCH)?-.17:.215,dz*.12);
            if(!p.getWorld().isSpaceEmpty(p,p.getBoundingBox().offset(v).contract(.025,.01,.025)))
                v=p.getWorld().isSpaceEmpty(p,p.getBoundingBox().offset(0,v.y,0).contract(.025,.01,.025))?new Vec3d(0,v.y,0):Vec3d.ZERO;
            return new Assist(new V3(v.x,v.y,v.z), first?MovementState.Action.ROPE:MovementState.Action.NONE);
        }
        climbing=false;
        if(in.forward()<1||in.held(MoveInput.CROUCH)){landing=null;return null;}
        boolean start=false;
        if(landing==null&&now>=availableAt&&p.getVelocity().y>-.55){
            V3 wish=V3.wish(p.getYaw(),in.forward(),in.strafe());
            landing=ledge(p,new Vec3d(wish.x(),0,wish.z()));expiry=now+11;start=landing!=null;
        }
        if(landing==null)return null;
        Vec3d delta=landing.subtract(p.getPos());double h=Math.hypot(delta.x,delta.z);
        if(now>expiry||h>1.3||delta.y<-.4||(h<.18&&delta.y<.14)){
            landing=null;availableAt=now+7;return null;
        }
        double vertical=delta.y>.09?Math.min(.37,Math.max(.15,delta.y*.69)):.045;
        double horizontal=delta.y>.14?.018:Math.min(.29,h);
        Vec3d v=new Vec3d(h>.001?delta.x/h*horizontal:0,vertical,h>.001?delta.z/h*horizontal:0);
        if(!p.getWorld().isSpaceEmpty(p,p.getBoundingBox().offset(v).contract(.018,.012,.018))){
            landing=null;availableAt=now+7;return null;
        }
        return new Assist(new V3(v.x,v.y,v.z),start?MovementState.Action.MANTLE:MovementState.Action.NONE);
    }
    private static Vec3d ledge(ServerPlayerEntity p,Vec3d dir){
        var world=p.getServerWorld();Box body=p.getBoundingBox();
        if(world.isSpaceEmpty(p,body.contract(.025,.12,.025).offset(dir.multiply(.30))))return null;
        Vec3d front=p.getPos().add(dir.multiply(.66));
        var hit=world.raycast(new RaycastContext(front.add(0,1.77,0),front.add(0,.35,0),
            RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p));
        if(hit.getType()!=HitResult.Type.BLOCK||hit.getSide()!=Direction.UP)return null;
        Vec3d landing=new Vec3d(front.x,hit.getPos().y+.025,front.z);Vec3d d=landing.subtract(p.getPos());
        if(d.y<.36||d.y>1.76)return null;
        // Two separate legs: rise clear of the lip, then move onto the flat supported surface.
        for(int i=1;i<=8;i++)if(!world.isSpaceEmpty(p,body.offset(0,d.y*i/8,0).contract(.022,.012,.022)))return null;
        for(int i=1;i<=4;i++)if(!world.isSpaceEmpty(p,body.offset(d.x*i/4,d.y,d.z*i/4).contract(.022,.012,.022)))return null;
        return landing;
    }
    private static Vec3d rope(ServerPlayerEntity p){
        Vec3d hand=p.getPos().add(0,1.17,0);BlockPos center=BlockPos.ofFloored(hand);
        Vec3d nearest=null;double best=.78*.78;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            BlockPos pos=center.add(x,0,z);var state=p.getWorld().getBlockState(pos);
            if(!state.isOf(Blocks.CHAIN)||state.get(ChainBlock.AXIS)!=Direction.Axis.Y)continue;
            double dx=pos.getX()+.5-hand.x,dz=pos.getZ()+.5-hand.z,d=dx*dx+dz*dz;
            if(d<=best){best=d;nearest=new Vec3d(pos.getX()+.5,hand.y,pos.getZ()+.5);}
        }
        return nearest;
    }
}
