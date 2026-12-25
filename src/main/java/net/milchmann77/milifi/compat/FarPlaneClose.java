package net.milchmann77.milifi.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * FarPlane 2 (0.0.1.739) konnte das Abmelden eines Spielers und das
 * Herunterfahren des Servers abbrechen. Dann speichert Minecraft die Welten
 * nicht mehr, und FP2s Datenbanken (RocksDB, je Welt und Darstellungsart) bleiben
 * offen, solange Minecraft laeuft - mit ihrer Datei LOCK, etwa
 * saves/WELT/DIM-343800852/fp2/heightmap/LOCK. Die Welt laesst sich dann nicht
 * loeschen ("Couldn't delete file ... LOCK"; Windows: Java greift noch darauf zu).
 *
 * Die Fehler in FP2 (core/FarPlaneCloseTransformer setzt diese Methoden ein):
 *
 * 1. Beim Abmelden ruft FP2 updateConfig(null, null). Ist eine Sitzung offen,
 *    aber ohne Darstellungsart (in fp2.json5 ist renderModes leer), gibt es
 *    keinen Kontext, und context.notifyConfigChange wirft eine
 *    NullPointerException. So eine Sitzung beginnt, sobald der Spieler die
 *    Dimension wechselt oder wiederbelebt wird. Meldet er sich danach ab,
 *    stuerzt der Server ab (crash-2026-12-04_19.10.48-server.txt) - bei einem
 *    LAN-Gast fliegen dann alle raus. Geschieht das Abmelden erst beim
 *    Herunterfahren, bricht dieses ab, bevor die Welten gespeichert und
 *    geschlossen werden ("Exception stopping the server"). Jetzt: ohne Kontext
 *    nichts tun (notifyConfigChange).
 * 2. Beim Schliessen einer Welt speichert FP2 noch die letzten Aenderungen
 *    (onTickEnd, shutdownUpdateQueue) und schliesst erst danach die Datenbank.
 *    Warf das Speichern (am 3.12.2026: NullPointerException in
 *    RocksStorage.markAllDirty), blieb die Datenbank offen, und das
 *    Herunterfahren brach ab. Jetzt: Fehler melden, Datenbank trotzdem
 *    schliessen.
 * 3. Was sonst in FP2s Abmelden oder Entladen einer Welt schiefgeht, bricht
 *    nichts mehr ab, sondern steht im Log (failed).
 */
public final class FarPlaneClose {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String CONTEXT = "net.daporkchop.fp2.mode.api.ctx.IFarServerContext";
    static final String CONFIG = "net.daporkchop.fp2.config.FP2Config";

    /** Gefundene Methoden: Klasse#Name -> Methode. */
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<String, Method>();

    private FarPlaneClose() {
    }

    /**
     * Statt context.notifyConfigChange(config) in FP2s updateConfig: Ohne Kontext
     * (eine Sitzung ohne Darstellungsart) gibt es nichts zu benachrichtigen.
     */
    public static void notifyConfigChange(Object context, Object config) throws Throwable {
        if (context == null) {
            return;
        }
        String key = CONTEXT + "#notifyConfigChange";
        Method method = METHODS.get(key);
        if (method == null) {
            ClassLoader loader = context.getClass().getClassLoader();
            method = Class.forName(CONTEXT, false, loader)
                    .getMethod("notifyConfigChange", Class.forName(CONFIG, false, loader));
            METHODS.put(key, method);
        }
        try {
            method.invoke(context, config);
        } catch (InvocationTargetException e) {
            throw e.getCause();   // wie vorher: was FP2 dort wirft, geht weiter
        }
    }

    /** Statt this.onTickEnd() in AbstractFarTileProvider.close(). */
    public static void onTickEnd(Object provider) {
        quietly(provider, "onTickEnd");
    }

    /** Statt this.shutdownUpdateQueue() in AbstractFarTileProvider.close(). */
    public static void shutdownUpdateQueue(Object provider) {
        quietly(provider, "shutdownUpdateQueue");
    }

    /** Ruft die Methode; wirft sie, steht es im Log, und FP2 schliesst danach seine Datenbank. */
    private static void quietly(Object provider, String name) {
        try {
            method(provider.getClass(), name).invoke(provider);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof VirtualMachineError) {
                throw (VirtualMachineError) cause;
            }
            LOG.warn("FarPlane 2: {} beim Schliessen einer Welt fehlgeschlagen - die Datenbank wird trotzdem "
                    + "geschlossen, damit die Welt sich loeschen laesst.", name, cause);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("FarPlane 2: {} liess sich beim Schliessen nicht aufrufen - die Datenbank wird trotzdem "
                    + "geschlossen.", name, e);
        }
    }

    /** Die Methode ohne Parameter, auch geschuetzt und in einer Oberklasse. */
    private static Method method(Class<?> type, String name) throws NoSuchMethodException {
        String key = type.getName() + "#" + name;
        Method known = METHODS.get(key);
        if (known != null) {
            return known;
        }
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Method method = c.getDeclaredMethod(name);
                method.setAccessible(true);
                METHODS.put(key, method);
                return method;
            } catch (NoSuchMethodException e) {
                // weiter oben suchen
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name + "()");
    }

    /**
     * Aus FP2s ServerEvents (worldUnload, onPlayerLoggedOut): ein Fehler dort -
     * melden, statt das Abmelden oder Herunterfahren abzubrechen.
     */
    public static void failed(Throwable error, String where) {
        if (error instanceof VirtualMachineError) {
            throw (VirtualMachineError) error;
        }
        LOG.error("FarPlane 2: Fehler in {} abgefangen - Minecraft macht weiter (Welten speichern, Dateien schliessen).",
                where, error);
    }
}
