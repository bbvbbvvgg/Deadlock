package dev.deadlockmc.combat;
import java.util.*;
/** Dependency-free assertions; invoked by both the fast check script and Gradle JUnit adapter. */
public final class CombatChecks {
    private static int checked;
    private static void eq(boolean b,String note){if(!b)throw new AssertionError(note); checked++;}
    public static void main(String[] args){System.out.println(run()+" combat checks passed");}
    public static int run(){
        checked=0;
        eq(WeaponCatalog.all().size()==44,"44 mapped hero primaries");
        for(Gun g:WeaponCatalog.all()){
            eq(WeaponCatalog.primary(""+g.sourceId())==g,"numeric alias "+g);
            eq(WeaponCatalog.primary("hero_"+g.alias())==g,"source class alias "+g);
            eq(g.maxClip(0,0)==g.clip(),"base magazine");
            eq(g.falloff(0)==1,"full damage in near space");
            eq(Math.abs(g.falloff(2000)-g.minimumScale())<1e-8,"clamp at falloff endpoint");
            eq(WeaponCatalog.publicProfile(g.heroId()).damage()==g.damage()/40,"scaled damage, exactly once");
            CombatClock a=new CombatClock(g,512);
            int[] n={0};
            for(long t=0;t<400;t++){a.hold(t,false,0);a.pump(t,null,0,0,x->n[0]++);}
            double expected=g.spinRps()>0?20*g.spinRps()-(g.spinRps()-g.roundsPerSecond())/(2*g.spinAccel()):20*g.roundsPerSecond();
            eq(Math.abs(n[0]-expected)<=g.burst()+2.1,"sustained cadence "+g.name()+" = "+n[0]);
            eq(n[0]==512-a.ammo(),"ammo accounting "+g.name());
        }
        Gun abr=WeaponCatalog.primary("abrams");
        eq(abr.pellets()==9&&abr.clip()==9&&abr.shellLoad(),"abrams independent shell/pellet counters");
        eq(WeaponCatalog.primary("Mo & Krill")==WeaponCatalog.primary("mo_krill"),"slug normalization");
        eq(WeaponCatalog.alt("shiv").orElseThrow().cost()==4,"Shiv alt consumes four");
        eq(WeaponCatalog.alt("abrams").isEmpty(),"no invented Abrams alternate");
        eq(WeaponCatalog.all().stream().filter(g->WeaponCatalog.alt(g.name()).isPresent()).count()==3,"3 real alt profiles");
        var c=new CombatClock(abr,9);
        c.hold(100,false,0);eq(c.pump(100,null,0,0,x->{})==1&&c.ammo()==8,"one valid round at first tick");
        for(int i=101;i<130;i++)c.pump(i,null,0,0,x->{throw new AssertionError("expired trigger lease");});
        eq(c.reload(140,0),"manual reload starts");eq(!c.reload(141,0),"reload not restarted by repeated input");
        c.pump(160,null,0,0,x->{});eq(c.ammo()==8,"before first shell");
        c.pump(162,null,0,0,x->{});eq(c.ammo()==9,"after first shell");eq(c.reloadRemaining(162)==0,"full reload stops");
        c.hold(1000,false,0);eq(c.pump(1000,null,0,0,x->{})==1,"no catchup across idle");
        c.capacity(3);eq(c.ammo()==3,"capacity shrink");
        eq(c.tryParry(1040)&&c.parrying(1047)&&!c.parrying(1048),"eight-tick parry window");
        eq(!c.beginCharge(1041),"cannot charge during parry");eq(!c.tryParry(1050),"parry cannot be spammed");
        c.successfulParry(1041);eq(c.tryParry(1053),"success shortens recovery");
        c.stun(1068,30);eq(c.stunned(1097)&&!c.stunned(1098),"stun expiry");
        eq(!c.beginCharge(1069),"stun denies attacks");
        eq(c.beginCharge(1100)&&c.releaseCharge(1108)==1,"8 ticks remains light");
        eq(c.beginCharge(1110)&&c.releaseCharge(1119)==2,"9 ticks heavy");
        c.meleeRecovery(1120,true,false);eq(!c.beginCharge(1145)&&c.beginCharge(1146),"26 ticks for missed heavy");
        eq(c.autoRelease(1170)==0&&c.autoRelease(1171)==2,"lost key-up does not stick indefinitely");
        c.beginCharge(1180);c.cancelInput();eq(!c.charging(),"cancel UI focus state");
        Gun par=WeaponCatalog.primary("paradox");CombatClock b=new CombatClock(par,40);b.hold(0,false,0);
        int[] burst={0};for(int t=0;t<=20;t++)b.pump(t,null,0,0,g->burst[0]++);
        eq(burst[0]==5,"one tap completes five round burst but no second burst");
        CombatClock alt=new CombatClock(WeaponCatalog.primary("shiv"),10);
        alt.hold(0,true,0);eq(alt.pump(0,WeaponCatalog.alt("shiv").orElseThrow(),0,0,g->{})==1&&alt.ammo()==6,"alternate shares magazine");
        eq(DamageMath.scaled(Float.NaN,0,0)==0,"nonfinite incoming is rejected");
        eq(Math.abs(DamageMath.scaled(5,.2,.3)-4.2)<1e-5,"multiplicative damage/resistance");
        eq(DamageMath.scaled(5,0,-.2)>5,"negative resist vulnerability");
        var s=new DamageMath.Shield();eq(s.soak(3,5,0)==0&&s.left()==2,"shield absorbs");
        eq(s.soak(4,5,10)==2&&s.left()==0,"shield overflow");eq(s.soak(3,5,249)==3,"no premature reset");
        eq(s.soak(1,5,490)==0&&s.left()==4,"shield returns out of combat");
        eq(DamageMath.head(1.7,0,1.8)&&!DamageMath.head(1.0,0,1.8),"head region");
        CombatClock slide=new CombatClock(abr,9);
        for(int t=0;t<200;t++){slide.hold(t,false,0);slide.pump(t,null,0,0,true,g->{});}
        eq(slide.ammo()==9,"verified slides preserve rounds");slide.hold(210,false,0);slide.pump(210,null,0,0,g->{});eq(slide.ammo()==8,"no free cost after slide");
        slide.restore(.25);eq(slide.ammo()==9,"active restores limited magazine");slide.restore(Double.NaN);eq(slide.ammo()==9,"invalid restore does not poison state");
        eq(WeaponCatalog.primary("celeste").travelling(),"Celeste flight not instant");eq(!WeaponCatalog.primary("bebop").travelling(),"beam is instant");
        eq(WeaponCatalog.alt("viscous").orElseThrow().splash()>3,"viscous alternate splash");
        eq(WeaponCatalog.primary("mcginnis").spinRps()>11,"spool-up profile");return checked;
    }
}
