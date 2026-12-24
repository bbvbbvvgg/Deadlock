package dev.deadlockmc.platform;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchEngineTest {
    private static UUID id(int n){return new UUID(0,n);}
    private MatchEngine started(){MatchEngine g=new MatchEngine(); assertTrue(g.join(id(1),0,"abrams",false)); assertTrue(g.join(id(2),1,"infernus",true)); assertTrue(g.start());return g;}
    @Test void sixPerSideWithIdempotentReconnect(){
        var g=new MatchEngine(); for(int i=0;i<12;i++) assertTrue(g.join(id(i),g.nextTeam(),"abrams",i!=0));
        assertEquals(6,g.size(0));assertEquals(6,g.size(1)); assertTrue(g.join(id(0),0,"abrams",false));assertFalse(g.join(id(0),1,"abrams",false)); assertFalse(g.join(id(13),0,"abrams",true));
    }
    @Test void noDoubleSpendNegativeOrOverflow(){
        var g=started(); assertFalse(g.debit(id(1),0)); assertFalse(g.debit(id(1),-10)); assertFalse(g.credit(id(1),-10)); assertTrue(g.debit(id(1),600)); assertFalse(g.debit(id(1),1)); assertTrue(g.credit(id(1),Integer.MAX_VALUE));assertEquals(MatchEngine.MAX_SOULS,g.member(id(1)).souls());assertEquals(36,g.member(id(1)).level());
    }
    @Test void refundRestoresWalletWithoutGrantingXP(){var g=started();assertTrue(g.debit(id(1),600));assertTrue(g.refund(id(1),300));assertEquals(300,g.member(id(1)).souls());assertEquals(0,g.member(id(1)).earned());}
    @Test void exactBoonEdgesAndUnlocksDoNotAlsoAwardAP(){
        assertEquals(1,MatchProgression.level(0));assertEquals(0,MatchProgression.totalAbilityPoints(199));
        assertEquals(2,MatchProgression.level(200));assertEquals(1,MatchProgression.totalAbilityPoints(200));
        assertEquals(3,MatchProgression.level(500));assertEquals(1,MatchProgression.totalAbilityPoints(500));assertEquals(2,MatchProgression.unlocksAtLevel(3));
        assertEquals(8,MatchProgression.level(3200));assertEquals(4,MatchProgression.unlocksAtLevel(8));assertEquals(4,MatchProgression.totalAbilityPoints(3200));
        assertEquals(36,MatchProgression.level(48600));assertEquals(32,MatchProgression.totalAbilityPoints(Integer.MAX_VALUE));
    }
    @Test void noHeroHotSwapMidfight(){var g=started();assertFalse(g.pick(id(1),"kelvin"));assertEquals("abrams",g.member(id(1)).hero());}
    @Test void emptyExhibitionExplicitOnly(){var g=new MatchEngine();assertFalse(g.start());assertTrue(g.startExhibition());assertTrue(g.join(id(2),0,"abrams",true));assertEquals(1,g.round());g.reset();assertTrue(g.startExhibition());assertEquals(2,g.round());}
    @Test void downedOnlyOnceAndRevivesAfterTimer(){
        var g=started(); assertEquals(100,g.death(id(1),id(2))); assertEquals(-1,g.death(id(1),id(2)));assertEquals(1,g.member(id(2)).kills());assertEquals(760,g.member(id(2)).souls()); for(int i=0;i<100;i++)g.advance();assertFalse(g.member(id(1)).down(g.tick()));assertEquals(200,g.death(id(1),null));assertEquals(2,g.member(id(1)).deaths());assertEquals(1,g.member(id(2)).kills());
    }
    @Test void rejuvenationUsesThreeSecondsWithoutKillsDeathsOrBounty(){
        var g=started();assertEquals(60,g.death(id(1),id(2),true));assertEquals(-1,g.death(id(1),id(2),true));
        assertEquals(0,g.member(id(2)).kills());assertEquals(0,g.member(id(1)).deaths());assertEquals(600,g.member(id(2)).souls());
        for(int i=0;i<60;i++)g.advance();assertEquals(160,g.death(id(1),id(2),false));assertEquals(1,g.member(id(2)).kills());assertEquals(1,g.member(id(1)).deaths());
    }
    @Test void teamKillsDontCredit(){var g=started();g.join(id(3),0,"kelvin",false);g.death(id(3),id(1));assertEquals(0,g.member(id(1)).kills());assertEquals(600,g.member(id(1)).souls());}
    @Test void winFreezesMatchAndResetRemovesStalePlayers(){
        var g=started();g.advance();assertFalse(g.win(-1));assertTrue(g.win(1));assertFalse(g.win(0));g.advance();assertEquals(1,g.tick());assertFalse(g.credit(id(1),150));g.reset();assertEquals(MatchEngine.Phase.LOBBY,g.phase());assertTrue(g.members().isEmpty());assertFalse(g.start());assertEquals(-1,g.winner());
    }
    @Test void snapshotRoundTripsAndCorruptionFailsClosed(){
        var g=started();g.advance();g.death(id(2),id(1));var s=g.snapshot();assertEquals(s,MatchEngine.load(s).snapshot());
        assertThrows(IllegalArgumentException.class,()->MatchEngine.load(new MatchEngine.Snapshot(99,s.phase(),s.tick(),s.winner(),s.round(),s.roster())));
        assertThrows(IllegalArgumentException.class,()->MatchEngine.load(new MatchEngine.Snapshot(1,s.phase(),s.tick(),s.winner(),s.round(),List.of(s.roster().get(0),s.roster().get(0)))));
    }
    @Test void lobbyCannotIssueWalletOrKillRewards(){
        MatchEngine g=new MatchEngine();g.join(id(1),0,"abrams",false);assertFalse(g.credit(id(1),100));assertFalse(g.debit(id(1),100));assertEquals(-1,g.death(id(1),null));assertFalse(g.pick(id(1),"../evil"));assertTrue(g.pick(id(1),"vindicta"));assertEquals("vindicta",g.member(id(1)).hero());
    }
}
