package net.milchmann77.milifi.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

import javax.net.ssl.SSLException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;

/**
 * Kurse fuer alle Krypto-Muenzen - nur auf dem Client, ein einziger
 * Hintergrund-Thread.
 *
 * Quellen, in dieser Reihenfolge:
 *   1. Binance, Handelspaar in Euro (z.B. BTCEUR). Am schnellsten, gibt es
 *      aber nur fuer einen Teil der Muenzen.
 *   2. Bitpanda. Ein einziger Abruf liefert Euro-Kurse fuer alle Muenzen der
 *      Liste - die Liste stammt von dort.
 *   3. Binance, Handelspaar in USDT (z.B. ABCUSDT), ueber den Euro-Kurs von
 *      USDT umgerechnet. Springt ein, wenn Bitpanda nicht erreichbar ist.
 * Genommen wird die erste Quelle mit aktuellem Kurs. Hat keine einen, zeigt
 * der Tooltip den neuesten vorhandenen und dazu, von wann er ist.
 *
 * Abgefragt wird nur, wenn jemand hinsieht: beim Start einmal beide Quellen,
 * damit das Log zeigt, was wo verfuegbar ist. Danach erst wieder, sobald ein
 * Tooltip mit gedrueckter Umschalttaste einen Kurs zeigt - und dann noch
 * fuenf Minuten lang. Wer die Muenzen nie ansieht, verursacht keinen Verkehr.
 *   - Binance: nur die Muenzen, die in der letzten Minute angesehen wurden,
 *     im Abstand aus der Config (Standard 3 s). Welche Handelspaare es gibt,
 *     klaert eine Vollabfrage beim Start und danach alle 30 Minuten. Sie
 *     nimmt die 24-Stunden-Statistik und nur Paare, auf denen in dieser Zeit
 *     rege gehandelt wurde: eingestellte Paare fuehrt Binance weiter - mit dem
 *     letzten Kurs vor der Einstellung, der Monate alt sein kann - und bei
 *     kaum gehandelten Paaren ist der letzte Kurs womoeglich Stunden alt.
 *     Solche Muenzen bekommen ihren Kurs von Bitpanda.
 *   - Bitpanda: alle Muenzen auf einmal, hoechstens alle 30 Sekunden.
 *
 * Gleiches Kuerzel heisst nicht gleiche Muenze: Weicht ein Binance-Kurs um
 * mehr als die Haelfte vom Bitpanda-Kurs ab, ist bei Binance vermutlich eine
 * andere Muenze mit demselben Kuerzel gemeint. Fuer diese Muenze gilt dann bis
 * zum Neustart nur noch Bitpanda.
 *
 * Stoerungen (z.B. kein Internet) meldet jede Quelle einmal und schweigt dann,
 * bis sich die Ursache aendert oder es wieder klappt. Der Abstand zwischen
 * zwei Versuchen verdoppelt sich dabei bis hoechstens fuenf Minuten.
 */
public final class CryptoPriceService {

    private static final Logger LOG = LogManager.getLogger("milifi");

    public static final String SOURCE_BINANCE = "Binance";
    public static final String SOURCE_BINANCE_USDT = "Binance (USDT)";
    public static final String SOURCE_BITPANDA = "Bitpanda";

    private static final String BINANCE_URL = "https://api.binance.com/api/v3/ticker/price";
    private static final String BINANCE_24H_URL = "https://api.binance.com/api/v3/ticker/24hr?type=MINI";
    private static final String BITPANDA_URL = "https://api.bitpanda.com/v1/ticker";

    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_RESPONSE_CHARS = 8 * 1024 * 1024;

    /** Takt, in dem der Hintergrund-Thread nachsieht, ob etwas faellig ist. */
    private static final long TICK_MS = 250L;
    private static final int MIN_INTERVAL_MS = 1000;
    private static final long BITPANDA_MIN_INTERVAL_MS = 30L * 1000L;
    private static final long DISCOVERY_INTERVAL_MS = 30L * 60L * 1000L;

    /** So lange nach dem letzten Blick auf einen Kurs wird weiter abgefragt. */
    private static final long ACTIVE_MS = 5L * 60L * 1000L;
    /** So lange gilt eine Muenze als angesehen und wird bei Binance einzeln abgefragt. */
    private static final long WATCHED_MS = 60L * 1000L;
    /** Hoechstens so viele Muenzen pro Binance-Abfrage (Umschalttaste + Maus uebers Inventar). */
    private static final int MAX_WATCHED = 50;

