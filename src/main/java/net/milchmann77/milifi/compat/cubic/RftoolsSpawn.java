package net.milchmann77.milifi.compat.cubic;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.opencubicchunks.cubicchunks.api.world.ICubeProviderServer;
import io.github.opencubicchunks.cubicchunks.api.world.ICubicWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * RFTools Dimensions baut die Plattform mit dem Materieempfaenger am Spawn einer neuen
 * Dimension in seinem Weltgenerator (GenericWorldGenerator, Spalte 0,0), also erst, wenn
 * diese Spalte bevoelkert wird. Ohne Cubic Chunks geschieht das beim Anlegen nebenbei:
 * touchSpawnChunk erzeugt die Spalte, und das Bevoelkern der Nachbarn zieht sie mit. In
 * einer Wuerfelwelt bevoelkert Cubic Chunks erst, wenn jemand dort ist - es gibt keinen
 * Empfaenger, das Waehlgeraet zeigt die Dimension nicht, und hin kommt niemand.
 *
 * Hier: Wird eine RFTools-Dimension in einer Wuerfelwelt geladen und hat sie noch keinen
 * Spawnpunkt (DimensionInformation.getSpawnPoint() ist null, bis RFTools die Plattform
 * gebaut hat), laesst milifi im naechsten Server-Tick den Wuerfel 0,0,0 bevoelkern. Cubic
 * Chunks bevoelkert dann die ganze Spalte im Minecraft-Bereich (VanillaCompatibilityGenerator)
 * samt den Weltgeneratoren der Mods - RFTools setzt Plattform, Empfaenger und Spawnpunkt.
 * Kostenlos wie die uebrige Erstausstattung (CubeBilling.starterBegin/starterEnd). Beim
 * ersten Tick nach dem Start werden RFTools-Dimensionen ohne Spawnpunkt einmal geladen -
 * so bekommen auch schon angelegte ihren Empfaenger.
 */
public final class RftoolsSpawn {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Diese Dimensionen bekommen im naechsten Server-Tick ihre Plattform. */
    static final Set<Integer> PENDING = ConcurrentHashMap.newKeySet();
    /** Schon gemeldet, dass es nicht klappt (je Dimension einmal). */
    private static final Set<Integer> FAILED = ConcurrentHashMap.newKeySet();
    /** Nach dem Start schon nach RFTools-Dimensionen ohne Spawnpunkt gesehen? */
    private static volatile boolean checked;

    /** Bevoelkern (in Tests ersetzbar). */
    static Predicate<WorldServer> populate = RftoolsSpawn::populateSpawnCube;
    /** Wuerfelwelt? (in Tests ersetzbar) */
    static Predicate<World> cubic = world -> world instanceof ICubicWorld && ((ICubicWorld) world).isCubicWorld();
    /** Eine Dimension laden (in Tests ersetzbar). */
    static IntConsumer load = DimensionManager::initDimension;

    private RftoolsSpawn() {
    }

    // ------------------------------------------------------------------ Ereignisse (proxy/CommonProxy)

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        World world = event.getWorld();
        if (world instanceof WorldServer && !world.isRemote
                && CubeBilling.kind(world.provider) == CubeBilling.Kind.RFTOOLS && cubic.test(world)) {
            PENDING.add(world.provider.getDimension());
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!checked) {
            checked = true;
            loadMissing();
        }
        if (PENDING.isEmpty()) {
            return;
        }
        for (Integer dim : PENDING.toArray(new Integer[0])) {
            PENDING.remove(dim);
            WorldServer world = DimensionManager.getWorld(dim);
            if (world != null) {
                place(world);
            }
        }
    }

    /** Die Oberwelt wird entladen (Server haelt an): beim naechsten Start wieder nachsehen. */
    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world != null && !world.isRemote && world.provider != null && world.provider.getDimension() == 0) {
            checked = false;
            PENDING.clear();
            FAILED.clear();
        }
    }

    // ------------------------------------------------------------------ Plattform

    /** RFTools-Dimensionen ohne Spawnpunkt, die noch nicht geladen sind: laden (WorldEvent.Load merkt sie vor). */
    static void loadMissing() {
        WorldServer overworld = DimensionManager.getWorld(0);
        Object manager = overworld == null || !cubic.test(overworld) ? null : manager(overworld);
        if (manager == null) {
            return;
        }
        for (Integer dim : dimensions(manager)) {
            if (dim == null || DimensionManager.getWorld(dim) != null || !DimensionManager.isDimensionRegistered(dim)) {
                continue;
            }
            Object info = information(manager, dim);
            if (info == null || spawnPoint(info) != null) {
                continue;
            }
            try {
                load.accept(dim);
            } catch (RuntimeException e) {
                LOG.warn("RFTools Dimensions: Dimension {} hat keinen Materieempfaenger und liess sich nicht laden.",
                        dim, e);
            }
        }
    }

    /** Hat die Dimension noch keinen Spawnpunkt: Spalte 0,0 bevoelkern lassen. true, wenn sie danach einen hat. */
    static boolean place(WorldServer world) {
        int dim = world.provider.getDimension();
        Object manager = manager(world);
        Object info = manager == null ? null : information(manager, dim);
        if (info == null || spawnPoint(info) != null) {
            return false;
        }
        CubeBilling.starterBegin(dim);
        try {
            populate.test(world);
        } catch (RuntimeException e) {
            LOG.error("RFTools Dimensions: In Dimension {} liess sich der Spawn nicht bevoelkern - kein "
                    + "Materieempfaenger.", dim, e);
            return false;
        } finally {
            CubeBilling.starterEnd();
        }
        BlockPos spawn = spawnPoint(info);
        if (spawn != null) {
            LOG.info("RFTools Dimensions: Dimension {} hat jetzt ihre Spawn-Plattform mit Materieempfaenger bei "
                    + "{}, {}, {} (Wuerfelwelt, kostenlos).", dim, spawn.getX(), spawn.getY(), spawn.getZ());
            return true;
        }
        if (FAILED.add(dim)) {
            LOG.warn("RFTools Dimensions: Dimension {} hat nach dem Bevoelkern noch keinen Spawnpunkt - der "
                    + "Materieempfaenger fehlt weiter.", dim);
        }
        return false;
    }

    /** Cubic Chunks: Wuerfel 0,0,0 bevoelkern - im Minecraft-Bereich bevoelkert das die ganze Spalte. */
    private static boolean populateSpawnCube(WorldServer world) {
        return ((ICubeProviderServer) world.getChunkProvider()).getCube(0, 0, 0,
                ICubeProviderServer.Requirement.POPULATE) != null;
    }

    // ------------------------------------------------------------------ RFTools (ueber Reflexion)

    @Nullable
    static Object manager(World world) {
        try {
            return Class.forName(CubeBilling.RFTOOLS_MANAGER).getMethod("getDimensionManager", World.class)
                    .invoke(null, world);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    static Set<Integer> dimensions(Object manager) {
        try {
            Object map = manager.getClass().getMethod("getDimensions").invoke(manager);
            if (map instanceof Map) {
                @SuppressWarnings("unchecked")
                Set<Integer> keys = ((Map<Integer, ?>) map).keySet();
                return keys;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // dann keine
        }
        return Collections.emptySet();
    }

    @Nullable
    static Object information(Object manager, int dim) {
        try {
            return manager.getClass().getMethod("getDimensionInformation", int.class).invoke(manager, dim);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    @Nullable
    static BlockPos spawnPoint(Object info) {
        try {
            Object spawn = info.getClass().getMethod("getSpawnPoint").invoke(info);
            return spawn instanceof BlockPos ? (BlockPos) spawn : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }
}
