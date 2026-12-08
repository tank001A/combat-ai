package dev.combatai.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;

/**
 * Acceptance tests for spec 28.9. Dependency-free: run with main(), exit code 1 on any failure.
 * Specialists are produced by Trainer (emergent), not by seeding numbers, and several tests are
 * negative controls proving the harness can tell real transfer from identical hardcoded behaviour.
 */
public final class AcceptanceTests {
    private static int passed, failed;

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++; else failed++;
        System.out.printf("%s  %s%s%n", ok ? "PASS" : "FAIL", name, detail.isEmpty() ? "" : "  [" + detail + "]");
    }

    private static String f(double d) { return String.format("%.2f", d); }

    private static CombatContext.Builder base(Discipline d) {
        return CombatContext.builder(d).opponent("opp1").distance(3).health(1.0).env(Env.ON_GROUND);
    }

    private static boolean reasonMentions(Decision d, String id, String needle) {
        List<String> r = d.rejected().get(id);
        return r != null && r.stream().anyMatch(s -> s.contains(needle));
    }

    public static void main(String[] args) {
        UniversalCombatBrain fresh = new UniversalCombatBrain();
        UniversalCombatBrain mace = Trainer.train(Discipline.MACE, 800, 1);
        UniversalCombatBrain pot = Trainer.train(Discipline.NETHERITE_POT, 800, 2);
        UniversalCombatBrain smp = Trainer.train(Discipline.SMP, 800, 3);
        UniversalCombatBrain elytra = Trainer.train(Discipline.ELYTRA_SPEAR, 800, 4);
        UniversalCombatBrain uhc = Trainer.train(Discipline.UHC, 800, 5);
        ProficiencyTable fp = fresh.proficiency();

        // 1. Mace specialist fights with a sword
        {
            ProficiencyTable p = mace.proficiency();
            Decision d = mace.decide(base(Discipline.MACE).weapon(Weapon.SWORD).distance(2.5).build());
            check("1a Mace->sword: keeps movement/spacing/tracking fundamentals",
                    p.effective(Skill.STRAFING) > fp.effective(Skill.STRAFING) + 0.15
                            && p.effective(Skill.SPACING) > fp.effective(Skill.SPACING) + 0.15
                            && p.effective(Skill.AIM_TRACKING) > fp.effective(Skill.AIM_TRACKING) + 0.15,
                    "strafe " + f(p.effective(Skill.STRAFING)) + " spacing " + f(p.effective(Skill.SPACING))
                            + " aim " + f(p.effective(Skill.AIM_TRACKING)));
            check("1b Mace->sword: never selects mace techniques without a mace",
                    !d.chosen().id.equals("mace_smash") && d.wasRejected("mace_smash")
                            && reasonMentions(d, "mace_smash", "mace held"), "chose " + d.chosen().id);
            check("1c Mace->sword: sword gets a head start but NO instant mastery",
                    p.effective(Skill.SWORD) > fp.effective(Skill.SWORD)
                            && p.effective(Skill.SWORD) <= ProficiencyTable.TRANSFER_CAP + 1e-9
                            && p.effective(Skill.SWORD) < p.effective(Skill.MACE),
                    "sword " + f(p.effective(Skill.SWORD)) + " mace " + f(p.effective(Skill.MACE)));
            UniversalCombatBrain a = mace.copy(), b = fresh.copy();
            Trainer.drill(a, "sword_crit_combo", 6);
            Trainer.drill(b, "sword_crit_combo", 6);
            check("1d Mace->sword: learns sword faster than a fresh bot",
                    a.proficiency().mastery(Skill.SWORD) > 1.4 * b.proficiency().mastery(Skill.SWORD),
                    "specialist " + f(a.proficiency().mastery(Skill.SWORD)) + " fresh " + f(b.proficiency().mastery(Skill.SWORD)));
        }

        // 2. Pot specialist enters UHC
        {
            ProficiencyTable p = pot.proficiency();
            CombatContext uhcLow = base(Discipline.UHC).weapon(Weapon.SWORD).health(0.25)
                    .item(Item.HEALING_POTION, 3).item(Item.GOLDEN_APPLE, 2).build();
            CombatContext potLow = base(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).health(0.25)
                    .item(Item.HEALING_POTION, 3).item(Item.GOLDEN_APPLE, 2).build();
            Decision inUhc = pot.decide(uhcLow), inPot = pot.decide(potLow);
            check("2a Pot->UHC: retains healing and resource-management knowledge",
                    p.effective(Skill.HEALING_AWARENESS) > fp.effective(Skill.HEALING_AWARENESS) + 0.15
                            && p.effective(Skill.RESOURCE_MANAGEMENT) > fp.effective(Skill.RESOURCE_MANAGEMENT) + 0.15,
                    "heal " + f(p.effective(Skill.HEALING_AWARENESS)) + " res " + f(p.effective(Skill.RESOURCE_MANAGEMENT)));
            check("2b Pot->UHC: adapts to UHC rules (no potions, uses golden apple)",
                    inUhc.wasRejected("splash_heal") && reasonMentions(inUhc, "splash_heal", "rules")
                            && inUhc.chosen().id.equals("golden_apple_heal"), "chose " + inUhc.chosen().id);
            check("2c Same bot still uses potions where the rules allow them",
                    inPot.chosen().id.equals("splash_heal"), "chose " + inPot.chosen().id);
        }

        // 3. SMP specialist uses a mace
        {
            ProficiencyTable p = smp.proficiency();
            Decision d = smp.decide(base(Discipline.SMP).weapon(Weapon.MACE).env(Env.AIRBORNE)
                    .fallDistance(4).distance(2.5).build());
            check("3a SMP->mace: applies mace mechanics immediately", d.chosen().id.equals("mace_smash"), "chose " + d.chosen().id);
            check("3b SMP->mace: fundamentals not relearned",
                    p.effective(Skill.AIM_TRACKING) > fp.effective(Skill.AIM_TRACKING) + 0.15
                            && p.effective(Skill.TIMING) > fp.effective(Skill.TIMING) + 0.15,
                    "aim " + f(p.effective(Skill.AIM_TRACKING)) + " timing " + f(p.effective(Skill.TIMING)));
        }

        // 4. Elytra specialist fights on the ground
        {
            Decision d = elytra.decide(base(Discipline.ELYTRA_SPEAR).weapon(Weapon.SPEAR).equip(Equip.ELYTRA)
                    .item(Item.FIREWORK, 8).distance(3).build());
            check("4a Elytra->ground: aerial techniques rejected (cannot glide)",
                    d.wasRejected("elytra_spear_dive") && reasonMentions(d, "elytra_spear_dive", "gliding")
                            && d.wasRejected("elytra_firework_boost"), "");
            check("4b Elytra->ground: still competent at normal ground combat",
                    elytra.proficiency().effective(Skill.GROUND_MOVEMENT) > fp.effective(Skill.GROUND_MOVEMENT) + 0.15
                            && !d.chosen().id.startsWith("elytra"),
                    "ground " + f(elytra.proficiency().effective(Skill.GROUND_MOVEMENT)) + " chose " + d.chosen().id);
        }

        // 5. UHC specialist enters Diamond Pot
        {
            ProficiencyTable p = uhc.proficiency();
            Decision d = uhc.decide(base(Discipline.DIAMOND_POT).weapon(Weapon.BOW).item(Item.ARROW, 20).distance(12).build());
            check("5a UHC->Diamond Pot: retains projectile prediction and positioning",
                    p.effective(Skill.PROJECTILE_PREDICTION) > fp.effective(Skill.PROJECTILE_PREDICTION) + 0.15
                            && p.effective(Skill.POSITIONING) > fp.effective(Skill.POSITIONING) + 0.10,
                    "proj " + f(p.effective(Skill.PROJECTILE_PREDICTION)) + " pos " + f(p.effective(Skill.POSITIONING)));
            check("5b UHC->Diamond Pot: projectile technique remains a top option",
                    d.rankOf("bow_lead_shot") >= 0 && d.rankOf("bow_lead_shot") <= 2, "rank " + d.rankOf("bow_lead_shot"));
        }

        // 6. Weapon change mid-encounter
        {
            UniversalCombatBrain b = smp.copy();
            Map<Skill, Double> before = b.proficiency().snapshot();
            b.memory().observe("opp1", Tendency.STRAFES_LEFT, true, 100);
            double conf = b.memory().confidence("opp1", Tendency.STRAFES_LEFT, 100);
            Decision sword = b.decide(base(Discipline.SMP).weapon(Weapon.SWORD).tick(100).build());
            Decision mc = b.decide(base(Discipline.SMP).weapon(Weapon.MACE).env(Env.AIRBORNE).fallDistance(3).distance(2).tick(110).build());
            check("6a Weapon swap: deciding never alters learned proficiencies", before.equals(b.proficiency().snapshot()), "");
            b.report(Outcome.of(sword.chosen().id, true));
            b.report(Outcome.of(mc.chosen().id, true));
            boolean monotone = true;
            for (Skill s : Skill.values()) if (b.proficiency().mastery(s) < before.get(s) - 1e-12) monotone = false;
            check("6b Weapon swap: general intelligence never regresses", monotone, "");
            check("6c Weapon swap: opponent memory survives", b.memory().confidence("opp1", Tendency.STRAFES_LEFT, 100) == conf, "");
            check("6d Weapon swap: each weapon gets a legal decision",
                    !sword.chosen().id.equals("mace_smash") && mc.chosen().id.equals("mace_smash"),
                    sword.chosen().id + " / " + mc.chosen().id);
        }

        // 7. Opponent learning across encounters
        {
            UniversalCombatBrain learner = smp.copy(), control = smp.copy();
            for (int i = 0; i < 8; i++) learner.memory().observe("opp7", Tendency.STRAFES_LEFT, true, 100 + i * 20L);
            CombatContext later = base(Discipline.UHC).weapon(Weapon.BOW).item(Item.ARROW, 10)
                    .distance(9).opponent("opp7").tick(2000).build();
            double withMem = learner.scoreOf(later, "counter_strafe_lead"), without = control.scoreOf(later, "counter_strafe_lead");
            double conf = learner.memory().confidence("opp7", Tendency.STRAFES_LEFT, 2000);
            check("7a Opponent tendency learned earlier is used in a later, different encounter", withMem > without + 0.01,
                    "with " + f(withMem) + " without " + f(without));
            check("7b Confidence is bounded (not an absolute truth)", conf > 0.2 && conf < 0.9, "conf " + f(conf));
            OpponentMemory one = new OpponentMemory();
            one.observe("x", Tendency.RETREATS_WHEN_PRESSURED, true, 0);
            check("7c A single observation yields low confidence", one.confidence("x", Tendency.RETREATS_WHEN_PRESSURED, 0) < 0.15,
                    f(one.confidence("x", Tendency.RETREATS_WHEN_PRESSURED, 0)));
            OpponentMemory contra = learner.memory().copy();
            for (int i = 0; i < 6; i++) contra.observe("opp7", Tendency.STRAFES_LEFT, false, 2000);
            check("7d Contradicting evidence lowers confidence",
                    contra.confidence("opp7", Tendency.STRAFES_LEFT, 2000) < conf - 0.1, "");
            long expired = 100 + 7 * 20L + OpponentMemory.TTL_TICKS + 1;
            OpponentMemory ttl = learner.memory().copy();
            double after = ttl.confidence("opp7", Tendency.STRAFES_LEFT, expired);
            ttl.prune(expired);
            check("7e Observations expire after the TTL and are pruned", after == 0.0 && ttl.trackedOpponents() == 0, "");
            check("7f Learning about one opponent does not leak to another",
                    learner.memory().confidence("someone_else", Tendency.STRAFES_LEFT, 2000) == 0.0, "");
        }

        // 8. Context-sensitive technique selection
        {
            Decision d = fresh.decide(base(Discipline.SMP).weapon(Weapon.FIST).build());
            check("8a No mace -> mace technique rejected", d.wasRejected("mace_smash") && d.wasRejected("wind_charge_launch"), "");
            check("8b No shield -> shield tactic rejected", reasonMentions(d, "shield_block", "shield"), "");
            check("8c No potion -> potion action rejected", reasonMentions(d, "splash_heal", "healing potion"), "");
            Decision glide = fresh.decide(base(Discipline.ELYTRA_SPEAR).weapon(Weapon.SPEAR).equip(Equip.ELYTRA).env(Env.GLIDING).distance(8).build());
            check("8d Aerial tactic selectable only when movement requirement is met",
                    !glide.wasRejected("elytra_spear_dive") && d.wasRejected("elytra_spear_dive"), "");
            boolean universalEverywhere = true;
            for (Weapon w : Weapon.values()) {
                Decision wd = fresh.decide(base(Discipline.MACE).weapon(w).build());
                if (wd.wasRejected("strafe_circle") || wd.wasRejected("track_target")) universalEverywhere = false;
            }
            check("8e Universal movement/tracking stay available with every weapon", universalEverywhere, "");
            Decision noWind = fresh.decide(base(Discipline.UHC).weapon(Weapon.MACE).item(Item.WIND_CHARGE, 3).build());
            check("8f Rules gate techniques even when the item exists", reasonMentions(noWind, "wind_charge_launch", "rules"), "");
        }

        // 9. Genuine transfer vs identical hardcoded behaviour
        {
            Random r = new Random(99);
            List<CombatContext> ctxs = new ArrayList<>();
            for (Discipline dd : Discipline.values()) for (int i = 0; i < 6; i++) ctxs.add(Trainer.sample(dd, r, 0));
            double dist = mace.proficiency().distance(pot.proficiency());
            check("9a Different histories produce different proficiency profiles", dist > 0.5, "L1 " + f(dist));
            check("9b Real bots diverge in behaviour from experience alone", diverges(mace, pot, ctxs), "");
            check("9c NEGATIVE CONTROL: a clone of one bot is detected as identical", !diverges(mace, mace.copy(), ctxs), "");
            check("9d NEGATIVE CONTROL: an experience-blind policy is detected as identical",
                    !divergesPolicy(hardcoded(), hardcoded(), ctxs), "");
            CombatContext probe = base(Discipline.MACE).weapon(Weapon.SWORD).distance(2).build();
            Decision a = mace.decide(probe), b = new UniversalCombatBrain().decide(probe);
            boolean differs = Math.abs(a.score() - b.score()) > 0.01 || !a.chosen().id.equals(b.chosen().id);
            check("9e Removing learned knowledge changes decisions (knowledge is actually used)", differs,
                    f(a.score()) + " vs " + f(b.score()));
        }

        // 11. Mace PvP techniques from the transcript research
        {
            CombatContext.Builder fall = base(Discipline.MACE).weapon(Weapon.MACE).env(Env.AIRBORNE)
                    .fallDistance(5).heightAdvantage(6).distance(3).heightAboveGround(6);
            Decision swapNoSword = mace.decide(fall.build());
            check("11a Attribute swap needs the item to swap from",
                    reasonMentions(swapNoSword, "density_swap_smash", "sword available"), "");
            Decision swapOk = mace.decide(base(Discipline.MACE).weapon(Weapon.MACE).available(Weapon.SWORD).env(Env.AIRBORNE)
                    .fallDistance(5).heightAdvantage(6).distance(3).build());
            check("11b Density swap becomes available once a sword is on the hotbar", !swapOk.wasRejected("density_swap_smash"), "");
            Decision bs = mace.decide(base(Discipline.MACE).weapon(Weapon.SWORD).available(Weapon.MACE).distance(2.5).build());
            check("11c Breach swap needs a breach mace", reasonMentions(bs, "breach_swap", "breach mace"), "");
            Decision bs2 = mace.decide(base(Discipline.MACE).weapon(Weapon.SWORD).available(Weapon.MACE).equip(Equip.BREACH_MACE).distance(2.5).build());
            check("11d Breach swap works on the ground with sword + breach mace", !bs2.wasRejected("breach_swap"), "");

            CombatContext.Builder shielded = base(Discipline.MACE).weapon(Weapon.MACE).available(Weapon.AXE).env(Env.AIRBORNE)
                    .fallDistance(5).heightAdvantage(6).distance(3).opponentShielding(true);
            Decision ss = mace.decide(shielded.build());
            check("11e Stun slam is available against a shield with axe + mace + fall time", !ss.wasRejected("stun_slam"), "");
            check("11f Plain slams are rejected against a shield (shield blocks the mace)",
                    reasonMentions(ss, "mace_smash", "shield") && ss.rankOf("stun_slam") <= 1, "rank " + ss.rankOf("stun_slam"));
            check("11g Stun slam needs an axe",
                    reasonMentions(mace.decide(base(Discipline.MACE).weapon(Weapon.MACE).env(Env.AIRBORNE).fallDistance(5)
                            .heightAdvantage(6).distance(3).opponentShielding(true).build()), "stun_slam", "axe"), "");
            check("11h Stun slam is rejected when the axe is not bound after the mace (tick lockout)",
                    reasonMentions(mace.decide(shielded.axeAfterMace(false).build()), "stun_slam", "tick lockout"), "");
            Decision tooFast = mace.decide(base(Discipline.MACE).weapon(Weapon.MACE).available(Weapon.AXE).env(Env.AIRBORNE)
                    .fallDistance(5).heightAdvantage(1.0).fallSpeed(1.5).distance(3).opponentShielding(true).build());
            check("11i Stun slam is rejected when there is not enough time for two ticks of input",
                    reasonMentions(tooFast, "stun_slam", "two-tick"), "");

            CombatContext.Builder glide = base(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).env(Env.GLIDING, Env.AIRBORNE)
                    .fallDistance(3).heightAdvantage(8).distance(10);
            Decision open = mace.decide(glide.build());
            Decision shieldedGlide = mace.decide(glide.opponentShielding(true).build());
            check("11j Dive bomb vs open opponent, backstab vs shielding opponent",
                    !open.wasRejected("elytra_dive_bomb") && open.wasRejected("elytra_backstab")
                            && shieldedGlide.wasRejected("elytra_dive_bomb") && !shieldedGlide.wasRejected("elytra_backstab"), "");
            check("11k Elytra techniques follow the rules (UHC bans elytra)",
                    reasonMentions(mace.decide(CombatContext.builder(Discipline.UHC).weapon(Weapon.MACE).equip(Equip.ELYTRA)
                            .env(Env.GLIDING).heightAdvantage(8).distance(10).build()), "elytra_dive_bomb", "rules"), "");

            check("11l Breach below ~7 blocks, density above",
                    MaceRules.preferredMace(5) == Equip.BREACH_MACE && MaceRules.preferredMace(10) == Equip.DENSITY_MACE, "");
            check("11m Breach armor ignore caps at 60%",
                    Math.abs(MaceRules.breachArmorIgnored(4) - 0.60) < 1e-9 && MaceRules.breachArmorIgnored(7) == 0.60
                            && Math.abs(MaceRules.breachArmorIgnored(1) - 0.15) < 1e-9, "");

            CombatContext.Builder pot0 = base(Discipline.MACE).weapon(Weapon.MACE).item(Item.BUFF_POTION, 2).buffsActive(false).distance(12);
            check("11n Never re-pot on the ground; do it in the air",
                    reasonMentions(mace.decide(pot0.build()), "air_repot", "in the air")
                            && !mace.decide(pot0.env(Env.AIRBORNE).build()).wasRejected("air_repot"), "");

            CombatContext.Builder pc = base(Discipline.MACE).weapon(Weapon.MACE).item(Item.ENDER_PEARL, 3).item(Item.WIND_CHARGE, 3).distance(6);
            check("11o Pearl catch needs near-zero momentum",
                    reasonMentions(mace.decide(pc.speed(0.5).build()), "pearl_catch", "stationary")
                            && !mace.decide(pc.speed(0.0).build()).wasRejected("pearl_catch"), "");
            check("11p Pearl catch is gated by wind-charge rules",
                    reasonMentions(mace.decide(CombatContext.builder(Discipline.UHC).weapon(Weapon.MACE)
                            .item(Item.ENDER_PEARL, 3).item(Item.WIND_CHARGE, 3).build()), "pearl_catch", "rules"), "");

            Decision tot = fresh.decide(base(Discipline.MACE).weapon(Weapon.MACE).item(Item.TOTEM, 2).health(0.9).build());
            check("11q After a totem pop, re-equipping a spare totem comes first even for an untrained bot",
                    tot.chosen().id.equals("totem_reequip"), "chose " + tot.chosen().id);
            check("11r No re-equip when the offhand totem is present",
                    fresh.decide(base(Discipline.MACE).weapon(Weapon.MACE).item(Item.TOTEM, 2).equip(Equip.TOTEM_OFFHAND).build()).wasRejected("totem_reequip"), "");

            check("11s Elytra preservation only when durability is low",
                    !mace.decide(glide.elytraDurability(0.2).build()).wasRejected("elytra_preservation")
                            && mace.decide(glide.elytraDurability(0.9).build()).wasRejected("elytra_preservation"), "");

            CombatContext.Builder dt = base(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA, Equip.BREACH_MACE, Equip.DENSITY_MACE)
                    .env(Env.GLIDING, Env.AIRBORNE).heightAdvantage(8).distance(10).opponentHealth(0.2).opponentHasTotem(true);
            check("11t Detap needs breach+density, a low-health opponent with a totem",
                    !mace.decide(dt.build()).wasRejected("detap")
                            && reasonMentions(mace.decide(dt.opponentHealth(0.9).build()), "detap", "30% health")
                            && reasonMentions(mace.decide(dt.opponentHealth(0.2).opponentHasTotem(false).build()), "detap", "totem to pop"), "");

            check("11u Wind charge cancel only vs an airborne/gliding opponent",
                    reasonMentions(fresh.decide(base(Discipline.MACE).weapon(Weapon.MACE).item(Item.WIND_CHARGE, 3).distance(8).build()),
                            "wind_charge_cancel", "falling or gliding")
                            && !fresh.decide(base(Discipline.MACE).weapon(Weapon.MACE).item(Item.WIND_CHARGE, 3).distance(8).opponentGliding(true).build())
                            .wasRejected("wind_charge_cancel"), "");
            check("11v Pearl chase triggers on an opponent pearl in flight",
                    !fresh.decide(base(Discipline.MACE).opponentPearlInFlight(true).distance(15).build()).wasRejected("pearl_chase")
                            && fresh.decide(base(Discipline.MACE).distance(15).build()).wasRejected("pearl_chase"), "");
            check("11w Lunge swap needs a Lunge spear and hunger",
                    reasonMentions(fresh.decide(base(Discipline.SPEAR_MACE).weapon(Weapon.SPEAR).distance(10).build()), "lunge_swap", "Lunge")
                            && reasonMentions(fresh.decide(base(Discipline.SPEAR_MACE).weapon(Weapon.SPEAR).equip(Equip.SPEAR_LUNGE).hunger(0.1).distance(10).build()), "lunge_swap", "hunger"), "");

            check("11x Mace training builds attribute-swap skill; a Pot bot lacks it",
                    mace.proficiency().mastery(Skill.ATTRIBUTE_SWAP) > pot.proficiency().mastery(Skill.ATTRIBUTE_SWAP) + 0.15,
                    "mace " + f(mace.proficiency().mastery(Skill.ATTRIBUTE_SWAP)) + " pot " + f(pot.proficiency().mastery(Skill.ATTRIBUTE_SWAP)));
            check("11y Attribute-swap skill transfers to an SMP bot that fights with maces",
                    smp.proficiency().effective(Skill.ATTRIBUTE_SWAP) > fp.effective(Skill.ATTRIBUTE_SWAP) + 0.10,
                    "smp " + f(smp.proficiency().effective(Skill.ATTRIBUTE_SWAP)));
        }

        // 12. Hit reactions (sword research)
        {
            CombatContext.Builder hitCtx = base(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).distance(2.5);
            Decision noHit = fresh.decide(hitCtx.build());
            Decision hit = fresh.decide(hitCtx.justHit(true).build());
            check("12a Jump reset is only available right after taking a hit", noHit.wasRejected("jump_reset") && !hit.wasRejected("jump_reset"), "");
            check("12b Right after a hit, jump reset outranks everything even for an untrained bot", hit.chosen().id.equals("jump_reset"), "chose " + hit.chosen().id);
            check("12c Jump reset needs the ground", reasonMentions(fresh.decide(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD)
                    .env(Env.AIRBORNE).distance(2.5).justHit(true).opponent("opp1").build()), "jump_reset", "ground"), "");
        }

        // 10. Determinism
        {
            UniversalCombatBrain x = Trainer.train(Discipline.MACE, 300, 7), y = Trainer.train(Discipline.MACE, 300, 7);
            check("10 Seeded training is reproducible", x.proficiency().snapshot().equals(y.proficiency().snapshot()), "");
        }

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    private static boolean diverges(UniversalCombatBrain a, UniversalCombatBrain b, List<CombatContext> ctxs) {
        return divergesPolicy((c, id) -> a.scoreOf(c, id), (c, id) -> b.scoreOf(c, id), ctxs);
    }

    private static boolean divergesPolicy(BiFunction<CombatContext, String, Double> a,
                                          BiFunction<CombatContext, String, Double> b, List<CombatContext> ctxs) {
        double total = 0; int n = 0;
        List<String> ids = Techniques.builtIn().stream().map(t -> t.id).toList();
        for (CombatContext c : ctxs) for (String id : ids) {
            double x = a.apply(c, id), y = b.apply(c, id);
            if (Double.isNaN(x) || Double.isNaN(y)) continue;
            total += Math.abs(x - y); n++;
        }
        return n > 0 && total / n > 0.01;
    }

    /** What "everyone gets identical hardcoded behaviour" looks like: scores ignore history entirely. */
    private static BiFunction<CombatContext, String, Double> hardcoded() {
        UniversalCombatBrain blank = new UniversalCombatBrain();
        return (c, id) -> blank.scoreOf(c, id);
    }
}