    /** Bis zu diesem Alter gilt ein Kurs als aktuell. */
    private static final long BINANCE_FRESH_MS = 60L * 1000L;
    private static final long BITPANDA_FRESH_MS = 5L * 60L * 1000L;

    /** Weniger Abschluesse in 24 Stunden: Paar gilt als tot oder zu duenn gehandelt. */
    private static final long MIN_TRADES_24H = 100L;

    /** Ab diesem Faktor zwischen Binance und Bitpanda: vermutlich andere Muenze. */
    private static final double MAX_DEVIATION = 1.5D;

    /** Nach dem Aufwachen so lange "wird geladen" statt "kein Kurs" anzeigen. */
    private static final long WAKE_GRACE_MS = 5000L;

    private static final long MAX_BACKOFF_MS = 5L * 60L * 1000L;
    private static final int MAX_BACKOFF_SHIFT = 16;

    /** Ein Euro-Kurs mit Quelle und Zeitpunkt. Unveraenderlich. */
    public static final class Quote {

        /** Preis einer Muenze in Euro. */
        public final double eur;

        /** Quelle, so wie sie im Tooltip stehen soll. */
        public final String source;

        /** Zeitpunkt der Abfrage (System.currentTimeMillis). */
        public final long time;

        Quote(double eur, String source, long time) {
            this.eur = eur;
            this.source = source;
            this.time = time;
        }

        public long ageMillis() {
            return Math.max(0L, System.currentTimeMillis() - time);
        }
    }

    /** Handelspaar einer Muenze bei Binance. */
    private static final class Pair {

        final String coin;
        final String symbol;

        /** EURxxx statt xxxEUR: der Kurs sagt, wie viele Muenzen es fuer einen Euro gibt. */
        final boolean inverted;

        /** xxxUSDT: wird ueber EURUSDT in Euro umgerechnet. */
        final boolean viaUsdt;

        Pair(String coin, String symbol, boolean inverted, boolean viaUsdt) {
            this.coin = coin;
            this.symbol = symbol;
            this.inverted = inverted;
            this.viaUsdt = viaUsdt;
        }
    }

    /** Erreichbarkeit einer Quelle. Ausser "tried" nur im Abfrage-Thread benutzt. */
    private static final class Source {

        final String name;
        final String host;
        int failures = 0;
        long nextAttemptAt = 0L;
        String reportedCause = null;

        /** Wurde seit dem Start mindestens einmal gefragt (egal mit welchem Ergebnis)? */
        volatile boolean tried = false;

        Source(String name, String host) {
            this.name = name;
            this.host = host;
        }

        boolean isDue(long now) {
            return now >= nextAttemptAt;
        }

        void succeeded(long now, long interval) {
            tried = true;
            if (failures > 0) {
                LOG.info("Kursabfrage bei {} wieder erreichbar (nach {} Fehlversuchen).",
                        name, Integer.valueOf(failures));
            }
            failures = 0;
            reportedCause = null;
            nextAttemptAt = now + interval;
        }

        void failed(long now, long interval, String cause) {
            tried = true;
            failures++;
            // 1x, 2x, 4x, 8x ... das normale Intervall, gedeckelt auf MAX_BACKOFF_MS.
            int shift = Math.min(failures - 1, MAX_BACKOFF_SHIFT);
            long wait = Math.min(MAX_BACKOFF_MS, interval << shift);
            nextAttemptAt = now + wait;
            if (!cause.equals(reportedCause)) {
                LOG.warn("Kursabfrage bei {} nicht moeglich: {}. Weitere Meldungen dazu werden "
                                + "unterdrueckt, naechster Versuch in {} s.",
                        name, cause, Long.valueOf(Math.max(1L, wait / 1000L)));
                reportedCause = cause;
            }
        }
    }

    /** HTTP-Antwort mit anderem Status als 200. */
    private static final class HttpStatusException extends IOException {

        private static final long serialVersionUID = 1L;

        final int code;

        HttpStatusException(String host, int code) {
            super(host + " antwortete mit HTTP " + code);
            this.code = code;
        }
    }

