package net.milchmann77.milifi.machine;

import java.util.function.BiConsumer;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Kanal der Maschinenfenster (Schwerionenbeschleuniger, Gasverfluessiger):
 *
 *   State   Server -> Client: was das offene Fenster anzeigen soll (Tanks,
 *           Energie, Fortschritt ...), als NBT - alle paar Ticks, solange es offen ist
 *   Action  Client -> Server: ein Knopf im Fenster (etwa: dieses Gas waehlen,
 *           diese Seite des Beschleunigers umstellen)
 *
 * Der Server prueft bei jeder Action, ob der Spieler das Fenster dieser
 * Maschine wirklich offen hat und nah genug ist (MachineActions).
 *
 * Die Client-Seite steht nur im Lambda (ClientMachines) - auf einem Dedicated
 * Server laeuft das nie.
 */
public final class MachineNetwork {

    private static SimpleNetworkWrapper channel;

    /** Wer Actions annimmt - fuer Maschinen, deren TileEntity nicht von milifi ist. */
    private static BiConsumer<EntityPlayerMP, Action> actionRouter;

    private MachineNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_machine");
        channel.registerMessage(State.Handler.class, State.class, 0, Side.CLIENT);
        channel.registerMessage(Action.Handler.class, Action.class, 1, Side.SERVER);
    }

    /** Fuer Fenster fremder Maschinen (Gasverfluessiger von Galacticraft). */
    public static void setActionRouter(BiConsumer<EntityPlayerMP, Action> router) {
        actionRouter = router;
    }

    public static void sendState(EntityPlayerMP player, BlockPos pos, NBTTagCompound data) {
        if (channel != null) {
            channel.sendTo(new State(pos, data), player);
        }
    }

    public static void sendAction(BlockPos pos, int action, int value) {
        if (channel != null) {
            channel.sendToServer(new Action(pos, action, value));
        }
    }

    /**
     * Position als drei int. Bis 26w51 stand sie als BlockPos.toLong im Paket - darin hat y nur 12 Bit (-2048 bis
     * 2047): Mit Cubic Chunks (Ende bei Y 59.000) kam die Maschine dann an falscher Hoehe an, das Fenster blieb leer
     * und Knoepfe taten nichts.
     */
    static void writePos(ByteBuf buf, BlockPos pos) {
        buf.writeInt(pos.getX());
        buf.writeInt(pos.getY());
        buf.writeInt(pos.getZ());
    }

    static BlockPos readPos(ByteBuf buf) {
        return new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
    }

    public static class State implements IMessage {
        BlockPos pos = BlockPos.ORIGIN;
        NBTTagCompound data = new NBTTagCompound();

        public State() {
        }

        State(BlockPos pos, NBTTagCompound data) {
            this.pos = pos;
            this.data = data;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = readPos(buf);
            NBTTagCompound read = ByteBufUtils.readTag(buf);
            data = read == null ? new NBTTagCompound() : read;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writePos(buf, pos);
            ByteBufUtils.writeTag(buf, data);
        }

        public static class Handler implements IMessageHandler<State, IMessage> {
            @Override
            public IMessage onMessage(final State message, MessageContext ctx) {
                FMLCommonHandler.instance().getWorldThread(ctx.getClientHandler()).addScheduledTask(
                        () -> net.milchmann77.milifi.client.ClientMachines.receive(message.pos, message.data));
                return null;
            }
        }
    }

    public static class Action implements IMessage {
        public BlockPos pos = BlockPos.ORIGIN;
        public int action;
        public int value;

        public Action() {
        }

        Action(BlockPos pos, int action, int value) {
            this.pos = pos;
            this.action = action;
            this.value = value;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = readPos(buf);
            action = buf.readInt();
            value = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writePos(buf, pos);
            buf.writeInt(action);
            buf.writeInt(value);
        }

        public static class Handler implements IMessageHandler<Action, IMessage> {
            @Override
            public IMessage onMessage(final Action message, MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (player.getDistanceSqToCenter(message.pos) > 64.0D) {
                        return;
                    }
                    net.minecraft.tileentity.TileEntity te = player.world.getTileEntity(message.pos);
                    if (te instanceof net.milchmann77.milifi.accelerator.TileEntityIonAccelerator) {
                        ((net.milchmann77.milifi.accelerator.TileEntityIonAccelerator) te).action(player,
                                message.action, message.value);
                        return;
                    }
                    BiConsumer<EntityPlayerMP, Action> router = actionRouter;
                    if (router != null) {
                        router.accept(player, message);
                    }
                });
                return null;
            }
        }
    }
}
