package net.milchmann77.milifi.compat;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketTimeUpdate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Zeitraffer beim Schlafen - ersetzt den von SleepingOverhaul.
 *
 * SleepingOverhaul beschleunigt ueber Tickrate Changer den ganzen Server (TickrateAPI.changeServerTickrate,
 * bis 1000 Takte je Sekunde): jede Dimension, Netzwerk, Spielerliste, Speichern alle 900 Takte. Ein Server,
 * der 20 Takte je Sekunde kaum schafft, wird so kaum schneller. Ausserdem startet SleepingOverhaul den
 * Zeitraffer nur ueber seine Abstimmungs-Aktion - steht die auf NONE, laeuft die Nacht im Bett in normalem
 * Tempo, obwohl "Timelapse active!" angezeigt wird.
 *
 * Hier: Schlafen alle Spieler (oder ist die Abstimmung von SleepingOverhaul durch), rechnet der Server nach
 * jedem eigenen Takt (ServerTickEvent END) zusaetzliche Takte der Oberwelt - so, wie
 * MinecraftServer.updateTimeLightAndEntities einen Takt rechnet (ServerTickEvent und WorldTickEvent drumherum,
 * WorldServer.tick, updateEntities) und danach die schlafenden Spieler wie NetHandlerPlayServer.update
 * (onUpdateEntity: Hunger, Durst, Traenke; die Lage bleibt). Was jeder Zusatztakt nicht rechnet: die anderen
 * Dimensionen, den Entity-Tracker, Netzwerk und Spielerliste, das Speichern. Wie viele es sind, bestimmen das
 * Tempo (sleepTimeLapseSpeed, bezogen auf 20 Takte je Sekunde) und die Rechenzeit je Takt
 * (sleepTimeLapseBudget). Danach geht die Uhrzeit an die Spieler der Oberwelt - jeden Takt statt nur alle 20,
 * damit der Himmel gleichmaessig laeuft.
 *
 * Die Abstimmung von SleepingOverhaul (TIMELAPSE_ANYWAY usw.) kommt ueber ModAccessors.TICKRATE_CHANGER an:
 * das Feld bekommt einen Stellvertreter, der statt der Tickrate den Zeitraffer schaltet. Dazu wird
 * TICKRATE_CHANGER_LOADED wahr - dann laesst SleepingOverhaul Minecrafts "Nacht ueberspringen" aus, auch ohne
 * Tickrate Changer. Ist der Zeitraffer in der Config aus, reicht der Stellvertreter an Tickrate Changer durch.
 */
public final class SleepTimeLapse {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String GUARD = "Zeitraffer beim Schlafen";

    /** Ein Takt bei normalem Tempo. */
    static final long TICK_NANOS = 50000000L;
    /** Hoechstens so viele Takte (mal Tempo) holt der Zeitraffer nach, wenn er hinterherhinkt. */
    static final double MAX_DEBT_TICKS = 4.0;

    private static final String ACCESSORS = "com.cosmicdan.sleepingoverhaul.common.interop.ModAccessors";
    private static final String CHANGER = "com.cosmicdan.sleepingoverhaul.common.interop.InteropTickrateChangerInterface";

    // SleepingOverhaul
    private static boolean hooked;
    private static boolean hookFailed;
    private static boolean originalLoaded;
    private static Field loadedField;
    /** Die Abstimmung von SleepingOverhaul will den Zeitraffer. */
    static volatile boolean vote;

