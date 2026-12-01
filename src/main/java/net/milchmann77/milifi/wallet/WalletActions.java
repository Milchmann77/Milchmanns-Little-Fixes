package net.milchmann77.milifi.wallet;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

/**
 * Was die Knoepfe und Klicks der Geldboerse mit den Zahlen machen - ohne
 * Spieler und ohne Netzwerk, damit es sich pruefen laesst. ContainerWallet
 * verbindet es mit dem Inventar.
 */
public final class WalletActions {

    /** Mehr Muenzen auf einmal zahlt sie nicht aus - ein volles Inventar. */
    public static final long MAX_PAYOUT_PIECES = 36L * 64L;

    // Was das GUI unter dem Gesamtbetrag meldet.
    public static final byte NONE = 0;
    public static final byte PAID = 1;
    public static final byte DEPOSITED = 2;
    public static final byte NO_COINS = 3;
    public static final byte NOT_ENOUGH = 4;
    public static final byte NO_MATCH = 5;
    public static final byte INVALID = 6;
    public static final byte VIEW_ONLY = 7;
    public static final byte TOO_MANY = 8;
    public static final byte DROPPED = 9;
    public static final byte COLLECT_ON = 10;
    public static final byte COLLECT_OFF = 11;

    private WalletActions() {
    }

    /** Was beim Auszahlen herauskommt. */
    public static final class Payout {
        public final byte status;
        /** Anzahl je Muenze, null, wenn nichts ausgezahlt wird. */
        public final long[] plan;
        public final long pieces;

        Payout(byte status, long[] plan, long pieces) {
            this.status = status;
            this.plan = plan;
            this.pieces = pieces;
        }
    }

    /** Legt n Muenzen dazu. false, wenn die Zahl ueberliefe - dann bleibt alles, wie es ist. */
    public static boolean add(long[] counts, WalletCoin coin, long n) {
        long now = counts[coin.ordinal()];
        if (n < 0 || now > Long.MAX_VALUE - n) {
            return false;
        }
        counts[coin.ordinal()] = now + n;
        return true;
    }

    /**
     * Plant eine Auszahlung, ohne etwas zu veraendern. Muenzen einer fehlenden
     * Mod zahlt sie nicht aus - es gaebe sie ja gar nicht als Gegenstand.
     */
    public static Payout plan(long[] counts, long amount) {
        if (amount <= 0) {
            return new Payout(INVALID, null, 0);
        }
        long[] usable = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            usable[coin.ordinal()] = coin.item() == null ? 0 : counts[coin.ordinal()];
        }
        if (amount > WalletData.total(usable)) {
            return new Payout(NOT_ENOUGH, null, 0);
        }
        long[] plan = WalletPayout.solve(amount, usable);
        if (plan == null) {
            return new Payout(NO_MATCH, null, 0);
        }
        long pieces = WalletData.pieces(plan);
        if (pieces > MAX_PAYOUT_PIECES) {
            return new Payout(TOO_MANY, null, pieces);
        }
        return new Payout(PAID, plan, pieces);
    }

    /** Die Muenzen eines Plans als Stapel, so gross, wie die Muenze es erlaubt. */
    public static List<ItemStack> stacks(long[] plan) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (int i = WalletCoin.COUNT - 1; i >= 0; i--) {   // die grossen zuerst
            WalletCoin coin = WalletCoin.values()[i];
            long left = plan[i];
            int max = Math.max(1, coin.stack(1).getMaxStackSize());
            while (left > 0) {
                int n = (int) Math.min(left, max);
                ItemStack stack = coin.stack(n);
                if (stack.isEmpty()) {
                    break;
                }
                out.add(stack);
                left -= n;
            }
        }
        return out;
    }
}
