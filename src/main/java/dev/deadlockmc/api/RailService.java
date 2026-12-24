package dev.deadlockmc.api;
import net.minecraft.server.world.ServerWorld;
public interface RailService {
    void registerRail(ServerWorld world,String id,int team,double[][] points);
    void clearRails(ServerWorld world);
}
