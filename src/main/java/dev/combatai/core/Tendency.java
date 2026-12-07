package dev.combatai.core;

/** Opponent behaviours worth remembering across weapons and disciplines (spec 28.6). */
public enum Tendency {
    STRAFES_LEFT,
    STRAFES_RIGHT,
    RETREATS_WHEN_PRESSURED,
    BLOCKS_WITH_SHIELD,
    HEALS_AT_LOW_HEALTH,
    USES_PROJECTILES,
    JUMPS_BEFORE_HITTING
}
