package net.milchmann77.milifi.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import net.milchmann77.milifi.atm.AtmAccount;
import net.milchmann77.milifi.atm.AtmData;
import net.milchmann77.milifi.atm.AtmMoney;
import net.milchmann77.milifi.item.ItemCrypto;
import net.milchmann77.milifi.util.CryptoPriceService;
import net.milchmann77.milifi.util.MilifiTime;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Texte des Geldautomaten in der Sprache des Spielers: Kontonamen, Betraege
 * mit Einheit, Meldungen und Kontoauszug. Trennzeichen wie bei der
 * Geldboerse (milifi.wallet.sep.*), Zeiten im Milifi-Format.
 */
@SideOnly(Side.CLIENT)
public final class AtmText {

    /** Wie die Waehrung von ForgeEssentials heisst - zuletzt vom Server gehoert. */
    static String feCurrency = "";

    private AtmText() {
    }

    static char thousands() {
        return WalletText.thousands();
    }

    static char decimal() {
        return WalletText.decimal();
    }

    /** "ProjectE-EMC", "ForgeEssentials", "Euro-Konto", "Bitcoin (BTC)". */
    public static String label(String key) {
        if (AtmAccount.EMC.equals(key)) {
            return I18n.format("milifi.atm.account.emc");
        }
        if (AtmAccount.FE.equals(key)) {
            return I18n.format("milifi.atm.account.fe");
        }
        if (AtmAccount.EUR.equals(key)) {
            return I18n.format("milifi.atm.account.eur");
        }
        ItemCrypto coin = AtmAccount.coin(key);
        return coin == null ? key : coin.getLabel();
    }

    /** Die Einheit: EMC, Euro-Zeichen, Kuerzel. */
    public static String unit(String key) {
        if (AtmAccount.EMC.equals(key)) {
            return "EMC";
        }
        if (AtmAccount.FE.equals(key)) {
            return feCurrency.isEmpty() ? "FE" : feCurrency;
        }
        if (AtmAccount.EUR.equals(key)) {
            return "\u20ac";
        }
        String symbol = AtmAccount.symbol(key);
        return symbol == null ? "" : symbol;
    }

    /** Eine Zahl ohne Einheit: Euro-Konten mit zwei Stellen, Kryptowaehrungen so genau wie noetig. */
    public static String number(String key, BigDecimal value, int digits) {
        if (AtmAccount.isEuro(key)) {
            int scale = value.signum() != 0 && value.abs().compareTo(new BigDecimal("0.01")) < 0
                    ? AtmMoney.significantScale(value, digits, 2) : 2;
            return AtmMoney.format(value, 2, scale, thousands(), decimal());
        }
        return AtmMoney.format(value, 0, AtmMoney.significantScale(value, digits, 2), thousands(), decimal());
    }

    /** Ein Betrag mit Einheit: "12.345,67 EMC", "0,01234567 BTC". */
    public static String amount(String key, BigDecimal value, int digits) {
        return number(key, value, digits) + " " + unit(key);
    }

    /** Der ganze, genau gespeicherte Betrag - fuer den Tooltip. */
    public static String exact(String key, BigDecimal value) {
        return AtmMoney.format(value, AtmAccount.isEuro(key) ? 2 : 0, AtmMoney.SCALE, thousands(), decimal())
                + " " + unit(key);
    }

    /** Euro: "1.234,56 EUR" (mit dem Euro-Zeichen). */
    public static String euros(BigDecimal value) {
        return I18n.format("milifi.wallet.amount", AtmMoney.format(value, 2, 2, thousands(), decimal()));
    }

    /** Ein Kurs: sieben gueltige Ziffern. */
    public static String price(BigDecimal value) {
        return AtmMoney.format(value, 2, AtmMoney.significantScale(value, 7, 2), thousands(), decimal());
    }

