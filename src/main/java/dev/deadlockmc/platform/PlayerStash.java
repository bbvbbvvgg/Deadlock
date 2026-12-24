package dev.deadlockmc.platform;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.nbt.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.GameMode;

/** Never publish this NBT. It belongs to the local game save and restores the player's survival inventory. */
final class PlayerStash {
    private PlayerStash() {}
    static NbtCompound capture(ServerPlayerEntity p) {
        NbtCompound n=new NbtCompound(); n.put("items",p.getInventory().writeNbt(new NbtList()));n.putInt("slot",p.getInventory().selectedSlot);
        n.putString("mode",p.interactionManager.getGameMode().getName());n.putFloat("health",p.getHealth());n.putFloat("absorption",p.getAbsorptionAmount());
        n.putInt("xp",p.totalExperience);n.putInt("level",p.experienceLevel);n.putFloat("bar",p.experienceProgress);n.putInt("fire",p.getFireTicks());
        NbtCompound hunger=new NbtCompound();p.getHungerManager().writeNbt(hunger);n.put("hunger",hunger);
        NbtList buffs=new NbtList();for(var s:p.getStatusEffects())buffs.add(s.writeNbt(new NbtCompound()));n.put("effects",buffs);
        return n;
    }
    static void enter(ServerPlayerEntity p) {
        p.closeHandledScreen();p.getInventory().clear();p.getInventory().selectedSlot=0;p.clearStatusEffects();p.setAbsorptionAmount(0);
        p.totalExperience=0;p.setExperienceLevel(0);p.setExperiencePoints(0);p.setOnFire(false);p.setFireTicks(0);p.fallDistance=0;
        p.getHungerManager().setFoodLevel(20);p.getHungerManager().setSaturationLevel(5);p.changeGameMode(GameMode.ADVENTURE);
        p.setHealth(p.getMaxHealth());p.currentScreenHandler.sendContentUpdates();
    }
    static void restore(ServerPlayerEntity p,NbtCompound n) {
        p.closeHandledScreen();p.changeGameMode(GameMode.byName(n.getString("mode"),GameMode.SURVIVAL));
        p.getInventory().clear();p.getInventory().readNbt(n.getList("items",NbtElement.COMPOUND_TYPE));p.getInventory().selectedSlot=Math.max(0,Math.min(8,n.getInt("slot")));
        p.clearStatusEffects();NbtList buffs=n.getList("effects",NbtElement.COMPOUND_TYPE);for(int i=0;i<buffs.size();i++){var effect=StatusEffectInstance.fromNbt(buffs.getCompound(i));if(effect!=null)p.addStatusEffect(effect);}
        p.getHungerManager().readNbt(n.getCompound("hunger"));p.totalExperience=n.getInt("xp");p.setExperienceLevel(n.getInt("level"));
        p.setExperiencePoints(Math.round(n.getFloat("bar")*p.getNextLevelExperience()));p.setHealth(Math.max(1,Math.min(p.getMaxHealth(),n.getFloat("health"))));
        p.setAbsorptionAmount(n.getFloat("absorption"));p.setFireTicks(n.getInt("fire"));p.fallDistance=0;
        p.currentScreenHandler.sendContentUpdates();p.sendAbilitiesUpdate();
    }
}
