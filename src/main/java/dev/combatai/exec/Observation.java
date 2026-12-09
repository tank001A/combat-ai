package dev.combatai.exec;

/** Per-tick feedback the executor cannot get from CombatContext: last attack result, cooldown, slot, view pitch. */
public record Observation(int currentSlot, boolean attackReady, boolean lastAttackHit, boolean opponentShieldDisabled, double pitch) {
    public Observation(int currentSlot, boolean attackReady, boolean lastAttackHit, boolean opponentShieldDisabled) {
        this(currentSlot, attackReady, lastAttackHit, opponentShieldDisabled, 0.0);
    }
    public static Observation at(int slot) { return new Observation(slot, true, false, false, 0.0); }
    public Observation ready(boolean r) { return new Observation(currentSlot, r, lastAttackHit, opponentShieldDisabled, pitch); }
    public Observation hit(boolean h) { return new Observation(currentSlot, attackReady, h, opponentShieldDisabled, pitch); }
    public Observation shieldDisabled(boolean d) { return new Observation(currentSlot, attackReady, lastAttackHit, d, pitch); }
    public Observation pitch(double p) { return new Observation(currentSlot, attackReady, lastAttackHit, opponentShieldDisabled, p); }
}
