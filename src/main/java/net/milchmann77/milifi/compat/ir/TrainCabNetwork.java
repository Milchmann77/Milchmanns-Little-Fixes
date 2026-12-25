package net.milchmann77.milifi.compat.ir;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Kanal des Fuehrerstands (TrainCab): Der Server schickt einem Spieler, der das Fenster einer Lok
 * offen hat, alle paar Ticks den Kilometerstand und bei einer Elektrolok Strom, Akkus und Reichweite.
 */
public final class TrainCabNetwork {

    private static SimpleNetworkWrapper channel;

    private TrainCabNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_cab");
        channel.registerMessage(Cab.Handler.class, Cab.class, 0, Side.CLIENT);
    }

    static void send(EntityPlayerMP player, Cab message) {
        if (channel != null) {
            channel.sendTo(message, player);
        }
    }

    /** Was das Fenster einer Lok zeigt. */
    public static class Cab implements IMessage {
        int entity;
        /** Kilometerstand in Metern; -1: der Zaehler ist aus. */
        double odometer = -1;
        boolean electric;
        int flags;
        long rf;
        long regen;
        long rated;
        double stored;
        double capacity;
        float factor = 1f;
        /** Reichweite mit den Akkus in Metern; -1: unbekannt. */
        double range = -1;

        public Cab() {
        }

        /** Unendlich bleibt (kreativer Wuerfel), NaN und Negatives werden 0. */
        static double nonNegative(double value) {
            return value > 0 ? value : 0;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            entity = buf.readInt();
            odometer = buf.readDouble();
            electric = buf.readBoolean();
            if (electric) {
                flags = buf.readInt();
                rf = Math.max(0, buf.readLong());
                regen = Math.max(0, buf.readLong());
                rated = Math.max(0, buf.readLong());
                stored = nonNegative(buf.readDouble());
                capacity = nonNegative(buf.readDouble());
                factor = Math.max(0f, Math.min(1f, buf.readFloat()));
                range = buf.readDouble();
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(entity);
            buf.writeDouble(odometer);
            buf.writeBoolean(electric);
            if (electric) {
                buf.writeInt(flags);
                buf.writeLong(rf);
                buf.writeLong(regen);
                buf.writeLong(rated);
                buf.writeDouble(stored);
                buf.writeDouble(capacity);
                buf.writeFloat(factor);
                buf.writeDouble(range);
            }
        }

        public static class Handler implements IMessageHandler<Cab, IMessage> {
            @Override
            public IMessage onMessage(Cab message, MessageContext ctx) {
                // Die Map ist threadsicher - kein Umweg ueber den Client-Thread noetig.
                TrainCab.CLIENT.put(message.entity, new TrainCab.CabState(message));
                if (TrainCab.CLIENT.size() > 16) {
                    TrainCab.prune();
                }
                return null;
            }
        }
    }
}
