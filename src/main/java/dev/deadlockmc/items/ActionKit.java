package dev.deadlockmc.items;
import java.util.*;

/** Authored effect summaries, not scraped game descriptions. Explicitly identifies alpha approximations. */
public final class ActionKit {
    public enum Action {
        BARRIER("short personal barrier"), WARD("shield an ally or yourself; grant speed"), RITE("restore health over time and boost sprint"), NOVA("short-range team heal over time"), CLEANSE("clear disables, heal briefly and gain speed"),
        FLEET("temporary movement boost"), FROST("radial spirit hit plus slow"), ARCTIC("radial hit plus brief freeze and slow"),
        HEX("slow a foe and lock dash"), BARREL("weaken enemy fire rate and armor"), DISARM("disable the enemy gun"), SILENCE("line strike: damage and silence"), SAP("reduce enemy spirit power and spirit defense"),
        STUN("delayed knockdown; a higher target is stunned longer"), BLINK("short collision-checked blink; temporary bullet resistance"), LEAP("upward launch with a temporary barrier"),
        METAL("bullet immunity at a movement cost"), INVULN("temporary stasis: immune but cannot attack or move"), BULK("resist damage and slow nearby enemies"), UNSTOP("cleanse and resist movement disables"),
        HASTE("burst of fire rate and lifesteal"), INFUSE("burst of spirit and spirit lifesteal"), AURA("team firing and movement buff"), VEIL("temporary invisibility and move speed"), DECAY("damage over time, proportional to target health"),
        CURSE("single-target silence and disarm"), BOLT("targeted spirit strike and slow"), VORTEX("slow nearby foes around a target and lock dash"), SCORCH("burn a ground area over time"), PORT("teleport near a foe; strike, slow and disarm"),
        SCOURGE("periodic percent-health damage around a marked ally"), RETURN("reflect a portion of bullet or spirit HP loss"), REFRESH("reset ability cooldowns"), FOCUS("silence foe, reduce spirit and defense"), RESCUE("channel healing on a visible ally; pull toward the caster"),
        CARPET("short levitating flight, gain movement speed"), SACRIFICE("finish a small enemy lane unit for bonus souls"), EGG("hatch after 2 seconds: collect its souls and permanent boons"), SUSTAIN("heal using charges stored near enemy casts"),
        TRIBUTE("toggle health drain for rate of fire and speed"), MULTISHOT("spread attacks in a forward cone"), NA("reference only: active effect not wired");
        final String text;Action(String text){this.text=text;} public String summary(){return text;}
    }
    static Action of(Catalog.Item i){return switch(Catalog.slug(i.name())){
      case "grit" -> Action.BARRIER; case "guardian_ward","divine_barrier" -> Action.WARD;case "healing_rite"->Action.RITE;case "healing_nova"->Action.NOVA;case "dispel_magic"->Action.CLEANSE;
      case "fleetfoot"->Action.FLEET;case "cold_front"->Action.FROST;case "arctic_blast"->Action.ARCTIC;case "slowing_hex"->Action.HEX;case "rusted_barrel"->Action.BARREL;case "disarming_hex"->Action.DISARM;
      case "silence_wave"->Action.SILENCE;case "spirit_sap"->Action.SAP;case "knockdown"->Action.STUN;case "warp_stone"->Action.BLINK;case "majestic_leap"->Action.LEAP;case "metal_skin"->Action.METAL;
      case "ethereal_shift"->Action.INVULN;case "colossus"->Action.BULK;case "unstoppable"->Action.UNSTOP;case "vampiric_burst","fury_trance"->Action.HASTE;case "infuser"->Action.INFUSE;
      case "heroic_aura"->Action.AURA;case "shadow_weave"->Action.VEIL;case "decay"->Action.DECAY;case "cursed_relic"->Action.CURSE;case "capacitor"->Action.BOLT;case "vortex_web"->Action.VORTEX;
      case "alchemical_fire"->Action.SCORCH;case "phantom_strike"->Action.PORT;case "scourge"->Action.SCOURGE;case "return_fire"->Action.RETURN;case "focus_lens"->Action.FOCUS;case "rescue_beam"->Action.RESCUE;
      case "golden_goose_egg"->Action.EGG;case "refresher"->Action.REFRESH;case "magic_carpet"->Action.CARPET;case "blood_tribute"->Action.TRIBUTE;case "split_shot"->Action.MULTISHOT;
      default->Action.NA;
    };}
    public static boolean supported(Catalog.Item i){return i.active()&&of(i)!=Action.NA;}
    private ActionKit(){}
}
