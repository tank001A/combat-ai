package dev.combatai.core;

import java.util.Map;

/** Result of executing a technique: feeds proficiencies, technique stats and opponent memory. */
public record Outcome(String techniqueId, boolean success, String opponentId, long tick,
                      Map<Tendency, Boolean> observations) {
    public static Outcome of(String techniqueId, boolean success) {
        return new Outcome(techniqueId, success, null, 0L, Map.of());
    }
}
