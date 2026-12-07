package dev.combatai.core;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Shared opponent learning (spec 28.6). Keyed by opponent only — never by weapon or discipline —
 * so observations carry over. Confidence shrinks toward zero with little evidence, decays with
 * age, and expires entirely after a TTL. Limited observations are never treated as absolute.
 */
public final class OpponentMemory {
    public static final long TTL_TICKS = 20L * 60 * 20;          // 20 minutes
    public static final double HALF_LIFE_TICKS = 20.0 * 60 * 5;  // 5 minutes
    private static final double PRIOR_WEIGHT = 3.0;

    private static final class Evidence {
        double positive, negative;
        long lastTick;
        Evidence copy() { Evidence e = new Evidence(); e.positive = positive; e.negative = negative; e.lastTick = lastTick; return e; }
    }

    private final Map<String, EnumMap<Tendency, Evidence>> data = new HashMap<>();

    public void observe(String opponent, Tendency t, boolean present, long tick) {
        Evidence e = data.computeIfAbsent(opponent, k -> new EnumMap<>(Tendency.class))
                .computeIfAbsent(t, k -> new Evidence());
        if (tick - e.lastTick > TTL_TICKS) { e.positive = 0; e.negative = 0; }
        if (present) e.positive++; else e.negative++;
        e.lastTick = tick;
    }

    /** 0 = nothing worth exploiting, approaching 1 = strong, fresh, consistent evidence. */
    public double confidence(String opponent, Tendency t, long now) {
        EnumMap<Tendency, Evidence> m = data.get(opponent);
        if (m == null) return 0.0;
        Evidence e = m.get(t);
        if (e == null) return 0.0;
        long age = now - e.lastTick;
        if (age > TTL_TICKS) return 0.0;
        double n = e.positive + e.negative;
        double posterior = (e.positive + 1.0) / (n + 2.0);
        double strength = Math.max(0.0, (posterior - 0.5) * 2.0);
        double weight = n / (n + PRIOR_WEIGHT);
        double freshness = Math.pow(0.5, Math.max(0, age) / HALF_LIFE_TICKS);
        return strength * weight * freshness;
    }

    public void prune(long now) {
        for (Iterator<EnumMap<Tendency, Evidence>> it = data.values().iterator(); it.hasNext(); ) {
            EnumMap<Tendency, Evidence> m = it.next();
            m.values().removeIf(e -> now - e.lastTick > TTL_TICKS);
            if (m.isEmpty()) it.remove();
        }
    }

    public int trackedOpponents() { return data.size(); }

    public OpponentMemory copy() {
        OpponentMemory c = new OpponentMemory();
        data.forEach((k, v) -> {
            EnumMap<Tendency, Evidence> m = new EnumMap<>(Tendency.class);
            v.forEach((t, e) -> m.put(t, e.copy()));
            c.data.put(k, m);
        });
        return c;
    }
}
