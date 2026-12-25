package net.milchmann77.milifi.compat.ic2;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ic2.core.util.StackUtil;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/**
 * Die Kasse des Tausch-O-Maten (compat/ic2/TradeOMat): die Muenzen in den Inventaren neben ihm - dieselben
 * Kisten, aus denen er die Ware holt und in die angekaufte Ware kommt. Er gibt nur Muenzen heraus, die dort
 * liegen (Erloes beim Ankauf, Wechselgeld, "Kasse leeren"), und legt eingenommene dort ab; neue Muenzen
 * entstehen nicht.
 *
 * take und put sind "alles oder nichts": Geht ein Teil nicht, kommt zurueck, was schon bewegt war.
 */
final class TradeOMatCash {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private TradeOMatCash() {
    }

    /** Die Inventare neben dem Automaten - fuer Pruefungen ohne Welt ersetzbar. */
    interface Store {
        /** Holt hoechstens n Muenzen dieser Sorte heraus (simulate: zaehlt nur); wie viele es waren. */
        long fetch(WalletCoin coin, long n, boolean simulate);

        /** Legt hoechstens n Muenzen dieser Sorte hinein (simulate: zaehlt nur); wie viele es waren. */
        long distribute(WalletCoin coin, long n, boolean simulate);
    }

    /** Die Kisten neben dem Automaten, mit IC2s StackUtil wie fuer die Ware. */
    static Store of(final TileEntity te) {
        return new Store() {
            @Override
            public long fetch(WalletCoin coin, long n, boolean simulate) {
                return move(coin, n, simulate, true);
            }

            @Override
            public long distribute(WalletCoin coin, long n, boolean simulate) {
                return move(coin, n, simulate, false);
            }

            private long move(WalletCoin coin, long n, boolean simulate, boolean fetch) {
                long done = 0;
                while (done < n) {
                    int part = (int) Math.min(Integer.MAX_VALUE, n - done);
                    ItemStack stack = coin.stack(part);
                    if (stack.isEmpty()) {
                        break;   // die Mod der Muenze fehlt
                    }
                    int moved = fetch ? StackUtil.fetch(te, stack, simulate)
                            : StackUtil.distribute(te, stack, simulate);
                    done += Math.max(0, moved);
                    if (moved < part || simulate) {
                        break;
                    }
                }
                return done;
            }
        };
    }

    /** Wie viele Muenzen je Sorte in den Kisten liegen. */
    static long[] counts(Store store) {
        long[] counts = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            counts[coin.ordinal()] = Math.max(0L, store.fetch(coin, Integer.MAX_VALUE, true));
        }
        return counts;
    }

    /** Holt genau diese Muenzen aus den Kisten - alle oder keine. */
    static boolean take(Store store, long[] coins) {
        long[] done = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            long want = coins[coin.ordinal()];
            if (want <= 0) {
                continue;
            }
            long got = store.fetch(coin, want, false);
            done[coin.ordinal()] = got;
            if (got < want) {
                undo(store, done, false);
                return false;
            }
        }
        return true;
    }

    /** Legt genau diese Muenzen in die Kisten - alle oder keine. */
    static boolean put(Store store, long[] coins) {
        long[] done = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            long want = coins[coin.ordinal()];
            if (want <= 0) {
                continue;
            }
            long stored = store.distribute(coin, want, false);
            done[coin.ordinal()] = stored;
            if (stored < want) {
                undo(store, done, true);
                return false;
            }
        }
        return true;
    }

    /** Legt so viele dieser Muenzen in die Kisten, wie dort Platz haben; was nicht passte, je Sorte. */
    static long[] putWhatFits(Store store, long[] coins) {
        long[] rest = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            long want = coins[coin.ordinal()];
            if (want > 0) {
                rest[coin.ordinal()] = want - Math.max(0L, Math.min(want, store.distribute(coin, want, false)));
            }
        }
        return rest;
    }

    /** Was take bzw. put schon bewegt hatte, wieder zurueck. */
    private static void undo(Store store, long[] done, boolean wasPut) {
        for (WalletCoin coin : WalletCoin.values()) {
            long n = done[coin.ordinal()];
            if (n <= 0) {
                continue;
            }
            long back = wasPut ? store.fetch(coin, n, false) : store.distribute(coin, n, false);
            if (back < n) {
                LOG.error("Tausch-O-Mat: {} von {} Muenzen ({} Cent) liessen sich nicht zuruecklegen.", n - back, n,
                        coin.cents());
            }
        }
    }
}
