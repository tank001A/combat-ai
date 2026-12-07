package dev.combatai.exec;

import dev.combatai.core.Equip;
import dev.combatai.core.MaceRules;

import java.util.EnumMap;
import java.util.Map;

/** Which hotbar slot (0-8) holds what. Slot order matters: the axe must come AFTER the mace for stun slams (tick lockout). */
public final class Hotbar {
    private final Map<SlotRole, Integer> slots = new EnumMap<>(SlotRole.class);

    public Hotbar put(SlotRole role, int slot) { slots.put(role, slot); return this; }
    public int slot(SlotRole role) { return slots.getOrDefault(role, -1); }
    public boolean has(SlotRole role) { return slot(role) >= 0; }

    /** Mace slot for a given fall: breach below ~7 blocks, density above, falling back to whichever exists. */
    public int maceFor(double fallDistance) {
        SlotRole preferred = MaceRules.preferredMace(fallDistance) == Equip.BREACH_MACE ? SlotRole.BREACH_MACE : SlotRole.DENSITY_MACE;
        SlotRole other = preferred == SlotRole.BREACH_MACE ? SlotRole.DENSITY_MACE : SlotRole.BREACH_MACE;
        if (has(preferred)) return slot(preferred);
        if (has(other)) return slot(other);
        return slot(SlotRole.MACE);
    }

    /** True when the axe sits after every mace slot, so its swap wins the same-tick priority. */
    public boolean axeAfterMace() {
        if (!has(SlotRole.AXE)) return false;
        int axe = slot(SlotRole.AXE);
        for (SlotRole r : new SlotRole[]{SlotRole.MACE, SlotRole.BREACH_MACE, SlotRole.DENSITY_MACE})
            if (has(r) && slot(r) > axe) return false;
        return true;
    }
}
