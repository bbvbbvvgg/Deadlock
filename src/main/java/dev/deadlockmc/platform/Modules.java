package dev.deadlockmc.platform;

import dev.deadlockmc.api.MatchAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Integrator can omit a feature jar/source tree; a present but broken module fails loudly. */
public final class Modules {
    private static final Logger LOG=LoggerFactory.getLogger("deadlockmc");
    private Modules() {}
    private static final String[] SERVER={
        "dev.deadlockmc.combat.CombatModule","dev.deadlockmc.movement.MovementModule",
        "dev.deadlockmc.heroes.HeroesModule","dev.deadlockmc.items.ItemsModule","dev.deadlockmc.world.WorldModule"};
    private static final String[] CLIENT={
        "dev.deadlockmc.combat.ClientCombatModule","dev.deadlockmc.movement.client.MovementClient",
        "dev.deadlockmc.heroes.ClientHeroesModule","dev.deadlockmc.items.ClientItemsModule"};
    public static void server(MatchAccess access){for(String name:SERVER)load(name,"initServer",new Class<?>[]{MatchAccess.class},access);}
    public static void client(){for(String name:CLIENT)load(name,"initClient",new Class<?>[0]);}
    private static void load(String className,String method,Class<?>[] sig,Object... args) {
        Class<?> c;try {c=Class.forName(className);}catch(ClassNotFoundException absent){LOG.info("Optional subsystem absent: {}",className);return;}
        try { c.getMethod(method,sig).invoke(null,args); LOG.info("Registered {}",className); }
        catch(ReflectiveOperationException failure){throw new IllegalStateException("Installed subsystem failed to register: "+className+"."+method,failure);}
    }
}
