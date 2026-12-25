package net.milchmann77.milifi.compat.ic2;

import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.client.TradeOMatClient;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Netzwerkkanal des Tausch-O-Maten (compat/ic2/TradeOMat).
 *
 * Zum Server: die Knoepfe - Preis, Richtung, Kasse leeren, Geld zurueck. Zum Client: was das Fenster zeigt
 * (Angebot, Lager, Kasse oder Guthaben und Geldboerse) und Meldungen. Die Pakete zum Client landen in
 * client/TradeOMatClient, erst im Client-Thread; auf einem Dedicated Server wird die Klasse nie geladen.
 */
public final class TradeOMatNetwork {

    private static SimpleNetworkWrapper channel;

    private TradeOMatNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_tradeomat");
        channel.registerMessage(Action.Handler.class, Action.class, 0, Side.SERVER);
        channel.registerMessage(State.Handler.class, State.class, 1, Side.CLIENT);
        channel.registerMessage(Status.Handler.class, Status.class, 2, Side.CLIENT);
    }

    /** Vom Fenster aus: ein Knopf. */
    public static void sendAction(int windowId, byte action, long amount) {
        if (channel != null) {
            channel.sendToServer(new Action(windowId, action, amount));
        }
    }

    static void sendState(EntityPlayerMP player, int windowId, ContainerTradeOMat c) {
        if (channel != null) {
            channel.sendTo(new State(windowId, c), player);
        }
    }

    static void sendStatus(EntityPlayerMP player, int windowId, byte code, long amount, long pieces, String text) {
        if (channel != null) {
            channel.sendTo(new Status(windowId, code, amount, pieces, text), player);
        }
    }

    // ------------------------------------------------------------------

    public static class Action implements IMessage {
        int windowId;
        byte action;
        long amount;

        public Action() {
        }

        Action(int windowId, byte action, long amount) {
            this.windowId = windowId;
            this.action = action;
            this.amount = amount;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            action = buf.readByte();
            amount = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            buf.writeLong(amount);
        }

        public static class Handler implements IMessageHandler<Action, IMessage> {
            @Override
            public IMessage onMessage(final Action message, MessageContext context) {
                final EntityPlayerMP player = context.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (player.openContainer instanceof ContainerTradeOMat
                            && player.openContainer.windowId == message.windowId) {
                        ((ContainerTradeOMat) player.openContainer).handle(player, message.action, message.amount);
                    }
                });
                return null;
            }
        }
    }

    public static class State implements IMessage {
        int windowId;
        byte mode;
        long price;
        ItemStack goods = ItemStack.EMPTY;
        int stock;
        int room;
        int trades;
        long till;
        long credit;
        long walletTotal;
        String walletOwner = "";
        String ownerName = "";
        boolean changed;

        public State() {
        }

        State(int windowId, ContainerTradeOMat c) {
            this.windowId = windowId;
            this.mode = c.mode;
            this.price = c.price;
            this.goods = c.goods.copy();
            this.stock = c.stock;
            this.room = c.room;
            this.trades = c.trades;
            this.till = c.till;
            this.credit = c.credit;
            this.walletTotal = c.walletTotal;
            this.walletOwner = c.walletOwner;
            this.ownerName = c.ownerName;
            this.changed = c.changed;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            mode = buf.readByte();
            price = buf.readLong();
            goods = ByteBufUtils.readItemStack(buf);
            stock = buf.readInt();
            room = buf.readInt();
            trades = buf.readInt();
            till = buf.readLong();
            credit = buf.readLong();
            walletTotal = buf.readLong();
            walletOwner = ByteBufUtils.readUTF8String(buf);
            ownerName = ByteBufUtils.readUTF8String(buf);
            changed = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(mode);
            buf.writeLong(price);
            ByteBufUtils.writeItemStack(buf, goods);
            buf.writeInt(stock);
            buf.writeInt(room);
            buf.writeInt(trades);
            buf.writeLong(till);
            buf.writeLong(credit);
            buf.writeLong(walletTotal);
            ByteBufUtils.writeUTF8String(buf, walletOwner == null ? "" : walletOwner);
            ByteBufUtils.writeUTF8String(buf, ownerName == null ? "" : ownerName);
            buf.writeBoolean(changed);
        }

        public static class Handler implements IMessageHandler<State, IMessage> {
            @Override
            public IMessage onMessage(final State m, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> TradeOMatClient.state(m.windowId, m.mode, m.price, m.goods, m.stock, m.room, m.trades,
                                m.till, m.credit, m.walletTotal, m.walletOwner, m.ownerName, m.changed));
                return null;
            }
        }
    }

    public static class Status implements IMessage {
        int windowId;
        byte code;
        long amount;
        long pieces;
        String text = "";

        public Status() {
        }

        Status(int windowId, byte code, long amount, long pieces, String text) {
            this.windowId = windowId;
            this.code = code;
            this.amount = amount;
            this.pieces = pieces;
            this.text = text == null ? "" : text;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            code = buf.readByte();
            amount = buf.readLong();
            pieces = buf.readLong();
            text = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(code);
            buf.writeLong(amount);
            buf.writeLong(pieces);
            ByteBufUtils.writeUTF8String(buf, text);
        }

        public static class Handler implements IMessageHandler<Status, IMessage> {
            @Override
            public IMessage onMessage(final Status m, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> TradeOMatClient.status(m.windowId, m.code, m.amount, m.pieces, m.text));
                return null;
            }
        }
    }
}
