package dev.mintpvp.practice;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** bot armor sets */
public enum ArmorPreset {
    NONE("no armor", Material.BARRIER, List.of("the bot wears nothing")),
    DIAMOND("max diamond", Material.DIAMOND_CHESTPLATE, List.of("protection iv on every piece", "unbreaking iii and mending", "no thorns")),
    NETHERITE("max netherite", Material.NETHERITE_CHESTPLATE, List.of("protection iv on every piece", "unbreaking iii and mending", "no thorns")),
    NETHERITE_BLAST_LEGS("netherite + blast leggings", Material.NETHERITE_LEGGINGS, List.of("blast protection iv leggings", "protection iv everywhere else", "no thorns")),
    NETHERITE_BLAST_LEGS_BOOTS("netherite + blast leggings & boots", Material.NETHERITE_BOOTS, List.of("blast protection iv leggings and boots", "protection iv on helmet and chestplate", "no thorns"));

    public final String label;
    public final Material icon;
    public final List<String> notes;

    ArmorPreset(String label, Material icon, List<String> notes) {
        this.label = label;
        this.icon = icon;
        this.notes = notes;
    }

    public ArmorPreset next(int step) {
        ArmorPreset[] all = values();
        return all[Math.floorMod(ordinal() + step, all.length)];
    }

    /** pieces, helmet first */
    public ItemStack[] build() {
        if (this == NONE) return new ItemStack[4];
        boolean diamond = this == DIAMOND;
        boolean blastLegs = this == NETHERITE_BLAST_LEGS || this == NETHERITE_BLAST_LEGS_BOOTS;
        boolean blastBoots = this == NETHERITE_BLAST_LEGS_BOOTS;
        ItemStack helmet = piece(diamond ? Material.DIAMOND_HELMET : Material.NETHERITE_HELMET, Enchantment.PROTECTION);
        add(helmet, Enchantment.RESPIRATION, 3);
        add(helmet, Enchantment.AQUA_AFFINITY, 1);
        ItemStack chest = piece(diamond ? Material.DIAMOND_CHESTPLATE : Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION);
        ItemStack legs = piece(diamond ? Material.DIAMOND_LEGGINGS : Material.NETHERITE_LEGGINGS, blastLegs ? Enchantment.BLAST_PROTECTION : Enchantment.PROTECTION);
        add(legs, Enchantment.SWIFT_SNEAK, 3);
        ItemStack boots = piece(diamond ? Material.DIAMOND_BOOTS : Material.NETHERITE_BOOTS, blastBoots ? Enchantment.BLAST_PROTECTION : Enchantment.PROTECTION);
        add(boots, Enchantment.FEATHER_FALLING, 4);
        add(boots, Enchantment.DEPTH_STRIDER, 3);
        return new ItemStack[] {helmet, chest, legs, boots};
    }

    /** enchanted shield */
    public static ItemStack shield() {
        ItemStack s = new ItemStack(Material.SHIELD);
        add(s, Enchantment.UNBREAKING, 3);
        add(s, Enchantment.MENDING, 1);
        unbreakable(s);
        return s;
    }

    private static ItemStack piece(Material m, Enchantment protection) {
        ItemStack i = new ItemStack(m);
        add(i, protection, 4);
        add(i, Enchantment.UNBREAKING, 3);
        add(i, Enchantment.MENDING, 1);
        unbreakable(i);
        return i;
    }

    private static void add(ItemStack i, Enchantment e, int level) {
        ItemMeta meta = i.getItemMeta();
        meta.addEnchant(e, level, true);
        i.setItemMeta(meta);
    }

    /** unbreakable armor */
    private static void unbreakable(ItemStack i) {
        ItemMeta meta = i.getItemMeta();
        meta.setUnbreakable(true);
        i.setItemMeta(meta);
    }
}
