package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.item.ItemCrypto;
import net.milchmann77.milifi.util.CryptoPriceService;
import net.milchmann77.milifi.wallet.WalletActions;
import net.milchmann77.milifi.wallet.WalletCoin;
import net.milchmann77.milifi.wallet.WalletData;
import net.milchmann77.milifi.wallet.WalletPayout;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Was am Geldautomaten mit dem Geld passiert - nur auf dem Server, und immer
 * mit der UUID des Spielers, der davorsteht. Was der Client schickt, sind nur
 * Konto, Betrag und Empfaenger; alles wird hier geprueft.
 *
 * Ein Konto mit ganzzahligem Teil anderswo (EMC bei ProjectE, das Konto von
 * ForgeEssentials) hat seinen Stand dort und die Nachkommastellen bei milifi.
 * Nach jeder Aenderung wandert alles Ganze dorthin (store), so dass man den
 * EMC auch am Transmutationstisch hat. Ist der Spieler nicht da (eine
 * Ueberweisung an ihn), bleibt es bei milifi, bis er wiederkommt (settle).
 *
 * Kurse: 1 EMC = 1 Euro, ForgeEssentials laut Config, Kryptowaehrungen zum
 * aktuellen Kurs aus CryptoPriceService - aelter als in der Config erlaubt
 * wird nicht getauscht.
 */
public final class AtmBank {

    /** Mehr Gegenstaende auf einmal gibt der Automat nicht heraus - ein volles Inventar. */
    public static final long MAX_PIECES = WalletActions.MAX_PAYOUT_PIECES;

    private static final BigDecimal LONG_MAX = BigDecimal.valueOf(Long.MAX_VALUE);

    /** Ergebnis einer Aktion: gut oder nicht, die Meldung und ihre Teile. */
    public static final class Result {
        public final boolean ok;
        public final String key;
        public final String[] args;

        Result(boolean ok, String key, String... args) {
            this.ok = ok;
            this.key = key;
            this.args = args;
        }
    }

    private AtmBank() {
    }

    static Result ok(String key, String... args) {
        return new Result(true, "milifi.atm.status." + key, args);
    }

    static Result fail(String key, String... args) {
        return new Result(false, "milifi.atm.status." + key, args);
    }

    /** Ein Betrag als Teil einer Meldung: der Client schreibt ihn in seiner Sprache, mit Einheit. */
    public static String amount(String key, BigDecimal value) {
        return "#" + key + "#" + AtmMoney.plain(value);
    }

    // ------------------------------------------------------------------
    // Welche Konten es gibt
    // ------------------------------------------------------------------

    public static boolean projectE() {
        return Loader.isModLoaded("projecte");
    }

    /** Wohin Muenzen gehen koennen, in dieser Reihenfolge - wenigstens eines. */
    public static List<String> euroAccounts() {
        List<String> list = new ArrayList<String>();
        if (projectE()) {
            list.add(AtmAccount.EMC);
        }
        if (AtmFe.available()) {
            list.add(AtmAccount.FE);
        }
        if (list.isEmpty()) {
            list.add(AtmAccount.EUR);
        }
        return list;
    }

    /** Kann man dieses Konto hier benutzen? */
    public static boolean usable(String key) {
        if (AtmAccount.EMC.equals(key)) {
            return projectE();
        }
        if (AtmAccount.FE.equals(key)) {
            return AtmFe.available();
        }
        return AtmAccount.EUR.equals(key) || AtmAccount.coin(key) != null;
    }

    /** Wie die Waehrung von ForgeEssentials heisst, "" ohne. */
    public static String feCurrency() {
        return AtmFe.currency(2L);
    }

    /** Euro je Einheit von ForgeEssentials. */
    public static BigDecimal feRate() {
        double rate = Milchmann77ConfigHandler.atmEuroPerFeUnit;
        return rate > 0.0D && !Double.isInfinite(rate) && !Double.isNaN(rate) ? BigDecimal.valueOf(rate) : BigDecimal.ONE;
    }

