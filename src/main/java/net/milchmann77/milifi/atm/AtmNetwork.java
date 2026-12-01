package net.milchmann77.milifi.atm;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.client.AtmClient;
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
 * Der Netzwerkkanal des Geldautomaten.
 *
 * Zum Server: Aktionen (Konto, Zielkonto, Betrag als Text, Empfaenger). Zum
 * Client: die Konten samt Kontoauszug, Meldungen und Nachrichten ueber
 * eingegangene Ueberweisungen. Betraege immer als Text (BigDecimal), damit
 * keine Stelle verloren geht.
 *
 * AtmClient steht nur in den Lambdas der Client-Pakete - auf einem Dedicated
 * Server wird die Klasse nie geladen.
 */
public final class AtmNetwork {

    private static final int MAX_TEXT = 64;
    private static final int MAX_LIST = 2048;

    private static SimpleNetworkWrapper channel;

    private AtmNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_atm");
        channel.registerMessage(Action.Handler.class, Action.class, 0, Side.SERVER);
        channel.registerMessage(State.Handler.class, State.class, 1, Side.CLIENT);
        channel.registerMessage(Status.Handler.class, Status.class, 2, Side.CLIENT);
        channel.registerMessage(Notice.Handler.class, Notice.class, 3, Side.CLIENT);
    }

    public static void sendAction(int windowId, byte action, String keyA, String keyB, String amount, String text) {
        if (channel != null) {
            channel.sendToServer(new Action(windowId, action, keyA, keyB, amount, text));
        }
    }

    static void sendState(EntityPlayerMP player, int windowId, String owner, String coinTarget, List<String> euros,
                          String feCurrency, BigDecimal feRate, Map<String, BigDecimal> balances,
                          List<AtmData.Entry> history) {
        if (channel != null) {
            channel.sendTo(new State(windowId, owner, coinTarget, euros, feCurrency, feRate, balances, history), player);
        }
    }

    static void sendStatus(EntityPlayerMP player, int windowId, AtmBank.Result result) {
        if (channel != null) {
            channel.sendTo(new Status(windowId, result.ok, result.key, result.args), player);
        }
    }

    static void sendNotice(EntityPlayerMP player, AtmData.Entry entry) {
        if (channel != null) {
            channel.sendTo(new Notice(entry), player);
        }
    }

    static String read(ByteBuf buf) {
        String s = ByteBufUtils.readUTF8String(buf);
        return s.length() > MAX_TEXT * 4 ? s.substring(0, MAX_TEXT * 4) : s;
    }

    static void writeEntry(ByteBuf buf, AtmData.Entry e) {
        buf.writeLong(e.time);
        buf.writeByte(e.type);
        ByteBufUtils.writeUTF8String(buf, e.keyA);
        ByteBufUtils.writeUTF8String(buf, e.amountA);
        ByteBufUtils.writeUTF8String(buf, e.keyB);
        ByteBufUtils.writeUTF8String(buf, e.amountB);
        ByteBufUtils.writeUTF8String(buf, e.partner);
    }

    static AtmData.Entry readEntry(ByteBuf buf) {
        long time = buf.readLong();
        byte type = buf.readByte();
        return new AtmData.Entry(time, type, read(buf), read(buf), read(buf), read(buf), read(buf));
    }

    // ------------------------------------------------------------------

    public static class Action implements IMessage {
        int windowId;
        byte action;
        String keyA = "";
        String keyB = "";
        String amount = "";
        String text = "";

        public Action() {
        }

        Action(int windowId, byte action, String keyA, String keyB, String amount, String text) {
            this.windowId = windowId;
            this.action = action;
            this.keyA = keyA == null ? "" : keyA;
            this.keyB = keyB == null ? "" : keyB;
            this.amount = amount == null ? "" : amount;
            this.text = text == null ? "" : text;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            action = buf.readByte();
            keyA = read(buf);
            keyB = read(buf);
            amount = read(buf);
            text = read(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            ByteBufUtils.writeUTF8String(buf, keyA);
            ByteBufUtils.writeUTF8String(buf, keyB);
            ByteBufUtils.writeUTF8String(buf, amount);
            ByteBufUtils.writeUTF8String(buf, text);
        }

        public static class Handler implements IMessageHandler<Action, IMessage> {
            @Override
            public IMessage onMessage(final Action message, MessageContext context) {
                final EntityPlayerMP player = context.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (player.openContainer instanceof ContainerAtm && player.openContainer.windowId == message.windowId
                            && (message.keyA.isEmpty() || AtmAccount.known(message.keyA))
                            && (message.keyB.isEmpty() || AtmAccount.known(message.keyB))) {
                        ((ContainerAtm) player.openContainer).handle(player, message.action, message.keyA,
                                message.keyB, message.amount, message.text);
                    }
                });
                return null;
            }
        }
    }

    public static class State implements IMessage {
        int windowId;
        String owner = "";
        String coinTarget = "";
        List<String> euros = new ArrayList<String>();
        String feCurrency = "";
        BigDecimal feRate = BigDecimal.ONE;
        Map<String, BigDecimal> balances = new LinkedHashMap<String, BigDecimal>();
        List<AtmData.Entry> history = new ArrayList<AtmData.Entry>();

        public State() {
        }

        State(int windowId, String owner, String coinTarget, List<String> euros, String feCurrency, BigDecimal feRate,
              Map<String, BigDecimal> balances, List<AtmData.Entry> history) {
            this.windowId = windowId;
            this.owner = owner;
            this.coinTarget = coinTarget;
            this.euros = euros;
            this.feCurrency = feCurrency == null ? "" : feCurrency;
            this.feRate = feRate;
            this.balances = balances;
            this.history = history;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            owner = read(buf);
            coinTarget = read(buf);
            int n = Math.min(MAX_LIST, buf.readShort());
            for (int i = 0; i < n; i++) {
                euros.add(read(buf));
            }
            feCurrency = read(buf);
            feRate = AtmMoney.read(read(buf));
            n = Math.min(MAX_LIST, buf.readInt());
            for (int i = 0; i < n; i++) {
                String key = read(buf);
                balances.put(key, AtmMoney.read(read(buf)));
            }
            n = Math.min(MAX_LIST, buf.readShort());
            for (int i = 0; i < n; i++) {
                history.add(readEntry(buf));
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            ByteBufUtils.writeUTF8String(buf, owner);
            ByteBufUtils.writeUTF8String(buf, coinTarget);
            buf.writeShort(euros.size());
            for (String key : euros) {
                ByteBufUtils.writeUTF8String(buf, key);
            }
            ByteBufUtils.writeUTF8String(buf, feCurrency);
            ByteBufUtils.writeUTF8String(buf, AtmMoney.plain(feRate));
            buf.writeInt(balances.size());
            for (Map.Entry<String, BigDecimal> e : balances.entrySet()) {
                ByteBufUtils.writeUTF8String(buf, e.getKey());
                ByteBufUtils.writeUTF8String(buf, AtmMoney.plain(e.getValue()));
            }
            buf.writeShort(history.size());
            for (AtmData.Entry e : history) {
                writeEntry(buf, e);
            }
        }

        public static class Handler implements IMessageHandler<State, IMessage> {
            @Override
            public IMessage onMessage(final State m, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> AtmClient.state(m.windowId, m.owner, m.coinTarget, m.euros, m.feCurrency, m.feRate,
                                m.balances, m.history));
                return null;
            }
        }
    }

    public static class Status implements IMessage {
        int windowId;
        boolean ok;
        String key = "";
        String[] args = new String[0];

        public Status() {
        }

        Status(int windowId, boolean ok, String key, String[] args) {
            this.windowId = windowId;
            this.ok = ok;
            this.key = key;
            this.args = args == null ? new String[0] : args;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            ok = buf.readBoolean();
            key = read(buf);
            int n = Math.min(16, buf.readByte());
            args = new String[Math.max(0, n)];
            for (int i = 0; i < args.length; i++) {
                args[i] = read(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeBoolean(ok);
            ByteBufUtils.writeUTF8String(buf, key);
            buf.writeByte(args.length);
            for (String a : args) {
                ByteBufUtils.writeUTF8String(buf, a == null ? "" : a);
            }
        }

        public static class Handler implements IMessageHandler<Status, IMessage> {
            @Override
            public IMessage onMessage(final Status m, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> AtmClient.status(m.windowId, m.ok, m.key, m.args));
                return null;
            }
        }
    }

    public static class Notice implements IMessage {
        AtmData.Entry entry;

        public Notice() {
        }

        Notice(AtmData.Entry entry) {
            this.entry = entry;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            entry = readEntry(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writeEntry(buf, entry);
        }

        public static class Handler implements IMessageHandler<Notice, IMessage> {
            @Override
            public IMessage onMessage(final Notice m, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> AtmClient.notice(m.entry));
                return null;
            }
        }
    }
}
