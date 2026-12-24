package dev.deadlockmc.heroes.client;
import com.google.gson.*;
import dev.deadlockmc.heroes.ClientHeroesModule;
import dev.deadlockmc.heroes.HeroRoster;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** New cuboids, not a reskinned Steve. Bone pivots use feet as origin; authored front is -Z. */
public final class HeroMesh {
 record Part(String group,float x,float y,float z,float w,float h,float d,float rx,float ry,float rz,int rgb){}
 record Mesh(float scale,Map<String,float[]> pivots,List<Part> parts){}
 static final Map<String,Mesh> meshes=new HashMap<>();
 static final Identifier GRAIN=new Identifier("deadlockmc","textures/heroes/grain.png");
 static final float[][] N={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,1,0},{0,-1,0}};
 static final int[][] Q={{0,3,2,1},{4,5,6,7},{0,4,7,3},{1,2,6,5},{3,7,6,2},{0,1,5,4}};
 static final int[][] P={{-1,-1,-1},{1,-1,-1},{1,1,-1},{-1,1,-1},{-1,-1,1},{1,-1,1},{1,1,1},{-1,1,1}};
 static final float[][] UV={{0,1},{1,1},{1,0},{0,0}};
 static Mesh load(String id){try(var stream=Objects.requireNonNull(HeroMesh.class.getResourceAsStream("/assets/deadlockmc/heroes/"+id+".json"));var r=new InputStreamReader(stream,StandardCharsets.UTF_8)){
 var o=JsonParser.parseReader(r).getAsJsonObject();Map<String,float[]> piv=new HashMap<>();o.getAsJsonObject("pivots").entrySet().forEach(x->{var a=x.getValue().getAsJsonArray();piv.put(x.getKey(),new float[]{f(a,0),f(a,1),f(a,2)});});List<Part> parts=new ArrayList<>();for(var v:o.getAsJsonArray("boxes")){var b=v.getAsJsonArray();parts.add(new Part(b.get(0).getAsString(),f(b,1),f(b,2),f(b,3),f(b,4),f(b,5),f(b,6),f(b,7),f(b,8),f(b,9),Integer.parseInt(b.get(10).getAsString(),16)));}return new Mesh(o.get("nominalHeight").getAsFloat(),piv,List.copyOf(parts));}catch(IOException e){throw new UncheckedIOException(e);}}
 static float f(JsonArray a,int i){return a.get(i).getAsFloat();}
 static void rot(MatrixStack m,float x,float y,float z){if(z!=0)m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(z));if(y!=0)m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(y));if(x!=0)m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(x));}
 public static boolean draw(LivingEntity e,float delta,MatrixStack m,VertexConsumerProvider provider,int light){
 var client=MinecraftClient.getInstance();if(client.player==null||e.isSpectator()||e.isInvisibleTo(client.player))return false;
 String id=ClientHeroesModule.actor(e.getId());if(id==null||!HeroRoster.playable(id))return false;
 Mesh mesh=meshes.computeIfAbsent(id,HeroMesh::load);float body=MathHelper.lerpAngleDegrees(delta,e.prevBodyYaw,e.bodyYaw),head=MathHelper.wrapDegrees(MathHelper.lerpAngleDegrees(delta,e.prevHeadYaw,e.headYaw)-body);
 float step=e.limbAnimator.getPos(delta)*.70f,motion=Math.min(1,e.limbAnimator.getSpeed(delta));float swing=MathHelper.sin(step)*motion*32;
 m.push();m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-body));float k=mesh.scale/16f;m.scale(k,k,k);if(e.isSneaking())m.translate(0,-1.2,0);var out=provider.getBuffer(RenderLayer.getEntityCutoutNoCull(GRAIN));
 for(var b:mesh.parts){m.push();var p=mesh.pivots.get(b.group);m.translate(p[0],p[1],p[2]);float pitch=0,yaw=0,roll=0;switch(b.group){case "head"->{yaw=-MathHelper.clamp(head,-70,70);pitch=-MathHelper.clamp(e.getPitch(delta),-45,55);}case "arm_l"->{pitch=-swing*.65f;roll=2;}case "arm_r"->{pitch=swing*.58f;roll=-2;}case "leg_l"->pitch=swing;case "leg_r"->pitch=-swing;}rot(m,pitch,yaw,roll);m.translate(b.x-p[0],b.y-p[1],b.z-p[2]);rot(m,b.rx,b.ry,b.rz);
 int r=(b.rgb>>16)&255,g=(b.rgb>>8)&255,bl=b.rgb&255;var entry=m.peek();for(int face=0;face<6;face++)for(int j=0;j<4;j++){var xyz=P[Q[face][j]];var uv=UV[j];var n=N[face];out.vertex(entry.getPositionMatrix(),xyz[0]*b.w*.5f,xyz[1]*b.h*.5f,xyz[2]*b.d*.5f).color(r,g,bl,255).texture(uv[0],uv[1]).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry.getNormalMatrix(),n[0],n[1],n[2]).next();}m.pop();}
 m.pop();return true;
 }
 private HeroMesh(){}
}
