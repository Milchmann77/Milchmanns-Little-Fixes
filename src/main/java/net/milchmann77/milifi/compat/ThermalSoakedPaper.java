package net.milchmann77.milifi.compat;

import java.util.Collections;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cofh.thermalexpansion.util.managers.machine.CentrifugeManager;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.needs.SewageTanks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * Pissegetraenktes Papier in der Zentrifuge von Thermal Expansion: heraus
 * kommen ein sauberes Papier und 1000 mB Abwasser (die Fluessigkeit der
 * Notdurft, normalerweise "sewage" von Industrial Foregoing).
 *
 * Gibt es die Fluessigkeit nicht, bleibt das Rezept weg - eine Zentrifuge, die
 * nur das Papier zurueckgibt, waere eine Muellpresse ohne Muell.
 *
 * Erst in milifis postInit, wenn alle Fluessigkeiten registriert sind. Nur
 * laden, wenn Thermal Expansion da ist - die Klasse braucht dessen Klassen.
 */
public final class ThermalSoakedPaper {

    /** So viel Abwasser steckt in einem Blatt. */
    static final int SEWAGE_MB = 1000;

    private static final Logger LOG = LogManager.getLogger("milifi");

    private ThermalSoakedPaper() {
    }

    public static void register() {
        Fluid sewage = SewageTanks.fluid();
        if (sewage == null) {
            LOG.info("Zentrifuge: Ohne die Fluessigkeit der Notdurft gibt es kein Rezept fuer das "
                    + "pissegetraenkte Papier.");
            return;
        }
        ItemStack paper = new ItemStack(MilifiItems.soakedPaper);
        if (CentrifugeManager.recipeExists(paper)) {
            return;   // hat schon jemand anders angelegt, etwa per CraftTweaker
        }
        CentrifugeManager.addRecipe(CentrifugeManager.DEFAULT_ENERGY, paper,
                Collections.singletonList(new ItemStack(Items.PAPER)),
                new FluidStack(sewage, SEWAGE_MB));
    }
}
