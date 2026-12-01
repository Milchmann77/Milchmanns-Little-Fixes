package net.milchmann77.milifi.wallet;

import java.util.HashSet;
import java.util.Set;

/**
 * Welche Muenzen ergeben genau einen Betrag? Aus dem, was in der Geldboerse
 * liegt, so wenige Muenzen wie moeglich. Kommen zwei Wege auf gleich viele
 * Muenzen, gewinnt der mit weniger 128-Euro-Muenzen - 345 Euro sind dann
 * 200 + 100 + 20 + 20 + 5 und nicht 200 + 128 + 10 + 5 + 2.
 *
 * Gesucht wird von der groessten Muenze abwaerts, je Muenze erst so viele wie
 * moeglich. Das ist meist schon der beste Weg; die Schranken unten schneiden
 * alles ab, was ihn nicht mehr schlagen kann, und die 128-Euro-Muenze, die
 * nicht in die Euro-Reihe passt, bekommt so trotzdem ihren Platz. Fehlen
 * kleine Muenzen, sucht es weiter, bis es aufgeht oder sicher nicht aufgeht;
 * was einmal nicht aufging, merkt es sich, damit es dieselbe Sackgasse nicht
 * ueber jeden Umweg neu ablaeuft.
 *
 * Ohne Minecraft, damit es sich pruefen laesst.
 */
public final class WalletPayout {

    /** Hoechstens so viele Schritte; dann gilt das beste Ergebnis bis dahin. */
    static final int BUDGET = 2000000;

    /** Hoechstens so viele Sackgassen merkt es sich. */
    static final int DEAD_ENDS = 200000;

    private final long[] value;      // Wert je Stufe, absteigend
    private final long[] available;  // Anzahl je Stufe
    private final boolean[] odd;     // die 128-Euro-Muenze
    private final int[] coin;        // Stufe -> Platz in WalletCoin
    private final long[] reach;      // was ab dieser Stufe hoechstens zusammenkommt
    private final long[] gcd;        // groesster gemeinsamer Teiler ab dieser Stufe
    private final long[] use;
    private final Set<Long> deadEnds = new HashSet<Long>();
    private long[] best;
    private long bestCoins = Long.MAX_VALUE;
    private long bestOdd = Long.MAX_VALUE;
    private int steps;

    private WalletPayout(long[] availableByCoin) {
        WalletCoin[] coins = WalletCoin.values();
        int n = coins.length;
        value = new long[n];
        available = new long[n];
        odd = new boolean[n];
        coin = new int[n];
        for (int k = 0; k < n; k++) {
            WalletCoin c = coins[n - 1 - k];   // WalletCoin ist aufsteigend sortiert
            coin[k] = c.ordinal();
            value[k] = c.cents();
            available[k] = Math.max(0, availableByCoin[c.ordinal()]);
            odd[k] = c == WalletCoin.EURO_128;
        }
        reach = new long[n + 1];
        gcd = new long[n + 1];
        for (int k = n - 1; k >= 0; k--) {
            reach[k] = add(reach[k + 1], times(available[k], value[k]));
            gcd[k] = available[k] > 0 ? gcd(gcd[k + 1], value[k]) : gcd[k + 1];
        }
        use = new long[n];
    }

    /**
     * Die Muenzen fuer genau amount Cent.
     *
     * @param amount    der Betrag in Cent
     * @param available Anzahl je Muenze, in der Reihenfolge von WalletCoin
     * @return Anzahl je Muenze, oder null, wenn es nicht genau aufgeht
     */
    public static long[] solve(long amount, long[] available) {
        if (amount <= 0 || available == null || available.length != WalletCoin.COUNT) {
            return null;
        }
        WalletPayout search = new WalletPayout(available);
        if (amount > search.reach[0]) {
            return null;
        }
        search.search(0, amount, 0, 0);
        if (search.best == null) {
            return null;
        }
        long[] result = new long[WalletCoin.COUNT];
        for (int k = 0; k < search.value.length; k++) {
            result[search.coin[k]] = search.best[k];
        }
        return result;
    }

    private void search(int k, long rest, long coins, long odds) {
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
        if (k == value.length || rest > reach[k] || gcd[k] == 0 || rest % gcd[k] != 0) {
            return;
        }
        Long state = Long.valueOf(rest * 32 + k);
        if (deadEnds.contains(state)) {
            return;
        }
        boolean nothingYet = best == null;
        // Mindestens so viele Muenzen kommen noch dazu - schlaegt das den besten Weg nicht, Schluss.
        long least = coins + ceilDiv(rest, value[k]);
        if (least > bestCoins || (least == bestCoins && odds >= bestOdd)) {
            return;
        }
        long most = Math.min(available[k], rest / value[k]);
        // So viele braucht es mindestens, sonst reichen die kleineren Muenzen nicht.
        long fewest = Math.max(0, ceilDiv(rest - reach[k + 1], value[k]));
        for (long c = most; c >= fewest; c--) {
            long after = rest - c * value[k];
            if (k + 1 < value.length && coins + c + ceilDiv(after, value[k + 1]) > bestCoins) {
                break;   // mit noch weniger dieser Muenze wird es nur mehr
            }
            use[k] = c;
            search(k + 1, after, coins + c, odd[k] ? odds + c : odds);
            if (steps > BUDGET) {
                break;
            }
        }
        use[k] = 0;
        // Ging von hier aus nichts auf, solange es noch gar keinen Weg gab, dann
        // lag das nicht an den Schranken - es geht von hier aus wirklich nicht.
        if (nothingYet && best == null && steps <= BUDGET && deadEnds.size() < DEAD_ENDS) {
            deadEnds.add(state);
        }
    }

    private static long ceilDiv(long a, long b) {
        return a <= 0 ? 0 : (a + b - 1) / b;
    }

    private static long gcd(long a, long b) {
        while (b != 0) {
            long t = a % b;
            a = b;
            b = t;
        }
        return a;
    }

    /** Addieren ohne Ueberlauf - nach oben ist bei Long.MAX_VALUE Schluss. */
    static long add(long a, long b) {
        long r = a + b;
        return r < 0 ? Long.MAX_VALUE : r;
    }

    /** Multiplizieren ohne Ueberlauf, fuer nicht negative Zahlen. */
    static long times(long a, long b) {
        if (a == 0 || b == 0) {
            return 0;
        }
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }
}
