package dev.combatai.exec;

import dev.combatai.core.CombatContext;
import dev.combatai.core.Env;
import dev.combatai.core.Equip;
import dev.combatai.core.Item;
import dev.combatai.core.MaceRules;
import dev.combatai.core.Weapon;

import java.util.Optional;

/**
 * Per-tick state machines for the techniques that have executors so far. Techniques not listed
 * in {@link #create} are decided by the brain but not yet executable; the controller skips them.
 * Timing numbers marked ESTIMATE are not sourced.
 */
public final class Executors {
    private Executors() { }

    static final int TIMEOUT_TICKS = 100;
    static final double REACH = Weapon.MACE.reach();
    /** ESTIMATE: blocks out at which a gliding bot starts unequipping the elytra and swapping to the mace. */
    static final double UNEQUIP_DISTANCE = 6.0;

    public static Optional<TechniqueExecutor> create(String id, Hotbar hb) {
        return Optional.ofNullable(switch (id) {
            case "stun_slam" -> new StunSlam(hb);
            case "density_swap_smash" -> new AttributeSwap(hb, "density_swap_smash", false);
            case "breach_swap" -> new AttributeSwap(hb, "breach_swap", true);
            case "mace_smash" -> new PlainSmash(hb);
            case "wind_charge_launch" -> new WindChargeLaunch(hb);
            case "elytra_dive_bomb" -> new DiveBomb(hb, false);
            case "elytra_backstab" -> new DiveBomb(hb, true);
            case "elytra_takeoff" -> new ElytraTakeoff();
            case "alien_launch" -> new AlienLaunch(hb);
            case "totem_reequip" -> new TotemReequip(hb);
            case "jump_reset" -> new JumpReset();
            case "sprint_reset_hit" -> new SprintCombo(hb);
            case "sword_crit_combo" -> new CritJump(hb);
            case "axe_shield_break" -> new AxeShieldBreak(hb);
            case "spear_lunge" -> new SpearJab(hb);
            case "strafe_circle" -> new StrafeCircle();
            case "track_target" -> new TrackTarget();
            default -> null;
        });
    }

    // ------------------------------------------------------------------ base
    abstract static class Base implements TechniqueExecutor {
        private final String id;
        Status status = Status.RUNNING;
        String detail = "";
        int ticks;

        Base(String id) { this.id = id; }

        @Override public String techniqueId() { return id; }
        @Override public Status status() { return status; }
        @Override public String detail() { return detail; }

        ControlFrame abort(String why) {
            status = Status.ABORTED; detail = why;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
        }
        ControlFrame fail(String why) {
            status = Status.FAILED; detail = why;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
        }
        ControlFrame succeed(ControlFrame f) { status = Status.SUCCEEDED; return f; }

        @Override public final ControlFrame next(CombatContext ctx, Observation obs) {
            if (status != Status.RUNNING) return ControlFrame.IDLE;
            if (++ticks > TIMEOUT_TICKS) return abort("timed out");
            return step(ctx, obs);
        }
        abstract ControlFrame step(CombatContext ctx, Observation obs);
    }

