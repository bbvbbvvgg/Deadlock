package dev.deadlockmc.movement.client;

import dev.deadlockmc.api.ClientState;
import dev.deadlockmc.api.ClientAim;
import dev.deadlockmc.movement.MovementIds;
import dev.deadlockmc.movement.physics.TraversalPose;
import java.util.HashMap;
import java.util.Map;
import dev.deadlockmc.movement.physics.MoveInput;
import dev.deadlockmc.movement.physics.MovementState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public final class MovementClient {
    private MovementClient(){}
    private static KeyBinding dash,boost;
    private static net.minecraft.client.world.ClientWorld lastWorld;
    private static boolean enabled;
    private static final Map<Integer,PoseSample> poses=new HashMap<>();
    private record PoseSample(TraversalPose pose,long t) {}
    public static TraversalPose pose(int entity){
        var world=MinecraftClient.getInstance().world;var p=poses.get(entity);
        return p==null||world==null||world.getTime()<p.t()||world.getTime()-p.t()>22?TraversalPose.STAND:p.pose();
    }
    private static Perspective previous;
    private static MoveInput sent=MoveInput.NONE; private static int ticker,actionTicks;
    private static MovementState.Display state=new MovementState.Display(MovementState.Mode.NORMAL,300,3,0,MovementState.Action.NONE,false);
    private static MovementState.Action cue=MovementState.Action.NONE;
    public static void initClient(){
        ProjectedAim.init();
        dash=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.deadlockmc.dash",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_LEFT_ALT,"key.categories.deadlockmc.movement"));
        boost=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.deadlockmc.zip_boost",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_UNKNOWN,"key.categories.deadlockmc.movement"));
        ClientPlayNetworking.registerGlobalReceiver(MovementIds.STATE,(mc,handler,buf,reply)->{
            int mode=buf.readUnsignedByte(),charge=buf.readUnsignedShort(),cap=buf.readUnsignedByte(),cd=buf.readVarInt(),a=buf.readUnsignedByte();boolean jumpWindow=buf.readBoolean();
            if(mode>=MovementState.Mode.values().length||a>=MovementState.Action.values().length||cap<1||cap>12||charge>cap*100||cd<0||cd>3000)return;
            var d=new MovementState.Display(MovementState.Mode.values()[mode],charge,cap,cd,MovementState.Action.values()[a],jumpWindow);
            mc.execute(()->{state=d;if(d.action()!=MovementState.Action.NONE){cue=d.action();actionTicks=12;}});
        });
        ClientPlayNetworking.registerGlobalReceiver(MovementIds.POSE,(mc,handler,buf,reply)->{
            int id=buf.readVarInt(),pose=buf.readUnsignedByte();if(pose>=TraversalPose.values().length)return;
            mc.execute(()->{if(mc.world==null)return;
                if(pose==0)poses.remove(id);else if(poses.size()<128||poses.containsKey(id))poses.put(id,new PoseSample(TraversalPose.values()[pose],mc.world.getTime()));
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(MovementClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->reset(mc));
        HudRenderCallback.EVENT.register((ctx,delta)->draw(ctx,MinecraftClient.getInstance()));
    }
    private static void reset(MinecraftClient mc){
        poses.clear();lastWorld=null;
        // A player who deliberately switched camera afterwards gets to keep their choice.
        if(enabled&&previous!=null&&mc.options.getPerspective()==Perspective.THIRD_PERSON_BACK)mc.options.setPerspective(previous);
        ClientAim.reset();enabled=false;previous=null;sent=MoveInput.NONE;cue=MovementState.Action.NONE;actionTicks=0;
        state=new MovementState.Display(MovementState.Mode.NORMAL,300,3,0,MovementState.Action.NONE,false);
    }
    public static boolean shoulderView(){return enabled&&MinecraftClient.getInstance().options.getPerspective()==Perspective.THIRD_PERSON_BACK;}
    private static void tick(MinecraftClient mc){
        if(mc.world!=lastWorld){poses.clear();lastWorld=mc.world;}
        if(mc.world!=null&&mc.world.getTime()%20==0)poses.values().removeIf(p->mc.world.getTime()-p.t()>22);
        // Preserve very short clicks even when key-up lands before the next 20 Hz sample.
        boolean tappedDash=false,tappedBoost=false;
        while(dash.wasPressed())tappedDash=true;
        while(boost.wasPressed())tappedBoost=true;
        var game=ClientState.get();
        boolean playing=mc.player!=null&&mc.world!=null&&game.active()&&game.participating();
        if(!playing){if(enabled)reset(mc);return;}
        if(!enabled){enabled=true;previous=mc.options.getPerspective();mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);ticker=0;}
        if(actionTicks>0)actionTicks--;
        int keys=0,f=0,s=0;
        if(mc.currentScreen==null&&mc.isWindowFocused()&&mc.player.isAlive()){
            if(dash.isPressed()||tappedDash)keys|=MoveInput.DASH;
            if(mc.options.jumpKey.isPressed())keys|=MoveInput.JUMP|MoveInput.GRAB;
            if(mc.options.sneakKey.isPressed())keys|=MoveInput.CROUCH;
            if(tappedBoost||boost.isPressed()||(state.mode()==MovementState.Mode.RAIL&&mc.options.sprintKey.isPressed()))keys|=MoveInput.BOOST;
            f=(mc.options.forwardKey.isPressed()?1:0)-(mc.options.backKey.isPressed()?1:0);
            s=(mc.options.leftKey.isPressed()?1:0)-(mc.options.rightKey.isPressed()?1:0);
        }
        var input=new MoveInput(keys,f,s);ticker++;
        if((!input.equals(sent)||ticker%3==0)&&ClientPlayNetworking.canSend(MovementIds.INPUT)){
            var b=PacketByteBufs.create();b.writeByte(keys);b.writeByte(f);b.writeByte(s);
            ClientPlayNetworking.send(MovementIds.INPUT,b);sent=input;
        }
    }
    private static void draw(DrawContext ctx,MinecraftClient mc){
        if(!enabled||mc.player==null||mc.options.hudHidden||mc.currentScreen!=null)return;
        int w=mc.getWindow().getScaledWidth(),h=mc.getWindow().getScaledHeight();
        int cx=Math.round(w*ClientAim.x()),cy=Math.round(h*ClientAim.y());
        if(shoulderView()){
            ctx.fill(cx-1,cy-2,cx+2,cy+3,0xe0303438);
            ctx.fill(cx-2,cy-1,cx+3,cy+2,0xe0303438);
            ctx.fill(cx,cy-1,cx+1,cy+2,0xffdcffeb);
            ctx.fill(cx-1,cy,cx+2,cy+1,0xffdcffeb);
        }
        int cap=state.capacity(),sw=6,gap=2,total=cap*(sw+gap)-gap,x=(w-total)/2,y=h/2+19;
        for(int i=0;i<cap;i++){
            int left=x+i*(sw+gap),v=Math.max(0,Math.min(100,state.charge100()-100*i));
            ctx.fill(left-1,y-1,left+sw+1,y+3,0xb016161a);
            ctx.fill(left,y,left+sw,y+2,0xec454849);
            if(v>0)ctx.fill(left,y,left+(sw*v+99)/100,y+2,state.jumpWindow()?0xffa8ebff:v==100?0xff9adabb:0xffe5b15a);
        }
        String text=switch(state.mode()){
            case RAIL -> state.boostCooldown()==0?(boost.isUnbound()?mc.options.sprintKey:boost).getBoundKeyLocalizedText().getString()+" · boost":"zip · "+((state.boostCooldown()+19)/20)+"s";
            case SLIDE -> "slide";default -> "";
        };
        if(state.jumpWindow()){
            ctx.fill(x-4,y,x-2,y+2,0xffa8ebff);ctx.fill(x+total+2,y,x+total+4,y+2,0xffa8ebff);
        }
        if(actionTicks>0&&cue==MovementState.Action.NO_STAMINA)text="×";
        if(!text.isEmpty())ctx.drawCenteredTextWithShadow(mc.textRenderer,text,w/2,y+5,0xffd5e8df);
    }
}
