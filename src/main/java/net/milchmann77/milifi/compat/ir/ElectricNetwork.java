package net.milchmann77.milifi.compat.ir;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Netzwerkkanal der elektrischen Loks: Der Server sagt den Clients, die eine E-Lok sehen,
 * ob sie Strom hat, woher, wie viel sie zieht und wie voll ihre Akkus sind (ElectricTrains).
 * Der Client braucht das fuer "Motor laeuft" (Geraeusche, Licht) und fuer die Anzeige.
 */
public final class ElectricNetwork {

    /** Nach so langer Zeit ohne Meldung vergisst der Client eine Lok. */
    static final long FORGET_MS = 30_000L;

    private static SimpleNetworkWrapper channel;
    private static long lastPrune;

    private ElectricNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_power");
        channel.registerMessage(Power.Handler.class, Power.class, 0, Side.CLIENT);
    }

    /** An alle Spieler, deren Client die Lok kennt. */
    static void send(LocomotiveDiesel loco, int flags, long rf, long regen, int permille, float factor) {
        if (channel == null || !(loco.getWorld().internal instanceof WorldServer)) {
            return;
        }
        Power message = new Power(loco.getId(), flags, rf, regen, permille, factor);
        Set<? extends EntityPlayer> players =
                ((WorldServer) loco.getWorld().internal).getEntityTracker().getTrackingPlayers(loco.internal);
        for (EntityPlayer player : players) {
            if (player instanceof EntityPlayerMP) {
                channel.sendTo(message, (EntityPlayerMP) player);
            }
        }
    }

    /**
     * Zustand einer Lok: Nummer der Entity, Bits, RF je Tick, beim Bremsen zurueckgewonnene RF je Tick,
     * Akku in Promille, Anteil Zugkraft.
     */
    public static class Power implements IMessage {
        int entity;
        int flags;
        long rf;
        long regen;
        int permille;
        float factor = 1f;

        public Power() {
        }

        Power(int entity, int flags, long rf, long regen, int permille, float factor) {
            this.entity = entity;
            this.flags = flags;
            this.rf = rf;
            this.regen = regen;
            this.permille = permille;
            this.factor = factor;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            entity = buf.readInt();
            flags = buf.readUnsignedShort();
            rf = buf.readLong();
            regen = Math.max(0, buf.readLong());
            permille = Math.max(0, Math.min(1000, buf.readUnsignedShort()));
            factor = Math.max(0f, Math.min(1f, buf.readFloat()));
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(entity);
            buf.writeShort(flags);
            buf.writeLong(Math.max(0, rf));
            buf.writeLong(Math.max(0, regen));
            buf.writeShort(permille);
            buf.writeFloat(factor);
        }

        public static class Handler implements IMessageHandler<Power, IMessage> {
            @Override
            public IMessage onMessage(Power message, MessageContext ctx) {
                // Die Map ist threadsicher - kein Umweg ueber den Client-Thread noetig.
                ElectricTrains.CLIENT.put(message.entity, new ElectricTrains.ClientState(message.flags, message.rf,
                        message.regen, message.permille, message.factor));
                prune();
                return null;
            }
        }
    }

    /** Alte Eintraege vergessen (Loks, die man nicht mehr sieht). */
    static void prune() {
        long now = System.currentTimeMillis();
        if (now - lastPrune < 10_000L) {
            return;
        }
        lastPrune = now;
        for (Iterator<Map.Entry<Integer, ElectricTrains.ClientState>> it = ElectricTrains.CLIENT.entrySet().iterator();
                it.hasNext();) {
            if (now - it.next().getValue().time > FORGET_MS) {
                it.remove();
            }
        }
    }
}