    /** Euro je Einheit - null, wenn es keinen (aktuellen) Kurs gibt. */
    @Nullable
    public static BigDecimal rate(String key) {
        if (AtmAccount.EMC.equals(key) || AtmAccount.EUR.equals(key)) {
            return BigDecimal.ONE;
        }
        if (AtmAccount.FE.equals(key)) {
            return feRate();
        }
        ItemCrypto coin = AtmAccount.coin(key);
        if (coin == null) {
            return null;
        }
        CryptoPriceService.Quote quote = CryptoPriceService.quote(coin.getSymbol());
        long maxAge = Math.max(1, Milchmann77ConfigHandler.atmQuoteMaxAgeMinutes) * 60000L;
        if (quote == null || !(quote.eur > 0.0D) || Double.isInfinite(quote.eur) || quote.ageMillis() > maxAge) {
            return null;
        }
        return BigDecimal.valueOf(quote.eur);
    }

    /** Die Kursabfrage laeuft sonst nur auf dem Client - auf einem Server fuer den Automaten anwerfen. */
    public static void wakePrices() {
        CryptoPriceService.start();
    }

    // ------------------------------------------------------------------
    // Kontostaende
    // ------------------------------------------------------------------

    /** Der ganzzahlige Teil anderswo, -1, wenn es dort keinen gibt oder er nicht erreichbar ist. */
    static long external(String key, UUID id, @Nullable EntityPlayerMP online) {
        if (AtmAccount.EMC.equals(key)) {
            return online == null || !projectE() ? -1L : AtmEmc.get(online);
        }
        if (AtmAccount.FE.equals(key)) {
            return AtmFe.get(id, online);
        }
        return -1L;
    }

    public static BigDecimal balance(World world, UUID id, @Nullable EntityPlayerMP online, String key) {
        BigDecimal kept = AtmData.get(world).get(id, key);
        long ext = external(key, id, online);
        return ext > 0L ? kept.add(BigDecimal.valueOf(ext)) : kept;
    }

    /** Alle Konten, die das Fenster zeigen soll: die Euro-Konten immer, die anderen, wenn etwas darauf ist. */
    public static Map<String, BigDecimal> balances(World world, EntityPlayerMP player) {
        Map<String, BigDecimal> out = new LinkedHashMap<String, BigDecimal>();
        UUID id = player.getUniqueID();
        for (String key : euroAccounts()) {
            out.put(key, balance(world, id, player, key));
        }
        for (Map.Entry<String, BigDecimal> e : AtmData.get(world).all(id).entrySet()) {
            String key = e.getKey();
            if (!out.containsKey(key) && (AtmAccount.isCrypto(key) || AtmAccount.EUR.equals(key)
                    || usable(key))) {
                out.put(key, balance(world, id, player, key));
            }
        }
        return out;
    }

    /**
     * Setzt den Stand eines Kontos. Bei EMC und ForgeEssentials geht das Ganze
     * dorthin, der Rest bleibt bei milifi. Laesst sich dort nichts schreiben,
     * nimmt milifi beim Gutschreiben den Unterschied auf; beim Abbuchen geht es
     * dann nicht - false, und nichts hat sich geaendert.
     */
    static boolean store(World world, UUID id, @Nullable EntityPlayerMP online, String key, BigDecimal total) {
        if (total.signum() < 0) {
            return false;
        }
        AtmData data = AtmData.get(world);
        long current = external(key, id, online);
        if (current < 0L) {
            data.set(id, key, total);
            return true;
        }
        BigDecimal whole = total.setScale(0, RoundingMode.DOWN);
        long target = whole.compareTo(LONG_MAX) > 0 ? Long.MAX_VALUE : whole.longValue();
        boolean written = target == current || (AtmAccount.EMC.equals(key)
                ? online != null && AtmEmc.set(online, target)
                : AtmFe.set(id, online, target));
        if (written) {
            data.set(id, key, total.subtract(BigDecimal.valueOf(target)));
            return true;
        }
        BigDecimal rest = total.subtract(BigDecimal.valueOf(current));
        if (rest.signum() < 0) {
            return false;
        }
        data.set(id, key, rest);
        return true;
    }

    static boolean credit(World world, UUID id, @Nullable EntityPlayerMP online, String key, BigDecimal amount) {
        return store(world, id, online, key, balance(world, id, online, key).add(amount));
    }

    /** Bucht ab, wenn genug da ist. */
    static boolean debit(World world, UUID id, @Nullable EntityPlayerMP online, String key, BigDecimal amount) {
        BigDecimal now = balance(world, id, online, key);
        return now.compareTo(amount) >= 0 && store(world, id, online, key, now.subtract(amount));
    }

