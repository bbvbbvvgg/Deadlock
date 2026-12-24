package dev.deadlockmc.movement.client.mixin;

import dev.deadlockmc.movement.client.MovementClient;

import dev.deadlockmc.movement.physics.TraversalPose;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityModel.class)
abstract class PlayerTraversalPoseMixin {
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void deadlockmc$pose(LivingEntity e,float limb,float amt,float age,float yaw,float pitch,CallbackInfo ci){
        TraversalPose pose=MovementClient.pose(e.getId());if(pose==TraversalPose.STAND||!e.isAlive()||e.hasVehicle())return;
        var model=(PlayerEntityModel<?>)(Object)this;
        var off=e.getMainArm()==Arm.RIGHT?model.leftArm:model.rightArm;
        // These angles are all recalculated by vanilla before every pose; keep the aiming arm and head free.
        switch(pose){
            case DASH->{model.body.pitch+=.22f;model.rightLeg.pitch=-.62f;model.leftLeg.pitch=.48f;off.pitch=.32f;}
            case SLIDE->{model.body.pitch=-.21f;model.leftLeg.pitch=-1.24f;model.rightLeg.pitch=-.87f;off.pitch=.35f;}
            case ZIP->{off.pitch=-2.83f;model.leftLeg.pitch=-.28f;model.rightLeg.pitch=.19f;model.body.pitch=-.10f;}
            case CLIMB->{float wave=(float)Math.sin(age*.48);model.leftArm.pitch=-2.08f+.55f*wave;model.rightArm.pitch=-2.08f-.55f*wave;
                model.leftLeg.pitch=-.5f-.39f*wave;model.rightLeg.pitch=-.5f+.39f*wave;}
            case MANTLE->{model.leftArm.pitch=-1.86f;model.rightArm.pitch=-1.80f;model.body.pitch=.30f;model.leftLeg.pitch=-.86f;}
            default->{}
        }
        model.jacket.copyTransform(model.body);model.leftSleeve.copyTransform(model.leftArm);model.rightSleeve.copyTransform(model.rightArm);
        model.leftPants.copyTransform(model.leftLeg);model.rightPants.copyTransform(model.rightLeg);
    }
}
