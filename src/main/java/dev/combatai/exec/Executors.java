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
            case "elytra_dive_bomb" -> new DiveBomb(hb);
            case "totem_reequip" -> new TotemReequip(hb);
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
                    if (ctx.fallDistance < MaceRules.MIN_SMASH_FALL) return abort("not falling far enough");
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
                    if (!ground && ctx.fallDistance < MaceRules.MIN_SMASH_FALL) return abort("not falling far enough");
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
                case 1 -> { phase = 2; return ControlFrame.builder().look(LookTarget.STRAIGHT_DOWN).use().jump().build(); }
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
        DiveBomb(Hotbar hb) { super("elytra_dive_bomb"); this.hb = hb; }

        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (s == S.SWUNG) {
                status = obs.lastAttackHit() ? Status.SUCCEEDED : Status.FAILED;
                detail = obs.lastAttackHit() ? "dive bomb landed" : "dive bomb missed";
                return ControlFrame.IDLE;
            }
            if (ctx.opponentShielding) return abort("opponent is shielding: use a backstab instead");
            int mace = hb.maceFor(ctx.fallDistance);
            if (mace < 0) return abort("no mace on the hotbar");
            if (s == S.APPROACH) {
                if (!ctx.in(Env.GLIDING)) return abort("not gliding");
                if (ctx.distance > UNEQUIP_DISTANCE) return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).forward().build();
                s = S.ARMED;
                return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).chest(ChestAction.EQUIP_CHESTPLATE).select(mace).build();
            }
            if (ctx.distance > REACH) return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).select(mace).build();
            s = S.SWUNG;
            return ControlFrame.builder().look(LookTarget.OPPONENT_FEET).select(mace).attack().build();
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

    static final class TrackTarget extends Base {
        TrackTarget() { super("track_target"); }
        @Override public boolean reportsOutcome() { return false; }
        @Override ControlFrame step(CombatContext ctx, Observation obs) {
            if (ticks > 5) status = Status.SUCCEEDED;
            return ControlFrame.builder().look(LookTarget.OPPONENT_BODY).build();
        }
    }
}
