package net.milchmann77.milifi.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.core.ItemIdNet;
import net.milchmann77.milifi.core.ItemIdTransformer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Items mit Nummern ueber 32767 (moeglich durch RoughlyEnoughIDs) gehen nur
 * heil uebers Netz, wenn BEIDE Seiten milifis angepasstes PacketBuffer haben
 * (core/ItemIdTransformer, core/ItemIdNet). Fehlt es auf einer Seite, flog der
 * Gast beim ersten solchen Item raus - etwa wenn jemand eine pinke Spitzhacke
 * droppt.
 *
 * Darum:
 *
 * - Jede Seite prueft selbst, ob es im laufenden Spiel wirklich greift
 *   (ItemIdNet.selfTest: einen Stapel schreiben und lesen) - nicht nur, ob der
 *   Transformer lief. Das Ergebnis steht im Log ("Item-IDs: Selbsttest ...").
 * - Besteht der Client den Selbsttest, meldet er das schon beim Verbinden:
 *   Er meldet einen Kanal mehr an (CAPABLE_CHANNEL). Die Liste der Kanaele
 *   bekommt der Server waehrend des Handshakes, lange bevor er das erste Item
 *   schickt - so ein Gast bekommt von Anfang an die echten Items. Auf eine
 *   Antwort spaeter kommt es dann nicht mehr an.
 * - Meldet ein Gast das nicht (aeltere Jar, Selbsttest nicht bestanden),
 *   bekommt er Items ueber 32767 zunaechst nur als Platzhalter - eine Barriere
 *   mit dem Namen des Items (ItemIdNet.writePlaceholder). So fliegt er nicht
 *   schon beim Beitreten raus, falls er sie nicht lesen kann. (Der Gastgeber im
 *   LAN teilt sich das Spiel mit dem Server und ist nie betroffen.)
 * - Der Server fragt jeden Gast gleich nach dem Beitreten (Hello -> Reply) -
 *   fuers Log und fuer den Vergleich der Jars. Kann er lange Nummern lesen,
 *   bekommt er ab da die echten Items, und Inventar und Umgebung werden neu
 *   geschickt - auch wenn die Antwort erst spaet kommt: Beim Beitreten hat ein
 *   Client mit vielen Mods oft lange zu tun, die Antwort kam schon einmal nach
 *   den zehn Sekunden, die der Server damals wartete, und wurde verworfen - der
 *   Gast hatte dann nur Barrieren. Kann er es nicht, gibt es Platzhalter,
 *   und er und der Gastgeber bekommen eine Meldung, warum - oder er wird
 *   getrennt, wenn die Config das will (Kick).
 * - Antwortet er gar nicht (milifi ohne diese Pruefung), bleibt es bei dem, was
 *   er beim Verbinden gemeldet hat; ohne Meldung bei den Platzhaltern, mit
 *   einem Hinweis an den Gastgeber.
 * - Eine andere milifi-Jar (anderer Fingerabdruck der Datei) gibt einen Hinweis.
 */
public final class ItemIdCheck {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** So lange wartet der Server auf die Antwort, bevor er den Gastgeber warnt, in Ticks. Spaeter gilt sie trotzdem. */
    static final int TIMEOUT_TICKS = 600;

    /**
     * Diesen Kanal meldet ein Client nur an, wenn sein Selbsttest bestanden ist - der
     * Server sieht ihn in der Liste der Kanaele beim Verbinden. Uebertragen wird darauf nichts.
     */
    public static final String CAPABLE_CHANNEL = "milifi_wide_ids";

    /** Was ein Gast ohne die Anpassung bekommt. */
    public enum GuestMode {
        /** Platzhalter statt Items ueber 32767 - er bleibt im Spiel. */
        PLACEHOLDER,
        /** Gleich trennen, mit Meldung. */
        KICK
    }

    private static SimpleNetworkWrapper channel;
    private static String build;
    private static ItemIdNet.Result local;

    /** Wer gefragt wurde und bis wann er antworten sollte (Server-Tick). Nur auf dem Server-Thread. */
    private static final Map<UUID, Long> AWAITING = new HashMap<UUID, Long>();
    /** Wer bis dahin nicht geantwortet hat - seine Antwort gilt auch spaeter noch. Nur auf dem Server-Thread. */
    private static final Set<UUID> LATE = new HashSet<UUID>();
    private static long serverTicks;

