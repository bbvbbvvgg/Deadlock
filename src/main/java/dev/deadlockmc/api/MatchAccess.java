package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import java.util.Collection;
import java.util.List;
/** Server-thread only. Team 0 or 1; -1 is neutral/unregistered. */
public interface MatchAccess {
    boolean active();
    boolean participant(LivingEntity entity);
    int team(LivingEntity entity);
    String hero(LivingEntity entity);
    boolean selectHero(LivingEntity entity, String id);
    int souls(LivingEntity entity);
    boolean spendSouls(LivingEntity entity, int amount);
    void addSouls(LivingEntity entity, int amount);
    default long roundId() { return 0L; }
    /** Remaining server ticks on the current hero respawn, including a dead bot awaiting replacement. */
    default long respawnTicksRemaining(LivingEntity actor) { return 0L; }
    default void refundSouls(LivingEntity entity,int amount) { addSouls(entity,amount); }
    int level(LivingEntity entity);
    default int abilityPoints(LivingEntity entity) { return 0; }
    default boolean spendAbilityPoints(LivingEntity entity, int count) { return false; }
    default boolean enemies(LivingEntity a,LivingEntity b) {
        return a != b && team(a)>=0 && team(b)>=0 && team(a)!=team(b);
    }
    default void registerBot(LivingEntity entity,int team,String heroId) {}
    default void registerNpc(LivingEntity entity,int team) {}
    default void unregisterActor(LivingEntity entity) {}
    default Collection<LivingEntity> participants() { return List.of(); }
    default long tick() { return 0L; }
    default ServerWorld world() { return null; }
    default void win(int team) {}
}
