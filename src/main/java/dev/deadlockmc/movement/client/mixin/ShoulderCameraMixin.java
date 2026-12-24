package dev.deadlockmc.movement.client.mixin;

import dev.deadlockmc.movement.client.MovementClient;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class ShoulderCameraMixin {
    @Shadow public abstract Vec3d getPos();
    @Shadow public abstract float getYaw();
    @Shadow protected abstract void setPos(double x,double y,double z);
    @Inject(method="update",at=@At("TAIL"))
    private void deadlockmc$shoulder(BlockView world,Entity focus,boolean thirdPerson,boolean inverse,float dt,CallbackInfo ci){
        if(!thirdPerson||inverse||!MovementClient.shoulderView())return;
        double yaw=Math.toRadians(getYaw());Vec3d base=getPos();
        Vec3d side=new Vec3d(-Math.cos(yaw)*.54,.12,-Math.sin(yaw)*.54);
        double fraction=1;
        // A short swept near-plane, after vanilla's backwards clipping, avoids peeking through a wall/corner.
        for(int a=-1;a<=1;a+=2)for(int b=-1;b<=1;b+=2)for(int c=-1;c<=1;c+=2){
            Vec3d from=base.add(a*.085,b*.085,c*.085),to=from.add(side);
            var hit=world.raycast(new RaycastContext(from,to,RaycastContext.ShapeType.VISUAL,RaycastContext.FluidHandling.NONE,focus));
            if(hit.getType()==HitResult.Type.BLOCK)fraction=Math.min(fraction,Math.max(0,(from.distanceTo(hit.getPos())-.035)/side.length()));
        }
        Vec3d result=base.add(side.multiply(fraction));setPos(result.x,result.y,result.z);
    }
}
