package net.milchmann77.milifi.item;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.google.gson.JsonObject;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntComparators;
import it.unimi.dsi.fastutil.ints.IntList;
import net.milchmann77.milifi.util.AllOres;
import net.minecraft.client.util.RecipeItemHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.IIngredientFactory;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Rezept-Zutat "milifi:other_ore": irgendein Erz, aber keins von denen, die
 * Mekanism fuenffach verarbeitet - fuer den Erzfilter Typ 2
 * (recipes/ore_filter.json, angemeldet in recipes/_factories.json).
 *
 * Gefragt wird beim Bauen jedes Mal das OreDict selbst (AllOres.isOtherOre),
 * auch was eine Mod spaet noch eintraegt. Welche Erze JEI und das Rezeptbuch
 * zeigen, wird beim ersten Mal aus dem OreDict zusammengestellt und neu, wenn
 * Forge alle Zutaten vergessen laesst (invalidate).
 */
public class OtherOreIngredient extends Ingredient {

    @Nullable
    private ItemStack[] stacks;
    @Nullable
    private IntList packed;

    public OtherOreIngredient() {
        super(0);
    }

    @Override
    public boolean apply(@Nullable ItemStack stack) {
        return stack != null && AllOres.isOtherOre(stack);
    }

    @Override
    public ItemStack[] getMatchingStacks() {
        if (stacks == null) {
            List<ItemStack> found = new ArrayList<ItemStack>();
            for (String name : OreDictionary.getOreNames()) {
                if (name == null || !AllOres.isOreName(name) || AllOres.isMekanismOreName(name)) {
                    continue;
                }
                for (ItemStack stack : OreDictionary.getOres(name, false)) {
                    if (stack.isEmpty() || AllOres.isMekanismOre(stack) || contains(found, stack)) {
                        continue;
                    }
                    found.add(stack.copy());
                }
            }
            stacks = found.toArray(new ItemStack[0]);
        }
        return stacks;
    }

    private static boolean contains(List<ItemStack> found, ItemStack stack) {
        for (ItemStack other : found) {
            if (other.getItem() == stack.getItem() && other.getMetadata() == stack.getMetadata()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public IntList getValidItemStacksPacked() {
        if (packed == null) {
            IntList list = new IntArrayList();
            for (ItemStack stack : getMatchingStacks()) {
                if (stack.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                    ItemStack zero = stack.copy();
                    zero.setItemDamage(0);
                    list.add(RecipeItemHelper.pack(zero));
                } else {
                    list.add(RecipeItemHelper.pack(stack));
                }
            }
            list.sort(IntComparators.NATURAL_COMPARATOR);
            packed = list;
        }
        return packed;
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    protected void invalidate() {
        stacks = null;
        packed = null;
    }

    /** Fuer recipes/_factories.json: {"type": "milifi:other_ore"}. */
    public static class Factory implements IIngredientFactory {
        @Override
        public Ingredient parse(JsonContext context, JsonObject json) {
            return new OtherOreIngredient();
        }
    }
}
