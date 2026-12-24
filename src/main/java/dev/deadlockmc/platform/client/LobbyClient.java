package dev.deadlockmc.platform.client;

import dev.deadlockmc.platform.ModsWire;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import java.util.*;

public final class LobbyClient {
    private LobbyClient(){}
    public static void init() {
        KeyBinding lobby=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.deadlockmc.platform.lobby", InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_F6,"category.deadlockmc.platform"));
        ClientTickEvents.END_CLIENT_TICK.register(client->{while(lobby.wasPressed())if(client.currentScreen==null && client.getNetworkHandler()!=null)client.getNetworkHandler().sendChatCommand("deadlock");});
        ClientPlayNetworking.registerGlobalReceiver(ModsWire.LOBBY,(client,handler,b,reply)->{
            int count=b.readVarInt();if(count<0 || count>128)return;
            List<String> heroes=new ArrayList<>();for(int i=0;i<count;i++){String id=b.readString(48);if(id.matches("[a-z][a-z0-9_]{0,47}")&&!heroes.contains(id))heroes.add(id);}
            boolean arena=b.readBoolean(),active=b.readBoolean();int next=b.readInt();client.execute(()->client.setScreen(new DraftScreen(heroes,arena,active,next)));
        });
    }
}