    /** Was bei milifi fuer EMC und ForgeEssentials liegt, wandert, soweit ganz, dorthin. */
    public static void settle(World world, EntityPlayerMP player) {
        UUID id = player.getUniqueID();
        for (String key : new String[] {AtmAccount.EMC, AtmAccount.FE}) {
            if (usable(key) && AtmData.get(world).get(id, key).compareTo(BigDecimal.ONE) >= 0) {
                store(world, id, player, key, balance(world, id, player, key));
            }
        }
    }

    static void log(World world, UUID id, byte type, String keyA, BigDecimal a, String keyB, BigDecimal b, String partner) {
        AtmData.get(world).log(id, new AtmData.Entry(world.getWorldTime(), type, keyA,
                a == null ? "" : AtmMoney.plain(a), keyB, b == null ? "" : AtmMoney.plain(b), partner));
    }

    // ------------------------------------------------------------------
    // Einzahlen
    // ------------------------------------------------------------------

    /** Laesst sich das einzahlen? Muenzen und Kryptowaehrungen. */
    public static boolean depositable(ItemStack stack) {
        return !stack.isEmpty() && (WalletCoin.of(stack) != null || stack.getItem() instanceof ItemCrypto);
    }

    /** Wohin ein Stapel geht und wie viel er wert ist - null, wenn er nicht hineinkann. */
    @Nullable
    static Object[] value(ItemStack stack, String coinTarget) {
        WalletCoin coin = WalletCoin.of(stack);
        if (coin != null) {
            return new Object[] {coinTarget, AtmMoney.euros(coin.cents()).multiply(BigDecimal.valueOf(stack.getCount()))};
        }
        if (stack.getItem() instanceof ItemCrypto) {
            return new Object[] {AtmAccount.crypto(((ItemCrypto) stack.getItem()).getSymbol()),
                    BigDecimal.valueOf(stack.getCount())};
        }
        return null;
    }

    /**
     * Zahlt Stapel ein. Muenzen gehen auf coinTarget, Kryptowaehrungen auf ihr
     * Konto. Was eingezahlt ist, wird aus den Stapeln genommen.
     */
    public static Result deposit(World world, EntityPlayerMP player, List<ItemStack> stacks, String coinTarget) {
        if (!euroAccounts().contains(coinTarget)) {
            coinTarget = euroAccounts().get(0);
        }
        Map<String, BigDecimal> sums = new LinkedHashMap<String, BigDecimal>();
        long pieces = 0L;
        for (ItemStack stack : stacks) {
            Object[] v = value(stack, coinTarget);
            if (v == null || stack.isEmpty()) {
                continue;
            }
            String key = (String) v[0];
            BigDecimal before = sums.get(key);
            sums.put(key, before == null ? (BigDecimal) v[1] : before.add((BigDecimal) v[1]));
            pieces += stack.getCount();
        }
        if (sums.isEmpty()) {
            return fail("nothing");
        }
        UUID id = player.getUniqueID();
        for (Map.Entry<String, BigDecimal> e : sums.entrySet()) {
            if (!credit(world, id, player, e.getKey(), e.getValue())) {
                return fail("failed");   // kann beim Gutschreiben nicht passieren - sicher ist sicher
            }
        }
        for (ItemStack stack : stacks) {
            if (value(stack, coinTarget) != null) {
                stack.setCount(0);
            }
        }
        for (Map.Entry<String, BigDecimal> e : sums.entrySet()) {
            log(world, id, AtmData.DEPOSIT, e.getKey(), e.getValue(), "", null, "");
        }
        if (sums.size() == 1) {
            Map.Entry<String, BigDecimal> only = sums.entrySet().iterator().next();
            return ok("deposited", amount(only.getKey(), only.getValue()), Long.toString(pieces));
        }
        return ok("deposited.many", Integer.toString(sums.size()), Long.toString(pieces));
    }

    // ------------------------------------------------------------------
    // Auszahlen
    // ------------------------------------------------------------------

    /** Die Muenzen fuer so viele Cent - der Automat hat von jeder genug. null: geht nicht genau. */
    @Nullable
    static long[] coinsFor(long cents) {
        long[] supply = new long[WalletCoin.COUNT];
        for (WalletCoin coin : WalletCoin.values()) {
            supply[coin.ordinal()] = coin.item() == null ? 0L : Long.MAX_VALUE / 4;
        }
        return WalletPayout.solve(cents, supply);
    }

