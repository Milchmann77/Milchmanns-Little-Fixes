package net.milchmann77.milifi.compat.cubic;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.atm.AtmPay;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Eigene Dimensionen kosten: In Dimensionen, die Spieler selbst anlegen, kostet mit
 * Cubic Chunks jeder neu erzeugte Wuerfel (16x16x16 Bloecke):
 * <ul>
 * <li>Mystcraft (Descriptive Book): Geld - der Besitzer bezahlt vom
 * ForgeEssentials-Konto, wenn dort genug liegt, sonst mit EMC (atm/AtmPay). Besitzer
 * ist, wer das neue Buch als Erster benutzt hat (DimensionOwners); ohne bekannten
 * Besitzer kosten neue Wuerfel nichts - Zeitalter von frueher und aus Befehlen.</li>
 * <li>RFTools Dimensions: nur RF, 1000 RF je Euro (1000 RF = 1 EMC) - aus dem
 * Energiespeicher der Dimension, den ihr Dimension Builder fuellt (RftoolsEnergy).
 * Unterhalt kostet sie dafuer keinen mehr. Cheater-Dimensionen aus dem Kreativmodus
 * zahlen nichts.</li>
 * </ul>
 * Reicht es nicht fuer einen ganzen Wuerfel, entsteht dort kein neuer Wuerfel mehr,
 * bis wieder genug da ist. Was schon erzeugt ist, bleibt und laedt wie immer,
 * kostenlos.
 * <ul>
 * <li>Wer den Wuerfel ausloest, ist egal: Besucher, Maschinen, das Bevoelkern der
 * Nachbarwuerfel - bezahlt wird von der Dimension bzw. ihrem Besitzer.</li>
 * <li>Pause: Cubic Chunks bekommt "noch nicht" (BilledCubeGenerator) und gibt seinen
 * leeren Platzhalter zurueck, gespeichert wird nichts; in fehlende Wuerfel kommt kein
 * Spieler hinein. Ob wieder genug da ist, wird hoechstens einmal je Sekunde
 * nachgesehen. Damit es dazu gar nicht erst kommt, prueft DimensionEntry schon vor
 * dem Betreten und vor dem Anlegen eines Zeitalters.</li>
 * <li>Erstausstattung: Was RFTools beim Anlegen einer Dimension um ihren Spawn
 * erzeugt (Plattform mit Materieempfaenger), kostet nichts (starterBegin) - sonst
 * fehlte der Empfaenger, solange ihr Speicher noch leer ist.</li>
 * <li>Besitzer und Spieler in der Dimension erfahren im Chat, wenn sie stehen bleibt
 * und wenn es weitergeht, der Besitzer auch beim Einloggen. Im Log steht alle 5
 * Minuten, wie viele Wuerfel wer bezahlt hat.</li>
 * </ul>
 * Config: "Own dimensions: new cubes cost money?" - OFF, SERVER (nur auf einem
 * richtigen Server, nie im Einzelspieler oder LAN) oder ALWAYS (auch dort, zum
 * Ausprobieren). Gilt fuer Dimensionen, die danach geladen werden; der Preis ("Own
 * dimensions: euros per new cube?", fuer RFTools mal 1000 in RF) gilt sofort. Diese
 * Klasse kennt Cubic Chunks nicht - das tut nur BilledCubeGenerator (und CubeForecast).
 */
public final class CubeBilling {

    /** Wo neue Wuerfel in eigenen Dimensionen Geld kosten. */
    public enum BillingMode {
        /** Nirgends. */
        OFF,
        /** Nur auf einem richtigen Server (Dedicated) - nie im Einzelspieler oder LAN. */
        SERVER,
        /** Auch im Einzelspieler und LAN, zum Ausprobieren. */
        ALWAYS
    }

    /** Woher die Dimension kommt. */
    enum Kind {
        MYSTCRAFT("Mystcraft-Zeitalter"),
        RFTOOLS("RFTools-Dimension");

        final String noun;

        Kind(String noun) {
            this.noun = noun;
        }
    }

    static final String MYSTCRAFT_PROVIDER = "com.xcompwiz.mystcraft.world.WorldProviderMyst";
    static final String RFTOOLS_PROVIDER = "mcjty.rftoolsdim.dimensions.world.GenericWorldProvider";
    static final String RFTOOLS_MANAGER = "mcjty.rftoolsdim.dimensions.RfToolsDimensionManager";
    static final String MYSTCRAFT_AGEDATA = "com.xcompwiz.mystcraft.world.agedata.AgeData";

    /** So oft hoechstens wird nachgesehen, ob wieder genug Geld da ist. */
    static final long RETRY_MILLIS = 1000L;
    /** So lange gilt der gefundene Besitzer, dann wird neu nachgesehen. */
    static final long OWNER_MILLIS = 30000L;
    /** So oft steht im Log, was bezahlt wurde. */
    static final long REPORT_MILLIS = 300000L;
    /** So oft hoechstens wird gemeldet, dass eine Dimension stehen bleibt. */
    static final long NOTICE_MILLIS = 60000L;
    /** So lange hoechstens gilt eine Erstausstattung (falls ihr Ende ausbleibt). */
    static final long STARTER_MILLIS = 10000L;
    /** RF je Euro: 1000 RF = 1 EMC = 1 Euro. */
    static final long RF_PER_EURO = 1000L;

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Beleg fuer einen Wuerfel, der nichts gekostet hat. */
    static final Object FREE = new Object();

    /** Die Welten, in denen gerade abgerechnet wird. */
    static final List<Dim> DIMS = new CopyOnWriteArrayList<Dim>();

    /** Erstausstattung: diese Dimension erzeugt gerade kostenlos (bis starterUntil). */
    private static volatile int starterDim;
    private static volatile long starterUntil;

    private static boolean toldNotHere;
    private static boolean toldRftools;

    private CubeBilling() {
    }

    /** Kostet ein neuer Wuerfel hier Geld? Nach der Config und der Art des Servers. */
    static boolean active(@Nullable MinecraftServer server) {
        BillingMode mode = Milchmann77ConfigHandler.cubeBillingMode;
        if (server == null || mode == null || mode == BillingMode.OFF) {
            return false;
        }
        return mode == BillingMode.ALWAYS || server.isDedicatedServer();
    }

    /** Was ein neuer Wuerfel in einem Mystcraft-Zeitalter kostet, in Euro (die Config gilt sofort). */
    static long price() {
        return Math.max(0L, (long) Milchmann77ConfigHandler.cubeBillingPrice);
    }

    /**
     * Was ein neuer Wuerfel in einer RFTools-Dimension kostet, in RF: 1000 RF je Euro - im Pack gilt
     * 1000 RF = 1 EMC = 1 Euro, also bei 4096 Euro je Wuerfel 4.096.000 RF (1000 RF je Block).
     */
    static long rfPrice() {
        return price() * RF_PER_EURO;
    }

    /** Mystcraft oder RFTools Dimensions? Sonst null - dann ist es keine eigene Dimension. */
    @Nullable
    static Kind kind(@Nullable WorldProvider provider) {
        for (Class<?> c = provider == null ? null : provider.getClass(); c != null && c != Object.class;
                c = c.getSuperclass()) {
            if (MYSTCRAFT_PROVIDER.equals(c.getName())) {
                return Kind.MYSTCRAFT;
            }
            if (RFTOOLS_PROVIDER.equals(c.getName())) {
                return Kind.RFTOOLS;
            }
        }
        return null;
    }

    /**
     * Fuer BilledCubeGenerator.wrap, wenn Cubic Chunks einer Welt ihren Generator gibt:
     * Wird hier abgerechnet? Dann der Zustand der Welt, sonst null.
     */
    @Nullable
    static Dim open(WorldServer world) {
        Kind kind = kind(world.provider);
        if (kind == null) {
            return null;
        }
        MinecraftServer server = world.getMinecraftServer();
        int dimension = world.provider.getDimension();
        if (!active(server)) {
            if (Milchmann77ConfigHandler.cubeBillingMode == BillingMode.SERVER && !toldNotHere) {
                toldNotHere = true;
                LOG.info("Eigene Dimensionen: neue Wuerfel kosten nur auf einem richtigen Server etwas - hier"
                        + " (Einzelspieler/LAN) nicht ({} {}).", kind.noun, dimension);
            }
            return null;
        }
        for (Dim old : DIMS) {
            if (old.world == world) {
                DIMS.remove(old);
            }
        }
        Dim dim = new Dim(world, kind, dimension);
        DIMS.add(dim);
        if (kind == Kind.RFTOOLS) {
            LOG.info("Eigene Dimensionen: {} {} - jeder neue Wuerfel kostet {} RF aus ihrem Energiespeicher, Unterhalt"
                    + " keinen.", kind.noun, dimension, rfPrice());
        } else {
            LOG.info("Eigene Dimensionen: {} {} - jeder neue Wuerfel kostet seinen Besitzer {} Euro"
                    + " (ForgeEssentials-Konto, sonst EMC).", kind.noun, dimension, price());
        }
        return dim;
    }

    /** Der Zustand dieser Welt, null, wenn dort nicht abgerechnet wird. */
    @Nullable
    static Dim find(@Nullable World world) {
        if (world == null) {
            return null;
        }
        for (Dim dim : DIMS) {
            if (dim.world == world) {
                return dim;
            }
        }
        return null;
    }

    @Nullable
    static EntityPlayerMP online(@Nullable MinecraftServer server, @Nullable UUID id) {
        return server == null || id == null || server.getPlayerList() == null ? null
                : server.getPlayerList().getPlayerByUUID(id);
    }

    /**
     * Aus RFTools Dimensions (RfToolsDimensionManager.touchSpawnChunk, core/RftoolsPowerTransformer):
     * Was jetzt in dieser neuen Dimension entsteht, ist ihre Erstausstattung und kostet nichts.
     */
    public static void starterBegin(int dimension) {
        starterDim = dimension;
        starterUntil = System.currentTimeMillis() + STARTER_MILLIS;
    }

    /** ... und vorbei. */
    public static void starterEnd() {
        starterUntil = 0L;
    }

    private static boolean starter(int dimension) {
        return starterDim == dimension && System.currentTimeMillis() < starterUntil;
    }

    /** Eine Zahl fuer den Chat, mit dem Tausendertrenner aus der Sprache des Clients. */
    static ITextComponent number(long value) {
        String digits = Long.toString(Math.abs(value));
        int first = digits.length() % 3 == 0 ? 3 : digits.length() % 3;
        TextComponentString text = new TextComponentString((value < 0L ? "-" : "") + digits.substring(0, first));
        for (int i = first; i < digits.length(); i += 3) {
            text.appendSibling(new TextComponentTranslation("milifi.wallet.sep.thousands"));
            text.appendSibling(new TextComponentString(digits.substring(i, i + 3)));
        }
        return text;
    }

    // ------------------------------------------------------------------
    // Eine abgerechnete Welt
    // ------------------------------------------------------------------

    /** Zustand einer Welt, in der neue Wuerfel etwas kosten. */
    static final class Dim {

        /** Beleg fuer einen mit RF bezahlten Wuerfel. */
        static final class RfPaid {
            final long rf;

            RfPaid(long rf) {
                this.rf = rf;
            }
        }

        final WorldServer world;
        final Kind kind;
        final int dimension;

        private UUID owner;
        private String ownerName = "";
        private String name = "";
        private boolean cheater;
        private long ownerCheckedAt;
        private boolean ownerReported;

        private volatile boolean paused;
        private volatile long retryAt;
        /** Wann zuletzt gemeldet wurde, dass sie stehen bleibt. */
        private long noticeAt = -NOTICE_MILLIS;
        /** Gemeldet, dass sie steht - dann wird auch gemeldet, dass es weitergeht. */
        private boolean told;

        /** Seit der letzten Zeile im Log. */
        private long cubes;
        private long feUnits;
        private long emc;
        private long rf;
        private long since;

        Dim(WorldServer world, Kind kind, int dimension) {
            this.world = world;
            this.kind = kind;
            this.dimension = dimension;
            this.since = System.currentTimeMillis();
        }

        /** Zahlt die Dimension mit RF (RFTools) statt mit Geld (Mystcraft)? */
        boolean paysRf() {
            return kind == Kind.RFTOOLS;
        }

        /** Preis eines Wuerfels: Euro (Mystcraft) oder RF (RFTools). */
        long unitPrice() {
            return paysRf() ? rfPrice() : price();
        }

        /**
         * Bezahlt einen neuen Wuerfel, bevor er erzeugt wird. null: zu wenig - dann
         * nicht erzeugen. Sonst ein Beleg fuer refund (FREE, wenn er nichts kostet).
         */
        @Nullable
        synchronized Object pay() {
            long price = unitPrice();
            if (price <= 0L || starter(dimension)) {
                return FREE;
            }
            long now = System.currentTimeMillis();
            if (paused && now < retryAt) {
                return null;
            }
            Object receipt;
            if (paysRf()) {
                owner(now);
                if (cheater) {
                    return FREE;
                }
                int paid = RftoolsEnergy.take(world, dimension, price);
                if (paid < 0) {
                    return FREE;
                }
                receipt = paid > 0 ? new RfPaid(price) : null;
            } else {
                UUID payer = owner(now);
                if (payer == null) {
                    return FREE;
                }
                receipt = AtmPay.pay(world.getMinecraftServer(), payer, price);
            }
            if (receipt == null) {
                retryAt = now + RETRY_MILLIS;
                if (!paused) {
                    paused = true;
                    // Kommt das Geld tropfenweise (etwa EMC aus einem Kondensator, RF aus dem
                    // Builder), wechselt das jede Sekunde - gemeldet wird hoechstens einmal je Minute.
                    if (now - noticeAt >= NOTICE_MILLIS) {
                        noticeAt = now;
                        told = true;
                        stopped(price);
                    }
                }
                return null;
            }
            if (paused) {
                paused = false;
                if (told) {
                    told = false;
                    resumed(price);
                }
            }
            count(receipt, 1);
            return receipt;
        }

        /** Der Wuerfel ist doch nicht entstanden: zurueck. */
        synchronized void refund(@Nullable Object paid) {
            if (paid instanceof AtmPay.Receipt) {
                AtmPay.Receipt receipt = (AtmPay.Receipt) paid;
                AtmPay.refund(world.getMinecraftServer(), receipt);
                count(receipt, -1);
            } else if (paid instanceof RfPaid) {
                if (!RftoolsEnergy.give(world, dimension, ((RfPaid) paid).rf)) {
                    LOG.warn("Eigene Dimensionen: {} RF fuer {} liessen sich nicht zurueckbuchen.", ((RfPaid) paid).rf,
                            describe());
                }
                count(paid, -1);
            }
        }

        /** Gerade keine neuen Wuerfel, und es ist noch nicht Zeit, wieder nachzusehen. */
        boolean waiting() {
            return paused && System.currentTimeMillis() < retryAt;
        }

        /** Steht diese Dimension, und gehoert sie diesem Spieler? */
        boolean pausedFor(UUID player) {
            return paused && player != null && player.equals(owner);
        }

        /**
         * Wie viele neue Wuerfel jetzt bezahlt werden koennten - Long.MAX_VALUE, wenn sie
         * nichts kosten (kein Besitzer, Cheater-Dimension, Preis 0, Speicher nicht lesbar).
         */
        synchronized long affordable() {
            long price = unitPrice();
            if (price <= 0L) {
                return Long.MAX_VALUE;
            }
            if (paysRf()) {
                owner(System.currentTimeMillis());
                long stored = cheater ? -1L : RftoolsEnergy.stored(world, dimension);
                return stored < 0L ? Long.MAX_VALUE : stored / price;
            }
            UUID payer = owner(System.currentTimeMillis());
            return payer == null ? Long.MAX_VALUE : AtmPay.affordable(world.getMinecraftServer(), payer, price);
        }

        /** Was die RFTools-Dimension gespeichert hat (fuer Meldungen), sonst 0. */
        long storedRf() {
            return paysRf() ? Math.max(0L, RftoolsEnergy.stored(world, dimension)) : 0L;
        }

        /** Der Besitzer, null, wenn keiner bekannt ist. */
        @Nullable
        synchronized UUID payer() {
            return owner(System.currentTimeMillis());
        }

        private void count(Object receipt, int sign) {
            cubes += sign;
            if (receipt instanceof RfPaid) {
                rf += sign * ((RfPaid) receipt).rf;
            } else if (receipt instanceof AtmPay.Receipt) {
                AtmPay.Receipt paid = (AtmPay.Receipt) receipt;
                if (paid.source == AtmPay.Source.FE) {
                    feUnits += sign * paid.units;
                } else {
                    emc += sign * paid.units;
                }
            }
        }

        /** Der Besitzer - alle 30 Sekunden neu nachgesehen. null: keiner bekannt. */
        @Nullable
        private UUID owner(long now) {
            if (ownerReported && now - ownerCheckedAt < OWNER_MILLIS) {
                return owner;
            }
            ownerCheckedAt = now;
            DimensionOwners.Owner found;
            if (kind == Kind.RFTOOLS) {
                Object[] info = rftools(world, dimension);
                found = (DimensionOwners.Owner) info[0];
                name = (String) info[1];
                cheater = RftoolsEnergy.cheater(world, dimension);
            } else {
                found = DimensionOwners.of(world.getMinecraftServer(), dimension);
                name = mystcraftName(dimension);
            }
            UUID before = owner;
            owner = found == null ? null : found.id;
            ownerName = found == null ? "" : found.name;
            if (!ownerReported || !Objects.equals(before, owner)) {
                ownerReported = true;
                if (paysRf()) {
                    LOG.info("Eigene Dimensionen: {} gehoert {} - jeder neue Wuerfel kostet {} RF aus ihrem"
                            + " Speicher{}.",
                            describe(), owner == null ? "niemandem" : ownerLabel(), rfPrice(),
                            cheater ? " (Cheater-Dimension: nichts)" : "");
                } else if (owner == null) {
                    LOG.info("Eigene Dimensionen: {} hat keinen bekannten Besitzer - neue Wuerfel dort kosten nichts.",
                            describe());
                } else {
                    LOG.info("Eigene Dimensionen: {} gehoert {} - jeder neue Wuerfel kostet {} Euro.", describe(),
                            ownerLabel(), price());
                }
            }
            return owner;
        }

        /** Fuer den Chat: "Name (Nummer)" oder nur die Nummer. */
        String label() {
            return name == null || name.isEmpty() ? Integer.toString(dimension) : name + " (" + dimension + ")";
        }

        /** Fuers Log. */
        String describe() {
            return kind.noun + " " + label();
        }

        String ownerLabel() {
            if (ownerName != null && !ownerName.isEmpty()) {
                return ownerName;
            }
            String known = owner == null ? null : UsernameCache.getLastKnownUsername(owner);
            return known != null ? known : String.valueOf(owner);
        }

        private void stopped(long price) {
            MinecraftServer server = world.getMinecraftServer();
            EntityPlayerMP online = online(server, owner);
            if (paysRf()) {
                LOG.info("Eigene Dimensionen: {} waechst nicht weiter - ihr Energiespeicher hat keine {} RF mehr.",
                        describe(), price);
                tell(online, new TextComponentTranslation("milifi.cubebilling.rf.paused.owner", label(), number(price)),
                        "milifi.cubebilling.rf.paused.visitor", label());
                return;
            }
            LOG.info("Eigene Dimensionen: {} waechst nicht weiter - {} hat weder auf dem ForgeEssentials-Konto noch"
                    + " als EMC {} Euro{}.", describe(), ownerLabel(), price,
                    online == null ? " (nicht online - EMC zaehlt nur, wenn er da ist)" : "");
            tell(online, new TextComponentTranslation("milifi.cubebilling.paused.owner", label(), Long.toString(price)),
                    "milifi.cubebilling.paused.visitor", label(), ownerLabel());
            AtmPay.flush(server, true);
        }

        private void resumed(long price) {
            EntityPlayerMP online = online(world.getMinecraftServer(), owner);
            if (paysRf()) {
                LOG.info("Eigene Dimensionen: {} waechst wieder - ihr Speicher hat wieder {} RF.", describe(), price);
                tell(online, new TextComponentTranslation("milifi.cubebilling.rf.resumed.owner", label(),
                        number(price)), "milifi.cubebilling.resumed.visitor", label());
                return;
            }
            LOG.info("Eigene Dimensionen: {} waechst wieder - {} kann neue Wuerfel bezahlen.", describe(),
                    ownerLabel());
            tell(online, new TextComponentTranslation("milifi.cubebilling.resumed.owner", label(),
                    Long.toString(price)), "milifi.cubebilling.resumed.visitor", label());
        }

        /**
         * Dem Besitzer seine Meldung, allen anderen in der Dimension die fuer Besucher. Scheitert
         * das Verschicken, wird trotzdem weiter erzeugt bzw. angehalten.
         */
        private void tell(@Nullable EntityPlayerMP online, TextComponentTranslation toOwner, String visitorKey,
                Object... visitorArgs) {
            try {
                if (online != null) {
                    online.sendMessage(toOwner);
                }
                for (EntityPlayer player : world.playerEntities.toArray(new EntityPlayer[0])) {
                    if (player instanceof EntityPlayerMP && !player.getUniqueID().equals(owner)) {
                        player.sendMessage(new TextComponentTranslation(visitorKey, visitorArgs));
                    }
                }
            } catch (RuntimeException e) {
                LOG.warn("Eigene Dimensionen: Meldung in {} liess sich nicht verschicken.", describe(), e);
            }
        }

        /** Was seit der letzten Zeile bezahlt wurde, ins Log - alle 5 Minuten oder zum Schluss. */
        synchronized void report(long now, boolean last) {
            if (cubes <= 0L) {
                since = now;
                return;
            }
            if (!last && now - since < REPORT_MILLIS) {
                return;
            }
            long minutes = Math.max(1L, (now - since + 30000L) / 60000L);
            if (paysRf()) {
                LOG.info("Eigene Dimensionen: {} - {} neue Wuerfel in {} min, bezahlt mit {} RF aus ihrem Speicher.",
                        describe(), cubes, minutes, rf);
            } else {
                LOG.info("Eigene Dimensionen: {} - {} neue Wuerfel in {} min, bezahlt von {}: {}"
                        + " ForgeEssentials-Einheiten, {} EMC.", describe(), cubes, minutes, ownerLabel(), feUnits,
                        emc);
            }
            cubes = 0L;
            feUnits = 0L;
            emc = 0L;
            rf = 0L;
            since = now;
        }
    }

    // ------------------------------------------------------------------
    // Besitzer und Namen aus den Mods - nur ueber Reflection
    // ------------------------------------------------------------------

    /** RFTools Dimensions: {Besitzer oder null, Name der Dimension}. */
    static Object[] rftools(World world, int dimension) {
        try {
            Class<?> manager = Class.forName(RFTOOLS_MANAGER);
            Object instance = manager.getMethod("getDimensionManager", World.class).invoke(null, world);
            Object info = instance == null ? null
                    : manager.getMethod("getDimensionInformation", int.class).invoke(instance, dimension);
            if (info == null) {
                return new Object[] {null, ""};
            }
            Object id = info.getClass().getMethod("getOwner").invoke(info);
            Object ownerName = info.getClass().getMethod("getOwnerName").invoke(info);
            Object name = info.getClass().getMethod("getName").invoke(info);
            DimensionOwners.Owner owner = id instanceof UUID
                    ? new DimensionOwners.Owner((UUID) id, ownerName == null ? "" : ownerName.toString()) : null;
            return new Object[] {owner, name == null ? "" : name.toString()};
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!toldRftools) {
                toldRftools = true;
                LOG.warn("Eigene Dimensionen: RFTools Dimensions nennt seinen Dimensionen keinen Besitzer und"
                        + " Namen.", e);
            }
            return new Object[] {null, ""};
        }
    }

    /** Der Name eines Mystcraft-Zeitalters, "" wenn unbekannt. */
    static String mystcraftName(int dimension) {
        try {
            Class<?> ageData = Class.forName(MYSTCRAFT_AGEDATA);
            Object age = ageData.getMethod("getAge", int.class, boolean.class).invoke(null, dimension, false);
            Object name = age == null ? null : ageData.getMethod("getAgeName").invoke(age);
            return name == null ? "" : name.toString();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // Ereignisse (proxy/CommonProxy meldet die Klasse an, nur mit Cubic Chunks)
    // ------------------------------------------------------------------

    /** Geaenderte EMC-Staende an die Clients, alle 5 Minuten eine Zeile im Log. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }
        AtmPay.flush(server, false);
        if (!DIMS.isEmpty()) {
            long now = System.currentTimeMillis();
            for (Dim dim : DIMS) {
                dim.report(now, false);
            }
        }
    }

    /** Beim Einloggen: Steht eine eigene Dimension, weil das Geld oder die Energie fehlt? */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP) || event.player.world.isRemote || DIMS.isEmpty()) {
            return;
        }
        UUID id = event.player.getUniqueID();
        for (Dim dim : DIMS) {
            if (dim.pausedFor(id)) {
                event.player.sendMessage(dim.paysRf()
                        ? new TextComponentTranslation("milifi.cubebilling.rf.login", dim.label(), number(rfPrice()))
                        : new TextComponentTranslation("milifi.cubebilling.login", dim.label(),
                                Long.toString(price())));
            }
        }
    }

    /** Eine Welt wird entladen: ihr Zustand faellt weg (mit einer letzten Zeile im Log). */
    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world == null || world.isRemote || DIMS.isEmpty()) {
            return;
        }
        for (Dim dim : DIMS) {
            if (dim.world == world) {
                DIMS.remove(dim);
                dim.report(System.currentTimeMillis(), true);
            }
        }
    }
}
