package net.milchmann77.milifi.client;

import net.milchmann77.milifi.wallet.ContainerWallet;
import net.milchmann77.milifi.wallet.WalletActions;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletMoney;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Betraege und Meldungen der Geldboerse in der Sprache des Spielers. Die
 * Trennzeichen und die Stellung des Euro-Zeichens stehen in der Sprachdatei:
 * deutsch "12.345,67 Euro", englisch "Euro 12,345.67".
 */
@SideOnly(Side.CLIENT)
public final class WalletText {

    /** So lange bleibt eine Meldung stehen. */
    static final long STATUS_MILLIS = 6000L;

    private WalletText() {
    }

    static char thousands() {
        return separator("milifi.wallet.sep.thousands", '.');
    }

    static char decimal() {
        return separator("milifi.wallet.sep.decimal", ',');
    }

    private static char separator(String key, char fallback) {
        String s = I18n.format(key);
        return s.length() == 1 ? s.charAt(0) : fallback;
    }

    /** Ein Betrag mit Waehrung: 12.345,67 \u20ac. */
    public static String amount(long cents) {
        return I18n.format("milifi.wallet.amount", WalletMoney.format(cents, thousands(), decimal()));
    }

    /** Eine Anzahl mit Tausendertrennern. */
    public static String number(long n) {
        return WalletMoney.group(n, thousands());
    }

    /** Eine Anzahl fuer den Muenzplatz, hoechstens vier Zeichen: 999, 1,2k, 45k, 3,4M. */
    public static String compact(long n) {
        if (n < 1000L) {
            return Long.toString(n);
        }
        String[] units = {"k", "M", "G", "T", "P", "E"};
        long scale = 1000L;
        int unit = 0;
        while (unit < units.length - 1 && n / scale >= 1000L) {
            scale *= 1000L;
            unit++;
        }
        long whole = n / scale;
        if (whole < 10L) {
            long tenth = (n % scale) / (scale / 10L);
            return whole + (tenth > 0 ? decimal() + Long.toString(tenth) : "") + units[unit];
        }
        return whole + units[unit];
    }

    /** Die Beschriftung unter einem Muenzplatz: 0,01 bis 10000. */
    public static String label(WalletCoin coin) {
        long cents = coin.cents();
        if (cents < 100L) {
            return "0" + decimal() + (cents < 10L ? "0" : "") + cents;
        }
        return Long.toString(cents / 100L);
    }

    /** Die Meldung unter dem Gesamtbetrag, "" wenn keine (mehr) da ist. */
    public static String status(ContainerWallet wallet) {
        if (wallet.status == WalletActions.NONE || System.currentTimeMillis() - wallet.statusTime > STATUS_MILLIS) {
            return "";
        }
        switch (wallet.status) {
            case WalletActions.PAID:
                return I18n.format("milifi.wallet.status.paid", amount(wallet.statusAmount), number(wallet.statusPieces));
            case WalletActions.DEPOSITED:
                return I18n.format("milifi.wallet.status.deposited", amount(wallet.statusAmount), number(wallet.statusPieces));
            case WalletActions.NO_COINS:
                return I18n.format("milifi.wallet.status.nocoins");
            case WalletActions.NOT_ENOUGH:
                return I18n.format("milifi.wallet.status.notenough", amount(wallet.statusAmount));
            case WalletActions.NO_MATCH:
                return I18n.format("milifi.wallet.status.nomatch", amount(wallet.statusAmount));
            case WalletActions.INVALID:
                return I18n.format("milifi.wallet.status.invalid");
            case WalletActions.VIEW_ONLY:
                return I18n.format("milifi.wallet.status.viewonly", wallet.ownerName);
            case WalletActions.TOO_MANY:
                return I18n.format("milifi.wallet.status.toomany", number(wallet.statusPieces),
                        number(WalletActions.MAX_PAYOUT_PIECES));
            case WalletActions.DROPPED:
                return I18n.format("milifi.wallet.status.dropped", amount(wallet.statusAmount), number(wallet.statusPieces));
            case WalletActions.COLLECT_ON:
                return I18n.format("milifi.wallet.status.collect.on");
            case WalletActions.COLLECT_OFF:
                return I18n.format("milifi.wallet.status.collect.off");
            default:
                return "";
        }
    }

    /** Gute Nachricht gruen, schlechte rot. */
    public static int statusColor(ContainerWallet wallet) {
        switch (wallet.status) {
            case WalletActions.PAID:
            case WalletActions.DEPOSITED:
            case WalletActions.DROPPED:
            case WalletActions.COLLECT_ON:
            case WalletActions.COLLECT_OFF:
                return 0x1E6B1E;
            default:
                return 0xA01010;
        }
    }
}
