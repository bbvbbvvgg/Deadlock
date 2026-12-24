package dev.deadlockmc.movement.physics;

import java.util.Collection;

/**
 * Deterministic authoritative 20 Hz traversal rules. No MC types: regressions can run without a game client.
 * Vanilla owns ordinary collision, base movement and the first ground jump; returned impulses override it
 * only during short, explicit traversal actions. Numbers are tuned for block geometry, not extracted stats.
 */
public final class MovementState {
    public enum Mode { NORMAL, DASH, SLIDE, RAIL }
    public enum Action { NONE,DASH,DASH_JUMP,AIR_JUMP,WALL_JUMP,SLIDE_START,SLIDE_JUMP,
        ATTACH,DETACH,BOOST,END_RAIL,INTERRUPTED,NO_STAMINA,MANTLE,ROPE }
    public record Surface(V3 feet,V3 velocity,float yaw,boolean grounded,V3 wallNormal,double downhill,
        boolean obstructed,boolean damaged,double observedSpeed,int team) {}
    public record Tuning(int capacity,int regenTicks,double dashScale,double speedScale,double slideScale) {
        public Tuning(int capacity,int regenTicks,double dashScale,double speedScale){this(capacity,regenTicks,dashScale,speedScale,1);}
        public Tuning {
            capacity=Math.max(1,Math.min(12,capacity)); regenTicks=Math.max(20,Math.min(600,regenTicks));
            dashScale=clamp(dashScale,.4,2);speedScale=clamp(speedScale,.5,1.8);slideScale=clamp(slideScale,.5,2.4);
        }
        public static final Tuning DEFAULT=new Tuning(3,100,1,1);
    }
    public record Result(V3 impulse,V3 railFeet,Action action) {}
    public record Display(Mode mode,int charge100,int capacity,int boostCooldown,Action action,boolean jumpWindow) {}
    private Mode mode=Mode.NORMAL;
    private double stamina=3; private int capacity=3;
    private int tick, keys, lastGround=-100, lastDash=-1000, dashLeft, lastSlide=-1000, wallCount, lastWall=-1000;
    private boolean airDashed,airJumped; private int resumeRegen,zipLock,boostReady,boostUntil,lastDamage=-1000;
    private V3 direction=V3.ZERO,prevWall=V3.ZERO; private double slideSpeed,railSpeed,railDistance; private int railSign;
    private ZipRail rail;
    public MovementState() {}
    public MovementState(Tuning tuning){stamina=capacity=tuning.capacity;}
    public boolean canDash(boolean grounded){return mode!=Mode.RAIL&&stamina>=1&&tick-lastDash>=9&&(!airDashed||grounded);}
    public Mode mode(){return mode;} public boolean sliding(){return mode==Mode.SLIDE;}
    public Display display(Action a){return new Display(mode,(int)Math.round(stamina*100),capacity,Math.max(0,boostReady-tick),a,mode==Mode.DASH&&tick-lastDash>=3&&tick-lastDash<=8&&!airJumped&&stamina>=1);}
    public String railId(){return rail==null?"":rail.id();}
    public void abortRail(){rail=null;if(mode==Mode.RAIL)mode=Mode.NORMAL;zipLock=tick+16;}
    public void interrupt(boolean all){if(mode==Mode.RAIL&&all)abortRail();if(mode==Mode.DASH||all)mode=Mode.NORMAL;}
    private static double clamp(double d,double min,double max){return Double.isFinite(d)?Math.max(min,Math.min(max,d)):min;}
    private boolean use(double n){if(stamina+1e-8<n)return false;stamina-=n;resumeRegen=tick+9;return true;}
    private Result done(V3 v,Action a){return new Result(v,null,a);}
    public Result step(MoveInput input,Surface s,Tuning t,Collection<ZipRail> rails) {
        tick++; int edges=input.keys()&~keys; keys=input.keys();
        if(t.capacity!=capacity){stamina=Math.min(t.capacity,stamina+Math.max(0,t.capacity-capacity));capacity=t.capacity;}
        if(tick>resumeRegen)stamina=Math.min(capacity,stamina+1.0/t.regenTicks);
        if(s.grounded){airDashed=false;airJumped=false;wallCount=0;prevWall=V3.ZERO;lastGround=tick;}
        if(s.damaged){lastDamage=tick;zipLock=Math.max(zipLock,tick+35);}
        V3 wish=V3.wish(s.yaw,input.forward(),input.strafe());
        V3 facing=V3.wish(s.yaw,1,0); if(wish.lengthSq()<.001)wish=facing;
        boolean dash=(edges&MoveInput.DASH)!=0,jump=(edges&MoveInput.JUMP)!=0;
        if(mode==Mode.RAIL) {
            if(rail==null||!rails.contains(rail)||s.damaged||s.obstructed||jump||(edges&MoveInput.CROUCH)!=0) {
                V3 carry=rail==null?V3.ZERO:rail.tangent(railDistance).mul(railSign*Math.min(railSpeed,1.15));
                abortRail();return done(carry.withY(s.damaged?-.15:(jump?.43:.05)),s.damaged||s.obstructed?Action.INTERRUPTED:Action.DETACH);
            }
            Action a=Action.NONE;
            if(((edges&MoveInput.BOOST)!=0||dash)&&tick>=boostReady){railSpeed=1.60;boostUntil=tick+48;boostReady=tick+2400;a=Action.BOOST;}
            double cap=tick<boostUntil?1.60:.82;
            railSpeed=railSpeed>cap?Math.max(cap,railSpeed-.035):Math.min(cap,railSpeed+.035);
            double next=railDistance+railSign*railSpeed;
            if(next<=0||next>=rail.length()){
                double end=clamp(next,0,rail.length());V3 pos=rail.at(end).add(new V3(0,-ZipRail.HANG,0));
                V3 carry=rail.tangent(end).mul(railSign*Math.min(.85,railSpeed));abortRail();
                return new Result(carry,pos,Action.END_RAIL);
            }
            railDistance=next;return new Result(V3.ZERO,rail.at(next).add(new V3(0,-ZipRail.HANG,0)),a);
        }
        if((input.held(MoveInput.GRAB)||input.held(MoveInput.JUMP))&&tick>=zipLock&&tick-lastDamage>35){
            ZipRail best=null;ZipRail.Projection projection=null;double nearest=2.3*2.3;
            V3 hand=s.feet.add(new V3(0,ZipRail.HANG,0));
            for(ZipRail z:rails) if(z.allows(s.team)){
                ZipRail.Projection p=z.project(hand);
                if(p.errorSq()<=nearest){best=z;nearest=p.errorSq();projection=p;}
            }
            if(best!=null){
                int sign=best.tangent(projection.distance()).dot(facing)>=0?1:-1;
                // At a terminus, travel into the cable rather than immediately detaching.
                if(projection.distance()<.6)sign=1;if(projection.distance()>best.length()-.6)sign=-1;
                rail=best;railDistance=projection.distance();railSign=sign;railSpeed=.34;mode=Mode.RAIL;
                return new Result(V3.ZERO,projection.nearest().add(new V3(0,-ZipRail.HANG,0)),Action.ATTACH);
            }
        }
        if(jump&&mode==Mode.DASH&&tick-lastDash>=3&&tick-lastDash<=8&&!airJumped){
            if(use(1)){mode=Mode.NORMAL;airJumped=true;return done(direction.mul(.94*t.dashScale).withY(.56),Action.DASH_JUMP);}
            return done(null,Action.NO_STAMINA);
        }
        if(dash&&tick-lastDash>=9&&(!airDashed||s.grounded)){
            if(!use(1))return done(null,Action.NO_STAMINA);
            if(!s.grounded&&tick-lastGround>1)airDashed=true;
            mode=Mode.DASH;dashLeft=8;direction=wish;lastDash=tick;
            return done(direction.mul(.85*t.dashScale).withY(s.grounded?.035:Math.max(-.04,s.velocity.y()*.2)),Action.DASH);
        }
        // Physical wall and a directed input away from it; a sequence cannot scale one flat wall repeatedly.
        if(jump&&!s.grounded&&tick-lastGround>1&&s.wallNormal.lengthSq()>.1&&tick-lastWall>=6
            &&(input.forward()!=0||input.strafe()!=0)&&wish.dot(s.wallNormal)>.15
            &&(wallCount==0||prevWall.dot(s.wallNormal)<.8)){
            if(wallCount>0&&!use(.5))return done(null,Action.NO_STAMINA);
            wallCount++;lastWall=tick;prevWall=s.wallNormal;mode=Mode.NORMAL;
            return done(s.wallNormal.mul(.40).add(wish.mul(.17)).withY(.55),Action.WALL_JUMP);
        }
        if(jump&&mode==Mode.SLIDE){mode=Mode.NORMAL;return done(direction.mul(slideSpeed*.92).withY(.42),Action.SLIDE_JUMP);}
        if(jump&&!s.grounded&&tick-lastGround>2&&!airJumped){
            if(!use(1))return done(null,Action.NO_STAMINA);
            airJumped=true;mode=Mode.NORMAL;
            return done(s.velocity.flat().mul(.68).add(wish.mul(.18)).withY(.46),Action.AIR_JUMP);
        }
        // Horizontal speed is measured server-side from two positions (player getVelocity is not authoritative for vanilla walking).
        boolean fast=s.observedSpeed>.245||s.velocity.horizontal()>.26||mode==Mode.DASH;
        if(mode!=Mode.SLIDE&&input.held(MoveInput.CROUCH)&&s.grounded&&(fast||s.downhill>.06)
            &&tick-lastSlide>=8&&!s.obstructed){
            slideSpeed=clamp(Math.max(s.observedSpeed,mode==Mode.DASH?.65:s.velocity.horizontal()),.34,.83)*t.speedScale;
            direction=s.velocity.flat().lengthSq()>.055?s.velocity.flat().unit():wish;
            mode=Mode.SLIDE;lastSlide=tick;
            return done(direction.mul(slideSpeed).withY(s.velocity.y()),Action.SLIDE_START);
        }
        if(mode==Mode.SLIDE) {
            if(!input.held(MoveInput.CROUCH)||(!s.grounded&&tick-lastGround>2)||s.obstructed||slideSpeed<.18){
                mode=Mode.NORMAL;lastSlide=tick;return done(null,Action.NONE);}
            slideSpeed=clamp(slideSpeed-.016/t.slideScale+clamp(s.downhill,-.65,.65)*.11,.1,.91*t.speedScale);
            direction=direction.mul(.95).add(wish.mul(.05)).unit();
            return done(direction.mul(slideSpeed).withY(Math.min(.05,s.velocity.y())),Action.NONE);
        }
        if(mode==Mode.DASH) {
            if(--dashLeft<=0||s.obstructed){mode=Mode.NORMAL;return done(null,Action.NONE);}
            double speed=(.48+.34*dashLeft/8.0)*t.dashScale;
            return done(direction.mul(speed).withY(s.velocity.y()),Action.NONE);
        }
        return done(null,Action.NONE);
    }
}
