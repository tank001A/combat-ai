package dev.combatai.exec;

import java.util.Random;

/**
 * Human-like aiming (pure math, no Minecraft types). The bot may only turn a limited number of degrees per
 * tick and its target angle carries Gaussian error; both improve with AIM_TRACKING proficiency. A swing then
 * only connects if the resulting crosshair ray actually crosses the opponent's hitbox.
 * Numbers marked ESTIMATE are not sourced from the transcripts and should be tuned against real fights.
 */
public final class AimModel {
    private AimModel() { }

    public record Rotation(double yaw, double pitch) { }

    /** ESTIMATE: degrees per tick the bot can turn: 12 (novice) to 40 (expert). */
    public static double maxTurnPerTick(double proficiency) { return 12.0 + 28.0 * clamp01(proficiency); }

    /**
     * ESTIMATE: standard deviation of aim error in degrees: 10 (novice) down to 1.5 (expert). A player hitbox has an angular
     * half-width of roughly 9 degrees at 2.5 blocks, so a novice misses a good share of swings and an expert almost never does.
     */
    public static double noiseSigma(double proficiency) { return 10.0 - 8.5 * clamp01(proficiency); }

    /** Vanilla convention: yaw 0 faces +Z, increases clockwise; pitch +90 is straight down. */
    public static double yawTo(double dx, double dz) { return Math.toDegrees(Math.atan2(dz, dx)) - 90.0; }

    public static double pitchTo(double dx, double dy, double dz) { return -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))); }

    /** Wrap an angle difference into [-180, 180). */
    public static double wrap(double degrees) {
        double d = degrees % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    /** One tick of turning from the current view toward the desired view. */
    public static Rotation step(double curYaw, double curPitch, double desYaw, double desPitch, double proficiency, Random rng) {
        double sigma = noiseSigma(proficiency);
        double max = maxTurnPerTick(proficiency);
        double noisyYaw = desYaw + rng.nextGaussian() * sigma;
        double noisyPitch = desPitch + rng.nextGaussian() * sigma * 0.5; // vertical error is smaller than horizontal
        double dYaw = clampAbs(wrap(noisyYaw - curYaw), max);
        double dPitch = clampAbs(noisyPitch - curPitch, max);
        double pitch = Math.max(-90.0, Math.min(90.0, curPitch + dPitch));
        return new Rotation(curYaw + dYaw, pitch);
    }

    private static double clampAbs(double v, double limit) { return Math.max(-limit, Math.min(limit, v)); }
    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }
}
