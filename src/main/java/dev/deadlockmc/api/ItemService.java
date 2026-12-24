package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
import java.util.List;
public interface ItemService {
    boolean buy(LivingEntity actor,String itemId);
    default boolean sell(LivingEntity actor,String itemId){return false;}
    default boolean activate(LivingEntity actor,String itemId){return false;}
    default List<String> inventory(LivingEntity actor){return List.of();}
}
