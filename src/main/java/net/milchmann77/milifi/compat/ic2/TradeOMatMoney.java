package net.milchmann77.milifi.compat.ic2;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletData;
import net.milchmann77.milifi.wallet.WalletPayout;

/**
 * Das Geld des Tausch-O-Maten (compat/ic2/TradeOMat) in Muenzen - ohne Welt und Spieler, damit es sich
 * pruefen laesst. Muenzen zaehlen wie in der Geldboerse: je Sorte eine Anzahl, in der Reihenfolge von
 * WalletCoin.
 *
 * Der Automat erzeugt keine Muenzen: Bezahlt wird mit den Muenzen des Kunden, Wechselgeld und Erloes kommen
 * aus den Muenzen in den Kisten neben dem Automaten (exchange). Nur die alte Kasse (bis zum 22.12.2026) - ein
 * Betrag ohne Muenzen - wird noch einmal in Muenzen ausgezahlt (coins), so wenige wie moeglich und ohne die
 * 128-Euro-Muenze von IC2.
 */
public final class TradeOMatMoney {

    /** Hoechster Preis: 99.999.999.999,99 Euro - weit unter Long.MAX_VALUE, auch mit vielen Verkaeufen. */
    public static final long MAX_PRICE = 9999999999999L;

    /** Mehr Muenzen einer Sorte zaehlt exchange nicht - so laeuft keine Rechnung ueber. */
    static final long COUNT_CAP = 100000000000L;

    /**
     * Hoechstens so viele Schritte sucht exchange (wenige Millisekunden); dann gilt das beste Ergebnis bis dahin.
     * Gewoehnliche Kassen brauchen weit weniger.
     */
    static final int BUDGET = 30000;

    /** Hoechstens so viele Sackgassen merkt sich exchange. */
    static final int DEAD_ENDS = 100000;

    /** Die Muenzen unter einem Euro: Alle groesseren sind Vielfache davon (auch die 128er). */
    private static final int CENTS = 100;

    /** Unerreichbar viele Muenzen. */
    private static final long NEVER = Long.MAX_VALUE / 4;

    /** Hoechstens so viele Teilungen in Cent- und Euro-Teil probiert die Schranke der Suche durch. */
    private static final int SPLITS = 16;

    private TradeOMatMoney() {
    }

    /** Addieren ohne Ueberlauf, fuer nicht negative Zahlen - oben ist bei Long.MAX_VALUE Schluss. */
    public static long add(long a, long b) {
        long r = a + b;
        return a > 0 && b > 0 && r < 0 ? Long.MAX_VALUE : r;
    }

    /** Welche Muenzen neu ausgegeben werden: alle, deren Mod geladen ist, ausser der 128-Euro-Muenze. */
    public static boolean[] mintable() {
        boolean[] usable = new boolean[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            usable[coin.ordinal()] = coin != WalletCoin.EURO_128 && coin.item() != null;
        }
        return usable;
    }

