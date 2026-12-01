package net.milchmann77.milifi.wallet;

import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.client.WalletClient;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Netzwerkkanal der Geldboerse.
 *
 * Zum Client: der Inhalt (Anzahl je Muenze als long - beliebig viele) samt
 * Besitzer und Schalter, Meldungen wie "Ausgezahlt" und - auch ohne offenes
 * Fenster - wie viel Geld der Spieler gerade ausgeworfen oder aufgesammelt hat
 * (Money, fuer die Anzeige ueber der XP-Leiste). Zum Server: Klicks auf die
 * Muenzplaetze, die Knoepfe und der Schalter.
 *
 * Die Pakete zum Client landen in WalletClient, und zwar erst im Client-Thread.
 * WalletClient steht nur in den Lambdas der Client-Pakete: auf einem Dedicated
 * Server laufen die nie, und dort wird die Klasse auch nie geladen.
 */
public final class WalletNetwork {

    private static SimpleNetworkWrapper channel;

    private WalletNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_wallet");
        channel.registerMessage(Action.Handler.class, Action.class, 0, Side.SERVER);
        channel.registerMessage(State.Handler.class, State.class, 1, Side.CLIENT);
        channel.registerMessage(Status.Handler.class, Status.class, 2, Side.CLIENT);
        channel.registerMessage(Money.Handler.class, Money.class, 3, Side.CLIENT);
    }

    /** Vom GUI aus: ein Klick oder Knopf. */
    public static void sendAction(int windowId, int action, int slot, int button, boolean shift, long amount) {
        if (channel != null) {
            channel.sendToServer(new Action(windowId, action, slot, button, shift, amount));
        }
    }

    public static void sendState(EntityPlayerMP player, int windowId, long[] counts, String owner, boolean owns,
                                 boolean collects) {
        if (channel != null) {
            channel.sendTo(new State(windowId, counts, owner, owns, collects), player);
        }
    }

    public static void sendStatus(EntityPlayerMP player, int windowId, byte status, long amount, long pieces) {
        if (channel != null) {
            channel.sendTo(new Status(windowId, status, amount, pieces), player);
        }
    }

    /** So viel Cent hat der Spieler gerade aufgesammelt (gained) oder ausgeworfen. */
    public static void sendMoney(EntityPlayerMP player, long cents, boolean gained) {
        if (channel != null && cents > 0L) {
            channel.sendTo(new Money(cents, gained), player);
        }
    }

    // ------------------------------------------------------------------

    public static class Action implements IMessage {
        int windowId;
        int action;
        int slot;
        int button;
        boolean shift;
        long amount;

        public Action() {
        }

        Action(int windowId, int action, int slot, int button, boolean shift, long amount) {
            this.windowId = windowId;
            this.action = action;
            this.slot = slot;
            this.button = button;
            this.shift = shift;
            this.amount = amount;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            action = buf.readByte();
            slot = buf.readByte();
            button = buf.readByte();
            shift = buf.readBoolean();
            amount = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            buf.writeByte(slot);
            buf.writeByte(button);
            buf.writeBoolean(shift);
            buf.writeLong(amount);
        }

        public static class Handler implements IMessageHandler<Action, IMessage> {
            @Override
            public IMessage onMessage(final Action message, MessageContext context) {
                final EntityPlayerMP player = context.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (player.openContainer instanceof ContainerWallet && player.openContainer.windowId == message.windowId) {
                        ((ContainerWallet) player.openContainer).handle(player, message.action, message.slot,
                                message.button, message.shift, message.amount);
                    }
                });
                return null;
            }
        }
    }

    public static class State implements IMessage {
        int windowId;
        long[] counts = new long[WalletCoin.COUNT];
        String owner = "";
        boolean owns;
        boolean collects;

        public State() {
        }

        State(int windowId, long[] counts, String owner, boolean owns, boolean collects) {
            this.windowId = windowId;
            this.counts = counts.clone();
            this.owner = owner;
            this.owns = owns;
            this.collects = collects;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            int n = buf.readByte();
            for (int i = 0; i < n; i++) {
                long count = buf.readLong();
                if (i < WalletCoin.COUNT) {
                    counts[i] = count;
                }
            }
            owner = ByteBufUtils.readUTF8String(buf);
            owns = buf.readBoolean();
            collects = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(counts.length);
            for (long count : counts) {
                buf.writeLong(count);
            }
            ByteBufUtils.writeUTF8String(buf, owner);
            buf.writeBoolean(owns);
            buf.writeBoolean(collects);
        }

        public static class Handler implements IMessageHandler<State, IMessage> {
            @Override
            public IMessage onMessage(final State message, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> WalletClient.state(message.windowId, message.counts, message.owner, message.owns,
                                message.collects));
                return null;
            }
        }
    }

    public static class Status implements IMessage {
        int windowId;
        byte status;
        long amount;
        long pieces;

        public Status() {
        }

        Status(int windowId, byte status, long amount, long pieces) {
            this.windowId = windowId;
            this.status = status;
            this.amount = amount;
            this.pieces = pieces;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            status = buf.readByte();
            amount = buf.readLong();
            pieces = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(status);
            buf.writeLong(amount);
            buf.writeLong(pieces);
        }

        public static class Handler implements IMessageHandler<Status, IMessage> {
            @Override
            public IMessage onMessage(final Status message, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> WalletClient.status(message.windowId, message.status, message.amount, message.pieces));
                return null;
            }
        }
    }

    public static class Money implements IMessage {
        long cents;
        boolean gained;

        public Money() {
        }

        Money(long cents, boolean gained) {
            this.cents = cents;
            this.gained = gained;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            cents = buf.readLong();
            gained = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(cents);
            buf.writeBoolean(gained);
        }

        public static class Handler implements IMessageHandler<Money, IMessage> {
            @Override
            public IMessage onMessage(final Money message, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> WalletClient.money(message.cents, message.gained));
                return null;
            }
        }
    }
}
