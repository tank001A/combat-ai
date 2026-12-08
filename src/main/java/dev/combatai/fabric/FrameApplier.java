package dev.combatai.fabric;

import dev.combatai.exec.ChestAction;
import dev.combatai.exec.ControlFrame;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Applies one {@link ControlFrame} to a server-side player entity (e.g. a Carpet fake player).
 * Order matters: slot/chest/offhand changes first, then aim, then movement, then use/attack.
 */
public final class FrameApplier {
    private FrameApplier() { }

    public static void apply(ServerPlayer bot, LivingEntity target, ControlFrame f) {
        if (f.selectSlot() >= 0) bot.getInventory().setSelectedSlot(f.selectSlot());

        switch (f.chest()) {
            case EQUIP_ELYTRA -> swapChest(bot, "elytra");
            case EQUIP_CHESTPLATE -> swapChest(bot, "_chestplate");
            case NONE -> { }
        }

        if (f.swapOffhand()) {
            ItemStack main = bot.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack off = bot.getItemInHand(InteractionHand.OFF_HAND);
            bot.setItemInHand(InteractionHand.MAIN_HAND, off);
            bot.setItemInHand(InteractionHand.OFF_HAND, main);
        }

        aim(bot, target, f);

        float forward = f.forward() ? 1f : (f.back() ? -1f : 0f);
        float strafe = f.left() ? 1f : (f.right() ? -1f : 0f);
        bot.zza = forward;
        bot.xxa = strafe;
        bot.setJumping(f.jump());
        bot.setSprinting(f.sprint() && forward > 0);
        bot.setShiftKeyDown(f.sneak());

        if (f.use()) {
            bot.gameMode.useItem(bot, bot.level(), bot.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND);
        }
        if (f.attack()) {
            bot.attack(target); // arm-swing animation is cosmetic and its signature changed in 26.x; TODO
        }
    }

    private static void aim(ServerPlayer bot, LivingEntity target, ControlFrame f) {
        switch (f.look()) {
            case KEEP -> { }
            case STRAIGHT_DOWN -> bot.setXRot(90f);
            default -> {
                double x = target.getX(), z = target.getZ(), y;
                switch (f.look()) {
                    case OPPONENT_FEET -> y = target.getY() + 0.1;
                    case OPPONENT_HEAD -> y = target.getEyeY();
                    case OPPONENT_BACK_OF_FEET -> {
                        Vec3 facing = target.getLookAngle();
                        x -= facing.x * 0.4;
                        z -= facing.z * 0.4;
                        y = target.getY() + 0.1;
                    }
                    default -> y = target.getY() + target.getBbHeight() * 0.5;
                }
                bot.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(x, y, z));
            }
        }
        if (f.pitchOverride() != null) bot.setXRot(f.pitchOverride().floatValue());
        bot.setYHeadRot(bot.getYRot());
    }

    /** Swap the chest slot with the first inventory item whose registry path matches (elytra / *_chestplate). */
    private static void swapChest(ServerPlayer bot, String pathMatch) {
        var inv = bot.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            String p = InventoryScan.path(s);
            if (!p.isEmpty() && (p.equals(pathMatch) || p.endsWith(pathMatch))) {
                ItemStack worn = bot.getItemBySlot(EquipmentSlot.CHEST);
                bot.setItemSlot(EquipmentSlot.CHEST, s.copy());
                inv.setItem(i, worn.copy());
                return;
            }
        }
    }
}
