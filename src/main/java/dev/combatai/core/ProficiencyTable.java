package dev.combatai.core;

import java.util.EnumMap;
import java.util.Map;

/**
 * Independent per-skill proficiencies (spec 28.5). Prerequisite fundamentals speed up learning
 * and give a small, capped starting floor — transfer helps, but never grants instant mastery.
 */
public final class ProficiencyTable {
    public static final double TRANSFER_CAP = 0.30;
    public static final double TRANSFER_FACTOR = 0.40;
    public static final double BASE_RATE = 0.04;
    public static final double LEARNING_BOOST = 1.5;

    private final EnumMap<Skill, Double> mastery = new EnumMap<>(Skill.class);

    public double mastery(Skill s) { return mastery.getOrDefault(s, 0.0); }

    public double prerequisiteAverage(Skill s) {
        if (s.prerequisites().isEmpty()) return 0.0;
        double sum = 0;
        for (Skill p : s.prerequisites()) sum += effective(p);
        return sum / s.prerequisites().size();
    }

    public double transferFloor(Skill s) {
        return Math.min(TRANSFER_CAP, TRANSFER_FACTOR * prerequisiteAverage(s));
    }

    /** What the bot can actually do right now: earned mastery, or the capped transfer floor if higher. */
    public double effective(Skill s) { return Math.max(mastery(s), transferFloor(s)); }

    public void learn(Skill s, double amount) {
        double rate = BASE_RATE * amount * (1.0 + LEARNING_BOOST * prerequisiteAverage(s));
        double m = mastery(s);
        mastery.put(s, m + (1.0 - m) * Math.min(1.0, rate));
    }

    public ProficiencyTable copy() {
        ProficiencyTable t = new ProficiencyTable();
        t.mastery.putAll(mastery);
        return t;
    }

    public Map<Skill, Double> snapshot() {
        Map<Skill, Double> m = new EnumMap<>(Skill.class);
        for (Skill s : Skill.values()) m.put(s, mastery(s));
        return m;
    }

    /** L1 distance between earned masteries; used to show bots differ because of experience. */
    public double distance(ProficiencyTable o) {
        double d = 0;
        for (Skill s : Skill.values()) d += Math.abs(mastery(s) - o.mastery(s));
        return d;
    }
}
