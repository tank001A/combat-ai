package dev.combatai.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * A combat technique with explicit requirements. Scope records WHY it is usable (universal,
 * weapon, equipment, environment, discipline rules, situational) — never WHO may use it.
 * Discipline "affinity" is only a soft score bonus, so no bot is locked to its specialisation.
 */
public final class Technique {
    public enum Scope { UNIVERSAL, WEAPON, EQUIPMENT, ENVIRONMENT, DISCIPLINE, SITUATIONAL }

    public record Requirement(String description, Predicate<CombatContext> test) { }

    public record Applicability(boolean applicable, List<String> unmet) { }

    public final String id;
    public final Scope scope;
    public final Set<Skill> skills;
    public final double utility;
    public final double risk;
    public final Set<Discipline> affinity;
    public final Set<Tendency> exploits;
    /** Survival moves get stronger as health drops; reflex moves are simple enough that low training barely matters. */
    public final boolean survival, reflex, urgent;
    private final List<Requirement> requirements;
    private final ToDoubleFunction<CombatContext> relevance;

    private Technique(Builder b) {
        this.id = b.id;
        this.scope = b.scope;
        this.skills = b.skills;
        this.utility = b.utility;
        this.risk = b.risk;
        this.affinity = b.affinity;
        this.exploits = b.exploits;
        this.survival = b.survival;
        this.reflex = b.reflex;
        this.urgent = b.urgent;
        this.requirements = List.copyOf(b.requirements);
        this.relevance = b.relevance;
    }

    /** Spec 28.3: check equipment, mechanics, resources, positioning and environment before selecting. */
    public Applicability evaluate(CombatContext ctx) {
        List<String> unmet = new ArrayList<>();
        for (Requirement r : requirements) {
            if (!r.test().test(ctx)) unmet.add(r.description());
        }
        return new Applicability(unmet.isEmpty(), unmet);
    }

    public double relevance(CombatContext ctx) { return clamp(relevance.applyAsDouble(ctx), 0.0, 1.0); }

    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    public static Builder builder(String id, Scope scope) { return new Builder(id, scope); }

    public static final class Builder {
        private final String id;
        private final Scope scope;
        private final Set<Skill> skills = EnumSet.noneOf(Skill.class);
        private double utility = 0.5, risk = 0.1;
        private final Set<Discipline> affinity = EnumSet.noneOf(Discipline.class);
        private final Set<Tendency> exploits = EnumSet.noneOf(Tendency.class);
        private final List<Requirement> requirements = new ArrayList<>();
        private ToDoubleFunction<CombatContext> relevance = c -> 1.0;
        private boolean survival, reflex, urgent;

        private Builder(String id, Scope scope) { this.id = id; this.scope = scope; }

        public Builder skills(Skill... s) { skills.addAll(Arrays.asList(s)); return this; }
        public Builder utility(double u) { utility = u; return this; }
        public Builder risk(double r) { risk = r; return this; }
        public Builder affinity(Discipline... d) { affinity.addAll(Arrays.asList(d)); return this; }
        public Builder exploits(Tendency... t) { exploits.addAll(Arrays.asList(t)); return this; }
        public Builder requires(String description, Predicate<CombatContext> test) {
            requirements.add(new Requirement(description, test));
            return this;
        }
        public Builder relevance(ToDoubleFunction<CombatContext> f) { relevance = f; return this; }
        public Builder survival() { survival = true; return this; }
        public Builder reflex() { reflex = true; return this; }
        /** Outranks ordinary attacks: being one hit from death without it (e.g. no offhand totem). */
        public Builder urgent() { urgent = true; return this; }
        public Technique build() { return new Technique(this); }
    }
}
