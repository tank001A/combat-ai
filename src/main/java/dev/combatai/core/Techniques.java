package dev.combatai.core;

import static dev.combatai.core.Technique.Scope.*;
import static dev.combatai.core.Technique.clamp;
import static dev.combatai.core.Discipline.*;

import java.util.ArrayList;
import java.util.List;

/** Built-in technique library: universal fundamentals plus weapon/equipment/discipline knowledge. */
public final class Techniques {
    private Techniques() { }

    public static List<Technique> builtIn() {
        List<Technique> l = new ArrayList<>();

        // ---- Universal fundamentals (usable with any weapon, including bare hands) ----
        l.add(Technique.builder("track_target", UNIVERSAL)
                .skills(Skill.AIM_TRACKING, Skill.REACTION).utility(0.30).risk(0.0).build());
        l.add(Technique.builder("strafe_circle", UNIVERSAL)
                .skills(Skill.STRAFING, Skill.GROUND_MOVEMENT).utility(0.55).risk(0.10)
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .relevance(c -> c.distance <= 5 ? 1.0 : 0.5).build());
        l.add(Technique.builder("counter_strafe_lead", UNIVERSAL)
                .skills(Skill.AIM_TRACKING, Skill.PREDICTION).utility(0.50).risk(0.10)
                .exploits(Tendency.STRAFES_LEFT, Tendency.STRAFES_RIGHT)
                .requires("opponent within tracking range", c -> c.distance <= 10)
                .relevance(c -> 0.8).build());
        l.add(Technique.builder("spacing_control", UNIVERSAL)
                .skills(Skill.SPACING, Skill.POSITIONING).utility(0.50).risk(0.10)
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .relevance(c -> clamp(Math.abs(c.distance - c.weapon.reach()) / 3.0, 0.3, 1.0)).build());
        l.add(Technique.builder("pressure_advance", UNIVERSAL)
                .skills(Skill.POSITIONING, Skill.TIMING, Skill.TACTICAL_ADAPTATION).utility(0.50).risk(0.30)
                .exploits(Tendency.RETREATS_WHEN_PRESSURED)
                .requires("health at least 40%", c -> c.health >= 0.4)
                .relevance(c -> 0.7).build());
        l.add(Technique.builder("retreat_reset", UNIVERSAL)
                .survival()
                .skills(Skill.DEFENSIVE_POSITIONING, Skill.THREAT_ASSESSMENT).utility(0.60).risk(0.10)
                .relevance(c -> 1.0 - c.health).build());
        l.add(Technique.builder("sprint_reset_hit", SITUATIONAL)
                .skills(Skill.TIMING, Skill.SPACING).utility(0.60).risk(0.15)
                .requires("melee weapon held", c -> c.weapon.melee())
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent within reach + 1", c -> c.distance <= c.weapon.reach() + 1.0).build());
        l.add(Technique.builder("jump_reset", UNIVERSAL)
                .skills(Skill.REACTION, Skill.TIMING, Skill.GROUND_MOVEMENT)
                .utility(0.80).risk(0.10)
                .requires("just took a hit", c -> c.justHit)
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent within 5 blocks", c -> c.distance <= 5.0)
                .reflex().urgent().build());
        l.add(Technique.builder("use_high_ground", ENVIRONMENT)
                .skills(Skill.ENVIRONMENT_AWARENESS, Skill.POSITIONING).utility(0.45).risk(0.15)
                .requires("height advantage of 1+ block", c -> c.heightAdvantage >= 1.0)
                .relevance(c -> 0.8).build());

        // ---- Weapon-specific ----
        l.add(Technique.builder("mace_smash", WEAPON)
                .skills(Skill.MACE, Skill.AERIAL_COMBAT, Skill.TIMING, Skill.AIM_TRACKING).utility(0.85).risk(0.40)
                .affinity(MACE, SPEAR_MACE, DIAMOND_SMP, SMP)
                .requires("mace held", c -> c.weapon == Weapon.MACE)
                .requires("falling at least 1.5 blocks", c -> c.fallDistance >= MaceRules.MIN_SMASH_FALL)
                .requires("opponent within 4 blocks", c -> c.distance <= 4.0)
                .requires("opponent not blocking with shield", c -> !c.opponentShielding)
                .relevance(c -> c.fallDistance / 3.0).build());
        l.add(Technique.builder("spear_lunge", WEAPON)
                .skills(Skill.SPEAR, Skill.TIMING, Skill.SPACING).utility(0.75).risk(0.35)
                .affinity(SPEAR_MACE, ELYTRA_SPEAR)
                .requires("spear held", c -> c.weapon == Weapon.SPEAR)
                .requires("opponent 2-4.5 blocks away (spear min range 2, reach 4.5)", c -> c.distance >= MaceRules.SPEAR_MIN_RANGE && c.distance <= MaceRules.SPEAR_REACH).build());
        l.add(Technique.builder("sword_crit_combo", WEAPON)
                .skills(Skill.SWORD, Skill.TIMING, Skill.SPACING).utility(0.70).risk(0.20)
                .requires("sword held", c -> c.weapon == Weapon.SWORD)
                .requires("opponent within 3.5 blocks", c -> c.distance <= 3.5).build());
        l.add(Technique.builder("axe_shield_break", WEAPON)
                .skills(Skill.AXE, Skill.TIMING).utility(0.80).risk(0.25)
                .requires("axe held", c -> c.weapon == Weapon.AXE)
                .requires("opponent is shielding", c -> c.opponentShielding)
                .requires("opponent within 3.5 blocks", c -> c.distance <= 3.5).build());
        l.add(Technique.builder("bow_lead_shot", WEAPON)
                .skills(Skill.BOW, Skill.PROJECTILE_PREDICTION, Skill.AIM_TRACKING).utility(0.60).risk(0.15)
                .affinity(UHC, SMP, DIAMOND_SMP)
                .exploits(Tendency.STRAFES_LEFT, Tendency.STRAFES_RIGHT)
                .requires("bow held", c -> c.weapon == Weapon.BOW)
                .requires("arrows available", c -> c.has(Item.ARROW))
                .requires("opponent at least 6 blocks away", c -> c.distance >= 6.0)
                .relevance(c -> clamp(c.distance / 12.0, 0.6, 1.0)).build());

        // ---- Equipment / consumable specific ----
        l.add(Technique.builder("wind_charge_launch", EQUIPMENT)
                .skills(Skill.MACE, Skill.AERIAL_COMBAT, Skill.RESOURCE_MANAGEMENT).utility(0.60).risk(0.30)
                .affinity(MACE, SPEAR_MACE, DIAMOND_SMP, SMP)
                .requires("mace available on hotbar", c -> c.hasWeapon(Weapon.MACE))
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent within 8 blocks", c -> c.distance <= 8.0).build());
        l.add(Technique.builder("elytra_spear_dive", EQUIPMENT)
                .skills(Skill.SPEAR, Skill.AERIAL_COMBAT, Skill.AIM_TRACKING).utility(0.85).risk(0.50)
                .affinity(ELYTRA_SPEAR, DIAMOND_SMP, SMP)
                .requires("spear held", c -> c.weapon == Weapon.SPEAR)
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("opponent within 12 blocks", c -> c.distance <= 12.0).build());
        l.add(Technique.builder("elytra_firework_boost", EQUIPMENT)
                .skills(Skill.AERIAL_COMBAT, Skill.RESOURCE_MANAGEMENT).utility(0.50).risk(0.25)
                .affinity(ELYTRA_SPEAR)
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("firework rocket available", c -> c.has(Item.FIREWORK))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .relevance(c -> clamp(c.distance / 15.0, 0.3, 1.0)).build());
        l.add(Technique.builder("shield_block", EQUIPMENT)
                .survival()
                .skills(Skill.DEFENSIVE_POSITIONING, Skill.REACTION).utility(0.55).risk(0.05)
                .requires("usable shield equipped", c -> c.has(Equip.SHIELD))
                .requires("opponent within 5 blocks", c -> c.distance <= 5.0)
                .relevance(c -> 0.4 + 0.6 * (1.0 - c.health)).build());
        l.add(Technique.builder("splash_heal", EQUIPMENT)
                .survival()
                .skills(Skill.POTION_MANAGEMENT, Skill.HEALING_AWARENESS, Skill.RESOURCE_MANAGEMENT)
                .utility(0.90).risk(0.30)
                .affinity(NETHERITE_POT, DIAMOND_POT, SMP, DIAMOND_SMP)
                .requires("healing potion in inventory", c -> c.has(Item.HEALING_POTION))
                .requires("potions allowed by rules", c -> c.rules.potionsAllowed())
                .requires("health below 80%", c -> c.health < 0.8)
                .relevance(c -> 1.0 - c.health).build());
        l.add(Technique.builder("pearl_escape", EQUIPMENT)
                .survival()
                .skills(Skill.RESOURCE_MANAGEMENT, Skill.ENVIRONMENT_AWARENESS).utility(0.60).risk(0.30)
                .requires("ender pearl in inventory", c -> c.has(Item.ENDER_PEARL))
                .requires("health below 40%", c -> c.health < 0.4)
                .relevance(c -> 1.0 - c.health).build());


        // ---- Mace PvP (from the 38-transcript Mace corpus) ----
        l.add(Technique.builder("density_swap_smash", WEAPON)
                .skills(Skill.ATTRIBUTE_SWAP, Skill.MACE, Skill.AERIAL_COMBAT, Skill.TIMING)
                .utility(0.95).risk(0.35).affinity(MACE, SPEAR_MACE, SMP, DIAMOND_SMP)
                .requires("sword available to swap from", c -> c.hasWeapon(Weapon.SWORD))
                .requires("mace available to swap to", c -> c.hasWeapon(Weapon.MACE))
                .requires("falling at least 1.5 blocks", c -> c.fallDistance >= MaceRules.MIN_SMASH_FALL)
                .requires("opponent within 4 blocks", c -> c.distance <= 4.0)
                .requires("opponent not blocking with shield", c -> !c.opponentShielding)
                .relevance(c -> c.fallDistance / 3.0).build());
        l.add(Technique.builder("breach_swap", WEAPON)
                .skills(Skill.ATTRIBUTE_SWAP, Skill.MACE, Skill.TIMING, Skill.SPACING)
                .utility(0.85).risk(0.20).affinity(MACE, SPEAR_MACE, SMP, DIAMOND_SMP)
                .requires("sword available to swap from", c -> c.hasWeapon(Weapon.SWORD))
                .requires("breach mace available", c -> c.has(Equip.BREACH_MACE))
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent within 3.5 blocks", c -> c.distance <= 3.5)
                .requires("opponent not blocking with shield", c -> !c.opponentShielding)
                .relevance(c -> c.count(Item.WIND_CHARGE) == 0 ? 1.0 : 0.7).build());
        l.add(Technique.builder("stun_slam", WEAPON)
                .skills(Skill.ATTRIBUTE_SWAP, Skill.MACE, Skill.AXE, Skill.TIMING, Skill.AERIAL_COMBAT)
                .utility(1.00).risk(0.55).affinity(MACE, SPEAR_MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("axe available to disable shield", c -> c.hasWeapon(Weapon.AXE))
                .requires("opponent is shielding", c -> c.opponentShielding)
                .requires("falling at least 1.5 blocks", c -> c.fallDistance >= MaceRules.MIN_SMASH_FALL)
                .requires("enough fall time for the two-tick axe+mace input",
                        c -> MaceRules.stunSlamFeasible(c.heightAdvantage, c.fallSpeed, MaceRules.STUN_SLAM_TICKS))
                .requires("axe bound after mace in hotbar (tick lockout)", c -> c.axeAfterMace)
                .requires("opponent within 5 blocks", c -> c.distance <= 5.0)
                .relevance(c -> Technique.clamp(c.fallDistance / 5.0, 0.4, 1.0)).build());
        l.add(Technique.builder("shield_drain", WEAPON)
                .skills(Skill.MACE, Skill.TIMING)
                .utility(0.50).risk(0.30).affinity(MACE, SPEAR_MACE)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("opponent is shielding", c -> c.opponentShielding)
                .requires("falling at least 1.5 blocks", c -> c.fallDistance >= MaceRules.MIN_SMASH_FALL)
                .requires("close to the ground (3 blocks or less)", c -> c.heightAboveGround <= 3.0)
                .requires("opponent within 4 blocks", c -> c.distance <= 4.0).build());
        l.add(Technique.builder("ground_backstab", WEAPON)
                .skills(Skill.MACE, Skill.AERIAL_COMBAT, Skill.AIM_TRACKING, Skill.POSITIONING)
                .utility(0.75).risk(0.45).affinity(MACE, SPEAR_MACE)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent is shielding", c -> c.opponentShielding)
                .requires("opponent within 6 blocks", c -> c.distance <= 6.0).build());
        l.add(Technique.builder("elytra_dive_bomb", EQUIPMENT)
                .skills(Skill.MACE, Skill.ELYTRA_CONTROL, Skill.AERIAL_COMBAT, Skill.AIM_TRACKING)
                .utility(0.90).risk(0.45).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("at least 3 blocks above opponent", c -> c.heightAdvantage >= 3.0)
                .requires("opponent not blocking with shield", c -> !c.opponentShielding)
                .requires("opponent within 25 blocks", c -> c.distance <= 25.0)
                .relevance(c -> Technique.clamp(c.heightAdvantage / 10.0, 0.3, 1.0)).build());
        l.add(Technique.builder("elytra_backstab", EQUIPMENT)
                .skills(Skill.MACE, Skill.ELYTRA_CONTROL, Skill.AERIAL_COMBAT, Skill.POSITIONING)
                .utility(0.90).risk(0.50).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("opponent is shielding", c -> c.opponentShielding)
                .requires("at least 3 blocks above opponent", c -> c.heightAdvantage >= 3.0)
                .requires("opponent within 15 blocks", c -> c.distance <= 15.0).build());
        l.add(Technique.builder("detap", EQUIPMENT)
                .skills(Skill.MACE, Skill.ATTRIBUTE_SWAP, Skill.ELYTRA_CONTROL, Skill.TIMING)
                .utility(1.00).risk(0.55).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("breach mace available", c -> c.has(Equip.BREACH_MACE))
                .requires("density mace available", c -> c.has(Equip.DENSITY_MACE))
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("opponent still has a totem to pop", c -> c.opponentHasTotem)
                .requires("opponent at 30% health or less", c -> c.opponentHealth <= 0.30)
                .requires("at least 4 blocks above opponent", c -> c.heightAdvantage >= 4.0).build());
        l.add(Technique.builder("alien_launch", EQUIPMENT)
                .skills(Skill.ELYTRA_CONTROL, Skill.AERIAL_COMBAT, Skill.RESOURCE_MANAGEMENT, Skill.TIMING)
                .utility(0.75).risk(0.40).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("within 6 blocks of the ground", c -> c.heightAboveGround <= 6.0)
                .relevance(c -> Technique.clamp(1.0 - c.heightAdvantage / 8.0, 0.3, 1.0)).build());
        l.add(Technique.builder("b_hop", EQUIPMENT)
                .skills(Skill.ELYTRA_CONTROL, Skill.AERIAL_COMBAT, Skill.TIMING)
                .utility(0.45).risk(0.25).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("within 6 blocks of the ground", c -> c.heightAboveGround <= 6.0)
                .relevance(c -> c.has(Item.WIND_CHARGE) ? 0.5 : 1.0).build());
        l.add(Technique.builder("elytra_takeoff", EQUIPMENT)
                .skills(Skill.ELYTRA_CONTROL, Skill.AERIAL_COMBAT, Skill.EQUIPMENT_MANAGEMENT)
                .utility(0.40).risk(0.30).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("elytra available", c -> c.has(Equip.ELYTRA))
                .requires("elytra allowed by rules", c -> c.rules.elytraAllowed())
                .requires("not already gliding", c -> !c.in(Env.GLIDING))
                .requires("opponent at least 8 blocks away", c -> c.distance >= 8.0)
                .relevance(c -> Technique.clamp(c.distance / 20.0, 0.2, 1.0)).build());
        l.add(Technique.builder("elytra_preservation", EQUIPMENT)
                .skills(Skill.ELYTRA_CONTROL, Skill.EQUIPMENT_MANAGEMENT, Skill.RESOURCE_MANAGEMENT)
                .utility(0.50).risk(0.20).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("elytra equipped", c -> c.has(Equip.ELYTRA))
                .requires("currently gliding", c -> c.in(Env.GLIDING))
                .requires("elytra durability below 40%", c -> c.elytraDurability < 0.40)
                .relevance(c -> 1.0 - c.elytraDurability).build());
        l.add(Technique.builder("pearl_catch", EQUIPMENT)
                .skills(Skill.PEARL_TECH, Skill.AERIAL_COMBAT, Skill.RESOURCE_MANAGEMENT, Skill.TIMING)
                .utility(0.80).risk(0.35).affinity(MACE, SPEAR_MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("ender pearl in inventory", c -> c.has(Item.ENDER_PEARL))
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("nearly stationary (low momentum)", c -> c.speed <= 0.15)
                .relevance(c -> Technique.clamp(1.0 - c.heightAdvantage / 6.0, 0.3, 1.0)).build());
        l.add(Technique.builder("diagonal_pearl_catch", EQUIPMENT)
                .skills(Skill.PEARL_TECH, Skill.PROJECTILE_PREDICTION, Skill.AERIAL_COMBAT, Skill.AIM_TRACKING)
                .utility(0.60).risk(0.45).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("ender pearl in inventory", c -> c.has(Item.ENDER_PEARL))
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("nearly stationary (low momentum)", c -> c.speed <= 0.15)
                .requires("opponent at least 6 blocks away", c -> c.distance >= 6.0).build());
        l.add(Technique.builder("pearl_grapple", EQUIPMENT)
                .skills(Skill.PEARL_TECH, Skill.AERIAL_COMBAT, Skill.AIM_TRACKING)
                .utility(0.70).risk(0.45).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("mace available", c -> c.hasWeapon(Weapon.MACE))
                .requires("ender pearl in inventory", c -> c.has(Item.ENDER_PEARL))
                .requires("opponent falling or gliding", c -> c.opponentInAir())
                .requires("opponent 6-30 blocks away", c -> c.distance >= 6.0 && c.distance <= 30.0).build());
        l.add(Technique.builder("pearl_chase", SITUATIONAL)
                .skills(Skill.PREDICTION, Skill.POSITIONING, Skill.REACTION)
                .utility(0.80).risk(0.20).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("opponent pearl in flight", c -> c.opponentPearlInFlight)
                .requires("opponent within 30 blocks", c -> c.distance <= 30.0).build());
        l.add(Technique.builder("wind_charge_cancel", EQUIPMENT)
                .skills(Skill.PROJECTILE_PREDICTION, Skill.AIM_TRACKING, Skill.TIMING)
                .utility(0.65).risk(0.35).affinity(MACE, SPEAR_MACE, SMP, DIAMOND_SMP)
                .requires("wind charge in inventory", c -> c.has(Item.WIND_CHARGE))
                .requires("wind charges allowed by rules", c -> c.rules.windChargesAllowed())
                .requires("opponent falling or gliding toward us", c -> c.opponentInAir())
                .requires("opponent 4-15 blocks away", c -> c.distance >= 4.0 && c.distance <= 15.0).build());
        l.add(Technique.builder("lunge_swap", EQUIPMENT)
                .skills(Skill.ATTRIBUTE_SWAP, Skill.SPEAR, Skill.TIMING, Skill.GROUND_MOVEMENT)
                .utility(0.70).risk(0.30).affinity(SPEAR_MACE)
                .requires("spear available", c -> c.hasWeapon(Weapon.SPEAR))
                .requires("spear with Lunge available", c -> c.has(Equip.SPEAR_LUNGE))
                .requires("enough hunger for lunge (30%+)", c -> c.hunger >= 0.30)
                .requires("on ground", c -> c.in(Env.ON_GROUND))
                .requires("opponent 4-20 blocks away", c -> c.distance >= 4.0 && c.distance <= 20.0).build());
        l.add(Technique.builder("air_repot", EQUIPMENT)
                .skills(Skill.POTION_MANAGEMENT, Skill.RESOURCE_MANAGEMENT, Skill.EQUIPMENT_MANAGEMENT)
                .utility(0.60).risk(0.30).affinity(MACE, SMP, DIAMOND_SMP)
                .requires("strength/speed potion in inventory", c -> c.has(Item.BUFF_POTION))
                .requires("buffs have run out", c -> !c.buffsActive)
                .requires("in the air (never re-pot on the ground)", c -> c.in(Env.AIRBORNE) || c.in(Env.GLIDING))
                .requires("opponent at least 8 blocks away", c -> c.distance >= 8.0).build());
        l.add(Technique.builder("totem_reequip", EQUIPMENT)
                .survival().reflex().urgent()
                .skills(Skill.EQUIPMENT_MANAGEMENT, Skill.REACTION)
                .utility(1.00).risk(0.0)
                .requires("spare totem in inventory", c -> c.has(Item.TOTEM))
                .requires("offhand totem missing", c -> !c.has(Equip.TOTEM_OFFHAND)).build());

        // ---- Discipline-rule driven ----
        l.add(Technique.builder("golden_apple_heal", DISCIPLINE)
                .survival()
                .skills(Skill.RESOURCE_MANAGEMENT, Skill.HEALING_AWARENESS).utility(0.75).risk(0.35)
                .affinity(UHC)
                .requires("golden apple in inventory", c -> c.has(Item.GOLDEN_APPLE))
                .requires("health below 85%", c -> c.health < 0.85)
                .relevance(c -> (1.0 - c.health) * (c.rules.naturalRegen() ? 1.0 : 1.3)).build());

        return l;
    }
}
