package dev.deadlockmc;

import dev.deadlockmc.api.*;
import dev.deadlockmc.platform.*;
import net.fabricmc.api.ModInitializer;

public final class DeadlockMod implements ModInitializer {
    public static final String ID="deadlockmc";
    @Override public void onInitialize(){
        ArenaServer game=new ArenaServer();Services.register(MatchAccess.class,game);
        game.install();Modules.server(game);
    }
}
