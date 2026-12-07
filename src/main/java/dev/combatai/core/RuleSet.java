package dev.combatai.core;

/**
 * The rules of the current encounter. Techniques consult these instead of checking which
 * discipline the bot "belongs" to, so a Pot specialist in UHC adapts to UHC's real rules.
 * Defaults per discipline approximate common server conventions; override per server.
 */
public record RuleSet(boolean naturalRegen, boolean potionsAllowed, boolean elytraAllowed, boolean windChargesAllowed) {
}
