package net.milchmann77.milifi.compat;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.netty.channel.ChannelHandlerContext;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.play.server.SPacketKeepAlive;

/**
 * BetterPortals fasst beim Gang durchs Portal die Pakete des Servers zu einer "Transaktion"
 * zusammen, damit der Client den Wechsel der Welt in einem Rutsch anwendet:
 *
 * - Im Netz (TransactionNettyHandler) haelt es nach "BP/view|TS" alle Pakete zurueck, bis
 *   "BP/view|TE" kommt - auch die Keep-Alives des Servers.
 * - Auf dem Haupt-Thread (Transaction$Handler$onMessage$1) wartet es nach START in einer
 *   Schleife auf die naechste Aufgabe, bis END kommt - mit LinkedBlockingQueue.poll und
 *   Long.MAX_VALUE Nanosekunden, also ohne Ende. Dabei haelt es Minecrafts Sperre auf die
 *   Aufgaben-Warteschlange.
 *
 * Kommt END nicht an, steht das Spiel fuer immer (Thread-Dump vom 7.12.2026, 03:09: Client-
 * Thread in Transaction.kt:60, Server-Thread beim Herunterfahren an derselben Sperre). Davor
 * hatte der Server den Spieler wegen Zeitueberschreitung entfernt. Warum END fehlte, ist nicht
 * geklaert; ausgeloest hat es ein schnelles Hin und Her durchs Portal, waehrend der Server
 * stark hing.
 *
 * core/BetterPortalsTransactionTransformer leitet drei Stellen hierher um:
 * - poll(): wartet in Scheiben von 50 ms. Kommt LIMIT lang keine Aufgabe oder ist die
 *   Verbindung zu, bricht es die Transaktion ab (Zaehler auf 0) - BetterPortals' Schleife
 *   endet dann und stellt die Warteschlange wieder her, das Spiel laeuft weiter.
 * - endWithoutStart(): ein END nach so einem Abbruch wird uebergangen, statt "Transaction end
 *   without start!" zu werfen.
 * - channelRead(): Keep-Alives gehen auch waehrend einer Transaktion sofort durch (sonst wirft
 *   der Server den Spieler nach 15 bis 30 s hinaus). Haelt das Netz laenger als BUFFER Pakete
 *   zurueck, gibt es sie in ihrer Reihenfolge frei; ein spaetes TE wird dann verschluckt,
 *   statt den Zaehler unter 0 zu druecken.
 *
 * Normalerweise kommt END Millisekunden nach START (das Netz gibt alles bis TE auf einmal
 * frei), und am Ablauf aendert sich nichts.
 */
public final class BetterPortalsTransaction {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TRANSACTION = "de.johni0702.minecraft.view.impl.net.Transaction";
    static final String START = "BP/view|TS";
    static final String END = "BP/view|TE";
    /** So lange (5 s) darf der Haupt-Thread in einer Transaktion ohne neue Aufgabe warten. */
    static long limitNanos = TimeUnit.SECONDS.toNanos(5);
    /** So lange (10 s) darf das Netz Pakete einer Transaktion zurueckhalten. */
    static long bufferNanos = TimeUnit.SECONDS.toNanos(10);
    private static final long SLICE_MS = 50;
    private static final int MAX_LOGS = 20;
    private static final Runnable NOTHING = new Runnable() {
        @Override
        public void run() {
        }
    };

    private static Field counter;
    private static Field handlerDepth;
    private static Field handlerQueue;
    /** Seit wann das Netz eines Kanals zurueckhaelt (System.nanoTime). */
    private static final Map<Object, Long> BUFFERING = new WeakHashMap<Object, Long>();
    private static int logs;
    private static boolean broken;

    private BetterPortalsTransaction() {
    }

    // ------------------------------------------------------------------ Haupt-Thread

    /** Statt queue.poll(Long.MAX_VALUE, NANOSECONDS) in der Schleife nach START. */
    public static Object poll(LinkedBlockingQueue<?> queue, long timeout, TimeUnit unit) throws InterruptedException {
        long start = System.nanoTime();
        while (true) {
            Object task = queue.poll(SLICE_MS, TimeUnit.MILLISECONDS);
            if (task != null) {
                return task;
            }
            long waited = System.nanoTime() - start;
            boolean open = connected();
            if (waited >= limitNanos || !open) {
                setCounter(0);
                log("BetterPortals: Eine Transaktion kam nach {} ms nicht zu Ende ({}) - abgebrochen, das Spiel laeuft weiter.",
                        TimeUnit.NANOSECONDS.toMillis(waited), open ? "kein END vom Server" : "Verbindung getrennt");
                return new FutureTask<Object>(NOTHING, null); // harmlos; danach endet BetterPortals' Schleife
            }
        }
    }

