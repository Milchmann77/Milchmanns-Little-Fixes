package net.milchmann77.milifi.needs;

import javax.annotation.Nullable;

import io.netty.buffer.ByteBuf;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Netzwerkkanal fuer die Anzeige.
 *
 * Die Werte leben auf dem Server. Damit die Leiste ueber der Hotbar etwas
 * anzeigen kann, schickt der Server sie dem Spieler - aber nur, wenn sich
 * etwas geaendert hat, nicht jeden Tick.
 *
 * Die Obergrenzen kommen mit, statt dass der Client seine eigene Config liest:
 * auf einem Server koennen die beiden auseinanderlaufen, und dann waere der
 * Balken schlicht falsch.
 *
 * Das Merkzeichen "busy" sagt, dass gerade ein Geschaeft laeuft. Waehrend
 * dessen bleibt die Anzeige stehen, auch wenn man nicht auf die Schuessel
 * schaut - man will schliesslich sehen, wie der Balken sinkt.
 *
 * Dazu kommt ein zweites Paket fuer die Geraeusche beim Pinkeln und Kacken.
 * Das geht nicht nur an den Spieler selbst, sondern an alle, die ihn gerade
 * sehen - hoeren sollen es schliesslich alle in der Naehe.
 */
public final class NeedsSync {

    /** Kein Geraeusch. */
    public static final int SOUND_NONE = 0;
    /** Es plaetschert. */
    public static final int SOUND_PEE = 1;
    /** Es plumpst. */
    public static final int SOUND_POOP = 2;

    private static SimpleNetworkWrapper channel;

    private NeedsSync() {
    }

    /**
     * Darf dieses Geraeusch laufen? Pinkeln und Kacken lassen sich in der
     * Config getrennt abschalten. Gefragt wird auf beiden Seiten: der Server
     * schickt dann nichts mehr, und ein Client spielt nichts ab, auch wenn
     * ein Server es noch schickt.
     */
    public static boolean soundEnabled(int sound) {
        switch (sound) {
            case SOUND_PEE:
                return Milchmann77ConfigHandler.needsPeeingSound;
            case SOUND_POOP:
                return Milchmann77ConfigHandler.needsPoopingSound;
            default:
                return true;
        }
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_needs");
        channel.registerMessage(PacketNeeds.Handler.class, PacketNeeds.class, 0, Side.CLIENT);
        channel.registerMessage(PacketSound.Handler.class, PacketSound.class, 1, Side.CLIENT);
    }

    /** Schickt den aktuellen Stand, falls er sich seit dem letzten Mal geaendert hat. */
    public static void sendIfChanged(EntityPlayerMP player, INeeds needs, boolean busy) {
        if (channel == null || needs == null) {
            return;
        }
        if (!needs.needsSync(needs.getUrine(), needs.getFeces(),
                needs.getPendingUrine(), needs.getPendingFeces(), busy)) {
            return;
        }
        sendNow(player, needs, busy);
    }

    /** Schickt den Stand auf jeden Fall - fuer Login, Respawn, Dimensionswechsel. */
    public static void sendNow(EntityPlayerMP player, INeeds needs, boolean busy) {
        if (channel == null || needs == null) {
            return;
        }
        needs.markSynced(needs.getUrine(), needs.getFeces(),
                needs.getPendingUrine(), needs.getPendingFeces(), busy);
        channel.sendTo(new PacketNeeds(
                needs.getUrine(), needs.getPendingUrine(),
                Math.max(1, Milchmann77ConfigHandler.bladderCapacity),
                needs.getFeces(), needs.getPendingFeces(),
                Math.max(1, Milchmann77ConfigHandler.bowelCapacity),
                busy), player);
    }

    /**
     * Sagt allen, die den Spieler sehen, und ihm selbst, welches Geraeusch
     * jetzt laeuft. Die Clients spielen es in Schleife, bis das naechste
     * Paket etwas anderes sagt.
     */
    public static void sendSound(EntityPlayerMP player, int sound) {
        if (channel == null) {
            return;
        }
        PacketSound packet = new PacketSound(player.getEntityId(), sound);
        channel.sendToAllTracking(packet, player);
        channel.sendTo(packet, player);
    }

    /** Fuer einen, der den Spieler gerade erst zu sehen bekommt. */
    public static void sendSound(EntityPlayerMP to, int entityId, int sound) {
        if (channel != null) {
            channel.sendTo(new PacketSound(entityId, sound), to);
        }
    }

    // ------------------------------------------------------------------

    public static class PacketNeeds implements IMessage {

        private int urine;
        private int pendingUrine;
        private int urineMax;
        private int feces;
        private int pendingFeces;
        private int fecesMax;
        private boolean busy;

        public PacketNeeds() {
        }

        PacketNeeds(int urine, int pendingUrine, int urineMax,
                    int feces, int pendingFeces, int fecesMax, boolean busy) {
            this.urine = urine;
            this.pendingUrine = pendingUrine;
            this.urineMax = urineMax;
            this.feces = feces;
            this.pendingFeces = pendingFeces;
            this.fecesMax = fecesMax;
            this.busy = busy;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.urine = buf.readInt();
            this.pendingUrine = buf.readInt();
            this.urineMax = buf.readInt();
            this.feces = buf.readInt();
            this.pendingFeces = buf.readInt();
            this.fecesMax = buf.readInt();
            this.busy = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.urine);
            buf.writeInt(this.pendingUrine);
            buf.writeInt(this.urineMax);
            buf.writeInt(this.feces);
            buf.writeInt(this.pendingFeces);
            buf.writeInt(this.fecesMax);
            buf.writeBoolean(this.busy);
        }

        public static class Handler implements IMessageHandler<PacketNeeds, IMessage> {
            @Nullable
            @Override
            public IMessage onMessage(PacketNeeds message, MessageContext context) {
                // Laeuft im Netty-Thread. ClientNeeds haelt nur ein paar
                // volatile Felder, deshalb ist kein Umweg ueber den
                // Client-Thread noetig.
                ClientNeeds.set(message.urine, message.pendingUrine, message.urineMax,
                                message.feces, message.pendingFeces, message.fecesMax,
                                message.busy);
                return null;
            }
        }
    }

    // ------------------------------------------------------------------

    public static class PacketSound implements IMessage {

        private int entityId;
        private int sound;

        public PacketSound() {
        }

        PacketSound(int entityId, int sound) {
            this.entityId = entityId;
            this.sound = sound;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entityId = buf.readInt();
            this.sound = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entityId);
            buf.writeByte(this.sound);
        }

        public static class Handler implements IMessageHandler<PacketSound, IMessage> {
            @Nullable
            @Override
            public IMessage onMessage(final PacketSound message, MessageContext context) {
                // Anders als die Zahlen oben muss das in den Client-Thread:
                // dort liegt die Welt mit dem Spieler, zu dem das Geraeusch
                // gehoert, und dort laufen auch die Pakete, die ihn erst
                // erscheinen lassen. FMLCommonHandler kennt diesen Thread,
                // ohne dass hier eine Client-Klasse auftaucht.
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> ClientNeeds.sound(message.entityId, message.sound));
                return null;
            }
        }
    }
}
