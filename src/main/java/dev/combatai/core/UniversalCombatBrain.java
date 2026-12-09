package dev.combatai.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ONE shared combat intelligence per bot (spec 28.1). The eight disciplines contribute rules,
 * techniques and affinities to this single object; they never get separate brains.
 *
 * Loop (spec 28.8): evaluate context -> filter applicable techniques -> score -> choose ->
 * (caller executes) -> report outcome -> update shared knowledge.
 */
public final class UniversalCombatBrain {
    private static final double SUCCESS_EMA = 0.15;

    private final ProficiencyTable proficiency;
    private final OpponentMemory memory;
    private final Map<String, Technique> library = new LinkedHashMap<>();
    private final Map<String, Double> successRate = new HashMap<>(); // shared across all disciplines

    public UniversalCombatBrain() {
        this(new ProficiencyTable(), new OpponentMemory(), Techniques.builtIn());
    }

    private UniversalCombatBrain(ProficiencyTable p, OpponentMemory m, List<Technique> techniques) {
        this.proficiency = p;
        this.memory = m;
        for (Technique t : techniques) library.put(t.id, t);
    }

    public void register(Technique t) { library.put(t.id, t); }
    public ProficiencyTable proficiency() { return proficiency; }
    public OpponentMemory memory() { return memory; }
    public Technique technique(String id) { return library.get(id); }
    public List<Technique> techniques() { return List.copyOf(library.values()); }

    public UniversalCombatBrain copy() {
        UniversalCombatBrain c = new UniversalCombatBrain(proficiency.copy(), memory.copy(), techniques());
        c.successRate.putAll(successRate);
        return c;
    }

    public double proficiencyFor(Technique t) {
        if (t.skills.isEmpty()) return 0.0;
        double sum = 0;
        for (Skill s : t.skills) sum += proficiency.effective(s);
        return sum / t.skills.size();
    }

    public List<Technique> applicable(CombatContext ctx) {
        List<Technique> out = new ArrayList<>();
        for (Technique t : library.values()) if (t.evaluate(ctx).applicable()) out.add(t);
        return out;
    }

    /** Score of one technique in this context, or NaN if its requirements are not met. */
    public double scoreOf(CombatContext ctx, String techniqueId) {
        Technique t = library.get(techniqueId);
        if (t == null || !t.evaluate(ctx).applicable()) return Double.NaN;
        return score(t, ctx);
    }

    private double score(Technique t, CombatContext ctx) {
        double prof = proficiencyFor(t);
        double learned = 0.75 + 0.5 * successRate.getOrDefault(t.id, 0.5);
        double tendency = 0;
        for (Tendency tn : t.exploits) tendency = Math.max(tendency, memory.confidence(ctx.opponentId, tn, ctx.tick));
        double affinity = t.affinity.contains(ctx.discipline) ? 1.15 : 1.0; // soft bonus, never a restriction
        double skillFactor = 0.4 + 0.6 * (t.reflex ? Math.max(prof, 0.6) : prof);
        double survival = t.survival ? 1.0 + 3.0 * Math.max(0.0, 0.5 - ctx.health) : 1.0;
        double benefit = t.utility * t.relevance(ctx) * skillFactor * learned * (1.0 + 0.6 * tendency) * affinity * survival * (t.urgent ? 2.5 : 1.0);
        double penalty = 0.35 * t.risk * (1.0 - 0.5 * prof);
        return benefit - penalty;
    }

    public Decision decide(CombatContext ctx) {
        List<Decision.Scored> ranked = new ArrayList<>();
        Map<String, List<String>> rejected = new LinkedHashMap<>();
        for (Technique t : library.values()) {
            Technique.Applicability a = t.evaluate(ctx);
            if (a.applicable()) ranked.add(new Decision.Scored(t, score(t, ctx)));
            else rejected.put(t.id, a.unmet());
        }
        ranked.sort(Comparator.comparingDouble(Decision.Scored::score).reversed());
        Decision.Scored best = ranked.get(0); // track_target has no requirements, so this is never empty
        return new Decision(best.technique(), best.score(), List.copyOf(ranked), rejected);
    }

    /** Direct practice signal for skills that are not tied to one technique (e.g. aim after each swing). */
    public void practice(Skill skill, double amount) { proficiency.learn(skill, amount); }

    /** Observe the outcome and update shared knowledge (spec 28.8 final steps). */
    public void report(Outcome o) {
        Technique t = library.get(o.techniqueId());
        if (t != null) {
            for (Skill s : t.skills) proficiency.learn(s, o.success() ? 1.0 : 0.4); // failures still teach
            double old = successRate.getOrDefault(t.id, 0.5);
            successRate.put(t.id, old + SUCCESS_EMA * ((o.success() ? 1.0 : 0.0) - old));
        }
        if (o.opponentId() != null) {
            for (Map.Entry<Tendency, Boolean> e : o.observations().entrySet())
                memory.observe(o.opponentId(), e.getKey(), e.getValue(), o.tick());
        }
    }
}
