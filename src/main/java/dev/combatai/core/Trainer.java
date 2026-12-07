package dev.combatai.core;

import java.util.List;
import java.util.Random;

/**
 * Simulated experience so specialists EMERGE from play instead of being hardcoded. Each
 * discipline has a typical loadout mix; outcomes succeed with probability tied to current
 * proficiency, so skills grow only for what the bot actually practises.
 */
public final class Trainer {
    private Trainer() { }

    public static UniversalCombatBrain train(Discipline d, int episodes, long seed) {
        UniversalCombatBrain brain = new UniversalCombatBrain();
        simulate(brain, d, episodes, new Random(seed));
        return brain;
    }

    public static void simulate(UniversalCombatBrain brain, Discipline d, int episodes, Random r) {
        for (int i = 0; i < episodes; i++) {
            CombatContext ctx = sample(d, r, i * 20L);
            Technique pick;
            if (r.nextDouble() < 0.25) {                 // exploration so every usable skill gets practice
                List<Technique> options = brain.applicable(ctx);
                pick = options.get(r.nextInt(options.size()));
            } else {
                pick = brain.decide(ctx).chosen();
            }
            double p = Math.min(0.95, 0.30 + 0.65 * brain.proficiencyFor(pick));
            brain.report(Outcome.of(pick.id, r.nextDouble() < p));
        }
    }

    /** Repeat one technique n successful times (deterministic practice for tests). */
    public static void drill(UniversalCombatBrain brain, String techniqueId, int n) {
        for (int i = 0; i < n; i++) brain.report(Outcome.of(techniqueId, true));
    }

    public static CombatContext sample(Discipline d, Random r, long tick) {
        CombatContext.Builder b = CombatContext.builder(d).tick(tick).opponent("sparring")
                .health(0.2 + 0.8 * r.nextDouble())
                .distance(1.5 + 8.5 * r.nextDouble())
                .heightAdvantage(-1 + 3 * r.nextDouble())
                .opponentShielding(r.nextDouble() < 0.25)
                .speed(r.nextDouble() < 0.5 ? 0.0 : 0.6 * r.nextDouble())
                .opponentHealth(0.2 + 0.8 * r.nextDouble())
                .opponentHasTotem(r.nextDouble() < 0.7)
                .opponentAirborne(r.nextDouble() < 0.15)
                .opponentPearlInFlight(r.nextDouble() < 0.10)
                .buffsActive(r.nextDouble() < 0.85)
                .elytraDurability(0.1 + 0.9 * r.nextDouble());
        if (r.nextDouble() < 0.2) b.env(Env.TIGHT_SPACE);

        switch (d) {
            case MACE -> {
                b.weapon(Weapon.MACE);
                maceKit(b, r, true);
                threeWayEnvironment(b, r, 0.40, 0.35, true);
            }
            case SPEAR_MACE -> {
                b.weapon(r.nextBoolean() ? Weapon.SPEAR : Weapon.MACE).available(Weapon.SPEAR, Weapon.MACE, Weapon.SWORD, Weapon.AXE)
                        .equip(Equip.SPEAR_LUNGE).item(Item.GOLDEN_APPLE, 3);
                maceKit(b, r, false);
                threeWayEnvironment(b, r, 0.60, 0.40, false);
            }
            case ELYTRA_SPEAR -> {
                b.weapon(Weapon.SPEAR).equip(Equip.ELYTRA).item(Item.FIREWORK, 16).item(Item.WIND_CHARGE, 3);
                double roll = r.nextDouble();
                if (roll < 0.50) b.env(Env.GLIDING, Env.AIRBORNE).fallDistance(2);
                else if (roll < 0.60) b.env(Env.AIRBORNE).fallDistance(r.nextDouble() * 4);
                else b.env(Env.ON_GROUND);
            }
            case DIAMOND_SMP, SMP -> {
                Weapon[] pool = {Weapon.SWORD, Weapon.AXE, Weapon.MACE, Weapon.BOW};
                b.weapon(pool[r.nextInt(pool.length)]).available(pool).equip(Equip.SHIELD)
                        .item(Item.GOLDEN_APPLE, 6).item(Item.ARROW, 32).item(Item.HEALING_POTION, 3);
                maceKit(b, r, true);
                threeWayEnvironment(b, r, 0.60, 0.25, true);
            }
            case UHC -> {
                Weapon[] pool = {Weapon.SWORD, Weapon.AXE, Weapon.BOW};
                b.weapon(pool[r.nextInt(pool.length)]).equip(Equip.SHIELD)
                        .item(Item.GOLDEN_APPLE, 5).item(Item.ARROW, 40);
                b.env(Env.ON_GROUND);
            }
            case NETHERITE_POT, DIAMOND_POT -> {
                b.weapon(Weapon.SWORD).item(Item.HEALING_POTION, 24).item(Item.ENDER_PEARL, 8).item(Item.GOLDEN_APPLE, 2);
                b.env(Env.ON_GROUND);
            }
        }
        return b.build();
    }

    /** Typical mace kit (PvP Club style): two maces, totems, pearls, wind charges, buff potions. */
    private static void maceKit(CombatContext.Builder b, Random r, boolean elytra) {
        b.available(Weapon.SWORD, Weapon.AXE, Weapon.MACE).equip(Equip.BREACH_MACE, Equip.DENSITY_MACE)
                .item(Item.WIND_CHARGE, 8).item(Item.ENDER_PEARL, 4).item(Item.TOTEM, 2).item(Item.BUFF_POTION, 2)
                .item(Item.GOLDEN_APPLE, 4).windBurstLevel(1 + r.nextInt(3));
        if (r.nextDouble() < 0.9) b.equip(Equip.TOTEM_OFFHAND);
        if (elytra) b.equip(Equip.ELYTRA);
    }

    /** Ground / falling / gliding mix. Glide only if the bot actually wears an elytra. */
    private static void threeWayEnvironment(CombatContext.Builder b, Random r, double ground, double air, boolean elytra) {
        double roll = r.nextDouble();
        if (roll < ground || (!elytra && roll >= ground + air)) {
            b.env(Env.ON_GROUND).heightAboveGround(0);
        } else if (roll < ground + air) {
            b.env(Env.AIRBORNE).fallDistance(1.5 + 6.5 * r.nextDouble())
                    .heightAdvantage(1 + 7 * r.nextDouble()).heightAboveGround(2 + 6 * r.nextDouble());
        } else {
            b.env(Env.GLIDING, Env.AIRBORNE).fallDistance(1 + 4 * r.nextDouble())
                    .heightAdvantage(2 + 10 * r.nextDouble()).heightAboveGround(3 + 17 * r.nextDouble());
        }
    }
}
