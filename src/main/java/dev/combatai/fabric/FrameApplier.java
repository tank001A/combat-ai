package dev.combatai.fabric;

import dev.combatai.exec.AimModel;
import dev.combatai.exec.ChestAction;
import dev.combatai.exec.ControlFrame;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Applies one {@link ControlFrame} to a server-side player entity (e.g. a Carpet fake player).
 * Order matters: slot/chest/offhand changes first, then aim, then movement, then use/attack.
 */
public final class FrameApplier {
    private FrameApplier() { }

    /**
     * @param aimSkill AIM_TRACKING proficiency (0..1): limits turn speed and sets aim error
     * @param reach    melee reach in blocks for the held weapon (3.0, spear 4.5)
     * @return true when an attack was made AND the crosshair ray actually hit the opponent's hitbox
     */
    public static boolean apply(ServerPlayer bot, LivingEntity target, ControlFrame f, double aimSkill, double reach, Random rng) {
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

        if (f.glide() && !bot.isFallFlying()) bot.startFallFlying();

        aim(bot, target, f, aimSkill, rng);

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
        boolean connected = false;
        if (f.attack()) {
            // A swing only lands if the crosshair ray crosses the target's hitbox within reach; a miss still burns the cooldown.
            Vec3 eye = bot.getEyePosition();
            Vec3 look = bot.getViewVector(1.0F);
            Vec3 end = eye.add(look.x * reach, look.y * reach, look.z * reach);
            if (target.getBoundingBox().inflate(0.1).clip(eye, end).isPresent()) {
                bot.attack(target); // arm-swing animation is cosmetic and its signature changed in 26.x; TODO
                connected = true;
            } else {
                bot.resetAttackStrengthTicker();
            }
        }
        return connected;
    }

    private static void aim(ServerPlayer bot, LivingEntity target, ControlFrame f, double aimSkill, Random rng) {
        double desYaw = bot.getYRot(), desPitch = bot.getXRot();
        switch (f.look()) {
            case KEEP -> { if (f.pitchOverride() == null) return; }
            case STRAIGHT_DOWN -> desPitch = 90.0;
            default -> {
                double x = target.getX(), z = target.getZ(), y;
                switch (f.look()) {
                    case OPPONENT_FEET -> y = target.getY() + 0.1;
                    case OPPONENT_HEAD -> y = target.getEyeY();
                    case OPPONENT_BACK_OF_FEET -> {
                        Vec3 facing = target.getLookAngle();
                        x -= facing.x * 0.2; // inside the hitbox (0.3 half-width): 0.4 sat on the edge and aim error made it miss
                        z -= facing.z * 0.2;
                        y = target.getY() + 0.1;
                    }
                    default -> y = target.getY() + target.getBbHeight() * 0.5;
                }
                double dx = x - bot.getX(), dy = y - bot.getEyeY(), dz = z - bot.getZ();
                desYaw = AimModel.yawTo(dx, dz);
                desPitch = AimModel.pitchTo(dx, dy, dz);
            }
        }
        if (f.pitchOverride() != null) desPitch = f.pitchOverride();
        AimModel.Rotation r = AimModel.step(bot.getYRot(), bot.getXRot(), desYaw, desPitch, aimSkill, rng);
        bot.setYRot((float) r.yaw());
        bot.setXRot((float) r.pitch());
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
