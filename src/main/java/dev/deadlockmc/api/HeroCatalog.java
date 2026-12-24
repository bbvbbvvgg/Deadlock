package dev.deadlockmc.api;
import java.util.List;
public interface HeroCatalog {
    List<String> ids();
    WeaponProfile weapon(String heroId);
    /** Minecraft HP; source-game health divided by 40. */
    default double health(String heroId) { return 20.0; }
    default double stamina(String heroId) { return 3.0; }
    default boolean exists(String heroId){return ids().contains(heroId);}
}
