package net.milchmann77.milifi.compat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.daporkchop.fp2.mode.api.IFarPos;
import net.daporkchop.fp2.mode.api.IFarTile;
import net.daporkchop.fp2.mode.api.server.gen.IFarGeneratorRough;
import net.daporkchop.fp2.mode.heightmap.event.RegisterRoughHeightmapGeneratorsEvent;
import net.daporkchop.fp2.mode.voxel.event.RegisterRoughVoxelGeneratorsEvent;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * FarPlane 2 (0.0.1.739) zeigt fernes Gelaende. Hat eine Welt keinen groben Generator - mitgeliefert sind nur welche fuer
 * CubicWorldGen und flache Welten, dazu kommt milifis End-Planet (compat/cubic/EndFarGenerator) -, laesst FP2 fuer die
 * Fernsicht die echten Wuerfel erzeugen, bis zur vollen Weite aller Stufen. Das hoert kaum auf, blaeht die Welt auf, laesst
 * Terra++ Kartendaten laden und kostet in eigenen Dimensionen den Besitzer jeden Wuerfel (compat/cubic/CubeBilling).
 * <p>
 * Darum meldet milifi als letzten groben Generator einen leeren an (Config farPlaneNoGeneration): Wo es noch keine Wuerfel
 * gibt, bleibt die Fernsicht leer. Was schon erzeugt ist, zeigt FP2 wie bisher, und was beim Spielen neu entsteht, kommt
 * dazu. Generatoren anderer Mods gehen vor. Fuer beide Darstellungen (voxel und heightmap). Wird nur geladen, wenn
 * FarPlane 2 da ist (Konstruktor von Milifi).
 */
public final class FarPlaneNoGeneration {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** Name in den Listen der groben Generatoren von FarPlane 2. */
    static final String NAME = "milifi_no_generation";

    private FarPlaneNoGeneration() {
    }

    /** Geschrieben fuer FarPlane 2 0.0.1.739; passt eine andere Version nicht, bleibt alles wie ohne milifi. */
    public static void register() {
        try {
            MinecraftForge.EVENT_BUS.register(FarPlaneNoGeneration.class);
        } catch (LinkageError e) {
            LOG.warn("FarPlane 2: Diese Version passt nicht - die Fernsicht erzeugt in Welten ohne groben Generator "
                    + "weiter Wuerfel.", e);
        }
    }

    /** Als letzter: FP2 nimmt den ersten Generator, der fuer eine Welt einen liefert. */
    @SubscribeEvent
    public static void voxel(RegisterRoughVoxelGeneratorsEvent event) {
        event.registry().addLast(NAME, world -> forWorld(world, "voxel"));
    }

    /** Als letzter, wie bei voxel. */
    @SubscribeEvent
    public static void heightmap(RegisterRoughHeightmapGeneratorsEvent event) {
        event.registry().addLast(NAME, world -> forWorld(world, "heightmap"));
    }

    /** Der leere Generator, solange die Config es will; null laesst FP2 die Wuerfel erzeugen. */
    static <P extends IFarPos, T extends IFarTile> IFarGeneratorRough<P, T> forWorld(WorldServer world, String mode) {
        if (!Milchmann77ConfigHandler.farPlaneNoGeneration) {
            return null;
        }
        LOG.info("FarPlane 2: DIM {} hat keinen groben Generator ({}) - die Fernsicht zeigt dort nur, was schon erzeugt "
                + "ist, und erzeugt keine Wuerfel.", world.provider.getDimension(), mode);
        return new Empty<>();
    }

    /** Leere Kacheln auf allen Stufen: Die Kachel kommt leer von FP2 und bleibt es. */
    private static final class Empty<P extends IFarPos, T extends IFarTile> implements IFarGeneratorRough<P, T> {

        @Override
        public boolean supportsLowResolution() {
            return true;
        }

        @Override
        public void generate(P pos, T tile) {
            // nichts: keine Flaeche, kein Wuerfel
        }
    }
}
