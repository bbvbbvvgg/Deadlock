package dev.deadlockmc.api;
import net.minecraft.server.world.ServerWorld;
public interface WorldHooks {
    void onMatchStart(ServerWorld world);
    void onMatchStop(ServerWorld world);
}
