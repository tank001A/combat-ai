package dev.combatai.fabric;

import dev.combatai.core.CombatContext;
import dev.combatai.core.Discipline;
import dev.combatai.core.Env;
import dev.combatai.core.Equip;
import dev.combatai.core.Item;
import dev.combatai.core.Weapon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Translates live game state into the version-independent {@link CombatContext}.
 *
 * UNVERIFIED against 26.3: written with Mojang's unobfuscated names but never compiled, because
 * the authoring sandbox could not reach Fabric/Mojang servers. Expect to fix small signature
 * differences on first build. Items are matched by registry path rather than Items.* constants
 * so renames (new spear tiers etc.) don't break it. Speed and fall speed come from position
 * deltas between calls (call once per tick) to avoid depending on Vec3's accessor style.
 *
 * Enchantment-based roles (breach/density mace, Lunge, wind burst) come from {@link InventoryScan}.
 */
public final class FabricContextAdapter {
    private FabricContextAdapter() { }

    private static final Map<UUID, double[]> LAST_POS = new ConcurrentHashMap<>();

    public static CombatContext build(Player bot, LivingEntity target, Discipline discipline, long tick, InventoryScan scan, boolean justHit, double fallDistance) {
        double[] last = LAST_POS.put(bot.getUUID(), new double[]{bot.getX(), bot.getY(), bot.getZ()});
        double speed = last == null ? 0.0 : Math.hypot(bot.getX() - last[0], bot.getZ() - last[2]);
        double fallSpeed = last == null ? 0.8 : Math.max(0.0, last[1] - bot.getY());

        CombatContext.Builder b = CombatContext.builder(discipline).tick(tick)
                .opponent(target.getUUID().toString())
                .health(bot.getHealth() / bot.getMaxHealth())
                .hunger(bot.getFoodData().getFoodLevel() / 20.0)
                .distance(eyeToHitbox(bot, target))
                .fallDistance(fallDistance)
                .fallSpeed(fallSpeed)
                .speed(speed)
                .heightAdvantage(bot.getY() - target.getY())
                .heightAboveGround(bot.onGround() ? 0.0 : heightAboveGround(bot))
                .windBurstLevel(Math.max(1, scan.windBurst()))
                .buffsActive(bot.hasEffect(MobEffects.STRENGTH) && bot.hasEffect(MobEffects.SPEED))
                .opponentPearlInFlight(pearlInFlight(bot, target))
                .weapon(weaponOf(bot.getMainHandItem()))
                .justHit(justHit)
                .opponentShielding(target.isBlocking())
                .opponentAirborne(!target.onGround())
                .opponentGliding(target.isFallFlying())
                .opponentHealth(target.getHealth() / target.getMaxHealth())
                .opponentHasTotem(pathOf(target.getOffhandItem()).equals("totem_of_undying")
                        || pathOf(target.getMainHandItem()).equals("totem_of_undying"));

        if (bot.onGround()) b.env(Env.ON_GROUND); else b.env(Env.AIRBORNE);
        if (bot.isFallFlying()) b.env(Env.GLIDING);
        if (bot.isInWater()) b.env(Env.IN_WATER);

        if (pathOf(bot.getOffhandItem()).equals("shield") || pathOf(bot.getMainHandItem()).equals("shield")) b.equip(Equip.SHIELD);
        if (pathOf(bot.getOffhandItem()).equals("totem_of_undying")) b.equip(Equip.TOTEM_OFFHAND);
        ItemStack chest = bot.getItemBySlot(EquipmentSlot.CHEST);
        if (pathOf(chest).equals("elytra")) {
            b.equip(Equip.ELYTRA);
            if (chest.getMaxDamage() > 0) b.elytraDurability(1.0 - (double) chest.getDamageValue() / chest.getMaxDamage());
        }

        if (scan.elytraInInventory()) b.equip(Equip.ELYTRA); // worn or carried: the takeoff equips it
        if (scan.breach()) b.equip(Equip.BREACH_MACE);
        if (scan.density()) b.equip(Equip.DENSITY_MACE);
        if (scan.lunge()) b.equip(Equip.SPEAR_LUNGE);

        var inv = bot.getInventory();
        for (int i = 0; i < 9 && i < inv.getContainerSize(); i++) b.available(weaponOf(inv.getItem(i)));

        int potions = 0, apples = 0, pearls = 0, wind = 0, fireworks = 0, arrows = 0, totems = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            int n = s.getCount();
            switch (pathOf(s)) {
                // TODO: splash_potion is counted as healing; inspect POTION_CONTENTS to confirm instant health vs buffs.
                case "splash_potion" -> potions += n;
                case "golden_apple", "enchanted_golden_apple" -> apples += n;
                case "ender_pearl" -> pearls += n;
                case "wind_charge" -> wind += n;
                case "firework_rocket" -> fireworks += n;
                case "arrow", "spectral_arrow", "tipped_arrow" -> arrows += n;
                case "totem_of_undying" -> totems += n;
                default -> { }
            }
        }
        b.item(Item.HEALING_POTION, potions).item(Item.GOLDEN_APPLE, apples).item(Item.ENDER_PEARL, pearls)
                .item(Item.WIND_CHARGE, wind).item(Item.FIREWORK, fireworks).item(Item.ARROW, arrows).item(Item.TOTEM, totems);
        return b.build();
    }

    /** Reach in the game is measured from the eyes to the nearest point of the target's hitbox, not centre to centre. */
    private static double eyeToHitbox(Player bot, LivingEntity target) {
        Vec3 e = bot.getEyePosition();
        var b = target.getBoundingBox();
        double dx = Math.max(Math.max(b.minX - e.x, 0.0), e.x - b.maxX);
        double dy = Math.max(Math.max(b.minY - e.y, 0.0), e.y - b.maxY);
        double dz = Math.max(Math.max(b.minZ - e.z, 0.0), e.z - b.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double heightAboveGround(Player bot) {
        Vec3 from = bot.position();
        Vec3 to = new Vec3(from.x, from.y - 64.0, from.z);
        BlockHitResult hit = bot.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot));
        return hit.getType() == HitResult.Type.MISS ? 64.0 : from.y - hit.getLocation().y;
    }

    private static boolean pearlInFlight(Player bot, LivingEntity target) {
        for (Entity e : bot.level().getEntities((Entity) null, target.getBoundingBox().inflate(64.0))) {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("ender_pearl") && e instanceof Projectile p && p.getOwner() == target) return true;
        }
        return false;
    }

    static Weapon weaponOf(ItemStack stack) {
        String p = pathOf(stack);
        if (p.endsWith("_sword")) return Weapon.SWORD;
        if (p.endsWith("_axe")) return Weapon.AXE;
        if (p.endsWith("_spear")) return Weapon.SPEAR;
        if (p.equals("mace")) return Weapon.MACE;
        if (p.equals("bow")) return Weapon.BOW;
        return Weapon.FIST;
    }

    private static String pathOf(ItemStack stack) {
        if (stack.isEmpty()) return "";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }
}
