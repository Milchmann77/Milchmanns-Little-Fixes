package net.milchmann77.milifi.atm;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;

/**
 * Das Konto von ForgeEssentials - nur ueber Reflection, milifi braucht FE
 * nicht zum Bauen:
 *
 *   APIRegistry.economy                  die Wirtschaft (Economy), null ohne das Modul
 *   economy.getWallet(EntityPlayerMP)    die Geldboerse eines Spielers, der da ist
 *   economy.getWallet(UserIdent.get(id)) ... oder eines, der nicht da ist
 *   wallet.get() / set(long)             der Stand, nur ganze Zahlen
 *   economy.currency(long)               wie die Waehrung heisst ("coin", "coins")
 *
 * Nur auf einem richtigen Server (Dedicated): im Einzelspieler und im LAN gibt
 * es kein ForgeEssentials-Konto. Klappt etwas nicht, gibt es das Konto bis zum
 * Neustart nicht - mit einer Zeile im Log.
 */
final class AtmFe {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static boolean broken;
    /** ForgeEssentials ist gar nicht da - nicht bei jedem Aufruf erneut suchen. */
    private static boolean missing;
    /** APIRegistry.economy, einmal gesucht: Die Abrechnung neuer Wuerfel fragt das sehr oft. */
    private static Field economyField;
    private static Method walletOfPlayer;
    private static Method walletOfIdent;
    private static Method identOf;
    private static Method get;
    private static Method set;
    private static Method currency;

    private AtmFe() {
    }

    /** Gibt es hier ein ForgeEssentials-Konto? */
    static boolean available() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        return !broken && server != null && server.isDedicatedServer() && economy() != null;
    }

    @Nullable
    private static Object economy() {
        if (missing) {
            return null;
        }
        try {
            if (economyField == null) {
                economyField = Class.forName("com.forgeessentials.api.APIRegistry").getField("economy");
            }
            return economyField.get(null);
        } catch (ClassNotFoundException e) {
            missing = true;
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    @Nullable
    private static Object wallet(UUID id, @Nullable EntityPlayerMP online) throws ReflectiveOperationException {
        Object economy = economy();
        if (economy == null) {
            return null;
        }
        if (walletOfPlayer == null && walletOfIdent == null) {
            for (Method m : economy.getClass().getMethods()) {
                if (!"getWallet".equals(m.getName()) || m.getParameterCount() != 1) {
                    continue;
                }
                Class<?> type = m.getParameterTypes()[0];
                if (EntityPlayerMP.class.isAssignableFrom(type) || type.isAssignableFrom(EntityPlayerMP.class)
                        && !type.getName().contains("UserIdent")) {
                    walletOfPlayer = m;
                } else if (type.getName().endsWith("UserIdent")) {
                    walletOfIdent = m;
                    identOf = type.getMethod("get", UUID.class);
                }
            }
        }
        if (online != null && walletOfPlayer != null) {
            return walletOfPlayer.invoke(economy, online);
        }
        if (walletOfIdent != null && identOf != null) {
            return walletOfIdent.invoke(economy, identOf.invoke(null, id));
        }
        return null;
    }

    private static void methods(Object wallet) throws NoSuchMethodException {
        if (get == null) {
            get = wallet.getClass().getMethod("get");
            set = wallet.getClass().getMethod("set", long.class);
        }
    }

    /** Der Stand, -1, wenn es kein Konto gibt. */
    static long get(UUID id, @Nullable EntityPlayerMP online) {
        if (!available()) {
            return -1L;
        }
        try {
            Object wallet = wallet(id, online);
            if (wallet == null) {
                return -1L;
            }
            methods(wallet);
            return Math.max(0L, ((Number) get.invoke(wallet)).longValue());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return -1L;
        }
    }

    /** Setzt den Stand. false: ging nicht. */
    static boolean set(UUID id, @Nullable EntityPlayerMP online, long value) {
        if (!available()) {
            return false;
        }
        try {
            Object wallet = wallet(id, online);
            if (wallet == null) {
                return false;
            }
            methods(wallet);
            set.invoke(wallet, Math.max(0L, value));
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /**
     * Bucht units ab, aber nur, wenn so viel da ist - Stand lesen und schreiben an
     * derselben Geldboerse. false: zu wenig, kein Konto oder ging nicht.
     */
    static boolean take(UUID id, @Nullable EntityPlayerMP online, long units) {
        return change(id, online, -units);
    }

    /** Schreibt units gut (eine Rueckbuchung). false: kein Konto oder ging nicht. */
    static boolean give(UUID id, @Nullable EntityPlayerMP online, long units) {
        return change(id, online, units);
    }

    private static boolean change(UUID id, @Nullable EntityPlayerMP online, long delta) {
        if (!available()) {
            return false;
        }
        try {
            Object wallet = wallet(id, online);
            if (wallet == null) {
                return false;
            }
            methods(wallet);
            long balance = Math.max(0L, ((Number) get.invoke(wallet)).longValue());
            if (delta < 0L ? balance < -delta : balance > Long.MAX_VALUE - delta) {
                return false;
            }
            set.invoke(wallet, balance + delta);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** Wie die Waehrung bei so vielen heisst - "" wenn unbekannt. */
    static String currency(long amount) {
        Object economy = available() ? economy() : null;
        if (economy == null) {
            return "";
        }
        try {
            if (currency == null) {
                currency = economy.getClass().getMethod("currency", long.class);
            }
            Object name = currency.invoke(economy, amount);
            return name == null ? "" : name.toString();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "";
        }
    }

    private static void fail(Throwable e) {
        if (!broken) {
            broken = true;
            LOG.warn("Geldautomat: ForgeEssentials-Konto nicht erreichbar - bis zum Neustart ohne.", e);
        }
    }
}
