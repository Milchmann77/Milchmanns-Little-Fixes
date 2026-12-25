package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.storage.DerivedWorldInfo;
import net.minecraft.world.storage.WorldInfo;

/**
 * Einzelspieler: Der eingebaute Server uebernimmt in jedem Tick den Schwierigkeitsgrad der Welt,
 * die der Client gerade zeigt (IntegratedServer.tick). Nach dem Betreten eines neuen
 * Mystcraft-Zeitalters (13.12.2026, mit BetterPortals) hatte diese Welt keinen - der Server
 * setzte daraufhin alle Welten auf null ("Changing difficulty to null, from NORMAL"), und die
 * erste Schlange von Mo'Creatures stuerzte in world.getDifficulty().getId() ab.
 *
 * core/DifficultyGuardTransformer laesst den Vergleich ueber client() laufen: Fehlt der Welt des
 * Clients der Schwierigkeitsgrad, bekommt sie den des Servers, und es aendert sich nichts. Den
 * Aufruf setDifficultyForAllWorlds ersetzt setAll(), das null nie weitergibt. Im Log steht
 * einmal, welche WorldInfo betroffen war, und - aus WorldInfo.setDifficulty - einmal die
 * Aufrufkette, falls jemand null setzt (zum Finden der Ursache).
 */
public final class DifficultyGuard {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static volatile boolean toldRepair;
    private static volatile boolean toldNull;
    private static volatile boolean toldNullSet;
    private static Field delegate;
    private static boolean delegateLooked;

    private DifficultyGuard() {
    }

    /** Statt client.getDifficulty() im Vergleich mit dem Server - nie null, solange der Server einen hat. */
    public static EnumDifficulty client(WorldInfo client, WorldInfo server) {
        EnumDifficulty own = client == null ? null : client.getDifficulty();
        if (own != null || client == null) {
            return own;
        }
        EnumDifficulty fix = server == null ? null : server.getDifficulty();
        if (fix == null) {
            return null;
        }
        String before = toldRepair ? null : describe(client);
        try {
            client.setDifficulty(fix);
        } catch (RuntimeException e) {
            LOG.debug("Schwierigkeitsgrad: konnte ihn der Welt des Clients nicht setzen", e);
        }
        if (!toldRepair) {
            toldRepair = true;
            LOG.warn("Schwierigkeitsgrad: Die Welt, die der Client zeigt, hatte keinen ({}) - sie bekommt {} vom"
                    + " Server, statt dass der Server allen Welten den Schwierigkeitsgrad nimmt.", before, fix);
        }
        return fix;
    }

    /** Statt server.setDifficultyForAllWorlds(difficulty) in IntegratedServer.tick: null nie. */
    public static void setAll(MinecraftServer server, EnumDifficulty difficulty) {
        if (difficulty == null) {
            if (!toldNull) {
                toldNull = true;
                LOG.warn("Schwierigkeitsgrad: null fuer alle Welten verhindert - es bleibt, wie es ist.");
            }
            return;
        }
        server.setDifficultyForAllWorlds(difficulty);
    }

    /**
     * Aus WorldInfo.setDifficulty, wenn jemand null setzt: einmal mit Aufrufkette ins Log - so findet
     * sich, wer der Welt den Schwierigkeitsgrad nimmt. Geaendert wird dabei nichts.
     */
    public static void nullSet(WorldInfo info) {
        if (!toldNullSet) {
            toldNullSet = true;
            LOG.warn("Schwierigkeitsgrad: jemand setzt ihn auf null ({}) - Aufrufkette zum Finden der Ursache:",
                    describe(info), new Throwable("WorldInfo.setDifficulty(null)"));
        }
    }

    /** Klasse, Name und Kette der WorldInfo, z. B. "WorldInfoMyst 'MpServer' -> WorldInfo (null)". */
    static String describe(WorldInfo info) {
        StringBuilder text = new StringBuilder();
        WorldInfo current = info;
        for (int depth = 0; current != null && depth < 5; depth++) {
            if (depth > 0) {
                text.append(" -> ");
            }
            text.append(current.getClass().getSimpleName());
            try {
                text.append(" '").append(current.getWorldName()).append("' (").append(current.getDifficulty())
                        .append(')');
            } catch (RuntimeException e) {
                text.append(" (?)");
            }
            current = inner(current);
        }
        return text.toString();
    }

    /** Die WorldInfo hinter einer DerivedWorldInfo (Feld delegate), sonst null. */
    private static WorldInfo inner(WorldInfo info) {
        if (!(info instanceof DerivedWorldInfo)) {
            return null;
        }
        synchronized (DifficultyGuard.class) {
            if (!delegateLooked) {
                delegateLooked = true;
                for (String name : new String[] {"delegate", "field_76115_a"}) {
                    try {
                        delegate = DerivedWorldInfo.class.getDeclaredField(name);
                        delegate.setAccessible(true);
                        break;
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        delegate = null;
                    }
                }
            }
        }
        try {
            return delegate == null ? null : (WorldInfo) delegate.get(info);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
