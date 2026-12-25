package net.milchmann77.milifi.util;

import java.lang.ref.WeakReference;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Wie weit das Erzeugen oder Laden einer Welt ist - fuer die Balken auf dem Erd-Bildschirm (client/WorldLoadBar), seit
 * 25.12.2026. Der Server-Thread zaehlt hier mit, der Client-Thread liest nur.
 * <p>
 * Was dabei gezaehlt wird:
 * <ul>
 * <li>die Dimensionen: Minecraft laedt beim Start alle angemeldeten der Reihe nach (WorldEvent.Load nach jeder);</li>
 * <li>die Chunks, die dabei geladen oder erzeugt werden (die Oberwelt einer neuen Terra++-Welt braucht Minuten, ohne
 * dass sonst etwas davon zu sehen waere);</li>
 * <li>die Wuerfel des Startgebiets: Cubic Chunks zaehlt sie selbst, schreibt aber nur einmal je Sekunde ganze Prozent
 * ins Log ("Preparing spawn area: 12%"). core/WorldLoadTransformer reicht jeden Schritt an spawnCubes weiter.</li>
 * </ul>
 * Angemeldet nur auf dem Client (ClientProxy); auf einem eigenen Server bleibt alles still.
 */
public final class WorldLoadProgress {

    /** Zu welchem Server die Zahlen gehoeren (schwach: ein beendeter Server soll nicht im Speicher bleiben). */
    private static volatile WeakReference<MinecraftServer> server = new WeakReference<MinecraftServer>(null);
    /** Gezaehlt wird nur, bis der Server fertig gestartet ist. */
    private static volatile boolean active;
    private static volatile int dimensions;
    private static volatile int loaded;
    private static volatile boolean overworld;
    /** Welche Dimension gerade geladen wird. */
    private static volatile int current;
    private static volatile String currentName = "";
    private static volatile int chunks;
    private static volatile int cubes;
    private static volatile int cubesTotal;

    private WorldLoadProgress() {
    }

    // ------------------------------------------------------------------
    // Server-Thread
    // ------------------------------------------------------------------

    /** Alle Mods wissen, dass ein Server startet - gleich laedt Minecraft die Welten (Milifi.serverAboutToStart). */
    public static void begin(MinecraftServer starting) {
        loaded = 0;
        overworld = false;
        chunks = 0;
        cubes = 0;
        cubesTotal = 0;
        next(null);
        server = new WeakReference<MinecraftServer>(starting);
        active = true;
    }

    /** Der Server ist fertig gestartet (Milifi.serverStarted) - ab jetzt nichts mehr zaehlen. */
    public static void end() {
        active = false;
    }

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        World world = event.getWorld();
        if (!active || world == null || world.isRemote || world.provider == null) {
            return;
        }
        loaded++;
        int dimension = world.provider.getDimension();
        if (dimension == 0) {
            overworld = true;
        }
        next(Integer.valueOf(dimension));
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (active && event.getWorld() != null && !event.getWorld().isRemote) {
            chunks++;
        }
    }

    /** Cubic Chunks: done von total Wuerfeln des Startgebiets sind da (core/WorldLoadTransformer). Darf nie werfen. */
    public static void spawnCubes(int done, int total) {
        cubesTotal = total;
        cubes = done;
    }

    /** Nach after kommt die naechste der angemeldeten Dimensionen - in derselben Reihenfolge, in der Minecraft sie laedt. */
    private static void next(Integer after) {
        try {
            Integer[] ids = DimensionManager.getStaticDimensionIDs();
            dimensions = ids.length;
            int index = 0;
            for (int i = 0; after != null && i < ids.length; i++) {
                if (after.equals(ids[i])) {
                    index = i + 1;
                }
            }
            if (index < ids.length) {
                current = ids[index].intValue();
                currentName = name(ids[index].intValue());
            }
        } catch (RuntimeException e) {
            // Nur fuers Auge: dann eben ohne Namen.
            currentName = "";
        }
    }

    private static String name(int dimension) {
        DimensionType type = DimensionManager.getProviderType(dimension);
        String name = type == null ? null : type.getName();
        return name == null ? "" : name.replace('_', ' ').trim();
    }

    // ------------------------------------------------------------------
    // Client-Thread
    // ------------------------------------------------------------------

    /** Die Mods sind auf diesen Server vorbereitet, seine Welten sind an der Reihe - die Zahlen hier gehoeren zu ihm. */
    public static boolean worldsStarted(MinecraftServer of) {
        return of != null && server.get() == of;
    }

    /** Alle angemeldeten Dimensionen sind geladen. */
    public static boolean worldsLoaded() {
        return dimensions > 0 && loaded >= dimensions;
    }

    public static int dimensions() {
        return dimensions;
    }

    public static int loaded() {
        return Math.min(loaded, dimensions);
    }

    public static boolean overworldLoaded() {
        return overworld;
    }

    public static int currentDimension() {
        return current;
    }

    /** Name der Dimension, die gerade geladen wird, wie die Mod sie nennt; leer = unbekannt. */
    public static String currentDimensionName() {
        return currentName;
    }

    public static int chunks() {
        return chunks;
    }

    public static int cubes() {
        return Math.min(cubes, cubesTotal);
    }

    /** Wie viele Wuerfel das Startgebiet hat; 0 = noch nicht dran oder ohne Cubic Chunks. */
    public static int cubesTotal() {
        return cubesTotal;
    }
}
