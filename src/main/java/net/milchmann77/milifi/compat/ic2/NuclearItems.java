package net.milchmann77.milifi.compat.ic2;

import net.minecraft.item.Item;
import net.minecraftforge.registries.IForgeRegistry;

/**
 * Die Gegenstaende der Brennstaebe: Brennstab (einfach, doppelt, vierfach),
 * aufgebrauchter Brennstab (ebenso), Kernbrennstoff und Kleines Haeufchen. Nur mit IC2 (siehe MilifiItems) - ohne
 * dessen Reaktor waeren sie nutzlos, und ItemFuelRod braucht seine
 * Schnittstellen.
 */
public final class NuclearItems {

    public static ItemFuelRod fuelRod;
    public static ItemFuelRod dualFuelRod;
    public static ItemFuelRod quadFuelRod;
    public static ItemNuclearPart depleted;
    public static ItemNuclearPart depletedDual;
    public static ItemNuclearPart depletedQuad;
    public static ItemNuclearPart fuel;
    public static ItemNuclearPart smallPile;

    private NuclearItems() {
    }

    public static void register(IForgeRegistry<Item> registry) {
        depleted = new ItemNuclearPart(ItemNuclearPart.Kind.DEPLETED);
        depletedDual = new ItemNuclearPart(ItemNuclearPart.Kind.DEPLETED_DUAL);
        depletedQuad = new ItemNuclearPart(ItemNuclearPart.Kind.DEPLETED_QUAD);
        fuel = new ItemNuclearPart(ItemNuclearPart.Kind.FUEL);
        smallPile = new ItemNuclearPart(ItemNuclearPart.Kind.SMALL_PILE);
        fuelRod = new ItemFuelRod(depleted, 1);
        dualFuelRod = new ItemFuelRod(depletedDual, 2);
        quadFuelRod = new ItemFuelRod(depletedQuad, 4);
        registry.registerAll(fuelRod, dualFuelRod, quadFuelRod, depleted, depletedDual, depletedQuad, fuel, smallPile);
    }

    /** Registriert? Nur mit IC2. */
    public static boolean present() {
        return fuelRod != null;
    }
}
