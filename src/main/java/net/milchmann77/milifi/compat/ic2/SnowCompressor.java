package net.milchmann77.milifi.compat.ic2;

import java.util.Collection;
import java.util.Iterator;

import org.apache.logging.log4j.Logger;

import ic2.api.recipe.IRecipeInput;
import ic2.api.recipe.MachineRecipe;
import ic2.api.recipe.Recipes;
import net.milchmann77.milifi.compat.SnowBlockValue;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * Der Kompressor von IC2 macht aus 4 Schneebaellen einen Schneeblock (aus
 * seiner compressor.ini). Gibt der Block beim Abbauen mehr, wird das Rezept
 * durch eines mit so vielen Schneebaellen ersetzt - siehe SnowBlockValue.
 * Andere Rezepte mit Schnee (Wasser zu Schneeblock, Schneeblock zu Eis)
 * bleiben, wie sie sind.
 */
public final class SnowCompressor {

    private SnowCompressor() {
    }

    public static void apply(int balls, Logger log) {
        if (Recipes.compressor == null || Recipes.inputFactory == null || !Recipes.compressor.isIterable()) {
            return;
        }
        ItemStack snowball = new ItemStack(Items.SNOWBALL);
        int old = 0;
        for (Iterator<? extends MachineRecipe<IRecipeInput, Collection<ItemStack>>> it =
                Recipes.compressor.getRecipes().iterator(); it.hasNext();) {
            MachineRecipe<IRecipeInput, Collection<ItemStack>> recipe = it.next();
            Collection<ItemStack> output = recipe.getOutput();
            IRecipeInput input = recipe.getInput();
            if (output.size() == 1 && SnowBlockValue.isOneSnowBlock(output.iterator().next())
                    && input.matches(snowball) && input.getAmount() < balls) {
                old = input.getAmount();
                it.remove();
            }
        }
        if (old > 0) {
            Recipes.compressor.addRecipe(Recipes.inputFactory.forStack(snowball, balls), null, false,
                    new ItemStack(Blocks.SNOW));
            log.info("Schnee: IC2-Kompressor macht einen Schneeblock jetzt aus {} statt {} Schneebaellen.", balls, old);
        }
    }
}