    /** Alle Muenzen der Liste, z.B. "BTC". */
    private static final Set<String> COINS =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Map<String, Quote> QUOTES_BINANCE_EUR = new ConcurrentHashMap<String, Quote>();
    private static final Map<String, Quote> QUOTES_BINANCE_USDT = new ConcurrentHashMap<String, Quote>();
    private static final Map<String, Quote> QUOTES_BITPANDA = new ConcurrentHashMap<String, Quote>();

    /** Muenze -> Zeitpunkt, zu dem ihr Kurs zuletzt angezeigt werden sollte. */
    private static final Map<String, Long> WATCHED = new ConcurrentHashMap<String, Long>();

    /** Muenzen, deren Binance-Kurs nicht zu Bitpanda passt. */
    private static final Set<String> MISMATCH =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Source BINANCE = new Source("Binance", "api.binance.com");
    private static final Source BITPANDA = new Source("Bitpanda", "api.bitpanda.com");

    // --- Nur im Abfrage-Thread ---
    /** Muenze -> Handelspaar bei Binance. null = muss (neu) ermittelt werden. */
    private static Map<String, Pair> pairs = null;
    private static long lastDiscovery = 0L;
    private static boolean binanceReported = false;
    private static boolean bitpandaReported = false;

    private static ScheduledExecutorService scheduler;
    private static volatile boolean running = false;
    private static volatile boolean warmup = false;
    private static volatile long intervalMs = 3000L;
    private static volatile long bitpandaIntervalMs = BITPANDA_MIN_INTERVAL_MS;
    private static volatile long lastWatch = 0L;
    private static volatile long wokeAt = 0L;

    private CryptoPriceService() {
    }

    // ------------------------------------------------------------------
    // Oeffentliche Schnittstelle
    // ------------------------------------------------------------------

    /** Nimmt eine Muenze in die Abfrage auf. Wird im ItemCrypto-Konstruktor aufgerufen. */
    public static void register(String coin) {
        COINS.add(coin.toUpperCase(Locale.ROOT));
    }

    /**
     * Bester vorhandener Euro-Kurs einer Muenze, oder null. Jeder Aufruf zaehlt
     * als "jemand sieht hin" und haelt die Abfrage fuer diese Muenze in Gang -
     * deshalb nur aufrufen, wenn der Kurs wirklich angezeigt wird.
     */
    public static Quote quote(String coin) {
        String key = coin.toUpperCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (now - lastWatch > ACTIVE_MS) {
            wokeAt = now;
        }
        lastWatch = now;
        WATCHED.put(key, Long.valueOf(now));

        Quote direct = QUOTES_BINANCE_EUR.get(key);
        Quote bitpanda = QUOTES_BITPANDA.get(key);
        Quote viaUsdt = QUOTES_BINANCE_USDT.get(key);

        if (isFresh(direct, BINANCE_FRESH_MS, now)) {
            return direct;
        }
        if (isFresh(bitpanda, BITPANDA_FRESH_MS, now)) {
            return bitpanda;
        }
        if (isFresh(viaUsdt, BINANCE_FRESH_MS, now)) {
            return viaUsdt;
        }
        return newest(newest(direct, bitpanda), viaUsdt);
    }

    /**
     * true, solange noch nicht jede Quelle einmal gefragt wurde oder die
     * Abfrage gerade erst wieder anlaeuft. Fuer den Tooltip: "wird geladen"
     * statt "kein Kurs verfuegbar".
     */
    public static boolean isLoading() {
        if (!running) {
            return false;
        }
        if (!BINANCE.tried || !BITPANDA.tried) {
            return true;
        }
        return System.currentTimeMillis() - wokeAt < WAKE_GRACE_MS;
    }