    /** Euro je Einheit auf dem Client - fuer Anzeige und Vorschau. null: kein Kurs. */
    public static BigDecimal rate(String key, BigDecimal feRate) {
        if (AtmAccount.EMC.equals(key) || AtmAccount.EUR.equals(key)) {
            return BigDecimal.ONE;
        }
        if (AtmAccount.FE.equals(key)) {
            return feRate;
        }
        ItemCrypto coin = AtmAccount.coin(key);
        if (coin == null) {
            return null;
        }
        CryptoPriceService.Quote q = CryptoPriceService.quote(coin.getSymbol());
        return q == null || !(q.eur > 0.0D) || Double.isInfinite(q.eur) ? null : BigDecimal.valueOf(q.eur);
    }

    /** Die Quelle des Kurses, "" ohne. */
    public static String source(String key) {
        ItemCrypto coin = AtmAccount.coin(key);
        if (coin == null) {
            return "";
        }
        CryptoPriceService.Quote q = CryptoPriceService.quote(coin.getSymbol());
        return q == null ? "" : q.source;
    }

    /** Ein Teil einer Meldung vom Server: "#c:BTC#0.5" ist ein Betrag, "@emc" ein Kontoname, sonst Text. */
    static Object arg(String token) {
        if (token == null) {
            return "";
        }
        if (token.startsWith("#")) {
            int second = token.indexOf('#', 1);
            if (second > 0) {
                String key = token.substring(1, second);
                return amount(key, AtmMoney.read(token.substring(second + 1)), 10);
            }
        }
        if (token.startsWith("@")) {
            return label(token.substring(1));
        }
        if (!token.isEmpty() && token.chars().allMatch(Character::isDigit)) {
            try {
                return WalletText.number(Long.parseLong(token));
            } catch (NumberFormatException e) {
                return token;
            }
        }
        return token;
    }

    public static String status(String key, String[] args) {
        Object[] parts = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            parts[i] = arg(args[i]);
        }
        return I18n.format(key, parts);
    }

    /** Wann: "Mo, 3.1.0001 14:23:07" im Milifi-Format. */
    public static String when(long worldTime) {
        LocalDateTime at = MilifiTime.at(worldTime, 0.0D);
        return MilifiTime.date(at) + " " + MilifiTime.time(at);
    }

    /** Eine Zeile im Kontoauszug, ohne Zeit. */
    public static String entry(AtmData.Entry e) {
        BigDecimal a = AtmMoney.read(e.amountA);
        BigDecimal b = AtmMoney.read(e.amountB);
        switch (e.type) {
            case AtmData.DEPOSIT:
                return TextFormatting.DARK_GREEN + I18n.format("milifi.atm.history.deposit", amount(e.keyA, a, 10));
            case AtmData.WITHDRAW:
                return TextFormatting.DARK_RED + I18n.format("milifi.atm.history.withdraw", amount(e.keyA, a, 10));
            case AtmData.EXCHANGE:
                return TextFormatting.DARK_BLUE + I18n.format("milifi.atm.history.exchange", amount(e.keyA, a, 10),
                        amount(e.keyB, b, 10));
            case AtmData.SENT:
                return TextFormatting.DARK_RED + I18n.format("milifi.atm.history.sent", amount(e.keyA, a, 10), e.partner);
            case AtmData.RECEIVED:
                return TextFormatting.DARK_GREEN + I18n.format("milifi.atm.history.received", amount(e.keyA, a, 10),
                        e.partner);
            case AtmData.TO_WALLET:
                return TextFormatting.DARK_RED + I18n.format("milifi.atm.history.towallet", amount(e.keyA, a, 10));
            default:
                return "";
        }
    }

    /** Die Chatzeile zu einer eingegangenen Ueberweisung. */
    public static String notice(AtmData.Entry e) {
        return TextFormatting.GOLD + I18n.format("milifi.atm.notice", amount(e.keyA, AtmMoney.read(e.amountA), 10),
                e.partner) + TextFormatting.GRAY + " (" + when(e.time) + ")";
    }
}
