package dev.combatai.fabric;

import dev.combatai.core.CombatContext;
import dev.combatai.core.Discipline;
import dev.combatai.core.UniversalCombatBrain;
import dev.combatai.exec.BotController;
import dev.combatai.exec.ControlFrame;
import dev.combatai.exec.Hotbar;
import dev.combatai.exec.Observation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the bots we drive. A "bot" is any online player entity attached by name (a Carpet fake player
 * spawned with /player <name> spawn works). Each attached bot has exactly ONE brain, whatever
 * discipline it is told it is fighting in.
 */
public final class BotManager {
    private static final int RESCAN_TICKS = 10;
    private static final double TARGET_RANGE = 64.0;

    private static final class Attached {
        final String name;
        Discipline discipline;
        ServerPlayer direct;          // set for test bots that are not in the player list
        LivingEntity fixedTarget;     // set for tests; otherwise the nearest player is used
        final UniversalCombatBrain brain = new UniversalCombatBrain();
        final BotController controller = new BotController(brain, new Hotbar());
        InventoryScan scan;
        boolean attackPending, wasBlocking;
        double hpBefore;
        String lastDebug = "no tick yet";
        float prevHealth = -1f;
        double peakY = Double.NaN; // highest point since last on the ground: fake players never get packet-driven fall distance
        int swings, hits, hitReactions, connects;
        final java.util.Random rng = new java.util.Random();
        final java.util.Map<String, Integer> techTicks = new java.util.TreeMap<>();
        Attached(String name, Discipline d) { this.name = name; this.discipline = d; }
    }

    private final Map<String, Attached> bots = new ConcurrentHashMap<>();

    public void attach(String name, Discipline d) {
        Attached existing = bots.get(name);
        if (existing != null) existing.discipline = d; // same brain, new rules: knowledge is kept
        else bots.put(name, new Attached(name, d));
    }

    /** Drive an entity directly (GameTest mock players are not in the player list). */
    public void attachDirect(ServerPlayer bot, LivingEntity target, Discipline d) { attachDirect(bot, target, d, null); }

    /** As above, but run the named technique first (used by in-game tests of individual executors). */
    public void attachDirect(ServerPlayer bot, LivingEntity target, Discipline d, String forcedTechnique) {
        String key = "direct:" + bot.getUUID();
        Attached a = new Attached(key, d);
        a.direct = bot;
        a.fixedTarget = target;
        if (forcedTechnique != null) a.controller.force(forcedTechnique);
        bots.put(key, a);
    }

    /**
     * Fired the instant a player takes damage. Knockback is applied immediately and the bot is airborne by its next
     * pass, so the jump reset has to be armed here: jumping flag is consumed by the next tick's movement, which is
     * exactly when a human's space-bar press would land. Only for attached bots standing on the ground.
     */
    public void onDamage(LivingEntity entity, boolean blocked) {
        if (blocked || !(entity instanceof ServerPlayer p) || !p.onGround()) return;
        for (Attached a : bots.values()) {
            ServerPlayer bot = a.direct != null ? a.direct : (p.getGameProfile().name().equals(a.name) ? p : null);
            if (bot == p) { p.setJumping(true); a.hitReactions++; return; }
        }
    }

    /** Test helper: give a directly attached bot practised aim (equivalent to many swings of experience). */
    public void trainAim(ServerPlayer bot, int repetitions) {
        Attached a = bots.get("direct:" + bot.getUUID());
        if (a != null) for (int i = 0; i < repetitions; i++) a.brain.practice(dev.combatai.core.Skill.AIM_TRACKING, 1.0);
    }

    public boolean detach(String name) { return bots.remove(name) != null; }

    /** One-line stats for a single directly attached bot (used by tests). */
    public String describeDirect(ServerPlayer bot) {
        Attached a = bots.get("direct:" + bot.getUUID());
        return a == null ? "not attached" : "doing " + a.controller.activeTechnique() + " hits=" + a.hits + " swings=" + a.swings
                + " connects=" + a.connects + " aim=" + String.format("%.2f", a.brain.proficiency().effective(dev.combatai.core.Skill.AIM_TRACKING)) + " jumpResets=" + a.hitReactions + " last=[" + a.controller.lastFinished() + "] techTicks=" + a.techTicks + " dbg=" + a.lastDebug;
    }

    public List<String> describe() {
        List<String> out = new ArrayList<>();
        for (Attached a : bots.values())
            out.add(a.name + " [" + a.discipline + "] doing " + a.controller.activeTechnique() + " | hits=" + a.hits + " swings=" + a.swings + " connects=" + a.connects + " aim=" + String.format("%.2f", a.brain.proficiency().effective(dev.combatai.core.Skill.AIM_TRACKING)) + " jumpResets=" + a.hitReactions + " techTicks=" + a.techTicks + " | " + a.lastDebug);
        return out;
    }

