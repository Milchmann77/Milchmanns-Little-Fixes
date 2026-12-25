package net.milchmann77.milifi.compat.cubic;

import java.lang.reflect.Method;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

/**
 * RFTools-Dimensionen im RF-Betrieb - immer dann, wenn CubeBilling abrechnet: Neue
 * Wuerfel bezahlt die Dimension mit RF aus ihrem Energiespeicher (DimensionStorage
 * von RFTools Dimensions, den ihr Dimension Builder fuellt), nie mit Geld oder EMC.
 * Dafuer:
 * <ul>
 * <li>kein Unterhalt mehr - der Speicher sinkt nur, wenn neue Wuerfel entstehen;</li>
 * <li>keine Folgen wenig Energie: dunkler Himmel, schwaechende Effekte, eingefrorene
 * Wesen, keine neuen Mobs, Wiedereinstieg woanders, Rauswurf oder Tod bei 0 RF.
 * Wo RFTools dafuer nach dem Stand fragt, bekommt es "voll" (effective). Die Effekte,
 * die die Dimension selbst mitbringt (Dimlets), wirken wie bei vollem Speicher;</li>
 * <li>keine Obergrenze des Speichers (RFTools: hoechstens 2.147.483.647 RF, das sind
 * kaum 524 Wuerfel), damit er eine ganze Ankunft vorab tragen kann (DimensionEntry).</li>
 * </ul>
 * core/RftoolsPowerTransformer haengt die oeffentlichen Methoden in RFTools Dimensions
 * ein; ohne Abrechnung verhaelt sich RFTools wie immer. Alles ueber Reflection, milifi
 * braucht RFTools nicht zum Bauen.
 */
public final class RftoolsEnergy {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String STORAGE = "mcjty.rftoolsdim.dimensions.DimensionStorage";

    /** So viel "hat" eine Dimension im RF-Betrieb fuer alles, was RFTools vom Stand abhaengig macht. */
    static final long FULL = Long.MAX_VALUE / 4L;
    /** Bis hierhin fuellt der Dimension Builder den Speicher im RF-Betrieb (10^15 RF). */
    static final long CAPACITY = 1000000000000000L;

    /** Cubic Chunks da? -1 unbekannt, 0 nein, 1 ja. */
    private static volatile int cubic = -1;

    private static Method storageOf;
    private static Method getLevel;
    private static Method setLevel;
    private static Method save;
    private static boolean broken;
    private static boolean toldCheater;

    private RftoolsEnergy() {
    }

    /**
     * RF-Betrieb? Auf dem Server (und im Einzelspieler, auch fuer den Client): wenn
     * CubeBilling dort abrechnet. Auf einem Client an einem fremden Server: wenn die
     * eigene Config die Abrechnung nicht ausschaltet - die Packvorlage gilt fuer beide.
     */
    public static boolean active() {
        if (!cubicChunks()) {
            return false;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null) {
            return CubeBilling.active(server);
        }
        CubeBilling.BillingMode mode = Milchmann77ConfigHandler.cubeBillingMode;
        return mode != null && mode != CubeBilling.BillingMode.OFF;
    }

    private static boolean cubicChunks() {
        int known = cubic;
        if (known < 0) {
            known = Loader.isModLoaded("cubicchunks") ? 1 : 0;
            cubic = known;
        }
        return known == 1;
    }

    // ------------------------------------------------------------------
    // Fuer core/RftoolsPowerTransformer
    // ------------------------------------------------------------------

    /** DimensionTickEvent.handlePower, ganz vorn: im RF-Betrieb kein Unterhalt, keine Folgen wenig Energie. */
    public static boolean noUpkeep() {
        return active();
    }

    /** ... und mit diesem Stand rechnet RFTools dann die Effekte der Dimension. */
    public static long fullPower() {
        return FULL;
    }

    /**
     * Wo RFTools den Stand liest, um Folgen wenig Energie zu bestimmen (Himmel, Mobs,
     * Wiedereinstieg, Einfrieren): im RF-Betrieb "voll", sonst der echte Stand.
     */
    public static long effective(long level) {
        return active() ? Math.max(level, FULL) : level;
    }

    /** DimensionBuilderTileEntity.maintainDimensionTick: bis wohin der Builder den Speicher fuellt. */
    public static long capacity(long max) {
        return active() ? Math.max(max, CAPACITY) : max;
    }

    // ------------------------------------------------------------------
    // Der Speicher als Konto (fuer CubeBilling und DimensionEntry)
    // ------------------------------------------------------------------

    @Nullable
    private static synchronized Object storage(World world) throws ReflectiveOperationException {
        if (broken) {
            return null;
        }
        if (storageOf == null) {
            Class<?> c = Class.forName(STORAGE);
            storageOf = c.getMethod("getDimensionStorage", World.class);
            getLevel = c.getMethod("getEnergyLevel", int.class);
            setLevel = c.getMethod("setEnergyLevel", int.class, long.class);
            save = c.getMethod("save");
        }
        return storageOf.invoke(null, world);
    }

    private static void fail(Throwable e) {
        if (!broken) {
            broken = true;
            LOG.error("Eigene Dimensionen: der Energiespeicher von RFTools Dimensions laesst sich nicht lesen - neue"
                    + " Wuerfel in RFTools-Dimensionen kosten bis zum Neustart nichts.", e);
        }
    }

    /** Was die Dimension an RF gespeichert hat, -1, wenn sich das nicht lesen laesst. */
    static long stored(World world, int dimension) {
        try {
            Object storage = storage(world);
            return storage == null ? -1L : Math.max(0L, ((Number) getLevel.invoke(storage, dimension)).longValue());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return -1L;
        }
    }

    /** Zieht rf ab, aber nur, wenn so viel da ist: 1 bezahlt, 0 zu wenig, -1 geht nicht. */
    static int take(World world, int dimension, long rf) {
        try {
            Object storage = storage(world);
            if (storage == null) {
                return -1;
            }
            long level = Math.max(0L, ((Number) getLevel.invoke(storage, dimension)).longValue());
            if (level < rf) {
                return 0;
            }
            setLevel.invoke(storage, dimension, level - rf);
            save.invoke(storage);
            return 1;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return -1;
        }
    }

    /** Schreibt rf gut (eine Rueckbuchung). false: ging nicht. */
    static boolean give(World world, int dimension, long rf) {
        try {
            Object storage = storage(world);
            if (storage == null) {
                return false;
            }
            long level = Math.max(0L, ((Number) getLevel.invoke(storage, dimension)).longValue());
            setLevel.invoke(storage, dimension, level > Long.MAX_VALUE - rf ? Long.MAX_VALUE : level + rf);
            save.invoke(storage);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** Eine "Cheater"-Dimension von RFTools (aus dem Kreativmodus): die braucht keine Energie - auch keine Wuerfel. */
    static boolean cheater(World world, int dimension) {
        try {
            Class<?> manager = Class.forName(CubeBilling.RFTOOLS_MANAGER);
            Object instance = manager.getMethod("getDimensionManager", World.class).invoke(null, world);
            Object info = instance == null ? null
                    : manager.getMethod("getDimensionInformation", int.class).invoke(instance, dimension);
            if (info == null) {
                return false;
            }
            Object cheater = info.getClass().getMethod("isCheater").invoke(info);
            return Boolean.TRUE.equals(cheater);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!toldCheater) {
                toldCheater = true;
                LOG.warn("Eigene Dimensionen: RFTools Dimensions sagt nicht, ob Dimension {} eine Cheater-Dimension ist"
                        + " - sie zahlt wie jede andere.", dimension, e);
            }
            return false;
        }
    }
}
