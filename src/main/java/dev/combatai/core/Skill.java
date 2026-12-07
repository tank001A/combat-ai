package dev.combatai.core;

import java.util.List;

/**
 * Every trackable proficiency. FUNDAMENTAL skills are shared by all disciplines and weapons.
 * WEAPON/SPECIALTY skills list prerequisites: those are the fundamentals that make them
 * faster to learn and give a capped starting floor, but never instant mastery (spec 28.5).
 */
public enum Skill {
    AIM_TRACKING(Kind.FUNDAMENTAL),
    GROUND_MOVEMENT(Kind.FUNDAMENTAL),
    POSITIONING(Kind.FUNDAMENTAL),
    SPACING(Kind.FUNDAMENTAL),
    TIMING(Kind.FUNDAMENTAL),
    REACTION(Kind.FUNDAMENTAL),
    PREDICTION(Kind.FUNDAMENTAL),
    THREAT_ASSESSMENT(Kind.FUNDAMENTAL),
    RESOURCE_MANAGEMENT(Kind.FUNDAMENTAL),
    HEALING_AWARENESS(Kind.FUNDAMENTAL),
    AERIAL_COMBAT(Kind.FUNDAMENTAL),
    ENVIRONMENT_AWARENESS(Kind.FUNDAMENTAL),
    EQUIPMENT_MANAGEMENT(Kind.FUNDAMENTAL),
    TACTICAL_ADAPTATION(Kind.FUNDAMENTAL),
    STRAFING(Kind.FUNDAMENTAL, GROUND_MOVEMENT),
    DEFENSIVE_POSITIONING(Kind.FUNDAMENTAL, POSITIONING, THREAT_ASSESSMENT),
    PROJECTILE_PREDICTION(Kind.FUNDAMENTAL, AIM_TRACKING, PREDICTION),
    POTION_MANAGEMENT(Kind.SPECIALTY, RESOURCE_MANAGEMENT, HEALING_AWARENESS),
    ATTRIBUTE_SWAP(Kind.SPECIALTY, TIMING, EQUIPMENT_MANAGEMENT, REACTION),
    PEARL_TECH(Kind.SPECIALTY, AIM_TRACKING, TIMING, PROJECTILE_PREDICTION),
    ELYTRA_CONTROL(Kind.SPECIALTY, AERIAL_COMBAT, TIMING),
    SWORD(Kind.WEAPON, AIM_TRACKING, SPACING, TIMING, STRAFING),
    AXE(Kind.WEAPON, AIM_TRACKING, SPACING, TIMING, STRAFING),
    MACE(Kind.WEAPON, AERIAL_COMBAT, TIMING, SPACING, AIM_TRACKING),
    SPEAR(Kind.WEAPON, SPACING, TIMING, AIM_TRACKING, GROUND_MOVEMENT),
    BOW(Kind.WEAPON, AIM_TRACKING, PROJECTILE_PREDICTION);

    public enum Kind { FUNDAMENTAL, WEAPON, SPECIALTY }

    private final Kind kind;
    private final List<Skill> prerequisites;

    Skill(Kind kind, Skill... prerequisites) {
        this.kind = kind;
        this.prerequisites = List.of(prerequisites);
    }

    public Kind kind() { return kind; }
    public List<Skill> prerequisites() { return prerequisites; }
}
