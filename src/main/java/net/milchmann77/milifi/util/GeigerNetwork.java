package net.milchmann77.milifi.util;

import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.client.GeigerClient;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Der Netzwerkkanal des Geigerzaehlers: Der Server sagt dem Spieler, in welchen
 * Bloecken strahlende Gegenstaende liegen und welche Entities Strahlendes
 * dabeihaben, wie stark das Staerkste darin strahlt und welche Elemente es
 * sind (GeigerTracker) - alle halbe Sekunde, solange er einen Geigerzaehler
 * haelt, auch wenn es keine sind.
 *
 * Das Paket landet erst im Client-Thread in GeigerClient. GeigerClient steht
 * nur im Lambda: auf einem Dedicated Server laeuft das nie, und dort wird die
 * Klasse auch nie geladen.
 */
public final class GeigerNetwork {

    /** Mehr nimmt der Client nicht an, egal was ein Server schickt - je fuer Bloecke und Entities. */
    public static final int MAX_POSITIONS = 256;

    private static final byte[] NO_ELEMENTS = new byte[0];

    private static SimpleNetworkWrapper channel;

    private GeigerNetwork() {
    }

    public static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("milifi_geiger");
        channel.registerMessage(Sources.Handler.class, Sources.class, 0, Side.CLIENT);
    }

    public static void send(EntityPlayerMP player, int dimension, BlockPos[] positions, byte[] levels,
                            byte[][] elements, int[] entities, byte[] entityLevels, byte[][] entityElements) {
        if (channel != null) {
            channel.sendTo(new Sources(dimension, positions, levels, elements, entities, entityLevels, entityElements),
                    player);
        }
    }

    /**
     * Die Bloecke mit strahlendem Inhalt, als je drei int (x, y, z - bis 26w51
     * BlockPos.toLong mit nur 12 Bit fuer y), und die Entities
     * mit Strahlendem dabei, als ihre Nummer - je die naechsten zuerst, mit der
     * Stufe (Element.Radiation.ordinal) des Staerksten darin und den
     * Ordnungszahlen der staerksten Elemente (hoechstens
     * RadioactiveElements.MAX_PER_SOURCE).
     */
    public static class Sources implements IMessage {
        int dimension;
        BlockPos[] positions = new BlockPos[0];
        byte[] levels = new byte[0];
        byte[][] elements = new byte[0][];
        int[] entities = new int[0];
        byte[] entityLevels = new byte[0];
        byte[][] entityElements = new byte[0][];

        public Sources() {
        }

        Sources(int dimension, BlockPos[] positions, byte[] levels, byte[][] elements, int[] entities,
                byte[] entityLevels, byte[][] entityElements) {
            this.dimension = dimension;
            this.positions = positions;
            this.levels = levels;
            this.elements = elements;
            this.entities = entities;
            this.entityLevels = entityLevels;
            this.entityElements = entityElements;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            dimension = buf.readInt();
            int count = Math.min(buf.readUnsignedShort(), MAX_POSITIONS);
            BlockPos[] pos = new BlockPos[count];
            byte[] lv = new byte[count];
            byte[][] el = new byte[count][];
            int n = 0;
            // Je Block mindestens 12 + 1 + 1 Bytes - ein kaputtes Paket liest nicht ueber sein Ende.
            while (n < count && buf.readableBytes() >= 14) {
                pos[n] = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
                lv[n] = buf.readByte();
                el[n] = readElements(buf);
                n++;
            }
            positions = java.util.Arrays.copyOf(pos, n);
            levels = java.util.Arrays.copyOf(lv, n);
            elements = java.util.Arrays.copyOf(el, n);

            int entityCount = buf.readableBytes() >= 2 ? Math.min(buf.readUnsignedShort(), MAX_POSITIONS) : 0;
            int[] ids = new int[entityCount];
            byte[] elv = new byte[entityCount];
            byte[][] eel = new byte[entityCount][];
            int m = 0;
            while (m < entityCount && buf.readableBytes() >= 6) {
                ids[m] = buf.readInt();
                elv[m] = buf.readByte();
                eel[m] = readElements(buf);
                m++;
            }
            entities = java.util.Arrays.copyOf(ids, m);
            entityLevels = java.util.Arrays.copyOf(elv, m);
            entityElements = java.util.Arrays.copyOf(eel, m);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            int count = Math.min(Math.min(positions.length, levels.length), MAX_POSITIONS);
            buf.writeInt(dimension);
            buf.writeShort(count);
            for (int i = 0; i < count; i++) {
                buf.writeInt(positions[i].getX());
                buf.writeInt(positions[i].getY());
                buf.writeInt(positions[i].getZ());
                buf.writeByte(levels[i]);
                writeElements(buf, elements, i);
            }
            int entityCount = Math.min(Math.min(entities.length, entityLevels.length), MAX_POSITIONS);
            buf.writeShort(entityCount);
            for (int i = 0; i < entityCount; i++) {
                buf.writeInt(entities[i]);
                buf.writeByte(entityLevels[i]);
                writeElements(buf, entityElements, i);
            }
        }

        static void writeElements(ByteBuf buf, byte[][] all, int i) {
            byte[] z = all != null && i < all.length && all[i] != null ? all[i] : NO_ELEMENTS;
            int n = Math.min(z.length, RadioactiveElements.MAX_PER_SOURCE);
            buf.writeByte(n);
            buf.writeBytes(z, 0, n);
        }

        static byte[] readElements(ByteBuf buf) {
            int n = Math.min(buf.readUnsignedByte(), buf.readableBytes());
            int keep = Math.min(n, RadioactiveElements.MAX_PER_SOURCE);
            byte[] z = new byte[keep];
            buf.readBytes(z);
            buf.skipBytes(n - keep);
            return z;
        }

        public static class Handler implements IMessageHandler<Sources, IMessage> {
            @Override
            public IMessage onMessage(final Sources message, MessageContext context) {
                FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(
                        () -> GeigerClient.get().sources(message.dimension, message.positions, message.levels,
                                message.elements, message.entities, message.entityLevels, message.entityElements));
                return null;
            }
        }
    }
}