    // -------------------------------------------------------------- stun slam
    /** Axe hit disables the shield, mace follows on the very next tick (two-tick chain). */
    static final class StunSlam extends Base {
        private enum S { WAIT, AXE_SENT, MACE_SENT }
        private final Hotbar hb;
        private S s = S.WAIT;
        StunSlam(Hotbar hb) { super("stun_slam"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (s) {
                case WAIT -> {
                    if (!hb.has(SlotRole.AXE) || hb.maceFor(ctx.fallDistance) < 0) return abort("needs an axe and a mace on the hotbar");
                    if (!hb.axeAfterMace()) return abort("axe must be bound after the mace (tick lockout)");
                    if (!ctx.opponentShielding) return abort("opponent is not shielding");
                    if (ctx.fallDistance < MaceRules.MIN_SMASH_FALL) {
                        if (ctx.in(Env.ON_GROUND)) return abort("not falling far enough");
                        return ControlFrame.builder().look(LookTarget.OPPONENT_HEAD).build(); // airborne: wait for the fall to build
                    }
                    if (ctx.distance > REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_HEAD).build();
                    s = S.AXE_SENT;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_HEAD).select(hb.slot(SlotRole.AXE)).attack().build();
                }
                case AXE_SENT -> {
                    if (!obs.lastAttackHit() || !obs.opponentShieldDisabled()) return fail("axe missed or shield not disabled");
                    if (ctx.fallDistance < MaceRules.MIN_SMASH_FALL) return fail("landed before the mace hit");
                    s = S.MACE_SENT;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_HEAD).select(hb.maceFor(ctx.fallDistance)).attack().build();
                }
                case MACE_SENT -> {
                    status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                    detail = obs.lastAttackHit() ? "stunned and slammed" : "mace hit missed";
                    return ControlFrame.IDLE;
                }
            }
            return ControlFrame.IDLE;
        }
    }

    // ----------------------------------------------------- attribute-swap hits
    /**
     * Hold the sword so its cooldown charges, then in ONE frame select the mace and attack: damage and
     * cooldown come from the sword, enchantments from the mace. Then swap back to the sword.
     */
    static final class AttributeSwap extends Base {
        private enum S { WAIT, SWAPPED, BACK }
        private final Hotbar hb;
        private final boolean ground;
        private S s = S.WAIT;
        AttributeSwap(Hotbar hb, String id, boolean ground) { super(id); this.hb = hb; this.ground = ground; }

        private int maceSlot(CombatContext ctx) {
            if (ground) return hb.has(SlotRole.BREACH_MACE) ? hb.slot(SlotRole.BREACH_MACE) : hb.maceFor(0);
            return hb.has(SlotRole.DENSITY_MACE) ? hb.slot(SlotRole.DENSITY_MACE) : hb.maceFor(MaceRules.BREACH_MAX_FALL);
        }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (s) {
                case WAIT -> {
                    if (!hb.has(SlotRole.SWORD) || maceSlot(ctx) < 0) return abort("needs a sword and a mace on the hotbar");
                    if (ctx.opponentShielding) return abort("opponent is shielding");
                    if (ground && !ctx.in(Env.ON_GROUND)) return abort("breach swap is a ground technique");
                    if (!ground && ctx.fallDistance < MaceRules.MIN_SMASH_FALL) {
                        if (ctx.in(Env.ON_GROUND)) return abort("not falling far enough");
                        return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).build(); // airborne: wait for the fall to build
                    }
                    if (obs.currentSlot() != hb.slot(SlotRole.SWORD))
                        return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(hb.slot(SlotRole.SWORD)).build();
                    if (ctx.distance > REACH || !obs.attackReady())
                        return ControlFrame.builder().look(ground ? LookTarget.OPPONENT_BODY : LookTarget.OPPONENT_FEET).build();
                    s = S.SWAPPED;
                    return ControlFrame.builder().look(ground ? LookTarget.OPPONENT_BODY : LookTarget.OPPONENT_FEET)
                            .select(maceSlot(ctx)).attack().build();
                }
                case SWAPPED -> {
                    status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                    detail = obs.lastAttackHit() ? "swap hit landed" : "swap hit missed";
                    s = S.BACK;
                    return ControlFrame.builder().select(hb.slot(SlotRole.SWORD)).build();
                }
                default -> { return ControlFrame.IDLE; }
            }
        }
    }

    // -------------------------------------------------------------- plain slam
    static final class PlainSmash extends Base {
        private boolean swung;
        private final Hotbar hb;
        PlainSmash(Hotbar hb) { super("mace_smash"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (swung) {
                status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                detail = obs.lastAttackHit() ? "slam landed" : "slam missed";
                return ControlFrame.IDLE;
            }
            if (ctx.opponentShielding) return abort("opponent is shielding");
            int mace = hb.maceFor(ctx.fallDistance);
            if (mace < 0) return abort("no mace on the hotbar");
            if (obs.currentSlot() != mace) return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).select(mace).build();
            if (ctx.fallDistance < MaceRules.MIN_SMASH_FALL) {
                if (ctx.in(Env.ON_GROUND)) return abort("landed without a slam");
                return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).build();
            }
            if (ctx.distance > REACH || !obs.attackReady()) return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).build();
            swung = true;
            return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).attack().build();
        }
    }

    // ------------------------------------------------------ wind charge launch
    /** Select charge + look down, then use + jump on the same tick, then back to the mace. */
    static final class WindChargeLaunch extends Base {
        private int phase;
        private final Hotbar hb;
        WindChargeLaunch(Hotbar hb) { super("wind_charge_launch"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (phase) {
                case 0 -> {
                    if (!hb.has(SlotRole.WIND_CHARGE) || !ctx.has(Item.WIND_CHARGE)) return abort("no wind charge");
                    if (!ctx.in(Env.ON_GROUND)) return abort("must launch from the ground");
                    phase = 1;
                    return ControlFrame.builder().look(LookTarget.STRAIGHT_DOWN).select(hb.slot(SlotRole.WIND_CHARGE)).build();
                }
                case 1 -> {
                    if (obs.pitch() < 80.0 && ticks < 25) return ControlFrame.builder().look(LookTarget.STRAIGHT_DOWN).build(); // aim turns at a limited speed
                    phase = 2;
                    return ControlFrame.builder().look(LookTarget.STRAIGHT_DOWN).use().jump().build();
                }
                case 2 -> {
                    phase = 3;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(hb.maceFor(0)).build();
                }
                default -> {
                    status = ctx.in(Env.AIRBORNE) ? Status.SUCCEEDED : Status.FAILED;
                    detail = ctx.in(Env.AIRBORNE) ? "launched" : "did not leave the ground";
                    return ControlFrame.IDLE;
                }
            }
        }
    }

    // ---------------------------------------------------------------- dive bomb
    /** Steer at the feet, drop the elytra + select the mace on approach, attack in reach. */
    static final class DiveBomb extends Base {
        private enum S { APPROACH, ARMED, SWUNG }
        private S s = S.APPROACH;
        private final Hotbar hb;
        private final boolean backstab;
        DiveBomb(Hotbar hb, boolean backstab) { super(backstab ? "elytra_backstab" : "elytra_dive_bomb"); this.hb = hb; this.backstab = backstab; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            LookTarget aim = backstab ? LookTarget.OPPONENT_BACK_OF_FEET : LookTarget.OPPONENT_FEET;
            if (s == S.SWUNG) {
                status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                detail = obs.lastAttackHit() ? (backstab ? "backstab landed" : "dive bomb landed") : "missed";
                return ControlFrame.IDLE;
            }
            if (!backstab && ctx.opponentShielding) return abort("opponent is shielding: use a backstab instead");
            if (backstab && !ctx.opponentShielding) return abort("opponent is not shielding: a plain dive bomb is enough");
            int mace = hb.maceFor(ctx.fallDistance);
            if (mace < 0) return abort("no mace on the hotbar");
            if (s == S.APPROACH) {
                if (!ctx.in(Env.GLIDING)) return abort("not gliding");
                if (ctx.distance > UNEQUIP_DISTANCE) return ControlFrame.builder().look(aim).forward().build();
                s = S.ARMED;
                return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).chest(ChestAction.EQUIP_CHESTPLATE).select(mace).build();
            }
            // Final approach: the required pitch changes fast and aim turns at a limited speed, so aim at the bigger body target.
            if (ctx.distance > REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(mace).build();
            s = S.SWUNG;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(mace).attack().build();
        }
    }

    /** Equip the elytra, jump, then start gliding. Succeeds once the bot is actually flying. */
    static final class ElytraTakeoff extends Base {
        private int phase;
        ElytraTakeoff() { super("elytra_takeoff"); }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ctx.in(Env.GLIDING)) { status = Status.SUCCEEDED; detail = "gliding"; return ControlFrame.IDLE; }
            if (!ctx.has(Equip.ELYTRA)) return abort("no elytra");
            if (phase == 0) {
                phase = 1;
                ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY).chest(ChestAction.EQUIP_ELYTRA);
                if (ctx.in(Env.ON_GROUND)) b.jump();
                return b.build();
            }
            if (ctx.in(Env.AIRBORNE) && !ctx.in(Env.ON_GROUND)) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).glide().build();
            if (ticks > 40) return fail("never got airborne");
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
        }
    }

    /**
     * Alien launch: dive at the ground, fire a wind charge straight down just above it, then pitch up and keep
     * jumping to rocket back into the air. Succeeds if the bot is still gliding afterwards.
     */
    static final class AlienLaunch extends Base {
        private enum S { DIVE, BOOST, UP }
        private S s = S.DIVE;
        private int upTicks;
        private final Hotbar hb;
        AlienLaunch(Hotbar hb) { super("alien_launch"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (s) {
                case DIVE -> {
                    if (!ctx.in(Env.GLIDING)) return abort("not gliding");
                    if (!hb.has(SlotRole.WIND_CHARGE) || !ctx.has(Item.WIND_CHARGE)) return abort("no wind charge");
                    ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.STRAIGHT_DOWN).select(hb.slot(SlotRole.WIND_CHARGE));
                    // The charge must explode just under the bot: fire about one tick before impact (fall speed + margin), not earlier.
                    double fireAt = Math.max(2.5, ctx.fallSpeed + 1.5);
                    if (ctx.heightAboveGround > fireAt || obs.pitch() < 70.0) return b.build();
                    s = S.BOOST;
                    return b.use().build();
                }
                case BOOST -> { s = S.UP; return ControlFrame.builder().look(LookTarget.KEEP).pitch(-30.0).jump().build(); }
                default -> {
                    upTicks++;
                    if (upTicks < 8) return ControlFrame.builder().look(LookTarget.KEEP).pitch(-30.0).jump().build();
                    status = ctx.in(Env.GLIDING) ? Status.SUCCEEDED : Status.FAILED;
                    detail = ctx.in(Env.GLIDING) ? "launched and still gliding" : "lost the glide";
                    return ControlFrame.IDLE;
                }
            }
        }
    }

    // -------------------------------------------------------------- totem swap
    static final class TotemReequip extends Base {
        private int phase;
        private int previousSlot = -1;
        private final Hotbar hb;
        TotemReequip(Hotbar hb) { super("totem_reequip"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (phase) {
                case 0 -> {
                    if (!hb.has(SlotRole.TOTEM) || !ctx.has(Item.TOTEM)) return abort("no spare totem");
                    if (ctx.has(Equip.TOTEM_OFFHAND)) return abort("offhand totem already present");
                    previousSlot = obs.currentSlot();
                    phase = 1;
                    return ControlFrame.builder().select(hb.slot(SlotRole.TOTEM)).build();
                }
                case 1 -> { phase = 2; return ControlFrame.builder().swapOffhand().build(); }
                case 2 -> { phase = 3; return ControlFrame.builder().select(previousSlot).build(); }
                default -> {
                    status = ctx.has(Equip.TOTEM_OFFHAND) ? Status.SUCCEEDED : Status.FAILED;
                    detail = ctx.has(Equip.TOTEM_OFFHAND) ? "totem restored" : "offhand still empty";
                    return ControlFrame.IDLE;
                }
            }
        }
    }



    /**
     * Jump on the very tick after taking a hit: the jump takes over from the knockback direction so you
     * take much less horizontal knockback. One frame; there is no clean success signal, so it does not learn.
     */
    static final class JumpReset extends Base {
        JumpReset() { super("jump_reset"); }
        @Override public boolean reportsOutcome() { return false; }
        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (!ctx.in(Env.ON_GROUND)) return abort("already airborne");
            status = Status.SUCCEEDED;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).jump().forward().build();
        }
    }

    // ------------------------------------------------------- basic melee (sword research)
    /** Hit distance used by the melee executors (client reach is 3 blocks; 3-block hits are the goal). */
    static final double MELEE_REACH = 3.0;
    /** Attack only when the cooldown is high enough for a full sprint hit/crit (videos say 80-90%). */
    static final int SPRINT_COMBO_MAX_HITS = 5;

    /**
     * Sprint-hit combo: sprint in, hit when the cooldown is ready, then release W (W-tap) or tap S when
     * too close (S-tap) so the NEXT hit is a sprint hit again; strafe while waiting for the cooldown.
     */
    static final class SprintCombo extends Base {
        private enum S { WAIT, SWUNG, RELEASE }
        private final Hotbar hb;
        private S s = S.WAIT;
        private int hits, swings, waitTicks;
        SprintCombo(Hotbar hb) { super("sprint_reset_hit"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ctx.opponentShielding) return abort("opponent is shielding: an axe disable comes first");
            int sword = hb.slot(SlotRole.SWORD);
            switch (s) {
                case WAIT -> {
                    if (sword >= 0 && obs.currentSlot() != sword)
                        return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(sword).forward().sprint().build();
                    if (ctx.distance > MELEE_REACH + 3.0) return abort("opponent too far for a combo");
                    if (ctx.distance > MELEE_REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).forward().sprint().build();
                    if (!obs.attackReady()) {
                        waitTicks++;
                        ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY);
                        if ((waitTicks / 6) % 2 == 0) b.left(); else b.right(); // strafe while the cooldown recharges
                        return b.build();
                    }
                    s = S.SWUNG;
                    swings++;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).forward().sprint().attack().build();
                }
                case SWUNG -> {
                    if (obs.lastAttackHit()) hits++;
                    if (hits >= SPRINT_COMBO_MAX_HITS || swings >= SPRINT_COMBO_MAX_HITS + 3) {
                        status = hits > 0 ? Status.SUCCEEDED : Status.FAILED;
                        detail = hits + " hits in " + swings + " swings";
                        return ControlFrame.IDLE;
                    }
                    s = S.RELEASE;
                    ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY); // W released
                    if (ctx.distance < 2.5) b.back(); // S-tap when we are too close
                    return b.build();
                }
                default -> { s = S.WAIT; waitTicks = 0; return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build(); }
            }
        }
    }

    /**
     * Crit: jump at the opponent, then release W/sprint and hit while FALLING with the cooldown ready.
     * (A sprint hit would take priority over a crit, so the attack frame must not sprint.)
     */
    static final class CritJump extends Base {
        private enum S { JUMP, AIR, SWUNG }
        private final Hotbar hb;
        private S s = S.JUMP;
        private int airTicks;
        CritJump(Hotbar hb) { super("sword_crit_combo"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ctx.opponentShielding) return abort("opponent is shielding");
            int sword = hb.slot(SlotRole.SWORD);
            switch (s) {
                case JUMP -> {
                    if (sword >= 0 && obs.currentSlot() != sword)
                        return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(sword).build();
                    if (!ctx.in(Env.ON_GROUND)) return abort("must start the jump from the ground");
                    s = S.AIR;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).jump().forward().build();
                }
                case AIR -> {
                    airTicks++;
                    if (ctx.in(Env.ON_GROUND) && airTicks > 3) return fail("landed without a crit");
                    boolean falling = !ctx.in(Env.ON_GROUND) && ctx.fallDistance > 0.1;
                    if (falling && obs.attackReady() && ctx.distance <= MELEE_REACH + 0.5) {
                        s = S.SWUNG;
                        return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).attack().build(); // no W, no sprint
                    }
                    ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY);
                    if (!falling && ctx.distance > MELEE_REACH) b.forward(); // drift in while rising, release before the hit
                    return b.build();
                }
                default -> {
                    status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                    detail = obs.lastAttackHit() ? "crit landed" : "crit missed";
                    return ControlFrame.IDLE;
                }
            }
        }
    }

    /** Axe hit on a raised shield (disables it for 5 s), then back to the sword so its short cooldown is ready (cooldown trick). */
    static final class AxeShieldBreak extends Base {
        private enum S { WAIT, SWUNG, BACK }
        private final Hotbar hb;
        private S s = S.WAIT;
        AxeShieldBreak(Hotbar hb) { super("axe_shield_break"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            switch (s) {
                case WAIT -> {
                    if (!hb.has(SlotRole.AXE)) return abort("no axe on the hotbar");
                    if (!ctx.opponentShielding) return abort("opponent is not shielding");
                    int axe = hb.slot(SlotRole.AXE);
                    if (obs.currentSlot() != axe) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(axe).forward().sprint().build();
                    if (ctx.distance > MELEE_REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).forward().sprint().build();
                    if (!obs.attackReady()) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
                    s = S.SWUNG;
                    return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).forward().sprint().attack().build();
                }
                case SWUNG -> {
                    boolean broke = obs.opponentShieldDisabled() || obs.lastAttackHit();
                    status = broke ? Status.SUCCEEDED : Status.FAILED;
                    detail = broke ? "shield disabled" : "axe missed";
                    s = S.BACK;
                    int sword = hb.slot(SlotRole.SWORD);
                    return sword >= 0 ? ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(sword).build() : ControlFrame.IDLE;
                }
                default -> { return ControlFrame.IDLE; }
            }
        }
    }


    /**
     * Spear jab (Mine Mentor research): reach 4.5 blocks but a MINIMUM range of 2 blocks, no crits, forced cooldown.
     * So: close in until inside 4.5, back off if closer than 2, jab when the cooldown is ready, repeat.
     * The charge attack (hold use at >= 4.2 blocks/s relative speed) is not implemented yet.
     */
    static final class SpearJab extends Base {
        private enum S { WAIT, SWUNG }
        private final Hotbar hb;
        private S s = S.WAIT;
        private int hits, swings, waitTicks;
        SpearJab(Hotbar hb) { super("spear_lunge"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ctx.opponentShielding) return abort("opponent is shielding: an axe disable comes first");
            int spear = hb.slot(SlotRole.SPEAR);
            if (spear < 0) return abort("no spear on the hotbar");
            if (s == S.SWUNG) {
                if (obs.lastAttackHit()) hits++;
                if (hits >= 3 || swings >= 6) {
                    status = hits > 0 ? Status.SUCCEEDED : Status.FAILED;
                    detail = hits + " jab hits in " + swings + " swings";
                    return ControlFrame.IDLE;
                }
                s = S.WAIT;
                return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
            }
            if (obs.currentSlot() != spear) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).select(spear).forward().sprint().build();
            if (ctx.distance > MaceRules.SPEAR_REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).forward().sprint().build();
            if (ctx.distance < MaceRules.SPEAR_MIN_RANGE) return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).back().build(); // inside minimum range
            if (!obs.attackReady()) {
                waitTicks++;
                ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY);
                if ((waitTicks / 6) % 2 == 0) b.left(); else b.right();
                return b.build();
            }
            s = S.SWUNG;
            swings++;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).attack().build();
        }
    }

    // ------------------------------------------------- universal movement (no learning signal)
    static final class StrafeCircle extends Base {
        StrafeCircle() { super("strafe_circle"); }
        @Override public boolean reportsOutcome() { return false; }
        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ticks > 10) { status = Status.SUCCEEDED; }
            ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY);
            if ((ticks / 8) % 2 == 0) b.left(); else b.right();
            if (ctx.distance > 3.0) b.forward().sprint();
            return b.build();
        }
    }

    /** Fallback: face the opponent and close the distance (works in the air too, e.g. after being knocked back). */
    static final class TrackTarget extends Base {
        TrackTarget() { super("track_target"); }
        @Override public boolean reportsOutcome() { return false; }
        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ticks > 5) status = Status.SUCCEEDED;
            ControlFrame.Builder b = ControlFrame.builder().look(LookTarget.OPPONENT_BODY);
            if (ctx.distance > MELEE_REACH) b.forward().sprint(); // re-engage
            // A fighter always swings when the cooldown is ready and the opponent is in reach, even mid-air.
            else if (obs.attackReady() && ctx.weapon.melee() && ctx.weapon != Weapon.FIST && !ctx.opponentShielding) b.attack();
            return b.build();
        }
    }
}
