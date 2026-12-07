package dev.combatai.exec;

/** Per-tick feedback the executor cannot get from CombatContext: what the last attack did, cooldown, selected slot. */
public record Observation(int currentSlot, boolean attackReady, boolean lastAttackHit, boolean opponentShieldDisabled) {
    public static Observation at(int slot) { return new Observation(slot, true, false, false); }
    public Observation ready(boolean r) { return new Observation(currentSlot, r, lastAttackHit, opponentShieldDisabled); }
    public Observation hit(boolean h) { return new Observation(currentSlot, attackReady, h, opponentShieldDisabled); }
    public Observation shieldDisabled(boolean d) { return new Observation(currentSlot, attackReady, lastAttackHit, d); }
}
