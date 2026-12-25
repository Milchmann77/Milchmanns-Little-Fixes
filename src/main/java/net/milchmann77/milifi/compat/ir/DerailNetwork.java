package net.milchmann77.milifi.compat.ir;

import java.util.Set;

import cam72cam.immersiverailroading.entity.EntityMoveableRollingStock;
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
 * Der Netzwerkkanal der Entgleisungen: Der Server sagt den Clients, welcher Wagen ein Wrack ist
 * und wie er liegt (DerailTrains.Wreck) - beim Entgleisen allen, die ihn sehen, und spaeter
 * jedem, der ihn neu zu sehen bekommt.
 */
public final class DerailNetwork {

    private static SimpleNetworkWrapper channel;

    private DerailNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_derail");
        channel.registerMessage(WreckMessage.Handler.class, WreckMessage.class, 0, Side.CLIENT);
    }

    /** An alle Spieler, deren Client den Wagen kennt. */
    static void send(EntityMoveableRollingStock stock, DerailTrains.Wreck wreck) {
        if (channel == null || !(stock.getWorld().internal instanceof WorldServer)) {
            return;
        }
        WreckMessage message = new WreckMessage(stock.getId(), wreck);
        Set<? extends EntityPlayer> players =
                ((WorldServer) stock.getWorld().internal).getEntityTracker().getTrackingPlayers(stock.internal);
        for (EntityPlayer player : players) {
            if (player instanceof EntityPlayerMP) {
                channel.sendTo(message, (EntityPlayerMP) player);
            }
        }
    }

    static void sendTo(EntityPlayerMP player, int entity, DerailTrains.Wreck wreck) {
        if (channel != null) {
            channel.sendTo(new WreckMessage(entity, wreck), player);
        }
    }

    /** Ein Wrack: Nummer der Entity und wie es liegt. */
    public static class WreckMessage implements IMessage {
        int entity;
        DerailTrains.Wreck wreck;

        public WreckMessage() {
        }

        WreckMessage(int entity, DerailTrains.Wreck wreck) {
            this.entity = entity;
            this.wreck = wreck;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            entity = buf.readInt();
            wreck = DerailTrains.Wreck.read(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(entity);
            wreck.write(buf);
        }

        public static class Handler implements IMessageHandler<WreckMessage, IMessage> {
            @Override
            public IMessage onMessage(WreckMessage message, MessageContext ctx) {
                // Die Map ist threadsicher - kein Umweg ueber den Client-Thread noetig.
                if (message.wreck != null) {
                    DerailTrains.CLIENT.put(message.entity, message.wreck);
                }
                return null;
            }
        }
    }
}
