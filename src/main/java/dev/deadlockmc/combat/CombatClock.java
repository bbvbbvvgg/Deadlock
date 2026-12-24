package dev.deadlockmc.combat;

import java.util.function.Consumer;

/** Server-tick state machine. No wall clock, threads, client timestamps, or client-selected victims. */
public final class CombatClock {
    private Gun primary, firing;
    private int ammo, capacity, burstLeft;
    private double nextRound, nextCycle, reloadAt = -1, spin;
    private long spinTick=-1;
    private long heldThrough=-1, lastAim=-1, stunnedUntil=-1, parryUntil=-1, parryReady=-1, meleeReady=-1;
    private long chargeSince=-1, chargeDeadline=-1;
    private boolean triggerAlt;
    public CombatClock(Gun gun,int capacity){equip(gun,capacity);}
    public void equip(Gun gun,int cap) {
        this.primary=gun; this.capacity=Gun.clamp(cap,1,512); this.ammo=capacity; firing=gun;
        burstLeft=0; spin=0;spinTick=-1;nextRound=nextCycle=0; heldThrough=-1; reloadAt=-1; chargeSince=-1; parryUntil=-1;
    }
    public void capacity(int n) {capacity=Gun.clamp(n,1,512);ammo=Math.min(ammo,capacity);}
    public void restore(double fraction){if(Double.isFinite(fraction)&&fraction>0){ammo=Math.min(capacity,ammo+(int)Math.ceil(capacity*Math.min(1,fraction)));if(ammo==capacity)reloadAt=-1;}}
    public int ammo(){return ammo;} public int capacity(){return capacity;}
    public boolean stunned(long t){return t<stunnedUntil;} public boolean parrying(long t){return t<parryUntil;}
    public boolean charging(){return chargeSince>=0;}
    public int parryRemaining(long t){return (int)Math.max(0,parryReady-t);}
    public int reloadRemaining(long t){return reloadAt<0?0:(int)Math.max(1,Math.ceil(reloadAt-t));}
    public void stun(long now,int ticks){stunnedUntil=Math.max(stunnedUntil,now+ticks);burstLeft=0;heldThrough=-1;chargeSince=-1;parryUntil=-1;}
    public boolean blocked(long now){return stunned(now)||parrying(now)||charging()||now<meleeReady;}
    public void hold(long now,boolean alt,int lease){if(!blocked(now)){triggerAlt=alt;heldThrough=now+Math.min(12,Math.max(0,lease));}}
    public void release(){heldThrough=-1;}
    private double reloadSpeed(double mod){return Math.max(.25,1+Gun.safe(mod,-.75,4));}
    public boolean reload(long now,double mod){
        if(ammo>=capacity||stunned(now)||reloadAt>=0)return false;
        burstLeft=0;heldThrough=-1;
        reloadAt=now+Math.max(1,20*(primary.reloadDelaySec()+primary.reloadSec())/reloadSpeed(mod));
        return true;
    }
    public boolean tryParry(long now){
        if(stunned(now)||charging()||now<meleeReady||now<parryReady) return false;
        parryUntil=now+8;parryReady=now+100;heldThrough=-1;burstLeft=0;return true;
    }
    public void successfulParry(long now){parryReady=Math.min(parryReady,now+12);}
    public boolean beginCharge(long now){if(blocked(now))return false;chargeSince=now;chargeDeadline=now+25;heldThrough=-1;burstLeft=0;return true;}
    /** Release before nine server ticks = light punch. Never trust a heavy flag from a client. */
    public int releaseCharge(long now){
        if(!charging()||stunned(now))return 0;
        int kind=now-chargeSince>=9?2:1;chargeSince=-1;return kind;
    }
    public int autoRelease(long now){return charging()&&now>=chargeDeadline?releaseCharge(now):0;}
    public void meleeRecovery(long now,boolean heavy,boolean hit){meleeReady=now+(heavy?(hit?20:26):7);heldThrough=-1;burstLeft=0;}
    public void cancelInput(){release();chargeSince=-1;burstLeft=0;}
    public int pump(long now,Gun alt,double rateMod,double reloadMod,Consumer<Gun> emit) {
        return pump(now,alt,rateMod,reloadMod,false,emit);
    }
    public int pump(long now,Gun alt,double rateMod,double reloadMod,boolean free,Consumer<Gun> emit) {
        if(reloadAt>=0&&now>=reloadAt){
            if(primary.shellLoad()){ammo=Math.min(capacity,ammo+1);reloadAt=ammo>=capacity?-1:now+Math.max(1,20*primary.reloadSec()/reloadSpeed(reloadMod));}
            else {ammo=capacity;reloadAt=-1;}
        }
        boolean held=heldThrough>=now;
        if(primary.spinRps()>0 && spinTick!=now){
            long elapsed=spinTick<0?1:Math.max(1,Math.min(1000,now-spinTick));spinTick=now;
            double direction=held&&!blocked(now)&&reloadAt<0?primary.spinAccel():-primary.spinDecay();
            spin=Math.max(0,Math.min(1,spin+direction*elapsed/20));
        }
        if(blocked(now)){burstLeft=0;return 0;}
        if(!held&&burstLeft==0)return 0;
        if(held&&triggerAlt&&alt==null)return 0;
        if(reloadAt>=0&&!free) {
            if(!primary.shellLoad()||!held||ammo<(triggerAlt&&alt!=null?alt:primary).cost())return 0;
            reloadAt=-1; // already loaded shells can be used without waiting for a full magazine
        }
        // Never repay a long idle or server hitch with a burst of damage.
        if(lastAim<now-1 && burstLeft==0){nextRound=Math.max(nextRound,now);nextCycle=Math.max(nextCycle,now);}
        lastAim=now;
        int count=0; double rate=Math.max(.15,1+Gun.safe(rateMod,-.85,3));
        while(count<4 && nextRound<=now+1.0e-8){
            if(burstLeft==0){
                if(!held||nextCycle>now+1.0e-8)break;
                firing=triggerAlt&&alt!=null?alt:primary;
                if(!free&&ammo<firing.cost()){reload(now,reloadMod);break;}
                burstLeft=firing.burst();
                double start=Math.max(now-1.0,nextCycle);
                double rps=firing.roundsPerSecond();
                if(firing.spinRps()>rps)rps+=(firing.spinRps()-rps)*spin;
                nextRound=start;nextCycle=start+20.0*firing.burst()/(rps*rate);
            }
            if(!free&&ammo<firing.cost()){burstLeft=0;reload(now,reloadMod);break;}
            if(!free)ammo-=firing.cost();burstLeft--;count++;emit.accept(firing);
            if(burstLeft>0)nextRound+=Math.max(.5,firing.burstInterval()*20/rate);
            else nextRound=nextCycle;
        }
        return count;
    }
}
