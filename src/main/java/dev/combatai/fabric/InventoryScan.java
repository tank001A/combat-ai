package dev.combatai.fabric;

import dev.combatai.exec.Hotbar;
import dev.combatai.exec.SlotRole;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Reads the live hotbar: where each role lives, which mace is breach/density, wind burst level, Lunge. */
public record InventoryScan(Hotbar hotbar, boolean breach, boolean density, boolean lunge, int windBurst, boolean elytraInInventory) {

    public static InventoryScan of(ServerPlayer bot) {
        Hotbar hb = new Hotbar();
        boolean breach = false, density = false, lunge = false;
        int windBurst = 0;
        var inv = bot.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            String p = path(s);
            if (p.endsWith("_sword") && !hb.has(SlotRole.SWORD)) hb.put(SlotRole.SWORD, i);
            else if (p.endsWith("_axe") && !hb.has(SlotRole.AXE)) hb.put(SlotRole.AXE, i);
            else if (p.endsWith("_spear")) {
                if (!hb.has(SlotRole.SPEAR)) hb.put(SlotRole.SPEAR, i);
                if (level(s, Enchantments.LUNGE) > 0) lunge = true;
            } else if (p.equals("mace")) {
                boolean b = level(s, Enchantments.BREACH) > 0, d = level(s, Enchantments.DENSITY) > 0;
                windBurst = Math.max(windBurst, level(s, Enchantments.WIND_BURST));
                if (b && !hb.has(SlotRole.BREACH_MACE)) { hb.put(SlotRole.BREACH_MACE, i); breach = true; }
                if (d && !hb.has(SlotRole.DENSITY_MACE)) { hb.put(SlotRole.DENSITY_MACE, i); density = true; }
                if (!b && !d && !hb.has(SlotRole.MACE)) hb.put(SlotRole.MACE, i);
            } else if (p.equals("wind_charge") && !hb.has(SlotRole.WIND_CHARGE)) hb.put(SlotRole.WIND_CHARGE, i);
            else if (p.equals("ender_pearl") && !hb.has(SlotRole.PEARL)) hb.put(SlotRole.PEARL, i);
            else if (p.equals("totem_of_undying") && !hb.has(SlotRole.TOTEM)) hb.put(SlotRole.TOTEM, i);
            else if (p.equals("golden_apple") && !hb.has(SlotRole.GOLDEN_APPLE)) hb.put(SlotRole.GOLDEN_APPLE, i);
            else if (p.equals("firework_rocket") && !hb.has(SlotRole.FIREWORK)) hb.put(SlotRole.FIREWORK, i);
            else if (p.equals("splash_potion") && !hb.has(SlotRole.HEAL_POTION)) hb.put(SlotRole.HEAL_POTION, i);
        }
        boolean elytra = false;
        for (int i = 0; i < inv.getContainerSize(); i++) if (path(inv.getItem(i)).equals("elytra")) elytra = true;
        return new InventoryScan(hb, breach, density, lunge, windBurst, elytra);
    }

    static String path(ItemStack stack) {
        if (stack.isEmpty()) return "";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        var ench = stack.getEnchantments();
        for (var holder : ench.keySet()) {
            if (holder.is(key)) return ench.getLevel(holder);
        }
        return 0;
    }
}