    /**
     * So wenige Muenzen wie moeglich fuer genau cents, aus beliebig vielen der erlaubten Sorten - nur fuer die
     * alte Kasse. Leer fuer 0 und weniger; null, wenn es damit nicht aufgeht (es fehlt eine kleine Muenze).
     */
    public static long[] coins(long cents, boolean[] usable) {
        long[] none = new long[WalletCoin.COUNT];
        if (cents <= 0) {
            return none;
        }
        long[] any = new long[WalletCoin.COUNT];
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            any[i] = usable[i] ? Long.MAX_VALUE / 4 : 0;
        }
        return WalletPayout.solve(cents, any);
    }

    /**
     * Ein Betrag geht von einem zum anderen - nur mit Muenzen, die beide haben: Der Zahlende gibt Muenzen, und
     * geht es damit nicht genau auf, gibt der Empfaenger Wechselgeld aus seinen Muenzen zurueck. Je Sorte
     * fliessen Muenzen nur in eine Richtung, und es bewegen sich so wenige wie moeglich (bei Gleichstand weniger
     * 128-Euro-Muenzen). Neue Muenzen entstehen nicht.
     *
     * @param payer  Anzahl je Muenze beim Zahlenden
     * @param payee  Anzahl je Muenze beim Empfaenger
     * @param amount der Betrag in Cent
     * @return je Muenze, wie viele der Zahlende gibt (positiv) oder als Wechselgeld bekommt (negativ) - lauter
     *         Nullen fuer 0 Cent; null, wenn es mit diesen Muenzen nicht aufgeht
     */
    public static long[] exchange(long[] payer, long[] payee, long amount) {
        if (amount < 0 || payer == null || payee == null || payer.length != WalletCoin.COUNT
                || payee.length != WalletCoin.COUNT) {
            return null;
        }
        if (amount == 0) {
            return new long[WalletCoin.COUNT];
        }
        Exchange search = new Exchange(payer, payee);
        if (amount > search.giveReach[0]) {
            return null;
        }
        search.search(0, amount, 0, 0);
        if (search.best == null) {
            return null;
        }
        long[] result = new long[WalletCoin.COUNT];
        for (int k = 0; k < WalletCoin.COUNT; k++) {
            result[search.coin[k]] = search.best[k];
        }
        return result;
    }

    /** Was der Zahlende nach exchange gibt: die positiven Anzahlen. */
    public static long[] given(long[] net) {
        long[] out = new long[WalletCoin.COUNT];
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            out[i] = Math.max(0L, net[i]);
        }
        return out;
    }

    /** Was der Zahlende nach exchange zurueckbekommt: die negativen Anzahlen, positiv gezaehlt. */
    public static long[] returned(long[] net) {
        long[] out = new long[WalletCoin.COUNT];
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            out[i] = Math.max(0L, -net[i]);
        }
        return out;
    }

    /** counts nach exchange beim Zahlenden: weniger, was er gab, mehr, was er zurueckbekam. */
    public static long[] afterPaying(long[] counts, long[] net) {
        long[] out = counts.clone();
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            out[i] = net[i] >= 0 ? out[i] - net[i] : add(out[i], -net[i]);
        }
        return out;
    }

    /** counts nach exchange beim Empfaenger: mehr, was er bekam, weniger, was er als Wechselgeld gab. */
    public static long[] afterReceiving(long[] counts, long[] net) {
        long[] negated = new long[WalletCoin.COUNT];
        for (int i = 0; i < WalletCoin.COUNT; i++) {
            negated[i] = -net[i];
        }
        return afterPaying(counts, negated);
    }

    /**
     * Hoechstens maxPieces Muenzen aus plan, die groessten zuerst - fuer das Leeren der Kasse, damit nicht
     * mehr herauskommt, als ins Inventar passt.
     */
    public static long[] limit(long[] plan, long maxPieces) {
        long[] out = new long[WalletCoin.COUNT];
        long left = maxPieces;
        for (int i = WalletCoin.COUNT - 1; i >= 0 && left > 0; i--) {
            long n = Math.min(plan[i], left);
            out[i] = n;
            left -= n;
        }
        return out;
    }

    /** Der Wert der Muenzen in Cent. */
    public static long total(long[] counts) {
        return WalletData.total(counts);
    }

    /** Wie viele Muenzen es sind. */
    public static long pieces(long[] counts) {
        return WalletData.pieces(counts);
    }

    /**
     * Die Suche zu exchange: von der groessten Muenze abwaerts je Sorte eine Anzahl mit Vorzeichen (positiv
     * gibt der Zahlende, negativ der Empfaenger), erst die, die dem Rest am naechsten kommen. Was die kleineren
     * Sorten hoechstens noch ausgleichen koennen (in beide Richtungen) und ihr groesster gemeinsamer Teiler
     * schneiden aus, was nicht mehr aufgehen kann; die Zahl der Muenzen, die mindestens noch dazukommt, alles,
     * was den besten Weg nicht mehr schlaegt. Die Cent-Stellen des Rests koennen nur die Cent-Muenzen
     * bezahlen - wie viele es dafuer mindestens braucht (fewest), steht vorab fest; braucht es dort viele (es
     * gibt nur 1-Cent-Muenzen) oder geht es gar nicht, faellt das schon bei den grossen Muenzen auf.
     */
    private static final class Exchange {
        final int n = WalletCoin.COUNT;
        final long[] value = new long[n];      // Wert je Stufe, absteigend
        final long[] give = new long[n];       // so viele kann der Zahlende geben
        final long[] back = new long[n];       // so viele kann der Empfaenger zurueckgeben
        final boolean[] odd = new boolean[n];  // die 128-Euro-Muenze
        final int[] coin = new int[n];         // Stufe -> Platz in WalletCoin
        final long[] giveReach = new long[n + 1];
        final long[] backReach = new long[n + 1];
        final long[] gcd = new long[n + 1];
        final long[] use = new long[n];
        final Set<State> deadEnds = new HashSet<State>();
        /** Je Cent-Rest (0 bis 99): so viele Cent-Muenzen braucht es mindestens; NEVER, wenn es nicht geht. */
        final long[] fewest = new long[CENTS];
        /** Erste Stufe der Cent-Muenzen; 0, wenn eine groessere kein Vielfaches von CENTS ist. */
        final int small;
        /** Groesster gemeinsamer Teiler der grossen Muenzen ab Stufe k, die es gibt (0: keine mehr). */
        final long[] bigGcd = new long[n + 1];
        /** Die groesste Muenze ab Stufe k, die der Zahlende hat bzw. der Empfaenger (0: keine mehr). */
        final long[] topGive = new long[n + 1];
        final long[] topBack = new long[n + 1];
        /** Dasselbe nur unter den grossen Muenzen, ab Stufe k bis vor die Cent-Muenzen. */
        final long[] bigTopGive = new long[n + 1];
        final long[] bigTopBack = new long[n + 1];
        long[] best;
        long bestCoins = Long.MAX_VALUE;
        long bestOdd = Long.MAX_VALUE;
        int steps;

        Exchange(long[] payer, long[] payee) {
            WalletCoin[] coins = WalletCoin.values();
            for (int k = 0; k < n; k++) {
                WalletCoin c = coins[n - 1 - k];   // WalletCoin ist aufsteigend sortiert
                coin[k] = c.ordinal();
                value[k] = c.cents();
                give[k] = Math.min(COUNT_CAP, Math.max(0L, payer[c.ordinal()]));
                back[k] = Math.min(COUNT_CAP, Math.max(0L, payee[c.ordinal()]));
                odd[k] = c == WalletCoin.EURO_128;
            }
            for (int k = n - 1; k >= 0; k--) {
                giveReach[k] = giveReach[k + 1] + give[k] * value[k];
                backReach[k] = backReach[k + 1] + back[k] * value[k];
                gcd[k] = give[k] > 0 || back[k] > 0 ? gcd(gcd[k + 1], value[k]) : gcd[k + 1];
            }
            int first = 0;
            while (first < n && value[first] >= CENTS) {
                first++;
            }
            boolean multiples = true;
            for (int k = 0; k < first; k++) {
                multiples &= value[k] % CENTS == 0;
            }
            small = multiples ? first : 0;
            for (int k = small - 1; k >= 0; k--) {
                bigGcd[k] = give[k] > 0 || back[k] > 0 ? gcd(bigGcd[k + 1], value[k]) : bigGcd[k + 1];
            }
            for (int k = n - 1; k >= 0; k--) {
                topGive[k] = give[k] > 0 ? value[k] : topGive[k + 1];
                topBack[k] = back[k] > 0 ? value[k] : topBack[k + 1];
            }
            for (int k = small - 1; k >= 0; k--) {
                bigTopGive[k] = give[k] > 0 ? value[k] : bigTopGive[k + 1];
                bigTopBack[k] = back[k] > 0 ? value[k] : bigTopBack[k + 1];
            }
            Arrays.fill(fewest, NEVER);
            fewest[0] = 0;
            for (int k = small; k < n && small > 0; k++) {
                if (give[k] == 0 && back[k] == 0) {
                    continue;
                }
                int v = (int) (value[k] % CENTS);
                long cycle = CENTS / gcd(v, CENTS);   // mehr Muenzen als ein Umlauf aendern den Cent-Rest nicht
                long lo = Math.max(-back[k], -cycle);
                long hi = Math.min(give[k], cycle);
                long[] next = fewest.clone();
                for (int r = 0; r < CENTS; r++) {
                    if (fewest[r] >= NEVER) {
                        continue;
                    }
                    for (long c = lo; c <= hi; c++) {
                        int to = (int) Math.floorMod(r + c * v, (long) CENTS);
                        next[to] = Math.min(next[to], fewest[r] + Math.abs(c));
                    }
                }
                System.arraycopy(next, 0, fewest, 0, CENTS);
            }
        }

        /**
         * So viele Muenzen kommen ab Stufe k mindestens noch dazu, damit rest aufgeht; NEVER, wenn es nicht gehen
         * kann. Vor den Cent-Muenzen wird rest geteilt: Den Cent-Teil t tragen die Cent-Muenzen (hoechstens so
         * viel, wie sie geben bzw. zurueckgeben koennen), den Rest die grossen - den muss ihr groesster
         * gemeinsamer Teiler g teilen, t liegt also auf rest modulo g. Je moeglichem t die Cent-Muenzen, die es
         * mindestens braucht, plus die grossen; davon das kleinste. Gibt es sehr viele t, zaehlen nur die
         * Cent-Stellen.
         */
        long lowerBound(int k, long rest) {
            if (k >= n) {
                return rest == 0 ? 0 : NEVER;
            }
            long plain = need(rest, topGive[k], topBack[k]);
            if (k >= small || plain >= NEVER) {
                return plain;
            }
            long cents = fewest[(int) Math.floorMod(rest, (long) CENTS)];
            long low = -backReach[small];
            long high = giveReach[small];
            long g = bigGcd[k];
            long t = g == 0 ? rest : low + Math.floorMod(rest - low, g);
            if (cents >= NEVER || t < low || t > high) {
                return NEVER;
            }
            if (g != 0 && (high - t) / g >= SPLITS) {
                long big = rest > high ? need(rest - high, bigTopGive[k], bigTopBack[k])
                        : rest < low ? need(rest - low, bigTopGive[k], bigTopBack[k]) : 0;
                return big >= NEVER ? NEVER : Math.max(plain, cents + big);
            }
            long least = NEVER;
            do {
                long centCoins = Math.max(cents, need(t, topGive[small], topBack[small]));
                long bigCoins = need(rest - t, bigTopGive[k], bigTopBack[k]);
                if (centCoins < NEVER && bigCoins < NEVER) {
                    least = Math.min(least, centCoins + bigCoins);
                }
                t += g;
            } while (g != 0 && t <= high);
            return least >= NEVER ? NEVER : Math.max(plain, least);
        }

        /**
         * So viele Muenzen braucht es mindestens fuer x, wenn die groesste des Zahlenden give und die groesste
         * des Empfaengers back wert ist (0: er hat keine).
         */
        static long need(long x, long give, long back) {
            if (x == 0) {
                return 0;
            }
            if (x > 0) {
                return give == 0 ? NEVER : ceilDiv(x, give);
            }
            return back == 0 ? NEVER : ceilDiv(-x, back);
        }

        void search(int k, long rest, long coins, long odds) {
            if (++steps > BUDGET) {
                return;
            }
            if (rest == 0) {
                if (coins < bestCoins || (coins == bestCoins && odds < bestOdd)) {
                    bestCoins = coins;
                    bestOdd = odds;
                    best = use.clone();
                }
                return;
            }
            if (k == n || rest > giveReach[k] || -rest > backReach[k] || gcd[k] == 0 || rest % gcd[k] != 0) {
                return;
            }
            // Mindestens so viele Muenzen kommen noch dazu - schlaegt das den besten Weg nicht, Schluss.
            long need = lowerBound(k, rest);
            if (need >= NEVER) {
                return;
            }
            long least = coins + need;
            if (least > bestCoins || (least == bestCoins && odds >= bestOdd)) {
                return;
            }
            State state = new State(k, rest);
            if (deadEnds.contains(state)) {
                return;
            }
            boolean nothingYet = best == null;
            // Nach dieser Stufe muss der Rest zwischen -backReach und giveReach der kleineren liegen.
            long lo = Math.max(-back[k], ceilDiv(rest - giveReach[k + 1], value[k]));
            long hi = Math.min(give[k], floorDiv(rest + backReach[k + 1], value[k]));
            if (lo <= hi) {
                // Am Rest liegen die Anzahl darunter (start) und die darueber (start + 1); von dort weg wird es nur
                // mehr - deshalb abwechselnd nach unten ab start und nach oben ab start + 1.
                long start = Math.max(lo, Math.min(hi, floorDiv(rest, value[k])));
                boolean downOpen = true;
                boolean upOpen = start + 1 <= hi;
                for (long d = 0; (downOpen || upOpen) && steps <= BUDGET; d++) {
                    if (downOpen) {
                        long c = start - d;
                        if (c < lo || !tryCount(k, rest, coins, odds, c)) {
                            downOpen = false;
                        }
                    }
                    if (upOpen) {
                        long c = start + 1 + d;
                        if (c > hi || !tryCount(k, rest, coins, odds, c)) {
                            upOpen = false;
                        }
                    }
                }
            }
            use[k] = 0;
            // Ging von hier aus nichts auf, solange es noch gar keinen Weg gab, dann lag das nicht an den
            // Schranken - es geht von hier aus wirklich nicht.
            if (nothingYet && best == null && steps <= BUDGET && deadEnds.size() < DEAD_ENDS) {
                deadEnds.add(state);
            }
        }

        /** Eine Anzahl auf Stufe k versuchen; false, wenn weiter in diese Richtung nichts Besseres mehr kommt. */
        private boolean tryCount(int k, long rest, long coins, long odds, long c) {
            long after = rest - c * value[k];
            long moved = coins + Math.abs(c);
            long more = need(after, topGive[k + 1], topBack[k + 1]);
            // Weiter weg wachsen Anzahl und Rest (mit demselben Vorzeichen) - schlaegt schon diese Wahl den besten
            // Weg nicht, Schluss. (Mit der einfachen Schranke: die mit den Cents waechst nicht in jedem Schritt;
            // sie prueft search.)
            if (best != null && moved + more > bestCoins) {
                return false;
            }
            use[k] = c;
            search(k + 1, after, moved, odd[k] ? odds + Math.abs(c) : odds);
            return true;
        }
    }

    /** Stufe und Rest, fuer die Sackgassen. */
    private static final class State {
        final int k;
        final long rest;

        State(int k, long rest) {
            this.k = k;
            this.rest = rest;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof State && ((State) o).k == k && ((State) o).rest == rest;
        }

        @Override
        public int hashCode() {
            return 31 * k + (int) (rest ^ (rest >>> 32));
        }
    }

    private static long ceilDiv(long a, long b) {
        return -Math.floorDiv(-a, b);
    }

    private static long floorDiv(long a, long b) {
        return Math.floorDiv(a, b);
    }

    private static long gcd(long a, long b) {
        while (b != 0) {
            long t = a % b;
            a = b;
            b = t;
        }
        return a;
    }
}
