package dev.combatai.exec;

import dev.combatai.core.CombatContext;
import dev.combatai.core.Discipline;
import dev.combatai.core.Env;
import dev.combatai.core.Equip;
import dev.combatai.core.Item;
import dev.combatai.core.Skill;
import dev.combatai.core.Trainer;
import dev.combatai.core.UniversalCombatBrain;
import dev.combatai.core.Weapon;
import dev.combatai.exec.TechniqueExecutor.Status;

/** Frame-by-frame tests of the executors and of the controller that links them to the brain. */
public final class ExecutorTests {
    private static int passed, failed;

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++; else failed++;
        System.out.printf("%s  %s%s%n", ok ? "PASS" : "FAIL", name, detail.isEmpty() ? "" : "  [" + detail + "]");
    }

    // Hotbar: 0 sword, 1 breach mace, 2 density mace, 3 axe, 4 wind charge, 5 pearl, 6 totem, 7 gapple
    private static Hotbar hotbar() {
        return new Hotbar().put(SlotRole.SWORD, 0).put(SlotRole.BREACH_MACE, 1).put(SlotRole.DENSITY_MACE, 2)
                .put(SlotRole.AXE, 3).put(SlotRole.WIND_CHARGE, 4).put(SlotRole.PEARL, 5).put(SlotRole.TOTEM, 6)
                .put(SlotRole.GOLDEN_APPLE, 7);
    }

    private static CombatContext.Builder air() {
        return CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).available(Weapon.SWORD, Weapon.AXE)
                .equip(Equip.BREACH_MACE, Equip.DENSITY_MACE, Equip.TOTEM_OFFHAND).env(Env.AIRBORNE)
                .fallDistance(5).heightAdvantage(6).distance(2.8).opponent("o");
    }

    private static CombatContext.Builder ground() {
        return CombatContext.builder(Discipline.MACE).weapon(Weapon.SWORD).available(Weapon.MACE)
                .equip(Equip.BREACH_MACE, Equip.DENSITY_MACE, Equip.TOTEM_OFFHAND).env(Env.ON_GROUND).distance(2.5).opponent("o");
    }

    private static TechniqueExecutor make(String id, Hotbar hb) { return Executors.create(id, hb).orElseThrow(); }

    public static void main(String[] args) {
        // ---- stun slam
        {
            TechniqueExecutor ex = make("stun_slam", hotbar());
            CombatContext far = air().opponentShielding(true).distance(6).build();
            CombatContext near = air().opponentShielding(true).build();
            ControlFrame f0 = ex.next(far, Observation.at(1));
            ControlFrame f1 = ex.next(near, Observation.at(1));
            ControlFrame f2 = ex.next(near, Observation.at(3).hit(true).shieldDisabled(true));
            ControlFrame f3 = ex.next(near, Observation.at(1).hit(true));
            check("E1a Stun slam waits out of reach, aiming at the head", !f0.attack() && f0.look() == LookTarget.OPPONENT_HEAD, "");
            check("E1b Tick 1: axe selected and attack in the SAME frame", f1.selectSlot() == 3 && f1.attack(), "");
            check("E1c Tick 2: mace selected and attack on the very next frame (breach mace for a 5-block fall)",
                    f2.selectSlot() == 1 && f2.attack(), "slot " + f2.selectSlot());
            check("E1d Stun slam succeeds when the mace hit lands", ex.status() == Status.SUCCEEDED, ex.status() + "");
            TechniqueExecutor miss = make("stun_slam", hotbar());
            miss.next(near = air().opponentShielding(true).build(), Observation.at(1));
            ControlFrame m = miss.next(near, Observation.at(3).hit(false));
            check("E2 Axe miss -> FAILED and no mace attack is sent", miss.status() == Status.FAILED && !m.attack(), miss.detail());
            TechniqueExecutor bad = make("stun_slam", new Hotbar().put(SlotRole.AXE, 0).put(SlotRole.BREACH_MACE, 1));
            ControlFrame b = bad.next(near, Observation.at(1));
            check("E3 Wrong hotbar order is refused (tick lockout)", bad.status() == Status.ABORTED && !b.attack()
                    && bad.detail().contains("tick lockout"), bad.detail());
            TechniqueExecutor noShield = make("stun_slam", hotbar());
            noShield.next(air().opponentShielding(false).build(), Observation.at(1));
            check("E4 No shield -> nothing to stun, ABORTED", noShield.status() == Status.ABORTED, "");
            TechniqueExecutor high = make("stun_slam", hotbar());
            high.next(air().opponentShielding(true).fallDistance(9).build(), Observation.at(1));
            ControlFrame hf = high.next(air().opponentShielding(true).fallDistance(9).build(), Observation.at(3).hit(true).shieldDisabled(true));
            check("E4b A tall fall uses the density mace", hf.selectSlot() == 2, "slot " + hf.selectSlot());
        }

        // ---- attribute swaps
        {
            TechniqueExecutor ex = make("density_swap_smash", hotbar());
            ControlFrame f0 = ex.next(air().build(), Observation.at(1));
            check("E5a Density swap first selects the sword to charge its cooldown", f0.selectSlot() == 0 && !f0.attack(), "");
            ControlFrame wait = ex.next(air().build(), Observation.at(0).ready(false));
            check("E5b It waits while the sword cooldown is not ready", !wait.attack() && wait.selectSlot() == -1, "");
            ControlFrame go = ex.next(air().build(), Observation.at(0).ready(true));
            check("E5c Swap hit: density mace selected and attack in ONE frame", go.selectSlot() == 2 && go.attack(), "");
            ControlFrame back = ex.next(air().build(), Observation.at(2).hit(true));
            check("E5d Then it swaps back to the sword and reports success", back.selectSlot() == 0 && ex.status() == Status.SUCCEEDED, ex.status() + "");

            TechniqueExecutor br = make("breach_swap", hotbar());
            ControlFrame bgo = br.next(ground().build(), Observation.at(0));
            check("E6a Breach swap on the ground: breach mace + attack in one frame", bgo.selectSlot() == 1 && bgo.attack(), "");
            TechniqueExecutor brAir = make("breach_swap", hotbar());
            brAir.next(air().build(), Observation.at(0));
            check("E6b Breach swap refuses to run in the air", brAir.status() == Status.ABORTED, "");
            TechniqueExecutor sh = make("density_swap_smash", hotbar());
            sh.next(air().opponentShielding(true).build(), Observation.at(0));
            check("E6c Swap smash refuses a shielding opponent", sh.status() == Status.ABORTED, "");
        }

        // ---- plain smash
        {
            TechniqueExecutor ex = make("mace_smash", hotbar());
            ControlFrame early = ex.next(air().fallDistance(0.5).build(), Observation.at(1));
            check("E7a Plain slam does not swing before 1.5 blocks of fall", !early.attack(), "");
            ControlFrame hit = ex.next(air().build(), Observation.at(1));
            check("E7b Plain slam swings once in reach and falling", hit.attack(), "");
            ex.next(air().build(), Observation.at(1).hit(true));
            check("E7c Plain slam success is reported", ex.status() == Status.SUCCEEDED, "");
        }

        // ---- dive bomb
        {
            CombatContext.Builder glide = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA, Equip.BREACH_MACE, Equip.DENSITY_MACE)
                    .env(Env.GLIDING, Env.AIRBORNE).fallDistance(3).heightAdvantage(8).opponent("o");
            TechniqueExecutor ex = make("elytra_dive_bomb", hotbar());
            ControlFrame far = ex.next(glide.distance(20).build(), Observation.at(1));
            ControlFrame arm = ex.next(glide.distance(5.5).build(), Observation.at(1));
            ControlFrame hit = ex.next(glide.distance(2.9).build(), Observation.at(1));
            check("E8a Far away: steer at the feet, no chest change", far.look() == LookTarget.OPPONENT_FEET && far.chest() == ChestAction.NONE, "");
            check("E8b On approach: take the elytra off and select the mace, no attack yet",
                    arm.chest() == ChestAction.EQUIP_CHESTPLATE && arm.selectSlot() >= 1 && !arm.attack(), "");
            check("E8c In reach: attack", hit.attack(), "");
            TechniqueExecutor ab = make("elytra_dive_bomb", hotbar());
            ab.next(glide.distance(20).build(), Observation.at(1));
            ab.next(glide.distance(10).opponentShielding(true).build(), Observation.at(1));
            check("E8d If the opponent raises a shield mid-dive, it aborts (backstab instead)", ab.status() == Status.ABORTED, "");
        }

        // ---- totem + wind charge
        {
            TechniqueExecutor ex = make("totem_reequip", hotbar());
            CombatContext noTotem = ground().item(Item.TOTEM, 2).build();
            CombatContext withTotem = CombatContext.builder(Discipline.MACE).weapon(Weapon.SWORD).equip(Equip.TOTEM_OFFHAND).item(Item.TOTEM, 1).env(Env.ON_GROUND).build();
            // ground() already has TOTEM_OFFHAND, so build one without it
            CombatContext lost = CombatContext.builder(Discipline.MACE).weapon(Weapon.SWORD).item(Item.TOTEM, 2).env(Env.ON_GROUND).build();
            ControlFrame a = ex.next(lost, Observation.at(5));
            ControlFrame b = ex.next(lost, Observation.at(6));
            ControlFrame c = ex.next(lost, Observation.at(6));
            ex.next(withTotem, Observation.at(5));
            check("E9 Totem swap: select totem slot, swap offhand, restore the previous slot",
                    a.selectSlot() == 6 && b.swapOffhand() && c.selectSlot() == 5 && ex.status() == Status.SUCCEEDED, ex.status() + "");

            CombatContext g = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).item(Item.WIND_CHARGE, 3).env(Env.ON_GROUND).build();
            CombatContext up = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).item(Item.WIND_CHARGE, 2).env(Env.AIRBORNE).build();
            TechniqueExecutor wc = make("wind_charge_launch", hotbar());
            ControlFrame w0 = wc.next(g, Observation.at(1));
            ControlFrame w1 = wc.next(g, Observation.at(4).pitch(90));
            ControlFrame w2 = wc.next(up, Observation.at(4));
            wc.next(up, Observation.at(1));
            check("E10 Wind charge launch: select + look down, then use + jump together, then back to the mace",
                    w0.selectSlot() == 4 && w0.look() == LookTarget.STRAIGHT_DOWN && !w0.use()
                            && w1.use() && w1.jump() && w2.selectSlot() >= 1 && wc.status() == Status.SUCCEEDED, wc.status() + "");
        }

        // ---- controller + learning
        {
            UniversalCombatBrain brain = new UniversalCombatBrain();
            double before = brain.proficiency().mastery(Skill.ATTRIBUTE_SWAP);
            BotController bc = new BotController(brain, hotbar());
            CombatContext far = air().opponentShielding(true).distance(4.5).tick(1).build();
            bc.tick(far, Observation.at(1));
            check("E11a Controller picks stun slam against a shielding opponent while falling", "stun_slam".equals(bc.activeTechnique()), bc.activeTechnique());
            CombatContext near = air().opponentShielding(true).tick(2).build();
            bc.tick(near, Observation.at(1));
            bc.tick(air().opponentShielding(true).tick(3).build(), Observation.at(3).hit(true).shieldDisabled(true));
            bc.tick(air().opponentShielding(true).tick(4).build(), Observation.at(1).hit(true));
            check("E11b A finished stun slam is reported back to the brain (skills improve)",
                    brain.proficiency().mastery(Skill.ATTRIBUTE_SWAP) > before && bc.activeTechnique() == null,
                    "attribute swap " + before + " -> " + brain.proficiency().mastery(Skill.ATTRIBUTE_SWAP));

            UniversalCombatBrain b2 = new UniversalCombatBrain();
            double sBefore = b2.proficiency().mastery(Skill.AXE);
            BotController c2 = new BotController(b2, hotbar());
            c2.tick(air().opponentShielding(true).distance(4.5).tick(1).build(), Observation.at(1));
            c2.tick(air().opponentShielding(true).tick(2).build(), Observation.at(1));
            c2.tick(air().opponentShielding(true).tick(3).build(), Observation.at(3).hit(false));
            check("E11c A missed axe hit counts as a failure and still teaches",
                    b2.proficiency().mastery(Skill.AXE) > sBefore, "axe " + sBefore + " -> " + b2.proficiency().mastery(Skill.AXE));

            BotController c3 = new BotController(Trainer.train(Discipline.MACE, 800, 1), hotbar());
            CombatContext detapCtx = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA, Equip.BREACH_MACE, Equip.DENSITY_MACE, Equip.TOTEM_OFFHAND)
                    .env(Env.GLIDING, Env.AIRBORNE).fallDistance(3).heightAdvantage(8).distance(10).opponentHealth(0.2).opponentHasTotem(true).opponent("o").tick(1).build();
            c3.tick(detapCtx, Observation.at(1));
            check("E12 Techniques without an executor (detap) are skipped, the next-best executable one runs",
                    c3.skippedNoExecutor().contains("detap") && !"detap".equals(c3.activeTechnique()),
                    "skipped " + c3.skippedNoExecutor() + " running " + c3.activeTechnique());

            BotController c4 = new BotController(Trainer.train(Discipline.MACE, 800, 1), hotbar());
            c4.tick(air().tick(1).build(), Observation.at(1));
            String first = c4.activeTechnique();
            CombatContext lostTotem = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).available(Weapon.SWORD).equip(Equip.BREACH_MACE, Equip.DENSITY_MACE)
                    .item(Item.TOTEM, 2).env(Env.AIRBORNE).fallDistance(5).heightAdvantage(6).distance(2.8).opponent("o").tick(2).build();
            c4.tick(lostTotem, Observation.at(1));
            check("E13 Losing the offhand totem pre-empts whatever is running", "totem_reequip".equals(c4.activeTechnique()),
                    first + " -> " + c4.activeTechnique());

            BotController c5 = new BotController(Trainer.train(Discipline.MACE, 800, 1), new Hotbar().put(SlotRole.AXE, 0).put(SlotRole.BREACH_MACE, 1).put(SlotRole.SWORD, 2));
            CombatContext sh = air().opponentShielding(true).tick(1).build();
            c5.tick(sh, Observation.at(1));
            String a1 = c5.activeTechnique();
            c5.tick(air().opponentShielding(true).tick(2).build(), Observation.at(1));
            check("E14 An aborted technique is blocked for a while, not retried every tick",
                    !"stun_slam".equals(c5.activeTechnique()), "first " + a1 + " then " + c5.activeTechnique());
        }

        // ---- melee fundamentals (sword research)
        {
            CombatContext.Builder g = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.ON_GROUND).opponent("o");
            TechniqueExecutor sc = make("sprint_reset_hit", hotbar());
            ControlFrame approach = sc.next(g.distance(6.0).build(), Observation.at(0));
            check("E15a Combo approach: sprint toward the opponent, no attack yet", approach.forward() && approach.sprint() && !approach.attack(), "");
            ControlFrame waiting = sc.next(g.distance(2.8).build(), Observation.at(0).ready(false));
            check("E15b In reach but cooldown not ready: no attack, no forward (strafes instead)", !waiting.attack() && !waiting.forward() && (waiting.left() || waiting.right()), "");
            ControlFrame hit = sc.next(g.distance(2.8).build(), Observation.at(0).ready(true));
            check("E15c Cooldown ready: sprint hit (forward + sprint + attack)", hit.attack() && hit.forward() && hit.sprint(), "");
            ControlFrame wtap = sc.next(g.distance(2.8).build(), Observation.at(0).hit(true));
            check("E15d After the hit W is released (W-tap)", !wtap.forward() && !wtap.back(), "");
            TechniqueExecutor close = make("sprint_reset_hit", hotbar());
            close.next(g.distance(2.8).build(), Observation.at(0));
            ControlFrame stap = close.next(g.distance(2.2).build(), Observation.at(0).hit(true));
            check("E15e If too close after the hit, tap S (S-tap)", stap.back() && !stap.forward(), "");
            TechniqueExecutor full = make("sprint_reset_hit", hotbar());
            for (int i = 0; i < 6 && full.status() == Status.RUNNING; i++) {
                full.next(g.distance(2.8).build(), Observation.at(0));              // swing
                full.next(g.distance(2.8).build(), Observation.at(0).hit(true));   // hit counted, release
                full.next(g.distance(2.8).build(), Observation.at(0));              // re-press
            }
            check("E15f A landed combo is reported SUCCEEDED", full.status() == Status.SUCCEEDED, full.status() + " " + full.detail());
            TechniqueExecutor sh = make("sprint_reset_hit", hotbar());
            sh.next(g.distance(2.8).opponentShielding(true).build(), Observation.at(0));
            check("E15g Sprint hits into a raised shield are refused", sh.status() == Status.ABORTED, "");
            g.opponentShielding(false);

            TechniqueExecutor cr = make("sword_crit_combo", hotbar());
            ControlFrame jump = cr.next(g.distance(3.5).build(), Observation.at(0));
            check("E16a Crit starts with a jump from the ground", jump.jump(), "");
            CombatContext rising = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).fallDistance(0.0).distance(3.5).opponent("o").build();
            ControlFrame rise = cr.next(rising, Observation.at(0));
            check("E16b While rising it drifts in but does not attack", !rise.attack() && rise.forward(), "");
            CombatContext falling = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).fallDistance(0.6).distance(2.8).opponent("o").build();
            ControlFrame notReady = cr.next(falling, Observation.at(0).ready(false));
            ControlFrame crit = cr.next(falling, Observation.at(0).ready(true));
            check("E16c It waits for the cooldown while falling, then attacks WITHOUT W or sprint (a sprint hit would beat the crit)",
                    !notReady.attack() && crit.attack() && !crit.forward() && !crit.sprint(), "");
            cr.next(falling, Observation.at(0).hit(true));
            check("E16d Crit success is reported", cr.status() == Status.SUCCEEDED, cr.status() + "");
            TechniqueExecutor crAir = make("sword_crit_combo", hotbar());
            crAir.next(rising, Observation.at(0));
            check("E16e It will not start a crit while already airborne", crAir.status() == Status.ABORTED, "");

            CombatContext shielded = g.distance(2.8).opponentShielding(true).build();
            TechniqueExecutor ax = make("axe_shield_break", hotbar());
            ControlFrame pick = ax.next(shielded, Observation.at(0));
            ControlFrame swing = ax.next(shielded, Observation.at(3));
            ControlFrame back = ax.next(shielded, Observation.at(3).hit(true).shieldDisabled(true));
            check("E17a Axe shield break: select the axe, hit the shield, then switch back to the sword",
                    pick.selectSlot() == 3 && swing.attack() && back.selectSlot() == 0 && ax.status() == Status.SUCCEEDED, ax.status() + "");
            TechniqueExecutor axNo = make("axe_shield_break", hotbar());
            axNo.next(g.opponentShielding(false).build(), Observation.at(0));
            check("E17b No shield up -> axe break aborts", axNo.status() == Status.ABORTED, "");
        }

        // ---- jump reset + urgent pre-emption
        {
            CombatContext hitNow = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.ON_GROUND).distance(2.5).justHit(true).opponent("o").build();
            TechniqueExecutor jr = make("jump_reset", hotbar());
            ControlFrame f = jr.next(hitNow, Observation.at(0));
            check("E18a Jump reset: jump on the tick after taking a hit (keep W held)", f.jump() && f.forward() && jr.status() == Status.SUCCEEDED, "");
            check("E18b Jump reset has no learning signal", !jr.reportsOutcome(), "");
            TechniqueExecutor air = make("jump_reset", hotbar());
            air.next(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).justHit(true).opponent("o").build(), Observation.at(0));
            check("E18c Jump reset aborts when already airborne", air.status() == Status.ABORTED, "");

            BotController bc = new BotController(new UniversalCombatBrain(), hotbar());
            CombatContext calm = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.ON_GROUND).distance(2.8).opponent("o").tick(1).build();
            bc.tick(calm, Observation.at(0));
            String before = bc.activeTechnique();
            ControlFrame reaction = bc.tick(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.ON_GROUND).distance(2.8).justHit(true).opponent("o").tick(2).build(), Observation.at(0));
            check("E18d Being hit interrupts the running technique: the very next frame is a jump", !"jump_reset".equals(before) && reaction.jump(),
                    "was " + before + ", jump=" + reaction.jump());
        }

        // ---- re-engage fallback
        {
            TechniqueExecutor tt = make("track_target", hotbar());
            CombatContext knocked = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).distance(6.0).opponent("o").build();
            ControlFrame f = tt.next(knocked, Observation.at(0));
            check("E19a Knocked back and airborne: the fallback closes the distance instead of standing still", f.forward() && f.sprint() && f.look() == LookTarget.OPPONENT_BODY, "");
            ControlFrame close = make("track_target", hotbar()).next(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).distance(2.0).opponent("o").build(), Observation.at(0));
            check("E19b Already in range: it only keeps facing the target (cooldown not ready)", !close.forward() && !make("track_target", hotbar())
                    .next(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).distance(2.0).opponent("o").build(), Observation.at(0).ready(false)).attack(), "");
            CombatContext inReach = CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD).env(Env.AIRBORNE).distance(2.0).opponent("o").build();
            check("E19c In reach with the cooldown ready it swings, even airborne", make("track_target", hotbar()).next(inReach, Observation.at(0).ready(true)).attack(), "");
            check("E19d It does not swing into a raised shield", !make("track_target", hotbar()).next(CombatContext.builder(Discipline.NETHERITE_POT).weapon(Weapon.SWORD)
                    .env(Env.AIRBORNE).distance(2.0).opponentShielding(true).opponent("o").build(), Observation.at(0).ready(true)).attack(), "");
        }

        // ---- aim model
        {
            java.util.Random r = new java.util.Random(5);
            check("E20a Yaw/pitch math follows the vanilla convention",
                    Math.abs(AimModel.yawTo(0, 5) - 0.0) < 1e-9 && Math.abs(AimModel.yawTo(-5, 0) - 90.0) < 1e-9
                            && Math.abs(AimModel.pitchTo(0, -5, 5) - 45.0) < 1e-9 && Math.abs(AimModel.pitchTo(0, 5, 5) + 45.0) < 1e-9, "");
            check("E20b Angle wrap-around takes the short way (359 -> 1 is +2, not -358)", Math.abs(AimModel.wrap(1 - 359) - 2.0) < 1e-9, "");
            AimModel.Rotation one = AimModel.step(0, 0, 90, 0, 0.0, new java.util.Random(1));
            check("E20c Turn speed is capped per tick (novice cannot snap 90 degrees)", Math.abs(one.yaw()) <= AimModel.maxTurnPerTick(0.0) + 1e-9, "turned " + one.yaw());
            double yaw = 0, pitch = 0; int ticks = 0;
            while (Math.abs(AimModel.wrap(90 - yaw)) > 8 && ticks < 40) { AimModel.Rotation n = AimModel.step(yaw, pitch, 90, 0, 0.5, r); yaw = n.yaw(); pitch = n.pitch(); ticks++; }
            check("E20d It converges on a target 90 degrees away within a few ticks", ticks > 1 && ticks < 15, ticks + " ticks");
            double novice = 0, expert = 0;
            for (int i = 0; i < 4000; i++) {
                novice += Math.abs(AimModel.wrap(AimModel.step(0, 0, 0, 0, 0.0, r).yaw()));
                expert += Math.abs(AimModel.wrap(AimModel.step(0, 0, 0, 0, 1.0, r).yaw()));
            }
            check("E20e Aim error shrinks a lot with proficiency", novice / 4000 > 3 * (expert / 4000) && expert / 4000 < 2.0,
                    String.format("novice %.2f deg, expert %.2f deg", novice / 4000, expert / 4000));
            check("E20f Pitch stays within +-90", Math.abs(AimModel.step(0, 89, 0, 200, 0.0, r).pitch()) <= 90.0, "");
            UniversalCombatBrain b = new UniversalCombatBrain();
            double before = b.proficiency().mastery(Skill.AIM_TRACKING);
            b.practice(Skill.AIM_TRACKING, 1.0);
            check("E20g Practising aim raises the aim skill", b.proficiency().mastery(Skill.AIM_TRACKING) > before, "");
        }

        // ---- aim: how often a swing at 3 blocks misses a 0.6-wide, 1.8-tall hitbox (+0.1 inflate)
        {
            java.util.Random r = new java.util.Random(11);
            double[] rate = new double[3]; double[] prof = {0.0, 0.35, 1.0};
            for (int k = 0; k < 3; k++) {
                int miss = 0, n = 20000;
                for (int i = 0; i < n; i++) {
                    AimModel.Rotation e = AimModel.step(0, 0, 0, 0, prof[k], r);
                    double lateral = 3.0 * Math.tan(Math.toRadians(e.yaw())), vertical = 3.0 * Math.tan(Math.toRadians(e.pitch()));
                    if (Math.abs(lateral) > 0.4 || Math.abs(vertical) > 0.95) miss++;
                }
                rate[k] = miss / (double) n;
            }
            check("E21 Novices miss many 3-block swings, skilled aim far fewer, experts almost never",
                    rate[0] > 0.30 && rate[0] < 0.65 && rate[1] < rate[0] && rate[2] < 0.02,
                    String.format("miss rates: skill0=%.1f%% skill0.35=%.1f%% skill1=%.1f%%", 100 * rate[0], 100 * rate[1], 100 * rate[2]));
        }

        // ---- executors wait for a fall that is still building, but refuse on the ground
        {
            CombatContext starting = air().fallDistance(0.2).build();
            TechniqueExecutor ds = make("density_swap_smash", hotbar());
            ControlFrame w = ds.next(starting, Observation.at(0));
            check("E22a Airborne with only a small fall so far: the swap smash waits instead of aborting", ds.status() == Status.RUNNING && !w.attack(), ds.status() + "");
            TechniqueExecutor gr = make("density_swap_smash", hotbar());
            gr.next(ground().build(), Observation.at(0));
            check("E22b On the ground it still aborts", gr.status() == Status.ABORTED, "");
            TechniqueExecutor st = make("stun_slam", hotbar());
            st.next(air().opponentShielding(true).fallDistance(0.2).build(), Observation.at(1));
            check("E22c Stun slam also waits while the fall builds", st.status() == Status.RUNNING, st.status() + "");
        }

        // ---- elytra family: takeoff, backstab, alien launch
        {
            CombatContext.Builder grounded = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).env(Env.ON_GROUND).distance(15).opponent("o");
            TechniqueExecutor tk = make("elytra_takeoff", hotbar());
            ControlFrame t0 = tk.next(grounded.build(), Observation.at(1));
            check("E23a Takeoff: equip the elytra and jump on the ground", t0.chest() == ChestAction.EQUIP_ELYTRA && t0.jump(), "");
            ControlFrame t1 = tk.next(CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).env(Env.AIRBORNE).distance(15).opponent("o").build(), Observation.at(1));
            check("E23b In the air it starts gliding", t1.glide(), "");
            tk.next(CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).env(Env.AIRBORNE, Env.GLIDING).distance(15).opponent("o").build(), Observation.at(1));
            check("E23c Takeoff succeeds once gliding", tk.status() == Status.SUCCEEDED, "");
            TechniqueExecutor noElytra = make("elytra_takeoff", hotbar());
            noElytra.next(CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).env(Env.ON_GROUND).distance(15).opponent("o").build(), Observation.at(1));
            check("E23d No elytra -> aborts", noElytra.status() == Status.ABORTED, "");

            CombatContext.Builder gl = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).env(Env.GLIDING, Env.AIRBORNE)
                    .fallDistance(3).heightAdvantage(8).opponent("o");
            TechniqueExecutor bs = make("elytra_backstab", hotbar());
            ControlFrame far = bs.next(gl.distance(20).opponentShielding(true).build(), Observation.at(1));
            check("E24a Backstab steers at the BACK of the feet", far.look() == LookTarget.OPPONENT_BACK_OF_FEET, "");
            ControlFrame arm = bs.next(gl.distance(5).opponentShielding(true).build(), Observation.at(1));
            check("E24b Backstab drops the elytra and selects the mace on approach", arm.chest() == ChestAction.EQUIP_CHESTPLATE && arm.selectSlot() >= 1, "");
            check("E24c Backstab attacks in reach", bs.next(gl.distance(2.5).opponentShielding(true).build(), Observation.at(1)).attack(), "");
            TechniqueExecutor bsOpen = make("elytra_backstab", hotbar());
            bsOpen.next(gl.distance(20).opponentShielding(false).build(), Observation.at(1));
            check("E24d Against an open opponent a backstab aborts (plain dive bomb instead)", bsOpen.status() == Status.ABORTED, "");

            TechniqueExecutor al = make("alien_launch", hotbar());
            CombatContext high = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).item(Item.WIND_CHARGE, 3).env(Env.GLIDING, Env.AIRBORNE).heightAboveGround(12).opponent("o").build();
            CombatContext low = CombatContext.builder(Discipline.MACE).weapon(Weapon.MACE).equip(Equip.ELYTRA).item(Item.WIND_CHARGE, 3).env(Env.GLIDING, Env.AIRBORNE).heightAboveGround(4).fallSpeed(3.0).opponent("o").build();
            ControlFrame dive = al.next(high, Observation.at(1).pitch(90));
            ControlFrame fire = al.next(low, Observation.at(4).pitch(90));
            ControlFrame up = al.next(low, Observation.at(4).pitch(90));
            check("E25a Alien launch dives while high (no charge yet), fires the charge near the ground, then pitches up and jumps",
                    dive.look() == LookTarget.STRAIGHT_DOWN && !dive.use() && fire.use() && up.jump() && up.pitchOverride() != null && up.pitchOverride() < 0, "");
            for (int i = 0; i < 10; i++) al.next(low, Observation.at(4));
            check("E25b It succeeds if still gliding afterwards", al.status() == Status.SUCCEEDED, al.status() + "");
        }

        // ---- spear jab (min range 2, reach 4.5)
        {
            Hotbar sh = new Hotbar().put(SlotRole.SPEAR, 0).put(SlotRole.AXE, 3);
            CombatContext.Builder sp = CombatContext.builder(Discipline.SPEAR_MACE).weapon(Weapon.SPEAR).env(Env.ON_GROUND).opponent("o");
            TechniqueExecutor j = Executors.create("spear_lunge", sh).orElseThrow();
            ControlFrame far = j.next(sp.distance(7).build(), Observation.at(0));
            check("E26a Spear: out of reach (4.5) it closes in without attacking", far.forward() && far.sprint() && !far.attack(), "");
            ControlFrame tooClose = j.next(sp.distance(1.2).build(), Observation.at(0));
            check("E26b Inside the 2-block minimum range it backs off instead of attacking", tooClose.back() && !tooClose.attack(), "");
            ControlFrame notReady = j.next(sp.distance(3.5).build(), Observation.at(0).ready(false));
            check("E26c In the window but cooldown not ready: waits (strafes), no attack", !notReady.attack() && (notReady.left() || notReady.right()), "");
            ControlFrame jab = j.next(sp.distance(4.0).build(), Observation.at(0).ready(true));
            check("E26d Jab from 4 blocks (beyond normal reach) once the cooldown is ready", jab.attack(), "");
            TechniqueExecutor full = Executors.create("spear_lunge", sh).orElseThrow();
            for (int i = 0; i < 8 && full.status() == Status.RUNNING; i++) { full.next(sp.distance(3.0).build(), Observation.at(0)); full.next(sp.distance(3.0).build(), Observation.at(0).hit(true)); }
            check("E26e Landed jabs are reported SUCCEEDED", full.status() == Status.SUCCEEDED, full.status() + "");
            TechniqueExecutor ns = Executors.create("spear_lunge", new Hotbar()).orElseThrow();
            ns.next(sp.distance(3.0).build(), Observation.at(0));
            check("E26f No spear on the hotbar -> aborts", ns.status() == Status.ABORTED, "");
        }

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }
}