    /** Am Anfang des END-Handlers: true = uebergehen (keine Transaktion offen, etwa nach einem Abbruch). */
    public static boolean endWithoutStart() {
        Integer open = getCounter();
        if (open == null || open > 0) {
            return false;
        }
        log("BetterPortals: END ohne offene Transaktion (nach einem Abbruch) - uebergangen.");
        return true;
    }

    // ------------------------------------------------------------------ Netz-Thread

    /**
     * Am Anfang von TransactionNettyHandler.channelRead. true = erledigt, BetterPortals' Code
     * laeuft fuer diese Nachricht nicht mehr.
     */
    public static boolean channelRead(Object handler, ChannelHandlerContext ctx, Object msg) {
        if (broken || handler == null || ctx == null) {
            return false;
        }
        try {
            if (handlerDepth == null) {
                Field depth = handler.getClass().getDeclaredField("inTransaction");
                Field queue = handler.getClass().getDeclaredField("queue");
                depth.setAccessible(true);
                queue.setAccessible(true);
                handlerQueue = queue;
                handlerDepth = depth;
            }
            int depth = handlerDepth.getInt(handler);
            if (depth <= 0) {
                synchronized (BUFFERING) {
                    BUFFERING.remove(handler);
                }
                if (depth < 0) {
                    handlerDepth.setInt(handler, 0); // unter 0 haette BetterPortals die naechste Transaktion nicht gepuffert
                }
                return isMarker(msg, END); // TE ohne TS: verschlucken
            }
            long now = System.nanoTime();
            long since;
            synchronized (BUFFERING) {
                Long first = BUFFERING.get(handler);
                if (first == null) {
                    BUFFERING.put(handler, now);
                    first = now;
                }
                since = first;
            }
            if (now - since >= bufferNanos) {
                @SuppressWarnings("unchecked")
                List<Object> held = (List<Object>) handlerQueue.get(handler);
                Object[] all = held.toArray();
                held.clear();
                handlerDepth.setInt(handler, 0);
                synchronized (BUFFERING) {
                    BUFFERING.remove(handler);
                }
                log("BetterPortals: Das Netz hielt {} Pakete einer Transaktion {} s lang zurueck - freigegeben.",
                        all.length, TimeUnit.NANOSECONDS.toSeconds(now - since));
                for (Object m : all) {
                    ReferenceCountUtil.release(m); // wie BetterPortals: beim Zurueckhalten +1, hier -1
                    ctx.fireChannelRead(m);
                }
                return isMarker(msg, END);
            }
            if (msg instanceof SPacketKeepAlive) {
                ctx.fireChannelRead(msg); // Keep-Alive sofort, die Antwort braucht keine Welt
                return true;
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken = true;
            LOG.warn("BetterPortals: Netz-Schutz fuer Transaktionen ausgeschaltet.", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ Hilfen

    static boolean isMarker(Object msg, String channel) {
        return msg instanceof SPacketCustomPayload && channel.equals(((SPacketCustomPayload) msg).getChannelName());
    }

    /**
     * Verbindung zum Server noch offen? Nur ein Kanal, der sicher zu ist, zaehlt als getrennt;
     * ohne Minecraft, Spieler oder Verbindung (Tests, Uebergaenge) gilt sie als offen.
     */
    static boolean connected() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NetHandlerPlayClient connection = mc == null ? null : mc.getConnection();
            if (connection == null || connection.getNetworkManager() == null) {
                return true;
            }
            return connection.getNetworkManager().isChannelOpen();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    static Integer getCounter() {
        try {
            return counterField().getInt(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    static void setCounter(int value) {
        try {
            counterField().setInt(null, value);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("BetterPortals: Transaktionszaehler nicht erreichbar.", e);
        }
    }

    private static Field counterField() throws ReflectiveOperationException {
        Field field = counter;
        if (field == null) {
            field = Class.forName(TRANSACTION, false, BetterPortalsTransaction.class.getClassLoader())
                    .getDeclaredField("inTransaction");
            field.setAccessible(true);
            counter = field;
        }
        return field;
    }

    private static void log(String message, Object... args) {
        if (logs < MAX_LOGS) {
            logs++;
            LOG.warn(message, args);
        }
    }
}
