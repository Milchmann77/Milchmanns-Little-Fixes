package net.milchmann77.milifi.compat;

import java.util.HashSet;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.compat.cubic.EndPlanetGenerator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;

/**
 * Mystcraft-Zeitalter in Cubic-Chunks-Welten (core/MystcraftCubicTransformer).
 *
 * Blocklicht: ChunkProviderMyst.generateChunk setzt nach dem Erzeugen jeder Spalte das
 * Blocklicht von y 0 bis 127 einzeln auf 0. Unter Cubic Chunks gehoert die frische Spalte schon
 * zur Welt: Jeder dieser Aufrufe holt den Wuerfel aus der Welt, und ein fehlender Wuerfel wird
 * erzeugt - wieder mit generateChunk derselben Spalte, die gerade entsteht. Beim Betreten eines
 * neuen Zeitalters endete das in einem StackOverflowError. In Wuerfelwelten faellt der Aufruf
 * deshalb weg: Die Spalte hat dort noch gar kein eigenes Licht, Cubic Chunks rechnet es fuer
 * jeden Wuerfel selbst.
 *
 * Instabilitaet: Vor der ersten Instabilitaet vermisst Mystcraft 400 Chunks rund um den Spawn
 * (AgeController.expandChunkProfile) und holt dafuer so lange Chunks, bis genug fertig
 * bevoelkert sind. Unter Cubic Chunks liefert das Holen nur leere Saeulen ohne Wuerfel, nichts
 * wird bevoelkert - die Schleife lief endlos, das Spiel fror ein. In Wuerfelwelten entfaellt die
 * Vermessung; der Anteil der Bloecke an der Instabilitaet ist dort 0, die Instabilitaet kommt nur
 * aus den Symbolen (und Mystcrafts Grundwert und Boni).
 *
 * Ohne Cubic Chunks und in flachen Welten laeuft beides wie bisher.
 */
public final class MystcraftCubic {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** -1 = noch nicht nachgesehen, 0 = ohne Cubic Chunks, 1 = mit. */
    private static volatile int cubicChunks = -1;
    /** Dimensionen, fuer die das Wegfallen der Vermessung schon im Log steht. */
    private static final Set<Integer> TOLD = new HashSet<Integer>();

    private MystcraftCubic() {
    }

    /** Statt chunk.setLightFor(type, pos, value) in ChunkProviderMyst.generateChunk. */
    public static void setLightFor(Chunk chunk, EnumSkyBlock type, BlockPos pos, int value) {
        if (!cubic(chunk.getWorld())) {
            chunk.setLightFor(type, pos, value);
        }
    }

    /**
     * Aus AgeController.updateProfiledInstability: true = diese Welt ist eine Wuerfelwelt, keine
     * Vermessung (der Haken setzt dann den Block-Anteil der Instabilitaet auf 0).
     */
    public static boolean noBlockProfile(World world) {
        if (!cubic(world)) {
            return false;
        }
        if (!world.isRemote) {
            int dim = world.provider == null ? 0 : world.provider.getDimension();
            boolean first;
            synchronized (TOLD) {
                first = TOLD.add(Integer.valueOf(dim));
            }
            if (first) {
                LOG.info("Mystcraft: Zeitalter {} ist eine Wuerfelwelt - keine Vermessung von 400 Chunks fuer die"
                        + " Instabilitaet (die endete mit Cubic Chunks nie); sie kommt dort nur aus den Symbolen.",
                        dim);
            }
        }
        return true;
    }

    static boolean cubic(World world) {
        if (cubicChunks < 0) {
            cubicChunks = Loader.isModLoaded("cubicchunks") ? 1 : 0;
        }
        return cubicChunks == 1 && world != null && EndPlanetGenerator.isCubic(world);
    }
}
