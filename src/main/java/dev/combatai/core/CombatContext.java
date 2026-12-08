package dev.combatai.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Immutable snapshot of everything the brain needs to evaluate techniques (spec 28.8 CONTEXT EVALUATION). */
public final class CombatContext {
    public final Discipline discipline;
    public final RuleSet rules;
    public final Weapon weapon;                 // currently held
    public final Set<Weapon> available;         // weapons on the hotbar (needed for attribute swaps)
    public final Set<Equip> equipment;
    public final Map<Item, Integer> items;
    public final Set<Env> env;
    public final double health;                 // 0..1
    public final double fallDistance;           // blocks
    public final double fallSpeed;              // blocks per tick, downward
    public final double speed;                  // horizontal blocks per tick
    public final double heightAdvantage;        // blocks above opponent (negative = below)
    public final double heightAboveGround;      // blocks above the floor beneath the bot
    public final double distance;               // blocks to opponent
    public final int windBurstLevel;            // level on the bot's density/wind-burst mace
    public final double hunger;                 // 0..1 (lunge costs hunger)
    public final double elytraDurability;       // 0..1
    public final boolean buffsActive;           // strength + speed currently active
    public final boolean axeAfterMace;          // axe bound later in hotbar than mace (tick lockout)
    public final boolean justHit;               // the bot took damage this tick (hit-reaction techniques)
    public final boolean opponentShielding;
    public final boolean opponentAirborne;
    public final boolean opponentGliding;
    public final boolean opponentHasTotem;
    public final boolean opponentPearlInFlight;
    public final double opponentHealth;         // 0..1
    public final String opponentId;
    public final long tick;

    private CombatContext(Builder b) {
        this.discipline = b.discipline;
        this.rules = b.rules != null ? b.rules : b.discipline.defaultRules();
        this.weapon = b.weapon;
        EnumSet<Weapon> av = EnumSet.noneOf(Weapon.class);
        av.addAll(b.available);
        av.add(b.weapon);
        this.available = Collections.unmodifiableSet(av);
        this.equipment = Collections.unmodifiableSet(EnumSet.copyOf(b.equipment));
        this.items = Collections.unmodifiableMap(new EnumMap<>(b.items));
        this.env = Collections.unmodifiableSet(EnumSet.copyOf(b.env));
        this.health = b.health;
        this.fallDistance = b.fallDistance;
        this.fallSpeed = b.fallSpeed;
        this.speed = b.speed;
        this.heightAdvantage = b.heightAdvantage;
        this.heightAboveGround = b.heightAboveGround;
        this.distance = b.distance;
        this.windBurstLevel = b.windBurstLevel;
        this.hunger = b.hunger;
        this.elytraDurability = b.elytraDurability;
        this.buffsActive = b.buffsActive;
        this.axeAfterMace = b.axeAfterMace;
        this.justHit = b.justHit;
        this.opponentShielding = b.opponentShielding;
        this.opponentAirborne = b.opponentAirborne;
        this.opponentGliding = b.opponentGliding;
        this.opponentHasTotem = b.opponentHasTotem;
        this.opponentPearlInFlight = b.opponentPearlInFlight;
        this.opponentHealth = b.opponentHealth;
        this.opponentId = b.opponentId;
        this.tick = b.tick;
    }

    public int count(Item item) { return items.getOrDefault(item, 0); }
    public boolean has(Item item) { return count(item) > 0; }
    public boolean has(Equip e) { return equipment.contains(e); }
    public boolean in(Env e) { return env.contains(e); }
    public boolean hasWeapon(Weapon w) { return available.contains(w); }
    public boolean opponentInAir() { return opponentAirborne || opponentGliding; }

    public static Builder builder(Discipline d) { return new Builder(d); }

    public static final class Builder {
        private final Discipline discipline;
        private RuleSet rules;
        private Weapon weapon = Weapon.FIST;
        private final Set<Weapon> available = EnumSet.noneOf(Weapon.class);
        private final Set<Equip> equipment = EnumSet.noneOf(Equip.class);
        private final Map<Item, Integer> items = new EnumMap<>(Item.class);
        private final Set<Env> env = EnumSet.noneOf(Env.class);
        private double health = 1.0, fallDistance, fallSpeed = 0.8, speed, heightAdvantage, heightAboveGround,
                distance = 3.0, hunger = 1.0, elytraDurability = 1.0, opponentHealth = 1.0;
        private int windBurstLevel = 1;
        private boolean buffsActive = true, axeAfterMace = true, justHit, opponentShielding, opponentAirborne,
                opponentGliding, opponentHasTotem = true, opponentPearlInFlight;
        private String opponentId = "unknown";
        private long tick;

        private Builder(Discipline d) { this.discipline = d; }

        public Builder rules(RuleSet r) { rules = r; return this; }
        public Builder weapon(Weapon w) { weapon = w; return this; }
        public Builder available(Weapon... w) { available.addAll(Arrays.asList(w)); return this; }
        public Builder equip(Equip... e) { equipment.addAll(Arrays.asList(e)); return this; }
        public Builder item(Item i, int n) { items.put(i, n); return this; }
        public Builder env(Env... e) { env.addAll(Arrays.asList(e)); return this; }
        public Builder health(double h) { health = h; return this; }
        public Builder fallDistance(double f) { fallDistance = f; return this; }
        public Builder fallSpeed(double f) { fallSpeed = f; return this; }
        public Builder speed(double s) { speed = s; return this; }
        public Builder heightAdvantage(double h) { heightAdvantage = h; return this; }
        public Builder heightAboveGround(double h) { heightAboveGround = h; return this; }
        public Builder distance(double d) { distance = d; return this; }
        public Builder windBurstLevel(int l) { windBurstLevel = l; return this; }
        public Builder hunger(double h) { hunger = h; return this; }
        public Builder elytraDurability(double d) { elytraDurability = d; return this; }
        public Builder buffsActive(boolean b) { buffsActive = b; return this; }
        public Builder axeAfterMace(boolean b) { axeAfterMace = b; return this; }
        public Builder justHit(boolean j) { justHit = j; return this; }
        public Builder opponentShielding(boolean s) { opponentShielding = s; return this; }
        public Builder opponentAirborne(boolean a) { opponentAirborne = a; return this; }
        public Builder opponentGliding(boolean g) { opponentGliding = g; return this; }
        public Builder opponentHasTotem(boolean t) { opponentHasTotem = t; return this; }
        public Builder opponentPearlInFlight(boolean p) { opponentPearlInFlight = p; return this; }
        public Builder opponentHealth(double h) { opponentHealth = h; return this; }
        public Builder opponent(String id) { opponentId = id; return this; }
        public Builder tick(long t) { tick = t; return this; }
        public CombatContext build() { return new CombatContext(this); }
    }
}
