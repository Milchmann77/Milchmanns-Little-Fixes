package net.milchmann77.milifi.compat.te;

import cofh.core.fluid.FluidTankCore;
import cofh.core.util.core.SideConfig;
import cofh.thermalexpansion.util.managers.machine.CentrifugeManager.CentrifugeRecipe;

/**
 * Was core/CentrifugeTransformer dem Zentrifugalseparator von Thermal Expansion (TileCentrifuge) beibringt, damit
 * CentrifugeExtras an seine privaten Teile kommt: den zweiten Tank, das laufende Rezept, die Seiten. Die Namen mit
 * milifi$, damit sie mit nichts von Thermal zusammenstossen.
 */
public interface CentrifugeAccess {

    /** Der Tank von Thermal Expansion. */
    FluidTankCore milifi$tank();

    /** Der zweite Tank von milifi. */
    FluidTankCore milifi$tank2();

    /** Das Rezept, das gerade laeuft oder starten soll; null, wenn keins. */
    CentrifugeRecipe milifi$recipe();

    /** Welche Seite was darf (geteilt von allen Zentrifugen). */
    SideConfig milifi$sideConfig();

    /** Augment "Secondary Nullifier" (Nullifikationskammer)? Dann geht ueberzaehlige Fluessigkeit verloren. */
    boolean milifi$secondaryNull();

    /** Tauscht die beiden Tanks - so gibt Thermals eigenes Ausgeben auch den zweiten an die Nachbarn ab. */
    void milifi$swapTanks();
}
