package dev.combatai.exec;

import dev.combatai.core.CombatContext;

/**
 * Turns one chosen technique into per-tick control frames. ABORTED = preconditions failed or it was
 * pre-empted (not the bot's fault, no learning). FAILED = it was attempted and missed (teaches).
 */
public interface TechniqueExecutor {
    enum Status { RUNNING, SUCCEEDED, FAILED, ABORTED }

    String techniqueId();
    ControlFrame next(CombatContext ctx, Observation obs);
    Status status();
    String detail();
    /** Continuous movement has no meaningful success signal, so it does not feed learning. */
    default boolean reportsOutcome() { return true; }
}
