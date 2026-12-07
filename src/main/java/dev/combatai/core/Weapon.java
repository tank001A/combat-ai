package dev.combatai.core;

/** Weapons the brain understands. Each maps to an independent proficiency skill (spec 28.5). */
public enum Weapon {
    FIST(null, 3.0, true),
    SWORD(Skill.SWORD, 3.0, true),
    AXE(Skill.AXE, 3.0, true),
    MACE(Skill.MACE, 3.0, true),
    SPEAR(Skill.SPEAR, 4.5, true),
    BOW(Skill.BOW, 20.0, false);

    private final Skill skill;
    private final double reach;
    private final boolean melee;

    Weapon(Skill skill, double reach, boolean melee) {
        this.skill = skill;
        this.reach = reach;
        this.melee = melee;
    }

    /** Proficiency skill for this weapon, or null (bare hands have none). */
    public Skill skill() { return skill; }
    public double reach() { return reach; }
    public boolean melee() { return melee; }
}
