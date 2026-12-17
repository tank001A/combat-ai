package dev.combatai.gametest;

import dev.combatai.core.Discipline;
import dev.combatai.fabric.CombatAiMod;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** In-game checks that the Fabric layer really drives a player entity. Run with: gradle runGameTest */
public class CombatAiGameTest {

    /** Sword + Breach mace on the hotbar, target 2 blocks away: the bot should land a breach-swap hit. */
    @GameTest(maxTicks = 200)
    public void botLandsABreachSwapHit(GameTestHelper ctx) {
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) ctx.setBlock(x, 0, z, Blocks.STONE);

        ServerPlayer bot = ctx.makeMockServerPlayerInLevel();
        ServerPlayer target = ctx.makeMockServerPlayerInLevel();
        bot.setGameMode(GameType.SURVIVAL);
        target.setGameMode(GameType.SURVIVAL);
        Vec3 base = ctx.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        bot.snapTo(base.x, base.y, base.z);
        target.snapTo(base.x + 2.0, base.y, base.z);

        var enchants = ctx.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack mace = new ItemStack(Items.MACE);
        mace.enchant(enchants.getOrThrow(Enchantments.BREACH), 4);
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setItem(1, mace);
        bot.getInventory().setSelectedSlot(0);

        // Harness mock players are not ticked by a connection, so drive their physics/cooldowns ourselves
        // (a real server or a Carpet fake player does this on its own).
        ctx.onEachTick(() -> { bot.doTick(); target.doTick(); });

        float startHealth = target.getHealth();
        CombatAiMod.bots().attachDirect(bot, target, Discipline.MACE);
        for (int t : new int[]{3, 10, 30, 80, 150}) {
            ctx.runAtTickTime(t, () -> System.out.println("[combatai-diag t=" + t + "] botPos=("
                    + bot.getX() + "," + bot.getY() + "," + bot.getZ() + ") onGround=" + bot.onGround()
                    + " targetHp=" + target.getHealth() + " " + CombatAiMod.bots().describe()));
        }

