package dev.combatai.core;

import java.util.List;
import java.util.Map;

/** Chosen technique plus the full reasoning: ranked candidates and why others were rejected. */
public record Decision(Technique chosen, double score, List<Scored> ranked, Map<String, List<String>> rejected) {
    public record Scored(Technique technique, double score) { }

    public boolean wasRejected(String techniqueId) { return rejected.containsKey(techniqueId); }

    public int rankOf(String techniqueId) {
        for (int i = 0; i < ranked.size(); i++) if (ranked.get(i).technique().id.equals(techniqueId)) return i;
        return -1;
    }
}