    public static Result withdraw(World world, EntityPlayerMP player, String key, BigDecimal amount) {
        if (!usable(key) || amount == null || amount.signum() <= 0) {
            return fail("invalid");
        }
        UUID id = player.getUniqueID();
        BigDecimal have = balance(world, id, player, key);
        List<ItemStack> items = new ArrayList<ItemStack>();
        BigDecimal taken;
        if (AtmAccount.isEuro(key)) {
            if (amount.scale() > 2 && amount.stripTrailingZeros().scale() > 2) {
                return fail("cents");
            }
            long cents = AtmMoney.cents(amount);
            taken = AtmMoney.euros(cents);
            if (cents <= 0L) {
                return fail("invalid");
            }
            if (have.compareTo(taken) < 0) {
                return fail("notenough", amount(key, have));
            }
            long[] plan = coinsFor(cents);
            if (plan == null) {
                return fail("nomatch", amount(key, taken));
            }
            long pieces = 0L;
            for (long n : plan) {
                pieces += n;
            }
            if (pieces > MAX_PIECES) {
                return fail("toomany", Long.toString(pieces), Long.toString(MAX_PIECES));
            }
            items.addAll(WalletActions.stacks(plan));
        } else {
            ItemCrypto coin = AtmAccount.coin(key);
            if (coin == null) {
                return fail("invalid");
            }
            if (amount.stripTrailingZeros().scale() > 0) {
                return fail("whole", coin.getSymbol());
            }
            if (have.compareTo(amount) < 0) {
                return fail("notenough", amount(key, have));
            }
            if (amount.compareTo(BigDecimal.valueOf(MAX_PIECES)) > 0) {
                return fail("toomany", AtmMoney.plain(amount), Long.toString(MAX_PIECES));
            }
            taken = amount.setScale(0, RoundingMode.DOWN);
            long left = taken.longValue();
            int max = Math.max(1, Math.min(64, new ItemStack(coin).getMaxStackSize()));
            while (left > 0L) {
                int n = (int) Math.min(left, max);
                items.add(new ItemStack(coin, n));
                left -= n;
            }
        }
        if (!debit(world, id, player, key, taken)) {
            return fail("failed");
        }
        long pieces = 0L;
        for (ItemStack stack : items) {
            pieces += stack.getCount();
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
        log(world, id, AtmData.WITHDRAW, key, taken, "", null, "");
        return ok("paid", amount(key, taken), Long.toString(pieces));
    }

    /**
     * Wie Auszahlen, nur landen die Muenzen gleich in der eigenen Geldboerse im
     * Inventar (der ersten, die dem Spieler gehoert) - nicht lose im Inventar.
     * Nur von Euro-Konten; Grenzen wie beim Auszahlen gibt es keine, es faellt
     * ja nichts heraus. Passt etwas nicht mehr hinein, wird nichts gebucht.
     */
    public static Result toWallet(World world, EntityPlayerMP player, String key, BigDecimal amount) {
        if (!usable(key) || !AtmAccount.isEuro(key) || amount == null || amount.signum() <= 0) {
            return fail("invalid");
        }
        if (amount.scale() > 2 && amount.stripTrailingZeros().scale() > 2) {
            return fail("cents");
        }
        UUID id = player.getUniqueID();
        ItemStack wallet = WalletData.ownWallet(player.inventory, id, false);
        if (wallet.isEmpty()) {
            return fail("nowallet");
        }
        long cents = AtmMoney.cents(amount);
        BigDecimal taken = AtmMoney.euros(cents);
        if (cents <= 0L) {
            return fail("invalid");
        }
        BigDecimal have = balance(world, id, player, key);
        if (have.compareTo(taken) < 0) {
            return fail("notenough", amount(key, have));
        }
        long[] plan = coinsFor(cents);
        if (plan == null) {
            return fail("nomatch", amount(key, taken));
        }
        long[] counts = WalletData.coins(wallet);
        long pieces = 0L;
        for (WalletCoin coin : WalletCoin.values()) {
            long n = plan[coin.ordinal()];
            if (n > 0L && !WalletActions.add(counts, coin, n)) {
                return fail("walletfull");
            }
            pieces += n;
        }
        if (!debit(world, id, player, key, taken)) {
            return fail("failed");
        }
        WalletData.setCoins(wallet, counts);
        log(world, id, AtmData.TO_WALLET, key, taken, "", null, "");
        return ok("towallet", amount(key, taken), Long.toString(pieces));
    }

    // ------------------------------------------------------------------
    // Tauschen
    // ------------------------------------------------------------------

    public static Result exchange(World world, EntityPlayerMP player, String from, String to, BigDecimal amount) {
        if (!usable(from) || !usable(to) || from.equals(to) || amount == null || amount.signum() <= 0) {
            return fail("invalid");
        }
        BigDecimal rateFrom = rate(from);
        BigDecimal rateTo = rate(to);
        if (rateFrom == null) {
            return fail("noprice", label(from));
        }
        if (rateTo == null) {
            return fail("noprice", label(to));
        }
        UUID id = player.getUniqueID();
        BigDecimal have = balance(world, id, player, from);
        if (have.compareTo(amount) < 0) {
            return fail("notenough", amount(from, have));
        }
        BigDecimal got = AtmMoney.exchange(amount, rateFrom, rateTo);
        if (got.signum() <= 0) {
            return fail("toosmall");
        }
        if (!debit(world, id, player, from, amount)) {
            return fail("failed");
        }
        if (!credit(world, id, player, to, got)) {
            credit(world, id, player, from, amount);   // zurueck, wie es war
            return fail("failed");
        }
        log(world, id, AtmData.EXCHANGE, from, amount, to, got, "");
        return ok("exchanged", amount(from, amount), amount(to, got));
    }

    /** Fuer Meldungen: Kontoname ueber den Client, als Betrag ohne Zahl. */
    static String label(String key) {
        return "@" + key;
    }

    // ------------------------------------------------------------------
    // Ueberweisen
    // ------------------------------------------------------------------

    /** Die UUID zu einem Spielernamen, den der Server kennt - null sonst. */
    @Nullable
    static UUID player(MinecraftServer server, String name) {
        if (name == null || name.isEmpty() || name.length() > 16) {
            return null;
        }
        EntityPlayerMP online = server.getPlayerList().getPlayerByUsername(name);
        if (online != null) {
            return online.getUniqueID();
        }
        for (Map.Entry<UUID, String> e : UsernameCache.getMap().entrySet()) {
            if (name.equalsIgnoreCase(e.getValue())) {
                return e.getKey();
            }
        }
        return null;
    }

    static String name(MinecraftServer server, UUID id) {
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(id);
        if (online != null) {
            return online.getName();
        }
        String cached = UsernameCache.getLastKnownUsername(id);
        return cached == null ? id.toString() : cached;
    }

    public static Result send(World world, EntityPlayerMP player, String key, BigDecimal amount, String recipient) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || !usable(key) || amount == null || amount.signum() <= 0) {
            return fail("invalid");
        }
        UUID to = player(server, recipient == null ? "" : recipient.trim());
        if (to == null) {
            return fail("unknown", recipient == null ? "" : recipient.trim());
        }
        UUID id = player.getUniqueID();
        if (to.equals(id)) {
            return fail("self");
        }
        BigDecimal have = balance(world, id, player, key);
        if (have.compareTo(amount) < 0) {
            return fail("notenough", amount(key, have));
        }
        EntityPlayerMP other = server.getPlayerList().getPlayerByUUID(to);
        if (!debit(world, id, player, key, amount)) {
            return fail("failed");
        }
        if (!credit(world, to, other, key, amount)) {
            credit(world, id, player, key, amount);
            return fail("failed");
        }
        String toName = name(server, to);
        log(world, id, AtmData.SENT, key, amount, "", null, toName);
        log(world, to, AtmData.RECEIVED, key, amount, "", null, player.getName());
        AtmData.Entry note = new AtmData.Entry(world.getWorldTime(), AtmData.RECEIVED, key, AtmMoney.plain(amount),
                "", "", player.getName());
        if (other != null) {
            tell(other, note);
        } else {
            AtmData.get(world).notice(to, note);
        }
        return ok("sent", amount(key, amount), toName);
    }

    /** Sagt einem Spieler, dass Geld fuer ihn kam. */
    public static void tell(EntityPlayerMP player, AtmData.Entry note) {
        AtmNetwork.sendNotice(player, note);
    }

    /** Beim Einloggen: was fuer ihn kam, waehrend er weg war - und das Ganze von EMC/FE einbuchen. */
    public static void login(EntityPlayerMP player) {
        World world = player.getServerWorld();
        settle(world, player);
        List<AtmData.Entry> notes = AtmData.get(world).takeNotices(player.getUniqueID());
        if (!notes.isEmpty()) {
            player.sendMessage(new TextComponentTranslation("milifi.atm.notice.offline", notes.size()));
            for (AtmData.Entry note : notes) {
                tell(player, note);
            }
        }
    }
}
