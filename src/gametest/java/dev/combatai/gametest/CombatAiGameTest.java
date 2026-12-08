package dev.combatai.gametest;

import dev.combatai.core.Discipline;
import dev.combatai.fabric.CombatAiMod;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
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
}
