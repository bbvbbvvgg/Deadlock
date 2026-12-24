package dev.deadlockmc.api;
import java.util.List;
public interface HeroCatalog {
    List<String> ids();
    WeaponProfile weapon(String heroId);
    default boolean exists(String heroId){return ids().contains(heroId);}
}
