package net.milchmann77.milifi.compat;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * ProjectE fragt OreDictionary.getOreIDs auch fuer leere Stapel - Forge wirft dann
 * "Stack can not be invalid!" und der Server stuerzt ab. So geschehen beim Rechtsklick
 * mit einer Materie-Axt (DarkAxe, auch milifis Materie-Aexte): PEToolBase.clearOdAOE
 * prueft "Item.getItemFromBlock(block) == null", in 1.12 ist das aber nie null, sondern
 * Luft - fuer Bloecke ohne eigenes Item (Kakao, Zuckerrohr, manche Pflanzen anderer Mods)
 * entsteht ein leerer Stapel.
 *
 * core/ProjectEOreIdsTransformer setzt diese Methode an die Stelle von getOreIDs in
 * PEToolBase und ItemHelper: Ein leerer Stapel hat keine OreDict-Eintraege.
 */
public final class ProjectEOreIds {

    private static final int[] NONE = new int[0];

    private ProjectEOreIds() {
    }

    public static int[] of(ItemStack stack) {
        return stack == null || stack.isEmpty() ? NONE : OreDictionary.getOreIDs(stack);
    }
}
