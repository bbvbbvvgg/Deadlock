package dev.deadlockmc.combat.client;
import com.google.gson.*;
import dev.deadlockmc.combat.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;

public final class FirstPersonProps {
    private static final Identifier GRAIN=new Identifier("minecraft","textures/block/white_concrete.png");
    private record Box(float x,float y,float z,float w,float h,float d,float rx,float ry,float rz,int color,String layer){}
    private static final Map<String,List<Box>> MODELS=load();
    private static Map<String,List<Box>> load(){
        var map=new HashMap<String,List<Box>>();
        try(var r=new InputStreamReader(Objects.requireNonNull(FirstPersonProps.class.getResourceAsStream("/assets/dlcombat/viewmodels/props.json")),StandardCharsets.UTF_8)){
            for(var model:JsonParser.parseReader(r).getAsJsonObject().entrySet()){
                var boxes=new ArrayList<Box>();for(var el:model.getValue().getAsJsonArray()){
                    var a=el.getAsJsonArray();float[] f=new float[9];for(int i=0;i<9;i++)f[i]=a.get(i).getAsFloat();
                    boxes.add(new Box(f[0],f[1],f[2],f[3],f[4],f[5],f[6],f[7],f[8],Integer.parseInt(a.get(9).getAsString(),16),a.get(10).getAsString()));}
                map.put(model.getKey(),List.copyOf(boxes));
            }
        } catch(IOException e){throw new UncheckedIOException(e);}return Map.copyOf(map);
    }
    private static final int[][] P={{-1,-1,-1},{1,-1,-1},{1,1,-1},{-1,1,-1},{-1,-1,1},{1,-1,1},{1,1,1},{-1,1,1}};
    private static final int[][] Q={{0,3,2,1},{4,5,6,7},{0,4,7,3},{1,2,6,5},{3,7,6,2},{0,1,5,4}};
    private static final int[][] N={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,1,0},{0,-1,0}};
    private static final int[][] UV={{0,1},{1,1},{1,0},{0,0}};
    public static void draw(String hero,AbstractClientPlayerEntity p,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        Gun gun=WeaponCatalog.primary(hero);String id=gun.heroId();
        String key=MODELS.containsKey(id)?id:gun.styles().contains("BeamWeapon")?"generic_beam":gun.pellets()>1?"generic_scatter":
                gun.styles().contains("LongRange")?"generic_precision":gun.roundsPerSecond()<3?"generic_heavy":"generic_auto";
        int e=p.getId();float recoil=ClientCombatVisual.recoil(e,delta),reload=ClientCombatVisual.reload(e,delta),
                lightHit=ClientCombatVisual.amount(e,ClientCombatVisual.LIGHT,delta),heavy=ClientCombatVisual.amount(e,ClientCombatVisual.HEAVY,delta),
                parry=ClientCombatVisual.amount(e,ClientCombatVisual.PARRY,delta);
        float punch=(float)Math.sin(Math.max(lightHit,heavy)*Math.PI);
        float sign=(p.getMainArm()==Arm.LEFT?-1:1)*(id.equals("shiv")?-1:1);
        boolean bat=id.equals("billy")&&(lightHit>0||heavy>0);
        float walk=p.limbAnimator.getSpeed(delta)*(float)Math.sin(p.limbAnimator.getPos(delta)*.64)*.009f;
        m.push();m.translate(sign*(.30-.065*parry-.05*punch),-.25+walk-.08*reload+.055*parry,-.53+.042*recoil-.14*punch);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sign*(13+reload*24+parry*22)));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(4-recoil*4+reload*22-heavy*17));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sign*(-3+reload*32+parry*19+lightHit*17)));
        m.scale(.044f*sign,.044f,.044f);var vertex=out.getBuffer(RenderLayer.getEntityCutoutNoCull(GRAIN));
        for(var b:MODELS.get(key)){
            if((b.layer.equals("bat")&&!bat)||(b.layer.equals("gun")&&bat))continue;
            m.push();m.translate(b.x,b.y,b.z);m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(b.rz));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(b.ry));m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(b.rx));
            var pose=m.peek();int r=b.color>>16&255,g=b.color>>8&255,bl=b.color&255;
            for(int i=0;i<6;i++)for(int j=0;j<4;j++){var xyz=P[Q[i][j]];var uv=UV[j];var normal=N[i];
                vertex.vertex(pose.getPositionMatrix(),xyz[0]*b.w*.5f,xyz[1]*b.h*.5f,xyz[2]*b.d*.5f)
                    .color(r,g,bl,255).texture(uv[0],uv[1]).overlay(OverlayTexture.DEFAULT_UV).light(light)
                    .normal(pose.getNormalMatrix(),normal[0],normal[1],normal[2]).next();}
            m.pop();
        }
        m.pop();
    }
    private FirstPersonProps(){}
}
