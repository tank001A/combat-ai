package dev.combatai.exec;

import dev.combatai.core.CombatContext;
import dev.combatai.core.Decision;
import dev.combatai.core.Outcome;
import dev.combatai.core.Technique;
import dev.combatai.core.UniversalCombatBrain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Glue between the shared brain and the executors. Each tick: pick the best-ranked technique that
 * has an executor, run it, and when it finishes report the outcome so the brain learns.
 * Techniques that abort at the start are blocked briefly so the bot does not retry them every tick.
 */
public final class BotController {
    static final long ABORT_BLOCK_TICKS = 40;

    private final UniversalCombatBrain brain;
    private Hotbar hotbar;
    private TechniqueExecutor active;
    private final Map<String, Long> blockedUntil = new HashMap<>();
    private List<String> skippedNoExecutor = List.of();
    private String forced;
    private String lastFinished = "none";

    /** Test hook: run this technique next regardless of the brain's ranking (the brain is covered by unit tests). */
    public void force(String techniqueId) { this.forced = techniqueId; }
    public String lastFinished() { return lastFinished; }

    public BotController(UniversalCombatBrain brain, Hotbar hotbar) {
        this.brain = brain;
        this.hotbar = hotbar;
    }

    /** The hotbar is rescanned from the live inventory every few ticks. */
    public void setHotbar(Hotbar hotbar) { this.hotbar = hotbar; }

    public String activeTechnique() { return active == null ? null : active.techniqueId(); }
    public List<String> skippedNoExecutor() { return skippedNoExecutor; }

    public ControlFrame tick(CombatContext ctx, Observation obs) {
        // Urgent pre-emption: a lost offhand totem or a fresh hit (jump reset) interrupts whatever is running.
        if (active != null) {
            Technique top = brain.decide(ctx).chosen();
            Technique running = brain.technique(active.techniqueId());
            boolean runningUrgent = running != null && running.urgent;
            if (top.urgent && !runningUrgent && !top.id.equals(active.techniqueId())
                    && Executors.create(top.id, hotbar).isPresent()) {
                active = null; // aborted by pre-emption: no learning
            }
        }
        if (active == null) startNext(ctx);

        ControlFrame frame = active.next(ctx, obs);
        if (active.status() != TechniqueExecutor.Status.RUNNING) finish(ctx);
        return frame;
    }

    private void startNext(CombatContext ctx) {
        if (forced != null) {
            Optional<TechniqueExecutor> f = Executors.create(forced, hotbar);
            forced = null;
            if (f.isPresent()) { active = f.get(); return; }
        }
        Decision d = brain.decide(ctx);
        List<String> skipped = new ArrayList<>();
        for (Decision.Scored sc : d.ranked()) {
            String id = sc.technique().id;
            if (blockedUntil.getOrDefault(id, 0L) > ctx.tick) continue;
            Optional<TechniqueExecutor> ex = Executors.create(id, hotbar);
            if (ex.isPresent()) { active = ex.get(); skippedNoExecutor = skipped; return; }
            skipped.add(id);
        }
        skippedNoExecutor = skipped;
        active = Executors.create("track_target", hotbar).orElseThrow();
    }

    private void finish(CombatContext ctx) {
        TechniqueExecutor done = active;
        active = null;
        lastFinished = done.techniqueId() + " " + done.status() + " (" + done.detail() + ")";
        switch (done.status()) {
            case SUCCEEDED, FAILED -> {
                if (done.reportsOutcome())
                    brain.report(new Outcome(done.techniqueId(), done.status() == TechniqueExecutor.Status.SUCCEEDED,
                            ctx.opponentId, ctx.tick, Map.of()));
            }
            case ABORTED -> blockedUntil.put(done.techniqueId(), ctx.tick + ABORT_BLOCK_TICKS);
            default -> { }
        }
    }
}
