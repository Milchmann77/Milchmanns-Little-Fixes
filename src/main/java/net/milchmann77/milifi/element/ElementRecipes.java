package net.milchmann77.milifi.element;

import java.util.Collection;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/**
 * Die Grundrezepte der hinzugefuegten Elemente: neun Barren (bei Nichtmetallen
 * neun Staub) zu einem Block und zurueck, Staub und Erz im Ofen zum Barren. Ueber
 * OreDict-Namen, so passen auch Teile anderer Mods hinein.
 */
public final class ElementRecipes {

    static final ResourceLocation GROUP = new ResourceLocation(Milchmann77Constants.MODID, "elements");

    private ElementRecipes() {
    }

    static void register(Collection<Element> active) {
        for (Element e : active) {
            if (!e.hasBlock()) {
                continue;
            }
            boolean metal = e.hasIngot();
            ElementForm unit = metal ? ElementForm.INGOT : ElementForm.DUST;
            String unitOre = unit.prefix + e.oreName;
            add(new ShapedOreRecipe(GROUP, ElementContent.stack(e, ElementForm.BLOCK, 1),
                    "###", "###", "###", '#', unitOre), e, "block");
            add(new ShapelessOreRecipe(GROUP, ElementContent.stack(e, unit, 9),
                    ElementForm.BLOCK.prefix + e.oreName), e, unit.prefix + "s");
            // Der Ofen sucht die Erfahrung nach dem Ergebnis, nicht nach dem, was hineinkam -
            // also fuer jeden Weg zum selben Barren dieselbe: 0,7 wie bei Eisenerz, wenn es ein Erz gibt.
            float experience = e.hasOre() ? 0.7F : 0.0F;
            if (metal) {
                GameRegistry.addSmelting(ElementContent.stack(e, ElementForm.DUST, 1),
                        ElementContent.stack(e, ElementForm.INGOT, 1), experience);
            }
            if (e.hasOre()) {
                GameRegistry.addSmelting(ElementContent.stack(e, ElementForm.ORE, 1),
                        ElementContent.stack(e, unit, 1), experience);
            }
        }
    }

    private static void add(IRecipe recipe, Element e, String what) {
        recipe.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, "element/" + e.key() + "_" + what));
        ForgeRegistries.RECIPES.register(recipe);
    }

    /** Ergebnis einer Vorlage, nur fuer Tests: was ein Rezept ergibt. */
    static ItemStack output(IRecipe recipe) {
        return recipe.getRecipeOutput();
    }
}
