package net.milchmann77.milifi.crafting;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Kanal der Rezeptwahl: Der Knopf unter dem Ergebnisfeld
 * (client/RecipeChoiceButton) sagt dem Server, dass weitergeschaltet werden
 * soll - der rechnet das Ergebnis neu (RecipeChoice.cycle) und schickt es wie
 * jedes andere Ergebnisfeld zum Client.
 */
public final class RecipeChoiceNetwork {

    private static SimpleNetworkWrapper channel;

    private RecipeChoiceNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_recipe");
        channel.registerMessage(Cycle.Handler.class, Cycle.class, 0, Side.SERVER);
    }

    /** Vom Knopf: im Fenster windowId eins weiter (step 1) oder zurueck (-1). */
    public static void sendCycle(int windowId, int step) {
        if (channel != null) {
            channel.sendToServer(new Cycle(windowId, step));
        }
    }

    public static class Cycle implements IMessage {
        int windowId;
        int step;

        public Cycle() {
        }

        Cycle(int windowId, int step) {
            this.windowId = windowId;
            this.step = step;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            step = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(step);
        }

        public static class Handler implements IMessageHandler<Cycle, IMessage> {
            @Override
            public IMessage onMessage(final Cycle message, MessageContext context) {
                final EntityPlayerMP player = context.getServerHandler().player;
                final int step = message.step < 0 ? -1 : 1;
                player.getServerWorld().addScheduledTask(() -> RecipeChoice.cycle(player, message.windowId, step));
                return null;
            }
        }
    }
}