    public void tick(MinecraftServer server) {
        long now = server.getTickCount();
        for (Attached a : bots.values()) {
            if (a.direct != null && a.direct.isRemoved()) { bots.remove(a.name); continue; } // test bot cleaned up by the harness
            ServerPlayer bot = a.direct != null ? a.direct : server.getPlayerList().getPlayerByName(a.name);
            if (bot == null || !bot.isAlive()) continue;
            LivingEntity target = a.fixedTarget != null ? a.fixedTarget : nearestTarget(server, bot);
            if (target == null) continue;

            if (a.scan == null || now % RESCAN_TICKS == 0) {
                a.scan = InventoryScan.of(bot);
                a.controller.setHotbar(a.scan.hotbar());
            }

            boolean hit = false, shieldOff = false;
            if (a.attackPending) {
                double hpNow = target.getHealth() + target.getAbsorptionAmount();
                shieldOff = a.wasBlocking && !target.isBlocking();
                hit = hpNow < a.hpBefore || shieldOff; // an axe hit that breaks a shield deals no health damage
                a.attackPending = false;
            }
            Observation obs = new Observation(bot.getInventory().getSelectedSlot(),
                    bot.getAttackStrengthScale(0.5F) >= 0.95F, hit, shieldOff, bot.getXRot());

            boolean justHit = a.prevHealth >= 0f && bot.getHealth() < a.prevHealth - 0.01f;
            a.prevHealth = bot.getHealth();
            if (obs.lastAttackHit()) a.hits++;
            double y = bot.getY();
            a.peakY = (bot.onGround() || Double.isNaN(a.peakY)) ? y : Math.max(a.peakY, y);
            double fall = bot.onGround() ? 0.0 : Math.max(0.0, a.peakY - y);
            CombatContext ctx = FabricContextAdapter.build(bot, target, a.discipline, now, a.scan, justHit, fall);
            ControlFrame frame = a.controller.tick(ctx, obs);
            a.lastDebug = String.format("scale=%.2f gm=%s slot=%d ground=%s airborne=%s dist=%.2f fall=%.2f ready=%s weapon=%s avail=%s equip=%s skipped=%s frame[sel=%d atk=%s look=%s]",
                    bot.getAttackStrengthScale(0.5F), bot.gameMode.getGameModeForPlayer(), obs.currentSlot(), ctx.in(dev.combatai.core.Env.ON_GROUND), ctx.in(dev.combatai.core.Env.AIRBORNE), ctx.distance, ctx.fallDistance,
                    obs.attackReady(), ctx.weapon, ctx.available, ctx.equipment, a.controller.skippedNoExecutor(),
                    frame.selectSlot(), frame.attack(), frame.look());
            a.lastDebug += String.format(" use=%s jump=%s heightAG=%.1f fallSpd=%.2f glide=%s tgtHp=%.1f tgtBlock=%s", frame.use(), frame.jump(), ctx.heightAboveGround, ctx.fallSpeed, ctx.in(dev.combatai.core.Env.GLIDING), target.getHealth(), ctx.opponentShielding);

            a.hpBefore = target.getHealth() + target.getAbsorptionAmount();
            a.wasBlocking = target.isBlocking();
            double aimSkill = a.brain.proficiency().effective(dev.combatai.core.Skill.AIM_TRACKING);
            double reach = Math.max(3.0, Math.min(ctx.weapon.reach(), dev.combatai.core.MaceRules.SPEAR_REACH));
            boolean connected = FrameApplier.apply(bot, target, frame, aimSkill, reach, a.rng);
            if (frame.attack()) {
                a.attackPending = connected; // only a connected swing can have hurt the target
                a.swings++;
                if (connected) a.connects++;
                a.brain.practice(dev.combatai.core.Skill.AIM_TRACKING, connected ? 0.25 : 0.12); // slow improvement per swing; misses teach too
            }
            String running = a.controller.activeTechnique();
            if (running != null) a.techTicks.merge(running, 1, Integer::sum);
        }
    }

    private LivingEntity nearestTarget(MinecraftServer server, ServerPlayer bot) {
        ServerPlayer best = null;
        double bestDist = TARGET_RANGE * TARGET_RANGE;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p == bot || p.isSpectator() || !p.isAlive() || bots.containsKey(p.getGameProfile().name())) continue;
            double d = bot.distanceToSqr(p);
            if (d < bestDist) { bestDist = d; best = p; }
        }
        return best;
    }
}
