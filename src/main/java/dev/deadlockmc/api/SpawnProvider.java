package dev.deadlockmc.api;
import net.minecraft.util.math.BlockPos;
public interface SpawnProvider {
    BlockPos spawn(int team);
}
