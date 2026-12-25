package net.milchmann77.milifi.compat.cubic;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.daporkchop.fp2.mode.voxel.event.RegisterRoughVoxelGeneratorsEvent;
import net.milchmann77.milifi.util.EndShift;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Meldet die Fernsicht auf Planet und Ringe des Endes (EndFarGenerator) bei FarPlaneTwo an. FarPlaneTwo sammelt seine
 * Generatoren schon in seinem preInit, also vor dem von milifi (after:*) - darum meldet sich milifi schon beim Erzeugen
 * der Mods an (Konstruktor von Milifi). Nur laden, wenn FarPlaneTwo und Cubic Chunks da sind.
 */
public final class EndFarRegistration {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Name in der Liste der groben Generatoren von FarPlaneTwo. */
    static final String NAME = "milifi_end_planet";

    private EndFarRegistration() {
    }

    /** Geschrieben fuer FarPlaneTwo 0.0.1.739; passt eine andere Version nicht, bleibt alles wie ohne milifi. */
    public static void register() {
        try {
            MinecraftForge.EVENT_BUS.register(EndFarRegistration.class);
        } catch (LinkageError e) {
            LOG.warn("Ende: Diese Version von FarPlaneTwo passt nicht - keine Fernsicht auf Planet und Ringe.", e);
        }
    }

    /**
     * Vor allen anderen: FarPlaneTwo nimmt den ersten Generator, der fuer eine Welt einen liefert. Fuer das Ende als
     * Planet ist das dieser, fuer alle anderen Welten bleibt es, wie es war.
     */
    @SubscribeEvent
    public static void roughGenerators(RegisterRoughVoxelGeneratorsEvent event) {
        event.registry().addFirst(NAME, EndFarRegistration::forWorld);
    }

    /** Der Generator fuer diese Welt; null, wenn sie nicht das Ende als Planet ist. */
    private static EndFarGenerator forWorld(WorldServer world) {
        if (!EndShift.planet(world)) {
            return null;
        }
        try {
            return new EndFarGenerator(world);
        } catch (LinkageError e) {
            LOG.warn("Ende: Diese Version von FarPlaneTwo passt nicht - keine Fernsicht auf Planet und Ringe.", e);
            return null;
        }
    }
}
