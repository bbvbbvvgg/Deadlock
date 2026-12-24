package dev.deadlockmc.movement.client;

import dev.deadlockmc.api.ClientAim;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector4f;

/** Project the unspread eye-ray's first solid surface or hittable actor using the actual world matrices. */
@Environment(EnvType.CLIENT)
final class ProjectedAim {
    private ProjectedAim(){}
    static void init(){
        WorldRenderEvents.START.register(ctx->{
            var client=MinecraftClient.getInstance();var p=client.player;
            if(p==null||client.world==null||!MovementClient.shoulderView()){ClientAim.reset();return;}
            float dt=ctx.tickDelta();Vec3d origin=p.getCameraPosVec(dt),dir=p.getRotationVec(dt);double reach=112;
            Vec3d end=origin.add(dir.multiply(reach));
            var block=client.world.raycast(new RaycastContext(origin,end,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p));
            Vec3d target=block.getType()==HitResult.Type.MISS?end:block.getPos();
            var hit=ProjectileUtil.raycast(p,origin,target,p.getBoundingBox().stretch(target.subtract(origin)).expand(.8),
                    e->e instanceof LivingEntity&&e!=p&&!e.isSpectator()&&e.isAlive()&&e.canHit()&&!p.isTeammate(e),
                    origin.squaredDistanceTo(target));
            if(hit!=null)target=hit.getPos();
            Vec3d rel=target.subtract(ctx.camera().getPos());
            Vector4f clip=new Vector4f((float)rel.x,(float)rel.y,(float)rel.z,1);
            ctx.matrixStack().peek().getPositionMatrix().transform(clip);
            ctx.projectionMatrix().transform(clip);
            if(clip.w<=.001f||!Float.isFinite(clip.w)){ClientAim.reset();return;}
            ClientAim.set(.5f+.5f*clip.x/clip.w,.5f-.5f*clip.y/clip.w);
        });
    }
}