    // der laufende Zeitraffer
    /** Der Server, fuer den der Zustand unten gilt (schwach gehalten: eine verlassene Welt bleibt nicht im Speicher). */
    private static WeakReference<MinecraftServer> current = new WeakReference<MinecraftServer>(null);
    private static boolean nested;
    private static boolean running;
    /** Ein Fehler in diesem Schlaf: kein Zeitraffer mehr, bis jemand aufsteht. */
    private static boolean broken;
    private static double debt;
    private static long last;
    private static long startedAt;
    private static long realTicks;
    private static long extraTicks;
    private static long extraNanos;

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || nested) {
            return;   // die eigenen Zusatztakte loesen das Ereignis auch aus
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }
        try {
            tick(server);
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            stop("Fehler");
            TickGuard.fail(GUARD, e);
        }
    }

    static void tick(MinecraftServer server) {
        if (current.get() != server) {
            // eine andere Welt (Einzelspieler): nichts vom letzten Schlaf mitnehmen
            current = new WeakReference<MinecraftServer>(server);
            running = false;
            broken = false;
            debt = 0.0;
        }
        boolean enabled = Milchmann77ConfigHandler.sleepTimeLapse;
        hook(enabled);
        WorldServer world = DimensionManager.getWorld(0);
        boolean on = enabled && world != null && wanted(server.getPlayerList().getPlayers());
        if (!on) {
            broken = false;
            stop(null);
            return;
        }
        if (broken) {
            return;
        }
        int speed = Math.max(2, Math.min(1000, Milchmann77ConfigHandler.sleepTimeLapseSpeed));
        long budget = Math.max(5, Math.min(2000, Milchmann77ConfigHandler.sleepTimeLapseBudget)) * 1000000L;
        long now = System.nanoTime();
        if (!running) {
            start(now, speed, budget);
        }
        debt = owed(debt, now - last, speed);
        last = now;
        int done = 0;
        server.profiler.startSection("milifiTimeLapse");
        nested = true;
        try {
            while (debt >= 1.0 && System.nanoTime() - now < budget) {
                extraTick(world);
                debt -= 1.0;
                done++;
                if (!wanted(server.getPlayerList().getPlayers())) {
                    break;   // jemand ist aufgestanden
                }
            }
        } finally {
            nested = false;
            server.profiler.endSection();
        }
        realTicks++;
        extraTicks += done;
        extraNanos += System.nanoTime() - now;
        server.getPlayerList().sendPacketToAllPlayersInDimension(new SPacketTimeUpdate(world.getTotalWorldTime(),
                world.getWorldTime(), world.getGameRules().getBoolean("doDaylightCycle")), world.provider.getDimension());
    }

    /**
     * Wie viele Zusatztakte faellig sind: bisherige Schuld plus Tempo mal vergangene Zeit in Takten, minus der
     * eigene Takt des Servers - nie unter 0 und nie mehr als MAX_DEBT_TICKS Takte bei diesem Tempo.
     */
    static double owed(double debt, long elapsedNanos, int speed) {
        double due = debt + (double) Math.max(0L, elapsedNanos) / TICK_NANOS * speed - 1.0;
        return Math.max(0.0, Math.min(due, speed * MAX_DEBT_TICKS));
    }

    /**
     * Soll der Zeitraffer laufen? Wenn alle Spieler schlafen (Zuschauer zaehlen nicht mit) - oder wenn die
     * Abstimmung von SleepingOverhaul durch ist und wenigstens einer schlaeft (eine alte Abstimmung aus der
     * letzten Welt startet so nichts).
     */
    static boolean wanted(List<? extends EntityPlayer> players) {
        int sleeping = 0;
        int awake = 0;
        for (EntityPlayer player : players) {
            if (player.isSpectator()) {
                continue;
            }
            if (player.isPlayerSleeping()) {
                sleeping++;
            } else {
                awake++;
            }
        }
        return sleeping > 0 && (awake == 0 || vote);
    }

    /** Ein Takt der Oberwelt, wie MinecraftServer.updateTimeLightAndEntities ihn rechnet - ohne Tracker und Netz. */
    static void extraTick(WorldServer world) {
        FMLCommonHandler fml = FMLCommonHandler.instance();
        fml.onPreServerTick();
        fml.onPreWorldTick(world);
        world.tick();
        world.updateEntities();
        fml.onPostWorldTick(world);
        sleepers(world);
        fml.onPostServerTick();
    }

    /**
     * Die schlafenden Spieler der Welt einen Takt weiter, wie NetHandlerPlayServer.update es tut: onUpdateEntity
     * (Hunger, Durst, Traenke, PlayerTickEvent), danach wieder an ihren Platz.
     */
    static void sleepers(WorldServer world) {
        if (world.playerEntities.isEmpty()) {
            return;
        }
        for (EntityPlayer player : new ArrayList<EntityPlayer>(world.playerEntities)) {
            if (!(player instanceof EntityPlayerMP) || player instanceof FakePlayer || player.isDead
                    || !player.isPlayerSleeping() || player.world != world) {
                continue;
            }
            EntityPlayerMP sleeper = (EntityPlayerMP) player;
            double x = sleeper.posX;
            double y = sleeper.posY;
            double z = sleeper.posZ;
            float yaw = sleeper.rotationYaw;
            float pitch = sleeper.rotationPitch;
            sleeper.onUpdateEntity();
            sleeper.setPositionAndRotation(x, y, z, yaw, pitch);
        }
    }

    static void start(long now, int speed, long budget) {
        running = true;
        debt = 0.0;
        last = now - TICK_NANOS;
        startedAt = now;
        realTicks = 0;
        extraTicks = 0;
        extraNanos = 0;
        LOG.info("Zeitraffer: alle schlafen - bis zu {}-fach, {} ms Rechenzeit je Takt.", speed, budget / 1000000L);
    }

    static void stop(String reason) {
        if (!running) {
            return;
        }
        running = false;
        debt = 0.0;
        long elapsed = System.nanoTime() - startedAt;
        LOG.info("Zeitraffer beendet{}: {}", reason == null ? "" : " (" + reason + ")", summary(realTicks, extraTicks, extraNanos, elapsed));
    }

    /** "1.234 Spieltakte in 5,6 s - 11,0-fach, Zusatztakt im Schnitt 3,2 ms" (Zahlen ohne Gruppierung). */
    static String summary(long real, long extra, long extraTime, long elapsed) {
        long game = real + extra;
        double seconds = elapsed / 1e9;
        double factor = elapsed <= 0 ? 0.0 : game / (elapsed / (double) TICK_NANOS);
        double perExtra = extra == 0 ? 0.0 : extraTime / 1e6 / extra;
        return String.format(Locale.ROOT, "%d Spieltakte in %.1f s - %.1f-fach, Zusatztakt im Schnitt %.1f ms", game,
                seconds, factor, perExtra);
    }

    // ------------------------------------------------------------------
    // SleepingOverhaul: Abstimmung statt Tickrate Changer
    // ------------------------------------------------------------------

    /** SleepingOverhauls Draht zu Tickrate Changer einmal auf den Zeitraffer umlegen; LOADED nach der Config. */
    static void hook(boolean enabled) {
        if (hookFailed) {
            return;
        }
        try {
            if (!hooked) {
                Class<?> accessors = Class.forName(ACCESSORS);
                Field changer = accessors.getField("TICKRATE_CHANGER");
                loadedField = accessors.getField("TICKRATE_CHANGER_LOADED");
                Object original = changer.get(null);
                if (original == null || !Proxy.isProxyClass(original.getClass())
                        || !(Proxy.getInvocationHandler(original) instanceof Relay)) {
                    Class<?> type = Class.forName(CHANGER);
                    changer.set(null, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, new Relay(original)));
                }
                originalLoaded = loadedField.getBoolean(null);
                hooked = true;
                LOG.info("SleepingOverhaul: der Zeitraffer laeuft ueber milifi statt ueber Tickrate Changer (Tickrate Changer {}).",
                        originalLoaded ? "vorhanden, bleibt ungenutzt" : "fehlt, wird nicht gebraucht");
            }
            boolean loaded = enabled || originalLoaded;
            if (loadedField.getBoolean(null) != loaded) {
                loadedField.setBoolean(null, loaded);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            hookFailed = true;
            LOG.warn("SleepingOverhaul: ModAccessors nicht wie erwartet - der Zeitraffer startet nur, wenn alle schlafen.", e);
        }
    }

    /** Steht in ModAccessors.TICKRATE_CHANGER: changeTickrate schaltet den Zeitraffer statt der Tickrate. */
    static final class Relay implements InvocationHandler {

        private final Object original;

        Relay(Object original) {
            this.original = original;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if ("changeTickrate".equals(name) && args != null && args.length == 1 && args[0] instanceof Float) {
                if (Milchmann77ConfigHandler.sleepTimeLapse) {
                    vote = ((Float) args[0]).floatValue() > 20.001F;
                    return null;
                }
                vote = false;
            } else if ("hashCode".equals(name) && args == null) {
                return Integer.valueOf(System.identityHashCode(proxy));
            } else if ("equals".equals(name) && args != null && args.length == 1) {
                return Boolean.valueOf(proxy == args[0]);
            } else if ("toString".equals(name) && args == null) {
                return "milifi: Zeitraffer statt Tickrate Changer";
            }
            if (original == null) {
                return null;
            }
            try {
                return method.invoke(original, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