    private ItemIdCheck() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_idcheck");
        channel.registerMessage(Hello.Handler.class, Hello.class, 0, Side.CLIENT);
        channel.registerMessage(Reply.Handler.class, Reply.class, 1, Side.SERVER);
        LOG.info("Item-IDs: milifi-Jar {}, Kern (Transformer) {}.", build(),
                ItemIdTransformer.active ? "aktiv" : "NICHT aktiv");
    }

    /** Wenn alle Items angemeldet sind: der Selbsttest fuers Log. */
    public static void loadComplete() {
        ItemIdNet.Result result = test();
        if (result.ok()) {
            LOG.info("Item-IDs: Selbsttest bestanden - {}.", result);
            announce();
        } else {
            LOG.error("Item-IDs: Selbsttest NICHT bestanden - {}. Items mit Nummern ueber 32767 werfen LAN-Gaeste "
                    + "raus. Transformer lief: {}. Danach passen PacketBuffer noch an: {}", result,
                    ItemIdTransformer.active ? "ja" : "nein", transformersAfterMilifi());
        }
    }

    /**
     * Nach bestandenem Selbsttest: den Kanal anmelden, an dem ein Server beim Verbinden
     * erkennt, dass dieses Spiel lange Nummern lesen kann. Angemeldete Kanaele schickt
     * Forge bei jedem Verbinden mit - ganz am Anfang, vor allen Items.
     */
    static void announce() {
        try {
            if (!NetworkRegistry.INSTANCE.hasChannel(CAPABLE_CHANNEL, Side.CLIENT)) {
                NetworkRegistry.INSTANCE.newChannel(CAPABLE_CHANNEL);
            }
        } catch (RuntimeException e) {
            LOG.warn("Item-IDs: Kanal {} nicht angemeldet - ein Server erkennt erst an der Antwort, dass dieses "
                    + "Spiel lange Nummern liest.", CAPABLE_CHANNEL, e);
        }
    }

    /** Der Selbsttest dieses Spiels - jedes Mal neu, die Nummern koennen sich beim Beitreten aendern. */
    static ItemIdNet.Result test() {
        local = ItemIdNet.selfTest();
        return local;
    }

    /** Die Transformer, die nach milifi noch an jeder Klasse arbeiten - fuers Log, wenn etwas fehlt. */
    static String transformersAfterMilifi() {
        try {
            List<IClassTransformer> all = Launch.classLoader.getTransformers();
            StringBuilder out = new StringBuilder();
            boolean after = false;
            for (IClassTransformer t : all) {
                if (t instanceof ItemIdTransformer) {
                    after = true;
                    continue;
                }
                if (after) {
                    out.append(out.length() == 0 ? "" : ", ").append(t.getClass().getName());
                }
            }
            return after ? out.toString() : "(milifi-Transformer nicht in der Liste)";
        } catch (RuntimeException | LinkageError e) {
            return "?";
        }
    }

    /** Der Fingerabdruck der eigenen milifi-Jar (SHA-1, 12 Zeichen) - "dev" ohne Jar. */
    static synchronized String build() {
        if (build == null) {
            build = fingerprint();
        }
        return build;
    }

    private static String fingerprint() {
        ModContainer mod = Loader.instance().getIndexedModList().get(Milchmann77Constants.MODID);
        File source = mod == null ? null : mod.getSource();
        if (source == null || !source.isFile()) {
            return "dev";
        }
        try (InputStream in = new FileInputStream(source)) {
            MessageDigest sha = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                sha.update(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : sha.digest()) {
                hex.append(String.format("%02x", b));
            }
            return hex.substring(0, 12);
        } catch (IOException | NoSuchAlgorithmException e) {
            return "?";
        }
    }

    // ------------------------------------------------------------------
    // Server
    // ------------------------------------------------------------------

    /**
     * Im Handshake, noch vor dem Beitreten: die Kanaele des Clients. Ist
     * CAPABLE_CHANNEL dabei, hat sein milifi den Selbsttest bestanden.
     * Kommt im Netzwerk-Thread - am Kanal merken reicht.
     */
    @SubscribeEvent
    public static void onChannels(FMLNetworkEvent.CustomPacketRegistrationEvent<?> event) {
        if (event.getSide() == Side.SERVER && "REGISTER".equals(event.getOperation()) && event.getManager() != null
                && event.getRegistrations().contains(CAPABLE_CHANNEL)) {
            ItemIdNet.setCapable(event.getManager().channel());
        }
    }

    /**
     * Ein Gast verbindet sich, gleich bevor er die ersten Items bekommt: Hat er
     * gemeldet, dass er lange Nummern lesen kann, bekommt er die echten Items.
     * Sonst Platzhalter, bis er es bestaetigt - so kommt er auch mit solchen
     * Items im Inventar ins Spiel. Der eigene Client des Gastgebers bekommt
     * Pakete ohne Bytes und ist nicht betroffen.
     */
    @SubscribeEvent
    public static void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
        if (!event.isLocal() && event.getManager() != null) {
            Channel net = event.getManager().channel();
            ItemIdNet.setNarrow(net, !ItemIdNet.isCapable(net));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP) || channel == null) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        MinecraftServer server = player.getServer();
        if (server == null || isHost(server, player)) {
            return;
        }
        ItemIdNet.Result mine = test();
        LATE.remove(player.getUniqueID());
        AWAITING.put(player.getUniqueID(), serverTicks + TIMEOUT_TICKS);
        LOG.info("Item-IDs: {} verbunden - {}.", player.getName(), ItemIdNet.isNarrow(channelOf(player))
                ? "hat nicht gemeldet, dass er lange Nummern lesen kann: Platzhalter, bis er antwortet"
                : "liest lange Nummern (beim Verbinden gemeldet): echte Items");
        channel.sendTo(new Hello(build(), mine.ok()), player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        AWAITING.remove(event.player.getUniqueID());
        LATE.remove(event.player.getUniqueID());
    }

    private static Channel channelOf(EntityPlayerMP player) {
        return player.connection == null || player.connection.getNetworkManager() == null ? null
                : player.connection.getNetworkManager().channel();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        serverTicks++;
        if (AWAITING.isEmpty()) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        for (Iterator<Map.Entry<UUID, Long>> it = AWAITING.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, Long> entry = it.next();
            if (serverTicks < entry.getValue()) {
                continue;
            }
            it.remove();
            EntityPlayerMP player = server == null ? null : server.getPlayerList().getPlayerByUUID(entry.getKey());
            if (player == null) {
                continue;
            }
            LATE.add(entry.getKey());   // antwortet er doch noch, gilt das
            if (!ItemIdNet.isNarrow(channelOf(player))) {
                LOG.info("Item-IDs: {} hat noch nicht geantwortet - er hat beim Verbinden gemeldet, dass er lange "
                        + "Nummern lesen kann, und bekommt die echten Items.", player.getName());
                continue;
            }
            LOG.warn("Item-IDs: {} hat nicht geantwortet - milifi ohne diese Pruefung (aeltere Jar?). Er bekommt "
                    + "Items mit Nummern ueber 32767 als Platzhalter, bis er doch noch antwortet.", player.getName());
            tellHost(server, new TextComponentTranslation("milifi.idcheck.silent", player.getName()));
        }
    }

    /** Die Antwort des Clients - auf dem Server-Thread. Kommt sie spaet, gilt sie trotzdem. */
    static void evaluate(EntityPlayerMP player, Reply reply) {
        UUID id = player.getUniqueID();
        boolean late = false;
        if (AWAITING.remove(id) == null) {
            if (!LATE.remove(id)) {
                return;   // nicht gefragt oder schon erledigt
            }
            late = true;
        }
        MinecraftServer server = player.getServer();
        String serverBuild = build();
        ItemIdNet.Result mine = local != null ? local : test();
        boolean clientRead = reply.read;
        boolean clientWrite = reply.write != 0;
        LOG.info("Item-IDs: {} - milifi {} (lesen {}, schreiben {}, hoechste Nummer {}), Server {} ({}){}.",
                player.getName(), reply.build, clientRead ? "ok" : "FEHLT",
                reply.write < 0 ? "nicht pruefbar" : clientWrite ? "ok" : "FEHLT", reply.maxId, serverBuild, mine,
                late ? " - Antwort kam spaet, gilt trotzdem" : "");

        Channel net = channelOf(player);
        boolean narrow = ItemIdNet.isNarrow(net);
        String who = !clientRead && !mine.ok() ? "both" : !clientRead ? "client" : !mine.ok() ? "server" : null;
        if (clientRead && narrow) {
            // Er kann sie lesen: ab jetzt die echten Items - und was er schon als Platzhalter hat, neu.
            ItemIdNet.setNarrow(net, false);
            resync(player);
            LOG.info("Item-IDs: {} bekommt ab jetzt die echten Items.", player.getName());
        } else if (!clientRead && !narrow && net != null) {
            // Beim Verbinden hiess es ja, jetzt nein: lieber Platzhalter als ein Rauswurf.
            ItemIdNet.setNarrow(net, true);
            resync(player);
        }
        if (who != null) {
            if (Milchmann77ConfigHandler.itemIdGuests == GuestMode.KICK && !clientRead) {
                player.connection.disconnect(new TextComponentTranslation("milifi.idcheck.kick." + who,
                        serverBuild, reply.build));
                return;
            }
            ITextComponent warning = new TextComponentTranslation(
                    clientRead ? "milifi.idcheck.warn." + who : "milifi.idcheck.placeholders." + who,
                    player.getName()).setStyle(new Style().setColor(TextFormatting.RED));
            player.sendMessage(warning);
            tellHost(server, warning);
        } else if (!clientWrite) {
            ITextComponent warning = new TextComponentTranslation("milifi.idcheck.warn.write", player.getName())
                    .setStyle(new Style().setColor(TextFormatting.RED));
            player.sendMessage(warning);
            tellHost(server, warning);
        }
        if (!serverBuild.equals(reply.build)) {
            ITextComponent hint = new TextComponentTranslation("milifi.idcheck.different", player.getName(),
                    serverBuild, reply.build).setStyle(new Style().setColor(TextFormatting.YELLOW));
            player.sendMessage(hint);
            tellHost(server, hint);
        }
    }

    /**
     * Schickt Inventar und Umgebung neu - was er bis eben als Platzhalter
     * bekommen hat, kommt jetzt richtig an: Die Wesen um ihn (Items am Boden,
     * Rahmen, andere Spieler mit dem, was sie halten) verschwinden kurz und
     * kommen mit dem naechsten Tick wieder.
     */
    static void resync(EntityPlayerMP player) {
        player.sendContainerToPlayer(player.inventoryContainer);
        if (player.openContainer != null && player.openContainer != player.inventoryContainer) {
            player.sendContainerToPlayer(player.openContainer);
        }
        player.getServerWorld().getEntityTracker().removePlayerFromTrackers(player);
    }

    /** Im LAN: der Spieler, dem das Spiel gehoert - er teilt sich PacketBuffer mit dem Server. */
    private static boolean isHost(MinecraftServer server, EntityPlayerMP player) {
        return !server.isDedicatedServer() && player.getName().equals(server.getServerOwner());
    }

    /** An den Gastgeber (LAN) oder an alle Operatoren (Server), dazu ins Log. */
    private static void tellHost(MinecraftServer server, ITextComponent text) {
        if (server == null) {
            return;
        }
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            boolean host = isHost(server, player);
            boolean op = server.getPlayerList().canSendCommands(player.getGameProfile());
            if (host || (server.isDedicatedServer() && op)) {
                player.sendMessage(text);
            }
        }
    }

    // ------------------------------------------------------------------
    // Pakete
    // ------------------------------------------------------------------

    /** Server an Client: so ist der Server gebaut - wie bist du gebaut? */
    public static class Hello implements IMessage {
        String build = "";
        boolean patched;

        public Hello() {
        }

        Hello(String build, boolean patched) {
            this.build = build;
            this.patched = patched;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            build = ByteBufUtils.readUTF8String(buf);
            patched = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, build);
            buf.writeBoolean(patched);
        }

        public static class Handler implements IMessageHandler<Hello, Reply> {
            @Override
            public Reply onMessage(Hello message, MessageContext ctx) {
                // Braucht nichts aus der Welt - gleich im Netzwerk-Thread pruefen und antworten.
                ItemIdNet.Result result = test();
                LOG.info("Item-IDs: Server {} fragt - hier {} ({}).", message.build, build(), result);
                return new Reply(build(), result);
            }
        }
    }

    /**
     * Client an Server: so bin ich gebaut. Vorne wie bei 26w46 (Jar,
     * Anpassung ja/nein), dahinter die Einzelheiten des Selbsttests - ein
     * aelterer Server liest nur den vorderen Teil.
     */
    public static class Reply implements IMessage {
        String build = "";
        boolean patched;
        boolean read;
        /** -1: nicht pruefbar, 0: fehlt, 1: ok */
        byte write = -1;
        int maxId;

        public Reply() {
        }

        Reply(String build, ItemIdNet.Result result) {
            this.build = build;
            this.patched = result.ok();
            this.read = result.read;
            this.write = (byte) (result.write == null ? -1 : result.write ? 1 : 0);
            this.maxId = result.maxId;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            build = ByteBufUtils.readUTF8String(buf);
            if (build.length() > 64) {
                build = build.substring(0, 64);
            }
            patched = buf.readBoolean();
            if (buf.readableBytes() >= 6) {
                read = buf.readBoolean();
                write = buf.readByte();
                maxId = buf.readInt();
            } else {
                read = patched;   // Client von 26w46
                write = (byte) (patched ? 1 : 0);
                maxId = -1;
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, build);
            buf.writeBoolean(patched);
            buf.writeBoolean(read);
            buf.writeByte(write);
            buf.writeInt(maxId);
        }

        public static class Handler implements IMessageHandler<Reply, IMessage> {
            @Override
            public IMessage onMessage(final Reply message, MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> evaluate(player, message));
                return null;
            }
        }
    }
}