        ctx.succeedWhen(() -> ctx.assertTrue(target.getHealth() < startHealth, "target was never hit"));
    }

    /** Sword only, no mace: the bot should still fight (approach, sprint hits / crits) and land at least two hits. */
    @GameTest(maxTicks = 400)
    public void botFightsWithAnOrdinarySword(GameTestHelper ctx) {
        for (int x = -8; x <= 8; x++)
            for (int z = -8; z <= 8; z++) ctx.setBlock(x, 0, z, Blocks.STONE);

        ServerPlayer bot = ctx.makeMockServerPlayerInLevel();
        ServerPlayer target = ctx.makeMockServerPlayerInLevel();
        bot.setGameMode(GameType.SURVIVAL);
        target.setGameMode(GameType.SURVIVAL);
        Vec3 base = ctx.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        bot.snapTo(base.x, base.y, base.z);
        target.snapTo(base.x + 5.0, base.y, base.z);

        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setSelectedSlot(0);

        ctx.onEachTick(() -> { bot.doTick(); target.doTick(); });
        for (int t : new int[]{10, 40, 100, 200, 300}) {
            ctx.runAtTickTime(t, () -> System.out.println("[combatai-diag sword t=" + t + "] botPos=("
                    + bot.getX() + "," + bot.getY() + "," + bot.getZ() + ") targetHp=" + target.getHealth()
                    + " " + CombatAiMod.bots().describe()));
        }

        float startHealth = target.getHealth();
        CombatAiMod.bots().attachDirect(bot, target, Discipline.NETHERITE_POT);
        ctx.succeedWhen(() -> ctx.assertTrue(target.getHealth() <= startHealth - 12.0f, "fewer than two sword hits landed"));
    }

    /** Two sword bots fight each other: first test where the bot gets hit back. Logs how each one behaved. */
    @GameTest(maxTicks = 900)
    public void twoSwordBotsDuel(GameTestHelper ctx) { duel(ctx, 4.0, "close"); }

    @GameTest(maxTicks = 900)
    public void twoSwordBotsDuelFromFarther(GameTestHelper ctx) { duel(ctx, 8.0, "far"); }

    /** Full unenchanted netherite armor, so fights last several exchanges instead of two hits. */
    private static void armor(ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
    }

    private void duel(GameTestHelper ctx, double spacing, String label) {
        for (int x = -10; x <= 10; x++)
            for (int z = -10; z <= 10; z++) ctx.setBlock(x, 0, z, Blocks.STONE);

        ServerPlayer a = ctx.makeMockServerPlayerInLevel();
        ServerPlayer b = ctx.makeMockServerPlayerInLevel();
        a.setGameMode(GameType.SURVIVAL);
        b.setGameMode(GameType.SURVIVAL);
        Vec3 base = ctx.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        a.snapTo(base.x, base.y, base.z);
        b.snapTo(base.x + spacing, base.y, base.z);
        a.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        b.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        armor(a);
        armor(b);
        a.getInventory().setSelectedSlot(0);
        b.getInventory().setSelectedSlot(0);

        ctx.onEachTick(() -> { a.doTick(); b.doTick(); });
        for (int t : new int[]{100, 200, 300, 450}) {
            ctx.runAtTickTime(t, () -> System.out.println("[combatai-duel " + label + " t=" + t + "] hpA=" + a.getHealth() + " hpB=" + b.getHealth()
                    + " || A: " + CombatAiMod.bots().describeDirect(a) + " || B: " + CombatAiMod.bots().describeDirect(b)));
        }
        CombatAiMod.bots().attachDirect(a, b, Discipline.NETHERITE_POT);
        CombatAiMod.bots().attachDirect(b, a, Discipline.NETHERITE_POT);
        final boolean[] logged = {false};
        ctx.succeedWhen(() -> {
            boolean done = a.getHealth() <= 4.0f || b.getHealth() <= 4.0f;
            if (done && !logged[0]) {
                logged[0] = true;
                System.out.println("[combatai-duel " + label + " END] hpA=" + a.getHealth() + " hpB=" + b.getHealth()
                        + " || A: " + CombatAiMod.bots().describeDirect(a) + " || B: " + CombatAiMod.bots().describeDirect(b));
            }
            ctx.assertTrue(done, "nobody took three hits");
        });
    }

    // ---- single-executor checks: the technique is forced so the brain's ranking does not matter here ----

    private ServerPlayer[] pair(GameTestHelper ctx, double spacing, double botHeight) {
        for (int x = -8; x <= 8; x++)
            for (int z = -8; z <= 8; z++) ctx.setBlock(x, 0, z, Blocks.STONE);
        ServerPlayer bot = ctx.makeMockServerPlayerInLevel();
        ServerPlayer target = ctx.makeMockServerPlayerInLevel();
        bot.setGameMode(GameType.SURVIVAL);
        target.setGameMode(GameType.SURVIVAL);
        // New players have 60 ticks of spawn protection (no damage) and a fresh attack cooldown: burn that off first.
        for (int i = 0; i < 70; i++) { bot.doTick(); target.doTick(); }
        Vec3 base = ctx.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        bot.snapTo(base.x, base.y + botHeight, base.z);
        target.snapTo(base.x + spacing, base.y, base.z);
        ctx.onEachTick(() -> { bot.doTick(); target.doTick(); });
        return new ServerPlayer[]{bot, target};
    }

    @GameTest(maxTicks = 200)
    public void totemIsRestoredToTheOffhand(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 6.0, 0.0);
        ServerPlayer bot = p[0];
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setItem(4, new ItemStack(Items.TOTEM_OF_UNDYING));
        bot.getInventory().setSelectedSlot(0);
        CombatAiMod.bots().attachDirect(bot, p[1], Discipline.MACE, "totem_reequip");
        ctx.succeedWhen(() -> ctx.assertTrue(bot.getItemInHand(InteractionHand.OFF_HAND).is(Items.TOTEM_OF_UNDYING),
                "offhand totem was not restored: " + CombatAiMod.bots().describeDirect(bot)));
    }

    @GameTest(maxTicks = 200)
    public void windChargeLaunchesTheBotUpward(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 6.0, 0.0);
        ServerPlayer bot = p[0];
        bot.getInventory().setItem(0, new ItemStack(Items.MACE));
        bot.getInventory().setItem(4, new ItemStack(Items.WIND_CHARGE, 8));
        bot.getInventory().setSelectedSlot(0);
        final double[] startY = {Double.NaN};
        ctx.runAtTickTime(5, () -> startY[0] = bot.getY());
        ctx.runAtTickTime(60, () -> System.out.println("[combatai-wind] y=" + bot.getY() + " start=" + startY[0] + " " + CombatAiMod.bots().describeDirect(bot)));
        ctx.runAtTickTime(6, () -> CombatAiMod.bots().attachDirect(bot, p[1], Discipline.MACE, "wind_charge_launch"));
        ctx.succeedWhen(() -> ctx.assertTrue(!Double.isNaN(startY[0]) && bot.getY() > startY[0] + 1.5,
                "bot never gained height: " + CombatAiMod.bots().describeDirect(bot)));
    }

    // ---- elytra family ----

    private static void wearElytra(ServerPlayer bot) {
        bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        bot.getInventory().setItem(20, new ItemStack(Items.NETHERITE_CHESTPLATE)); // for the pre-hit elytra removal
    }

    @GameTest(maxTicks = 200)
    public void botTakesOffWithItsElytra(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 15.0, 0.0);
        ServerPlayer bot = p[0];
        bot.getInventory().setItem(0, new ItemStack(Items.MACE));
        bot.getInventory().setItem(10, new ItemStack(Items.ELYTRA)); // carried, not worn
        bot.getInventory().setSelectedSlot(0);
        ctx.runAtTickTime(6, () -> CombatAiMod.bots().attachDirect(bot, p[1], Discipline.MACE, "elytra_takeoff"));
        ctx.runAtTickTime(40, () -> System.out.println("[combatai-takeoff t=40] gliding=" + bot.isFallFlying() + " y=" + bot.getY() + " " + CombatAiMod.bots().describeDirect(bot)));
        ctx.succeedWhen(() -> ctx.assertTrue(bot.isFallFlying(), "bot never started gliding: " + CombatAiMod.bots().describeDirect(bot)));
    }

    // New players take no damage for their first 60 ticks (spawn protection), and the harness ticks them on top of the
    // level's own ticking, so strike scenarios only begin after tick 60: the bot hovers (no gravity) until then.
    private static final int SPAWN_PROTECTION_OVER = 62;

    private void glidingStrike(GameTestHelper ctx, String technique, boolean targetShielding) {
        ServerPlayer[] p = pair(ctx, 30.0, 60.0);
        ServerPlayer bot = p[0], target = p[1];
        bot.setNoGravity(true);
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setItem(1, new ItemStack(Items.MACE));
        bot.getInventory().setSelectedSlot(1);
        wearElytra(bot);
        bot.setYRot(-90f);      // face +X, toward the target
        bot.setXRot(35f);
        if (targetShielding) {
            target.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            target.setYRot(-90f);   // faces +X, AWAY from the incoming bot: the bot comes from behind
            target.setYHeadRot(-90f);
            ctx.runAtTickTime(50, () -> target.startUsingItem(InteractionHand.OFF_HAND));
        }
        final float start = target.getHealth();
        ctx.runAtTickTime(SPAWN_PROTECTION_OVER, () -> { bot.setNoGravity(false); bot.startFallFlying(); });
        ctx.runAtTickTime(SPAWN_PROTECTION_OVER + 4, () -> { CombatAiMod.bots().attachDirect(bot, target, Discipline.MACE, technique); CombatAiMod.bots().trainAim(bot, 150); });
        ctx.succeedWhen(() -> ctx.assertTrue(target.getHealth() < start - 3.0f, technique + " never landed: " + CombatAiMod.bots().describeDirect(bot)));
    }

    @GameTest(maxTicks = 450)
    public void elytraDiveBombHitsAnOpenOpponent(GameTestHelper ctx) { glidingStrike(ctx, "elytra_dive_bomb", false); }

    @GameTest(maxTicks = 450)
    public void elytraBackstabHitsAShieldingOpponentFromBehind(GameTestHelper ctx) { glidingStrike(ctx, "elytra_backstab", true); }

    @GameTest(maxTicks = 400)
    public void densitySwapSmashHitsFromAHeight(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 0.6, 14.0);
        ServerPlayer bot = p[0], target = p[1];
        bot.setNoGravity(true);
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setItem(1, new ItemStack(Items.MACE));
        bot.getInventory().setSelectedSlot(0);
        bot.setXRot(90f);
        final float start = target.getHealth();
        ctx.runAtTickTime(SPAWN_PROTECTION_OVER, () -> {
            bot.setNoGravity(false);
            CombatAiMod.bots().attachDirect(bot, target, Discipline.MACE, "density_swap_smash");
            CombatAiMod.bots().trainAim(bot, 150);
        });
        ctx.succeedWhen(() -> ctx.assertTrue(target.getHealth() < start - 3.0f,
                "the swap smash never landed: " + CombatAiMod.bots().describeDirect(bot)));
    }

    /** The shield puzzle: with spawn protection over, does a full-charge axe hit disable a shield that faces the bot? */
    @GameTest(maxTicks = 300)
    public void axeBreaksAShieldFacingTheBot(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 3.0, 0.0);
        ServerPlayer bot = p[0], target = p[1];
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        bot.getInventory().setItem(3, new ItemStack(Items.NETHERITE_AXE));
        bot.getInventory().setSelectedSlot(0);
        target.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        target.setYRot(90f);       // faces -X, toward the bot: the shield blocks the axe
        target.setYHeadRot(90f);
        ctx.runAtTickTime(SPAWN_PROTECTION_OVER, () -> target.startUsingItem(InteractionHand.OFF_HAND)); // raised once: a re-raise would hide the disable
        ctx.runAtTickTime(SPAWN_PROTECTION_OVER + 8, () -> { CombatAiMod.bots().attachDirect(bot, target, Discipline.NETHERITE_POT, "axe_shield_break"); CombatAiMod.bots().trainAim(bot, 150); });
        ctx.succeedWhen(() -> ctx.assertTrue(CombatAiMod.bots().describeDirect(bot).contains("axe_shield_break SUCCEEDED"),
                "shield was not disabled: " + CombatAiMod.bots().describeDirect(bot)));
    }

    @GameTest(maxTicks = 300)
    public void spearJabsFromBeyondNormalReach(GameTestHelper ctx) {
        ServerPlayer[] p = pair(ctx, 6.0, 0.0);
        ServerPlayer bot = p[0], target = p[1];
        bot.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SPEAR));
        bot.getInventory().setSelectedSlot(0);
        final float start = target.getHealth();
        ctx.runAtTickTime(6, () -> { CombatAiMod.bots().attachDirect(bot, target, Discipline.SPEAR_MACE, "spear_lunge"); CombatAiMod.bots().trainAim(bot, 150); });
        ctx.succeedWhen(() -> ctx.assertTrue(target.getHealth() < start, "spear never hurt the target: " + CombatAiMod.bots().describeDirect(bot)));
    }
}
