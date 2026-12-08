package dev.combatai.core;

/**
 * Mace PvP constants and pure helper rules, taken from the 38-transcript Mace corpus. Where
 * videos disagree the note says so. Anything marked ESTIMATE is a bot-side assumption, not a
 * sourced figure, and should be tuned against real fights.
 */
public final class MaceRules {
    private MaceRules() { }

    /** Smash attack needs more than 1.5 blocks of fall (w3st, Vitreall). */
    public static final double MIN_SMASH_FALL = 1.5;
    /** Use breach below ~7 blocks of fall, density above (Livvie says 8, Rasplin/Gpplesauce/EnchanterSky say 7). */
    public static final double BREACH_MAX_FALL = 7.0;
    /** Breach ignores 15% armor per level up to 60% (levels 1-4). */
    public static final double BREACH_PER_LEVEL = 0.15, BREACH_MAX = 0.60;
    /** Mace cooldown: Vitreall says 1.67 s, KineticRealm/Livid say ~0.6 - CONFLICT, low confidence. */
    public static final double MACE_COOLDOWN_SECONDS = 1.67;
    public static final double SWORD_COOLDOWN_SECONDS = 0.625;
    /** Shield takes 5 ticks (0.25 s) to become effective, plus ping; axe hit disables it for 5 s. */
    public static final int SHIELD_RAISE_TICKS = 5, AXE_DISABLE_TICKS = 100;
    /** Inputs are processed per 50 ms tick; clicks closer than one tick register together. */
    public static final int TICK_MS = 50, MIN_CLICK_GAP_MS = 50;
    /** A stun slam is two ticks: disable shield, then mace. */
    public static final int STUN_SLAM_TICKS = 2;
    /** Spear reach vs mace reach in blocks (attribute swap lets the mace attack at spear reach). */
    public static final double SPEAR_REACH = 4.5, MACE_REACH = 3.0;
    /** Spears cannot hit anything closer than 2 blocks (Mine Mentor). Charge attacks need relative speed >= 4.2 blocks/s. */
    public static final double SPEAR_MIN_RANGE = 2.0, SPEAR_CHARGE_MIN_SPEED = 4.2;
    /** Elytra durability drains 1 per second of flight regardless of speed. */
    public static final double ELYTRA_DURABILITY_PER_SECOND = 1.0;
    /** ESTIMATE: spare ticks the bot wants between finishing the input and impact. */
    public static final int REACTION_MARGIN_TICKS = 1;

    /** Which mace to hold for a given fall height. */
    public static Equip preferredMace(double fallDistance) {
        return fallDistance < BREACH_MAX_FALL ? Equip.BREACH_MACE : Equip.DENSITY_MACE;
    }

    public static double breachArmorIgnored(int level) {
        return Math.min(BREACH_MAX, BREACH_PER_LEVEL * Math.max(0, level));
    }

    /** Can a stun slam's input chain still finish before impact? heightAbove = blocks above the target. */
    public static boolean stunSlamFeasible(double heightAbove, double fallSpeedBlocksPerTick, int inputTicks) {
        double ticksLeft = Math.max(0.0, heightAbove) / Math.max(fallSpeedBlocksPerTick, 0.05);
        return ticksLeft >= inputTicks + REACTION_MARGIN_TICKS;
    }
}