    /** Nur clientseitig aufrufen (ClientProxy.init). */
    public static synchronized void start() {
        if (scheduler != null) {
            return;
        }
        if (COINS.isEmpty()) {
            LOG.info("Keine Krypto-Muenzen angemeldet - die Kursabfrage bleibt aus.");
            return;
        }

        intervalMs = Math.max(MIN_INTERVAL_MS, Milchmann77ConfigHandler.priceUpdateInterval);
        bitpandaIntervalMs = Math.max(intervalMs, BITPANDA_MIN_INTERVAL_MS);
        warmup = true;
        running = true;

        scheduler = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "Milifi Crypto Prices");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            }
        });

        // scheduleWithFixedDelay: eine langsame Antwort staut keine Abfragen auf.
        // Wann welche Quelle wieder dran ist, entscheidet tick() selbst.
        scheduler.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                tick();
            }
        }, 0L, TICK_MS, TimeUnit.MILLISECONDS);

        LOG.info("Kursabfrage fuer {} Muenzen bereit. Abgefragt wird nur, solange jemand Kurse "
                        + "ansieht: Binance alle {} ms, Bitpanda alle {} s.",
                Integer.valueOf(COINS.size()), Long.valueOf(intervalMs),
                Long.valueOf(bitpandaIntervalMs / 1000L));
    }

    public static synchronized void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    /** Nur noch fuer aelteren Code: meldet ein Handelspaar wie "BTCEUR" an. */
    @Deprecated
    public static void watch(String pair) {
        String coin = coinOfPair(pair);
        if (coin != null) {
            register(coin);
        }
    }

    /** Nur noch fuer aelteren Code: Kurs eines Handelspaars wie "BTCEUR" oder "EURUSDT". */
    @Deprecated
    public static Float getPrice(String pair) {
        String p = pair.toUpperCase(Locale.ROOT);
        String coin = coinOfPair(p);
        Quote quote = coin == null ? null : quote(coin);
        if (quote == null) {
            return null;
        }
        boolean inverted = p.startsWith("EUR") && !p.endsWith("EUR");
        return Float.valueOf((float) (inverted ? 1.0D / quote.eur : quote.eur));
    }

    // ------------------------------------------------------------------
    // Abfrage-Thread
    // ------------------------------------------------------------------

    private static void tick() {
        try {
            long now = System.currentTimeMillis();
            if (!warmup && now - lastWatch >= ACTIVE_MS) {
                return;     // niemand sieht hin
            }
            if (BINANCE.isDue(now)) {
                runBinance(now);
            }
            if (BITPANDA.isDue(now)) {
                runBitpanda(now);
            }
            if (warmup && BINANCE.tried && BITPANDA.tried) {
                warmup = false;
            }
        } catch (Throwable t) {
            // Darf den Scheduler nie beenden, sonst stehen die Kurse bis zum Neustart.
            LOG.error("Unerwarteter Fehler in der Kursabfrage", t);
        }
    }

    private static void runBinance(long now) {
        try {
            if (pairs == null || now - lastDiscovery >= DISCOVERY_INTERVAL_MS) {
                discover();
            } else {
                pollWatched(now);
            }
            BINANCE.succeeded(now, intervalMs);
        } catch (Throwable t) {
            // Bewusst Throwable: auch eine RuntimeException (z.B. kaputtes JSON)
            // soll nur als Stoerung dieser Quelle zaehlen.
            BINANCE.failed(now, intervalMs, describe(t, BINANCE.host));
        }
    }

    /** Vollabfrage: welche Handelspaare werden gehandelt, und gleich alle Kurse dazu. */
    private static void discover() throws IOException {
        Map<String, Double> all = parseBinanceActive(request(BINANCE_24H_URL));
        if (all.isEmpty()) {
            throw new IOException("Binance lieferte eine leere Kursliste");
        }
        long at = System.currentTimeMillis();

        Double usdtPerEur = all.get("EURUSDT");
        Map<String, Pair> found = new HashMap<String, Pair>();
        int direct = 0;
        int viaUsdt = 0;
        for (String coin : COINS) {
            if (MISMATCH.contains(coin)) {
                continue;
            }
            Pair pair;
            if (all.containsKey(coin + "EUR")) {
                pair = new Pair(coin, coin + "EUR", false, false);
            } else if (all.containsKey("EUR" + coin)) {
                pair = new Pair(coin, "EUR" + coin, true, false);
            } else if (usdtPerEur != null && all.containsKey(coin + "USDT")) {
                pair = new Pair(coin, coin + "USDT", false, true);
            } else {
                continue;
            }
            found.put(coin, pair);
            if (pair.viaUsdt) {
                viaUsdt++;
            } else {
                direct++;
            }
            store(pair, all.get(pair.symbol), usdtPerEur, at);
        }

        pairs = found;
        lastDiscovery = at;
        checkIdentity(found.keySet());

        if (!binanceReported) {
            binanceReported = true;
            LOG.info("Krypto-Kurse bei Binance: {} Muenzen direkt in Euro, {} ueber USDT, {} gar nicht.",
                    Integer.valueOf(direct), Integer.valueOf(viaUsdt),
                    Integer.valueOf(COINS.size() - direct - viaUsdt));
        }
    }

    /** Laufende Abfrage: nur die Muenzen, die gerade jemand ansieht. */
    private static void pollWatched(long now) throws IOException {
        List<Pair> wanted = new ArrayList<Pair>();
        boolean needUsdt = false;
        for (String coin : watchedCoins(now)) {
            Pair pair = pairs.get(coin);
            if (pair == null || MISMATCH.contains(coin)) {
                continue;
            }
            // Ueber USDT nur, solange Bitpanda fuer diese Muenze nichts Aktuelles hat.
            if (pair.viaUsdt && isFresh(QUOTES_BITPANDA.get(coin), BITPANDA_FRESH_MS, now)) {
                continue;
            }
            wanted.add(pair);
            needUsdt |= pair.viaUsdt;
        }
        if (wanted.isEmpty()) {
            return;
        }

        List<String> symbols = new ArrayList<String>();
        for (Pair pair : wanted) {
            symbols.add(pair.symbol);
        }
        if (needUsdt && !symbols.contains("EURUSDT")) {
            symbols.add("EURUSDT");
        }

        Map<String, Double> prices;
        try {
            prices = parseBinance(request(BINANCE_URL + "?symbols=" + encodeSymbols(symbols)));
        } catch (HttpStatusException e) {
            if (e.code == 400) {
                // Binance kennt eines der Paare nicht (mehr), vermutlich eingestellt.
                // Beim naechsten Versuch die Liste komplett neu ermitteln.
                pairs = null;
                throw new IOException("Binance kennt eines der Handelspaare nicht mehr - "
                        + "die Liste wird neu ermittelt");
            }
            throw e;
        }
        long at = System.currentTimeMillis();

        Double usdtPerEur = prices.get("EURUSDT");
        List<String> updated = new ArrayList<String>();
        for (Pair pair : wanted) {
            if (store(pair, prices.get(pair.symbol), usdtPerEur, at)) {
                updated.add(pair.coin);
            }
        }
        checkIdentity(updated);
    }

    private static boolean store(Pair pair, Double price, Double usdtPerEur, long at) {
        if (price == null || !(price.doubleValue() > 0.0D) || price.isInfinite()) {
            return false;
        }
        if (pair.viaUsdt) {
            if (usdtPerEur == null || !(usdtPerEur.doubleValue() > 0.0D)) {
                return false;
            }
            // USDT pro Muenze / USDT pro Euro = Euro pro Muenze
            QUOTES_BINANCE_USDT.put(pair.coin, new Quote(
                    price.doubleValue() / usdtPerEur.doubleValue(), SOURCE_BINANCE_USDT, at));
        } else {
            double eur = pair.inverted ? 1.0D / price.doubleValue() : price.doubleValue();
            QUOTES_BINANCE_EUR.put(pair.coin, new Quote(eur, SOURCE_BINANCE, at));
        }
        return true;
    }

    private static void runBitpanda(long now) {
        try {
            JsonElement root = new JsonParser().parse(request(BITPANDA_URL));
            if (!root.isJsonObject()) {
                throw new IOException("Unerwartete Antwort von Bitpanda (kein JSON-Objekt)");
            }
            JsonObject all = root.getAsJsonObject();
            long at = System.currentTimeMillis();

            List<String> updated = new ArrayList<String>();
            for (String coin : COINS) {
                JsonElement entry = all.get(coin);
                if (entry == null || !entry.isJsonObject()) {
                    continue;
                }
                JsonElement eur = entry.getAsJsonObject().get("EUR");
                if (eur == null || !eur.isJsonPrimitive()) {
                    continue;
                }
                try {
                    double value = Double.parseDouble(eur.getAsString());
                    if (value > 0.0D && !Double.isInfinite(value)) {
                        QUOTES_BITPANDA.put(coin, new Quote(value, SOURCE_BITPANDA, at));
                        updated.add(coin);
                    }
                } catch (NumberFormatException ignored) {
                    // Ein unbrauchbarer Kurs darf die anderen nicht verhindern.
                }
            }
            if (updated.isEmpty()) {
                throw new IOException("Bitpanda lieferte keinen einzigen passenden Euro-Kurs");
            }
            checkIdentity(updated);

            if (!bitpandaReported) {
                bitpandaReported = true;
                LOG.info("Krypto-Kurse bei Bitpanda: {} von {} Muenzen.",
                        Integer.valueOf(updated.size()), Integer.valueOf(COINS.size()));
            }
            BITPANDA.succeeded(now, bitpandaIntervalMs);
        } catch (Throwable t) {
            BITPANDA.failed(now, bitpandaIntervalMs, describe(t, BITPANDA.host));
        }
    }

    /**
     * Vergleicht Binance mit Bitpanda. Liegen beide weit auseinander, ist bei
     * Binance vermutlich eine andere Muenze mit gleichem Kuerzel gemeint - die
     * Muenze stammt aus der Bitpanda-Liste, also gilt Bitpanda.
     */
    private static void checkIdentity(Collection<String> coins) {
        List<String> rejected = null;
        for (String coin : coins) {
            if (MISMATCH.contains(coin)) {
                continue;
            }
            Quote bitpanda = QUOTES_BITPANDA.get(coin);
            Quote binance = QUOTES_BINANCE_EUR.get(coin);
            if (binance == null) {
                binance = QUOTES_BINANCE_USDT.get(coin);
            }
            if (bitpanda == null || binance == null
                    || Math.abs(bitpanda.time - binance.time) > BITPANDA_FRESH_MS) {
                continue;
            }
            double ratio = binance.eur > bitpanda.eur
                    ? binance.eur / bitpanda.eur
                    : bitpanda.eur / binance.eur;
            if (ratio > MAX_DEVIATION) {
                MISMATCH.add(coin);
                QUOTES_BINANCE_EUR.remove(coin);
                QUOTES_BINANCE_USDT.remove(coin);
                if (rejected == null) {
                    rejected = new ArrayList<String>();
                }
                rejected.add(coin);
            }
        }
        if (rejected != null) {
            Collections.sort(rejected);
            LOG.info("Binance-Kurs weicht um mehr als die Haelfte von Bitpanda ab, vermutlich eine "
                    + "andere Muenze mit gleichem Kuerzel. Bis zum Neustart gilt dafuer nur Bitpanda: {}",
                    String.join(", ", rejected));
        }
    }

    /** Die zuletzt angesehenen Muenzen, neueste zuerst. Raeumt alte Eintraege weg. */
    private static List<String> watchedCoins(long now) {
        List<Map.Entry<String, Long>> recent = new ArrayList<Map.Entry<String, Long>>();
        Iterator<Map.Entry<String, Long>> it = WATCHED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            if (now - entry.getValue().longValue() > WATCHED_MS) {
                it.remove();
            } else {
                recent.add(entry);
            }
        }
        Collections.sort(recent, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return b.getValue().compareTo(a.getValue());
            }
        });
        List<String> coins = new ArrayList<String>();
        for (int i = 0; i < recent.size() && i < MAX_WATCHED; i++) {
            coins.add(recent.get(i).getKey());
        }
        return coins;
    }

    // ------------------------------------------------------------------
    // Hilfsfunktionen
    // ------------------------------------------------------------------

    private static boolean isFresh(Quote quote, long maxAge, long now) {
        return quote != null && now - quote.time <= maxAge;
    }

    private static Quote newest(Quote a, Quote b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return b.time > a.time ? b : a;
    }

    private static String coinOfPair(String pair) {
        String p = pair.toUpperCase(Locale.ROOT);
        if (p.length() > 3 && p.endsWith("EUR")) {
            return p.substring(0, p.length() - 3);
        }
        if (p.length() > 3 && p.startsWith("EUR")) {
            return p.substring(3);
        }
        return null;
    }

    private static Map<String, Double> parseBinance(String json) throws IOException {
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonArray()) {
            throw new IOException("Unerwartete Antwort von Binance (kein JSON-Array)");
        }
        Map<String, Double> prices = new HashMap<String, Double>();
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            JsonElement symbol = entry.get("symbol");
            JsonElement price = entry.get("price");
            if (symbol == null || price == null || !symbol.isJsonPrimitive() || !price.isJsonPrimitive()) {
                continue;
            }
            try {
                prices.put(symbol.getAsString().toUpperCase(Locale.ROOT),
                        Double.valueOf(price.getAsString()));
            } catch (NumberFormatException ignored) {
                // Einzelner unbrauchbarer Kurs darf den Rest nicht verhindern.
            }
        }
        return prices;
    }

    /**
     * 24-Stunden-Statistik aller Handelspaare. Behalten werden nur Paare mit
     * mindestens MIN_TRADES_24H Abschluessen in dieser Zeit, und zwar mit ihrem
     * letzten Kurs. Fehlt die Angabe, wird das Paar behalten.
     */
    private static Map<String, Double> parseBinanceActive(String json) throws IOException {
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonArray()) {
            throw new IOException("Unerwartete Antwort von Binance (kein JSON-Array)");
        }
        Map<String, Double> prices = new HashMap<String, Double>();
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            JsonElement symbol = entry.get("symbol");
            JsonElement price = entry.get("lastPrice");
            JsonElement trades = entry.get("count");
            if (symbol == null || price == null || !symbol.isJsonPrimitive() || !price.isJsonPrimitive()) {
                continue;
            }
            try {
                if (trades != null && trades.isJsonPrimitive() && trades.getAsLong() < MIN_TRADES_24H) {
                    continue;   // eingestellt oder kaum gehandelt
                }
                prices.put(symbol.getAsString().toUpperCase(Locale.ROOT),
                        Double.valueOf(price.getAsString()));
            } catch (NumberFormatException ignored) {
                // Einzelner unbrauchbarer Eintrag darf den Rest nicht verhindern.
            }
        }
        return prices;
    }

    /** Uebersetzt die ueblichen Netzwerkfehler in einen kurzen, lesbaren Grund. */
    private static String describe(Throwable t, String host) {
        String msg = t.getMessage();
        if (t instanceof UnknownHostException) {
            return host + " ist nicht aufloesbar (keine Internetverbindung?)";
        }
        if (t instanceof SocketTimeoutException) {
            return "Zeitueberschreitung bei " + host;
        }
        if (t instanceof ConnectException) {
            return "Verbindung zu " + host + " abgelehnt";
        }
        if (t instanceof NoRouteToHostException) {
            return "Keine Route zu " + host;
        }
        if (t instanceof SSLException) {
            return "Verschluesselte Verbindung zu " + host + " gescheitert"
                    + (msg == null ? "" : " (" + msg + ")");
        }
        if (t instanceof SocketException) {
            return "Netzwerkfehler bei " + host + (msg == null ? "" : " (" + msg + ")");
        }
        if ((t instanceof HttpStatusException || t.getClass() == IOException.class) && msg != null) {
            return msg;
        }
        return t.getClass().getSimpleName() + (msg == null ? "" : ": " + msg);
    }

    private static String request(String spec) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(spec).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent",
                Milchmann77Constants.MODID + "/" + Milchmann77Constants.VERSION);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Accept-Encoding", "gzip");

        boolean complete = false;
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new HttpStatusException(connection.getURL().getHost(), code);
            }

            InputStream body = connection.getInputStream();
            if ("gzip".equalsIgnoreCase(connection.getContentEncoding())) {
                body = new GZIPInputStream(body);
            }
            StringBuilder sb = new StringBuilder();
            BufferedReader in = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
            try {
                char[] buffer = new char[8192];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    sb.append(buffer, 0, n);
                    if (sb.length() > MAX_RESPONSE_CHARS) {
                        throw new IOException("Antwort von " + connection.getURL().getHost()
                                + " unerwartet gross");
                    }
                }
            } finally {
                in.close();
            }
            complete = true;
            return sb.toString();
        } finally {
            // Nach vollstaendig gelesener Antwort bleibt die Verbindung fuer die
            // naechste Abfrage offen (Keep-Alive). Nur nach Fehlern trennen.
            if (!complete) {
                connection.disconnect();
            }
        }
    }

    private static String encodeSymbols(List<String> symbols) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < symbols.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(symbols.get(i)).append('"');
        }
        sb.append(']');
        return URLEncoder.encode(sb.toString(), "UTF-8");
    }
}
