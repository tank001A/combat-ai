package dev.combatai.core;

/** The eight PvP disciplines. They contribute rules and specialised knowledge to ONE shared brain. */
public enum Discipline {
    MACE(new RuleSet(true, true, true, true)),
    SPEAR_MACE(new RuleSet(true, true, false, true)),
    ELYTRA_SPEAR(new RuleSet(true, true, true, true)),
    DIAMOND_SMP(new RuleSet(true, true, true, true)),
    SMP(new RuleSet(true, true, true, true)),
    UHC(new RuleSet(false, false, false, false)),
    NETHERITE_POT(new RuleSet(true, true, false, false)),
    DIAMOND_POT(new RuleSet(true, true, false, false));

    private final RuleSet defaultRules;

    Discipline(RuleSet defaultRules) { this.defaultRules = defaultRules; }

    public RuleSet defaultRules() { return defaultRules; }
}
