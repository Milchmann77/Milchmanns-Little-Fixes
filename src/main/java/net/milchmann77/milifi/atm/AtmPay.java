package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/**
 * Bezahlen mit Geld, das woanders liegt - fuer Kosten, die milifi selbst erhebt
 * (bisher: neue Wuerfel in eigenen Dimensionen, compat/cubic/CubeBilling). Der
 * ganze Betrag kommt immer von einem Konto, nie geteilt:
 * <ol>
 * <li>vom Konto bei ForgeEssentials, wenn dort genug liegt - auch fuer Spieler,
 * die nicht da sind (nach UUID), aber nur auf einem richtigen Server. Euro werden
 * mit dem Kurs des Geldautomaten ("ATM: euros per ForgeEssentials unit") in ganze
 * Einheiten umgerechnet, aufgerundet;</li>
 * <li>sonst mit EMC von ProjectE, 1 EMC = 1 Euro - nur fuer Spieler, die gerade
 * da sind (ProjectE haelt den Stand an der Spielerfigur).</li>
 * </ol>
 * Was milifi an Nachkommastellen fuer EMC und ForgeEssentials verwahrt (AtmData),
 * bleibt dabei unberuehrt.
 *
 * Den EMC-Stand schickt ProjectE nur zusammen mit dem ganzen Wissen des Spielers
 * an den Client. Deshalb geht er nicht nach jeder Zahlung hinaus, sondern
 * hoechstens alle 5 Sekunden (flush, jeden Server-Tick aufgerufen). Der Server
 * rechnet immer mit dem richtigen Stand.
 */
public final class AtmPay {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Woher das Geld kam. */
    public enum Source {
        FE, EMC
    }

    /** Eine Zahlung - fuer die Rueckbuchung und das Log. */
    public static final class Receipt {
        public final Source source;
        public final UUID payer;
        /** ForgeEssentials-Einheiten bzw. EMC. */
        public final long units;

        Receipt(Source source, UUID payer, long units) {
            this.source = source;
            this.payer = payer;
            this.units = units;
        }
    }

    /** So oft hoechstens geht ein geaenderter EMC-Stand an den Client. */
    static final long EMC_SYNC_MILLIS = 5000L;

    private static final Set<UUID> EMC_CHANGED = new HashSet<UUID>();
    private static long emcSyncedAt;

    /** Zuletzt umgerechnet - die Abrechnung fragt immer wieder denselben Betrag. */
    private static long lastEuros = -1L;
    private static BigDecimal lastRate;
    private static long lastUnits;

    private AtmPay() {
    }

    /**
     * Bezahlt euros: vom ForgeEssentials-Konto, wenn dort genug liegt, sonst mit EMC,
     * wenn davon genug da ist. null: weder noch (oder nichts davon erreichbar) - dann
     * wurde nichts abgebucht.
     */
    @Nullable
    public static synchronized Receipt pay(@Nullable MinecraftServer server, UUID payer, long euros) {
        if (payer == null || euros <= 0L) {
            return null;
        }
        EntityPlayerMP online = online(server, payer);
        long units = feUnits(euros);
        if (AtmFe.take(payer, online, units)) {
            return new Receipt(Source.FE, payer, units);
        }
        if (online != null && AtmBank.projectE() && AtmEmc.take(online, euros)) {
            EMC_CHANGED.add(payer);
            return new Receipt(Source.EMC, payer, euros);
        }
        return null;
    }

    /**
     * Wie oft euros jetzt ganz bezahlt werden koennten - so, wie pay() es taete: erst vom
     * ForgeEssentials-Konto, solange es einen ganzen Betrag traegt, dann mit EMC (nur,
     * wenn der Spieler da ist). Abgebucht wird nichts.
     */
    public static synchronized long affordable(@Nullable MinecraftServer server, UUID payer, long euros) {
        if (payer == null || euros <= 0L) {
            return Long.MAX_VALUE;
        }
        EntityPlayerMP online = online(server, payer);
        long count = 0L;
        long units = feUnits(euros);
        long fe = AtmFe.get(payer, online);
        if (fe > 0L && units > 0L) {
            count += fe / units;
        }
        if (online != null && AtmBank.projectE()) {
            long emc = AtmEmc.get(online);
            if (emc > 0L) {
                count += emc / euros;
            }
        }
        return count;
    }

    /** Bucht eine Zahlung zurueck - auf dasselbe Konto. */
    public static synchronized void refund(@Nullable MinecraftServer server, @Nullable Receipt receipt) {
        if (receipt == null || receipt.units <= 0L) {
            return;
        }
        EntityPlayerMP online = online(server, receipt.payer);
        boolean back;
        if (receipt.source == Source.FE) {
            back = AtmFe.give(receipt.payer, online, receipt.units);
        } else {
            back = online != null && AtmBank.projectE() && AtmEmc.give(online, receipt.units);
            if (back) {
                EMC_CHANGED.add(receipt.payer);
            }
        }
        if (!back) {
            LOG.warn("Bezahlen: {} {} fuer {} liessen sich nicht zurueckbuchen.", receipt.units,
                    receipt.source == Source.FE ? "ForgeEssentials-Einheiten" : "EMC", receipt.payer);
        }
    }

    /** Schickt geaenderte EMC-Staende an ihre Spieler - jeden Server-Tick aufrufen; force: gleich jetzt. */
    public static synchronized void flush(@Nullable MinecraftServer server, boolean force) {
        if (EMC_CHANGED.isEmpty() || server == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!force && now - emcSyncedAt < EMC_SYNC_MILLIS) {
            return;
        }
        emcSyncedAt = now;
        if (AtmBank.projectE()) {
            for (UUID id : EMC_CHANGED) {
                EntityPlayerMP player = online(server, id);
                if (player != null) {
                    AtmEmc.sync(player);
                }
            }
        }
        EMC_CHANGED.clear();
    }

    @Nullable
    private static EntityPlayerMP online(@Nullable MinecraftServer server, UUID id) {
        return server == null || server.getPlayerList() == null ? null : server.getPlayerList().getPlayerByUUID(id);
    }

    /** Euro in ganze ForgeEssentials-Einheiten, aufgerundet (Kurs des Geldautomaten). */
    public static synchronized long feUnits(long euros) {
        BigDecimal rate = AtmBank.feRate();
        if (euros != lastEuros || !rate.equals(lastRate)) {
            BigDecimal units = BigDecimal.valueOf(Math.max(0L, euros)).divide(rate, 0, RoundingMode.CEILING);
            lastUnits = units.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0 ? Long.MAX_VALUE : units.longValue();
            lastEuros = euros;
            lastRate = rate;
        }
        return lastUnits;
    }
}
