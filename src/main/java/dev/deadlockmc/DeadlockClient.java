package dev.deadlockmc;

import dev.deadlockmc.api.ClientState;
import dev.deadlockmc.platform.ModsWire;
import dev.deadlockmc.platform.Modules;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.*;

public final class DeadlockClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ModsWire.SNAPSHOT,(client,handler,buf,reply)->{
            ClientState.Snapshot s=new ClientState.Snapshot(buf.readBoolean(),buf.readBoolean(),buf.readInt(),buf.readString(48),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarLong());
            client.execute(()->ClientState.update(s));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->ClientState.reset());
        dev.deadlockmc.platform.client.LobbyClient.init();
        dev.deadlockmc.platform.client.MatchHud.init();
        Modules.client();
    }
}
