package net.milchmann77.milifi.client;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.compat.ic2.FuelRods;
import net.milchmann77.milifi.compat.ic2.ItemNuclearPart;
import net.milchmann77.milifi.compat.ic2.NuclearItems;
import net.milchmann77.milifi.element.Element;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.model.ModelLoader;

/**
 * Wie die Brennstaebe aussehen: je Element und Art ein eigenes Bild
 * (textures/items/nuclear/fuel_rod_thorium.png usw.) - wie bei Barren und
 * Staub fertig eingefaerbte Platzhalter im Stil der Staebe von IC2, zum
 * Uebermalen. Welches Bild wohin gehoert, steht in
 * blockstates/nuclear_items.json.
 *
 * Nur mit IC2 aufrufen (MilifiModels) - sonst gibt es die Gegenstaende nicht.
 */
public final class NuclearClient {

    private NuclearClient() {
    }

    public static void registerModels() {
        if (!NuclearItems.present()) {
            return;
        }
        for (FuelRods.Rod rod : FuelRods.all()) {
            model(NuclearItems.fuelRod, NuclearItems.fuelRod.id(), rod.element);
            model(NuclearItems.dualFuelRod, NuclearItems.dualFuelRod.id(), rod.element);
            model(NuclearItems.quadFuelRod, NuclearItems.quadFuelRod.id(), rod.element);
            model(NuclearItems.depleted, ItemNuclearPart.Kind.DEPLETED.id, rod.element);
            model(NuclearItems.depletedDual, ItemNuclearPart.Kind.DEPLETED_DUAL.id, rod.element);
            model(NuclearItems.depletedQuad, ItemNuclearPart.Kind.DEPLETED_QUAD.id, rod.element);
            model(NuclearItems.fuel, ItemNuclearPart.Kind.FUEL.id, rod.element);
        }
        for (Element e : FuelRods.smallPiles()) {
            model(NuclearItems.smallPile, ItemNuclearPart.Kind.SMALL_PILE.id, e);
        }
    }

    static ModelResourceLocation variant(String kind, Element e) {
        return new ModelResourceLocation(Milchmann77Constants.MODID + ":nuclear_items", "type=" + kind + "_" + e.key());
    }

    private static void model(Item item, String kind, Element e) {
        ModelLoader.setCustomModelResourceLocation(item, e.z, variant(kind, e));
    }
}
