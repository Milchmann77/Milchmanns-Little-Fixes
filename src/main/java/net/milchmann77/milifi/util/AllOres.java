package net.milchmann77.milifi.util;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Erkennt Erze am OreDict - gleich aus welcher Mod.
 *
 * Erz ist, was einen OreDict-Namen aus "ore" und einem Grossbuchstaben hat:
 * oreIron, oreNetherCopper, oreClathrateRedstone - aber nicht oreberryIron
 * (die Erzbeeren von Tinkers' Construct).
 *
 * Gefragt wird jedes Mal das OreDict selbst, keine Abschrift. Was eine Mod
 * oder ein Skript spaet noch eintraegt, zaehlt deshalb auch.
 */
public final class AllOres {

    private AllOres() {
    }

    /** Ein Erzname: "ore" und dahinter ein Grossbuchstabe. */
    public static boolean isOreName(String name) {
        return name != null && name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3));
    }

    /**
     * Die Erze, die Mekanism fuenffach verarbeitet (Erzfilter Typ 1): genau
     * diese OreDict-Namen, ohne Nether- und End-Varianten.
     */
    public static final String[] MEKANISM_ORES = {
            "oreIron", "oreGold", "oreOsmium", "oreCopper", "oreTin", "oreSilver", "oreLead" };

    /** Einer der Namen aus MEKANISM_ORES? */
    public static boolean isMekanismOreName(String name) {
        if (name == null) {
            return false;
        }
        for (String ore : MEKANISM_ORES) {
            if (ore.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Traegt der Gegenstand einen der Namen aus MEKANISM_ORES? */
    public static boolean isMekanismOre(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            if (isMekanismOreName(OreDictionary.getOreName(id))) {
                return true;
            }
        }
        return false;
    }

    /** Ein Erz, aber keins von MEKANISM_ORES (Erzfilter Typ 2). */
    public static boolean isOtherOre(ItemStack stack) {
        return isOre(stack) && !isMekanismOre(stack);
    }

    /** Ob der Gegenstand ein Erz ist - also mindestens einen Erznamen im OreDict hat. */
    public static boolean isOre(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;   // OreDictionary.getOreIDs nimmt keinen leeren Stapel
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            if (isOreName(OreDictionary.getOreName(id))) {
                return true;
            }
        }
        return false;
    }
}
