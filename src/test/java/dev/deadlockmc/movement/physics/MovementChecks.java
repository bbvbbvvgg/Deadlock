package dev.deadlockmc.movement.physics;

import java.util.*;

public final class MovementChecks {
    private static int checks;
    private static final MovementState.Tuning T=MovementState.Tuning.DEFAULT;
    static final V3 P=V3.ZERO,EAST=new V3(1,0,0),WEST=new V3(-1,0,0);
    static MoveInput in(int bits){return new MoveInput(bits,1,0);}
    static MovementState.Surface surface(boolean ground){return ctx(ground,0,V3.ZERO,0);}
    static MovementState.Surface ctx(boolean ground,double speed,V3 wall,double downhill){
        return new MovementState.Surface(P,new V3(0,0,speed),0,ground,wall,downhill,false,false,speed,0);}
    static void yes(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    static void approx(double a,double b,String name){yes(Math.abs(a-b)<.00001,name+" "+a+" != "+b);}
    static MovementState.Result step(MovementState m,int k,boolean g){return m.step(in(k),surface(g),T,List.of());}
    static void throwsIAE(Runnable fn,String name){try {fn.run();throw new AssertionError(name);}catch(IllegalArgumentException ex){checks++;}}
    static int runAll(){
        checks=0;
        approx(V3.wish(0,1,1).length(),1,"no diagonal speed gain");
        yes(V3.wish(90,1,0).x()<-.99,"world yaw left");yes(V3.wish(0,0,1).x()>.99,"left");
        throwsIAE(()->new MoveInput(32,0,0),"unknown action bits");throwsIAE(()->new MoveInput(0,2,0),"axis not signed unit");
        throwsIAE(()->new V3(Double.NaN,0,0),"finite positions");
        var m=new MovementState();
        var d=step(m,MoveInput.DASH,true);yes(d.action()==MovementState.Action.DASH,"ground dash starts");
        approx(d.impulse().horizontal(),T.profile().dashStep(0,false,1),"profile dash speed");yes(m.display(d.action()).charge100()==200,"one pip");
        for(int i=1;i<Math.max(3,(int)Math.floor(T.profile().dashTicks(false)*.36));i++)step(m,0,true);
        var dj=step(m,MoveInput.JUMP,true);yes(dj.action()==MovementState.Action.DASH_JUMP,"timed dash jump");
        yes(dj.impulse().y()>.5&&dj.impulse().horizontal()>.85,"launch stronger than dash");
        yes(m.display(dj.action()).charge100()==100,"dash jump costs one more pip");
        var a=new MovementState();
        step(a,0,true);step(a,MoveInput.JUMP,true);
        for(int i=0;i<4;i++)step(a,0,false);
        yes(step(a,MoveInput.JUMP,false).action()==MovementState.Action.AIR_JUMP,"air jumps after ordinary jump");
        step(a,0,false);yes(step(a,MoveInput.JUMP,false).action()!=MovementState.Action.AIR_JUMP,"cannot fly by pressing jump repeatedly");
        step(a,0,true);step(a,0,false);step(a,0,false);step(a,0,false);
        yes(step(a,MoveInput.JUMP,false).action()==MovementState.Action.AIR_JUMP,"ground contact resets jump");
        var only=new MovementState(new MovementState.Tuning(1,100,1,1));
        only.step(in(MoveInput.DASH),surface(false),new MovementState.Tuning(1,100,1,1),List.of());
        for(int i=0;i<18;i++)only.step(in(0),surface(true),new MovementState.Tuning(1,100,1,1),List.of());
        yes(only.step(in(MoveInput.DASH),surface(true),new MovementState.Tuning(1,100,1,1),List.of()).action()==MovementState.Action.NO_STAMINA,"no stamina veto");
        for(int i=0;i<110;i++)only.step(in(0),surface(true),new MovementState.Tuning(1,100,1,1),List.of());
        yes(only.display(MovementState.Action.NONE).charge100()==100,"regen clamps at capacity");
        var w=new MovementState();
        var w1=w.step(new MoveInput(MoveInput.JUMP,0,1),ctx(false,0,EAST,0),T,List.of());
        yes(w1.action()==MovementState.Action.WALL_JUMP&&w1.impulse().x()>.4,"wall kick away from contact");
        yes(w.display(w1.action()).charge100()==300,"first wall jump free");
        for(int i=0;i<6;i++)step(w,0,false);
        var w2=w.step(new MoveInput(MoveInput.JUMP,0,-1),ctx(false,0,WEST,0),T,List.of());
        yes(w2.action()==MovementState.Action.WALL_JUMP&&w2.impulse().x()<-.4,"alternating wall kick");
        yes(w.display(w2.action()).charge100()==250,"next wall costs half pip");
        var slide=new MovementState();
        yes(slide.step(in(MoveInput.CROUCH),surface(true),T,List.of()).action()!=MovementState.Action.SLIDE_START,"cannot slide from standstill on flat");
        yes(slide.step(in(MoveInput.CROUCH),ctx(true,.36,V3.ZERO,0),T,List.of()).action()==MovementState.Action.SLIDE_START,"speed grants slide");
        yes(slide.sliding(),"ammo contract true while sliding");double speed=1;
        for(int i=0;i<30;i++){
            var r=slide.step(in(MoveInput.CROUCH),surface(true),T,List.of());
            if(r.impulse()!=null){yes(r.impulse().horizontal()<=speed+.00001,"flat-ground momentum dissipates");speed=r.impulse().horizontal();}
        }
        yes(!slide.sliding(),"flat slide ends");var down=new MovementState();
        yes(down.step(in(MoveInput.CROUCH),ctx(true,0,V3.ZERO,.45),T,List.of()).action()==MovementState.Action.SLIDE_START,"downhill start");
        yes(down.step(in(MoveInput.CROUCH|MoveInput.JUMP),ctx(true,.35,V3.ZERO,.4),T,List.of()).action()==MovementState.Action.SLIDE_JUMP,"jump out of slide");
        var rail=new ZipRail("amber",0,List.of(new V3(0,ZipRail.HANG,0),new V3(0,ZipRail.HANG,5),new V3(0,ZipRail.HANG,5),new V3(8,ZipRail.HANG,5)));
        approx(rail.length(),13,"arc length");approx(rail.at(7).x(),2,"length across corner");
        approx(rail.project(new V3(3,ZipRail.HANG,5.2)).distance(),8,"projection onto second segment");
        throwsIAE(()->new ZipRail("bad",2,List.of(P,EAST)),"illegal team");
        throwsIAE(()->new ZipRail("bad",-1,List.of(P,P)),"degenerate line");
        var z=new MovementState();
        yes(z.step(in(MoveInput.GRAB),surface(true),T,List.of(rail)).action()==MovementState.Action.ATTACH,"rail attach");
        var boost=z.step(in(MoveInput.BOOST),surface(false),T,List.of(rail));
        yes(boost.action()==MovementState.Action.BOOST&&boost.railFeet().z()>1,"boost accelerates");
        yes(z.display(boost.action()).boostCooldown()>0,"boost on cooldown");boolean end=false;
        for(int i=0;i<25;i++){
            var r=z.step(in(0),surface(false),T,List.of(rail));if(r.action()==MovementState.Action.END_RAIL){end=true;approx(r.railFeet().x(),8,"terminus");break;}
        }yes(end&&z.mode()==MovementState.Mode.NORMAL,"clean terminus");
        var deny=new MovementState();var enemy=new ZipRail("enemy",1,List.of(new V3(0,ZipRail.HANG,0),new V3(0,ZipRail.HANG,5)));
        yes(deny.step(in(MoveInput.GRAB),surface(true),T,List.of(enemy)).action()!=MovementState.Action.ATTACH,"enemy rail blocked");
        yes(deny.step(in(MoveInput.GRAB),new MovementState.Surface(new V3(80,0,0),P,0,true,P,0,false,false,0,0),T,List.of(rail)).action()!=MovementState.Action.ATTACH,"distant rail rejected");
        var interrupted=new MovementState();interrupted.step(in(MoveInput.GRAB),surface(true),T,List.of(rail));
        yes(interrupted.step(in(0),new MovementState.Surface(P,P,0,false,P,0,false,true,0,0),T,List.of(rail)).action()==MovementState.Action.INTERRUPTED,"damage dismounts");
        yes(interrupted.step(in(MoveInput.GRAB),surface(true),T,List.of(rail)).action()!=MovementState.Action.ATTACH,"post-damage no immediate regrab");
        var clear=new MovementState();clear.step(in(MoveInput.GRAB),surface(true),T,List.of(rail));
        yes(clear.step(in(0),surface(true),T,List.of()).action()==MovementState.Action.DETACH,"removed rail dismounts");
        var mb=new IntentMailbox();
        mb.offer(new MoveInput(MoveInput.DASH,1,0));mb.offer(new MoveInput(0,1,0));
        var batch=mb.drain();yes(batch.held().keys()==0&&batch.pressed()==MoveInput.DASH,"short tap within one server tick retained");
        yes(mb.drain()==null,"tap drained exactly once");
        yes(HeroMotion.ids().size()==44,"44 playable heroes in numerical snapshot");
        var abrams=HeroMotion.of("abrams");var vin=HeroMotion.of("vindicta");
        yes(abrams.stamina()==3&&vin.stamina()==2,"distinct real stamina pools");
        approx(abrams.walkMps(),6.4,"Abrams live movement field");approx(vin.walkMps(),7.9,"Vindicta live movement field");
        yes(HeroMotion.of("shiv").regenTicks()>HeroMotion.of("mina").regenTicks(),"Shiv genuinely regenerates slower than Mina");
        yes(abrams.dashTicks(false)>HeroMotion.of("haze").dashTicks(false),"different dash-duration buckets");
        for(String slug:HeroMotion.ids()){HeroMotion h=HeroMotion.of(slug);
            for(boolean air:new boolean[]{false,true}){double sum=0;int len=h.dashTicks(air);
                for(int age=0;age<len;age++)sum+=h.dashStep(age,air,1);
                approx(sum,h.dashMeters(air),slug+" velocity schedule area");
            }
        }
        approx(abrams.walkMultiplier(false,false,0,0,false)*4.317,6.4,"base walk translation");
        approx(abrams.walkMultiplier(true,true,0,0,false)*4.317*1.3,8.0,"vanilla sprint bonus not applied twice");
        var refund=new MovementState();step(refund,MoveInput.DASH,true);refund.onLedgeOrRail();
        approx(refund.stamina(),3,"early traversal refund");refund.onLedgeOrRail();approx(refund.stamina(),3,"never duplicate refund");
        var swap=new MovementState(new MovementState.Tuning(2,100,1,1));
        swap.step(in(MoveInput.DASH),surface(true),new MovementState.Tuning(2,100,1,1),List.of());
        swap.step(in(0),surface(true),new MovementState.Tuning(4,100,1,1),List.of());
        approx(swap.stamina(),2,"larger pool preserves charge fraction");
        swap.step(in(0),surface(true),new MovementState.Tuning(2,100,1,1),List.of());
        approx(swap.stamina(),1,"hero selection cannot refill stamina");
        return checks;
    }
    public static void main(String[] args){System.out.println("movement: "+runAll()+" traversal checks passed");}
}
