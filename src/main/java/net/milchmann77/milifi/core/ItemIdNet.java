package net.milchmann77.milifi.core;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.lang.reflect.Method;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.PacketBuffer;

/**
 * Items mit einer Nummer ueber 32767 im Netz.
 *
 * Minecraft 1.12 schreibt die Nummer eines Items als short in jedes Paket -
 * mehr als 32767 passt nicht hinein. RoughlyEnoughIDs (REID) hebt die Grenze
 * bei der Vergabe auf, laesst das Netzformat aber, wie es ist. Ein Item mit
 * hoeherer Nummer kommt beim Empfaenger deshalb als negative Zahl an. Die
 * heisst dort "leerer Stapel"; Anzahl, Metadaten und NBT bleiben ungelesen
 * liegen und werden als das gedeutet, was im Paket danach kommt. Heraus kommen
 * Verbindungsabbrueche wie "found 4 bytes extra" oder "fieldSize is too long".
 *
 * Wer die Welt oeffnet, merkt davon nichts: sein eigener Client bekommt die
 * Pakete im Speicher gereicht, sie werden nie zu Bytes. Erst wer per LAN oder
 * auf einem Server mitspielt, liest sie aus dem Netz.
 *
 * Abhilfe: Bis 32767 bleibt alles Byte fuer Byte wie bei Minecraft. Bei
 * groesseren Nummern steht im short der Merker -2, dahinter die volle Nummer
 * als VarInt, danach Anzahl, Metadaten und NBT wie gewohnt.
 *
 * Aufgerufen wird das ganz am Anfang von PacketBuffer.writeItemStack und
 * readItemStack - dort setzt es der ItemIdTransformer beim Laden ein. Beide
 * Seiten brauchen es: Gastgeber und Gast muessen dieselbe Milifi-Jar haben.
 * Ob es im laufenden Spiel wirklich greift, prueft selfTest() - schreibt und
 * liest einen Stapel, statt nur zu glauben, dass der Transformer lief.
 *
 * Kann ein Gast die langen Nummern nicht lesen (util/ItemIdCheck), bekommt er
 * statt solcher Items eine Barriere mit dem Namen des Items (writePlaceholder) -
 * er fliegt nicht mehr raus, sieht nur das Item nicht richtig. Wer gerade
 * Empfaenger ist, sagt der NettyPacketEncoder (encoding), den der
 * ItemIdTransformer ebenfalls anpasst.
 *
 * Dazu die Stellen anderer Mods, die die Nummer selbst als short schreiben
 * (ForeignItemIdTransformer): CodeChickenLib (Ender Storage, Draconic Evolution
 * ...), Galacticraft und seine Planeten, Extra Utilities 2, bdlib (Gendustry) -
 * gleiches Format, je nach Art des Puffers (net*, ccl*, stream*), und fuer
 * Galacticrafts NBT die Nummer als int (setNbtId, getNbtId).
 *
 * Bringt REID das Netzformat irgendwann selbst in Ordnung, gehoert das hier
 * wieder raus - zwei verschiedene Loesungen fuer dieselbe Stelle vertragen
 * sich nicht.
 */
public final class ItemIdNet {

    /** Steht im short statt der Nummer, wenn die volle Nummer als VarInt folgt. */
    public static final short WIDE = -2;

    /** Typnummer eines short im NBT. */
    static final int NBT_SHORT = 2;

    /** Am Kanal eines Gastes: Er kann lange Nummern nicht lesen - Platzhalter schicken. */
    private static final AttributeKey<Boolean> NARROW = AttributeKey.valueOf("milifi_narrow_item_ids");

    /** Am Kanal eines Gastes: Sein milifi hat beim Verbinden gemeldet, dass es lange Nummern liest. */
    private static final AttributeKey<Boolean> CAPABLE = AttributeKey.valueOf("milifi_reads_wide_item_ids");

    /** Fuer wen der NettyPacketEncoder in diesem Thread gerade schreibt. */
    private static final ThreadLocal<Channel> ENCODING = new ThreadLocal<Channel>();

    private ItemIdNet() {
    }

    // ------------------------------------------------------------------
    // PacketBuffer (Minecraft)
    // ------------------------------------------------------------------

    /**
     * Schreibt den Stapel selbst, wenn seine Nummer nicht in einen short passt.
     *
     * @return true, wenn geschrieben - sonst macht writeItemStack wie immer weiter
     */
    public static boolean writeWide(PacketBuffer buf, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        int id = Item.getIdFromItem(item);
        if (id <= Short.MAX_VALUE) {
            return false;
        }
        if (narrowTarget()) {
            writePlaceholder(buf, stack);
            return true;
        }
        buf.writeShort(WIDE);
        buf.writeVarInt(id);
        // Ab hier genau wie bei Minecraft und Forge.
        buf.writeByte(stack.getCount());
        buf.writeShort(stack.getMetadata());
        NBTTagCompound tag = null;
        if (item.isDamageable() || item.getShareTag()) {
            tag = item.getNBTShareTag(stack);
        }
        buf.writeCompoundTag(tag);
        return true;
    }

    /** Kommt als Naechstes ein Stapel mit langer Nummer? Liest dabei nichts. */
    public static boolean isWide(PacketBuffer buf) {
        return buf.readableBytes() >= 2 && buf.getShort(buf.readerIndex()) == WIDE;
    }

    /** Liest einen Stapel mit langer Nummer - nur aufrufen, wenn isWide stimmt. */
    public static ItemStack readWide(PacketBuffer buf) throws IOException {
        buf.readShort();
        int id = buf.readVarInt();
        // Ab hier genau wie bei Minecraft und Forge.
        int count = buf.readByte();
        int meta = buf.readShort();
        ItemStack stack = new ItemStack(Item.getItemById(id), count, meta);
        stack.getItem().readNBTShareTag(stack, buf.readCompoundTag());
        return stack;
    }

    // ------------------------------------------------------------------
    // Gaeste ohne die Anpassung: Platzhalter statt Rauswurf
    // ------------------------------------------------------------------

    /** Aus NettyPacketEncoder.encode, ganz am Anfang: fuer wen gerade geschrieben wird. */
    public static void encoding(ChannelHandlerContext ctx) {
        ENCODING.set(ctx == null ? null : ctx.channel());
    }

    /** Aus NettyPacketEncoder.encode, am Ende. */
    public static void encoded() {
        ENCODING.remove();
    }

    /** Merkt am Kanal, ob der Empfaenger lange Nummern lesen kann (false) oder nicht (true). */
    public static void setNarrow(Channel channel, boolean narrow) {
        if (channel != null) {
            channel.attr(NARROW).set(narrow ? Boolean.TRUE : null);
        }
    }

    /** Bekommt der Empfaenger auf diesem Kanal Platzhalter? */
    public static boolean isNarrow(Channel channel) {
        return channel != null && Boolean.TRUE.equals(channel.attr(NARROW).get());
    }

    /** Merkt am Kanal: Der Client hat beim Verbinden gemeldet, dass er lange Nummern lesen kann. */
    public static void setCapable(Channel channel) {
        if (channel != null) {
            channel.attr(CAPABLE).set(Boolean.TRUE);
        }
    }

    /** Hat der Client auf diesem Kanal beim Verbinden gemeldet, dass er lange Nummern lesen kann? */
    public static boolean isCapable(Channel channel) {
        return channel != null && Boolean.TRUE.equals(channel.attr(CAPABLE).get());
    }

    static boolean narrowTarget() {
        return isNarrow(ENCODING.get());
    }

    /**
     * Statt des Items eine Barriere (Nummer 166 - liest jeder) mit dem Namen
     * des Items und einem Hinweis. Der Server behaelt das echte Item.
     */
    static void writePlaceholder(PacketBuffer buf, ItemStack stack) {
        buf.writeShort(Item.getIdFromItem(Item.getItemFromBlock(Blocks.BARRIER)));
        buf.writeByte(stack.getCount());
        buf.writeShort(0);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound display = new NBTTagCompound();
        String name;
        try {
            name = stack.getDisplayName();
        } catch (RuntimeException e) {
            name = String.valueOf(stack.getItem().getRegistryName());
        }
        display.setString("Name", "§r" + name);
        NBTTagList lore = new NBTTagList();
        lore.appendTag(new NBTTagString("§7" + stack.getItem().getRegistryName()));
        lore.appendTag(new NBTTagString("§c" + net.minecraft.util.text.translation.I18n
                .translateToLocal("milifi.idcheck.placeholder")));
        display.setTag("Lore", lore);
        tag.setTag("display", display);
        tag.setString("MilifiPlaceholder", String.valueOf(stack.getItem().getRegistryName()));
        buf.writeCompoundTag(tag);
    }

    // ------------------------------------------------------------------
    // Selbsttest
    // ------------------------------------------------------------------

    /** Was selfTest() herausgefunden hat. */
    public static final class Result {
        /** Liest PacketBuffer.readItemStack das lange Format? */
        public final boolean read;
        /** Schreibt PacketBuffer.writeItemStack es? null: kein Item ueber 32767 zum Pruefen da. */
        public final Boolean write;
        /** Hoechste Item-Nummer in diesem Spiel. */
        public final int maxId;
        /** Das Item dazu - fuer die Meldung. */
        public final String maxItem;

        Result(boolean read, Boolean write, int maxId, String maxItem) {
            this.read = read;
            this.write = write;
            this.maxId = maxId;
            this.maxItem = maxItem;
        }

        /** Alles in Ordnung - oder nichts zu pruefen, weil kein Item ueber 32767 liegt. */
        public boolean ok() {
            return read && (write == null || write);
        }

        @Override
        public String toString() {
            return "lesen " + (read ? "ok" : "FEHLT") + ", schreiben "
                    + (write == null ? "nicht pruefbar" : write ? "ok" : "FEHLT")
                    + ", hoechste Nummer " + maxId + " (" + maxItem + ")";
        }
    }

    /**
     * Schreibt und liest im laufenden Spiel einen Stapel, so wie es ein Paket
     * taete - und sieht nach, ob dabei das lange Format herauskommt. Prueft
     * also, was wirklich ankommt, auch wenn eine andere Mod PacketBuffer nach
     * milifi noch einmal umgebaut hat.
     */
    public static Result selfTest() {
        boolean read;
        try {
            // Lesen: ein Stapel aus 3 Stoecken im langen Format, von Hand geschrieben.
            PacketBuffer in = new PacketBuffer(Unpooled.buffer());
            in.writeShort(WIDE);
            in.writeVarInt(Item.getIdFromItem(Items.STICK));
            in.writeByte(3);
            in.writeShort(0);
            in.writeByte(0);   // kein NBT
            ItemStack back = in.readItemStack();
            read = back.getItem() == Items.STICK && back.getCount() == 3 && in.readableBytes() == 0;
        } catch (IOException | RuntimeException e) {
            read = false;
        }
        Item high = null;
        int maxId = -1;
        for (Item item : Item.REGISTRY) {
            int id = Item.getIdFromItem(item);
            if (id > maxId) {
                maxId = id;
                high = item;
            }
        }
        Boolean write = null;
        if (high != null && maxId > Short.MAX_VALUE) {
            try {
                PacketBuffer out = new PacketBuffer(Unpooled.buffer());
                ItemStack stack = new ItemStack(high);
                Channel before = ENCODING.get();
                ENCODING.remove();   // nie als Platzhalter pruefen
                try {
                    out.writeItemStack(stack);
                } finally {
                    ENCODING.set(before);
                }
                boolean marker = out.getShort(0) == WIDE;
                ItemStack back = out.readItemStack();
                write = marker && back.getItem() == high && out.readableBytes() == 0;
            } catch (IOException | RuntimeException e) {
                write = Boolean.FALSE;
            }
        }
        return new Result(read, write, maxId, high == null ? "-" : String.valueOf(high.getRegistryName()));
    }

    // ------------------------------------------------------------------
    // Andere Mods (ForeignItemIdTransformer): Nummer selbst als short
    // ------------------------------------------------------------------

    /** Statt buf.writeShort(Item.getIdFromItem(item)) - Netty-Puffer (Galacticraft, Extra Utilities 2). */
    public static ByteBuf netWriteId(ByteBuf buf, Item item) {
        int id = Item.getIdFromItem(item);
        if (id <= Short.MAX_VALUE) {
            return buf.writeShort(id);   // wie bisher, Byte fuer Byte
        }
        buf.writeShort(WIDE);
        return writeVarInt(buf, id);
    }

    /** Statt buf.readShort() beim Lesen der Nummer. */
    public static int netReadId(ByteBuf buf) {
        short id = buf.readShort();
        return id == WIDE ? readVarInt(buf) : id;
    }

    /** Statt out.writeShort(id) in java.io (bdlib). */
    public static void streamWriteId(DataOutput out, Item item) throws IOException {
        int id = Item.getIdFromItem(item);
        if (id <= Short.MAX_VALUE) {
            out.writeShort(id);
            return;
        }
        out.writeShort(WIDE);
        out.writeInt(id);
    }

    /** Statt in.readShort() in java.io (bdlib). */
    public static int streamReadId(DataInput in) throws IOException {
        short id = in.readShort();
        return id == WIDE ? in.readInt() : id;
    }

    private static volatile Method cclWriteShort;
    private static volatile Method cclWriteVarInt;
    private static volatile Method cclReadShort;
    private static volatile Method cclReadVarInt;

    /** Statt out.writeShort(id) bei CodeChickenLib (MCDataOutput) - ohne CCL zum Uebersetzen. */
    public static Object cclWriteId(Object out, Item item) {
        int id = Item.getIdFromItem(item);
        try {
            if (cclWriteShort == null) {
                Class<?> type = Class.forName("codechicken.lib.data.MCDataOutput");
                cclWriteVarInt = type.getMethod("writeVarInt", int.class);
                cclWriteShort = type.getMethod("writeShort", int.class);
            }
            if (id <= Short.MAX_VALUE) {
                return cclWriteShort.invoke(out, id);
            }
            cclWriteShort.invoke(out, (int) WIDE);
            return cclWriteVarInt.invoke(out, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("CodeChickenLib: Item-Nummer nicht geschrieben", e);
        }
    }

    /** Statt in.readShort() bei CodeChickenLib (MCDataInput). */
    public static int cclReadId(Object in) {
        try {
            if (cclReadShort == null) {
                Class<?> type = Class.forName("codechicken.lib.data.MCDataInput");
                cclReadVarInt = type.getMethod("readVarInt");
                cclReadShort = type.getMethod("readShort");
            }
            short id = ((Number) cclReadShort.invoke(in)).shortValue();
            return id == WIDE ? ((Number) cclReadVarInt.invoke(in)).intValue() : id;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("CodeChickenLib: Item-Nummer nicht gelesen", e);
        }
    }

    /** Statt nbt.setShort(key, (short) id) - Galacticraft speichert Items so. */
    public static void setNbtId(NBTTagCompound nbt, String key, int id) {
        if (id <= Short.MAX_VALUE) {
            nbt.setShort(key, (short) id);   // wie bisher
        } else {
            nbt.setInteger(key, id);
        }
    }

    /** Statt nbt.getShort(key) - auch ein frueher abgeschnittener short (unter 65536) kommt heil heraus. */
    public static int getNbtId(NBTTagCompound nbt, String key) {
        int id = nbt.getInteger(key);   // short wie int
        if (id < 0 && nbt.getTagId(key) == NBT_SHORT) {
            return id & 0xFFFF;
        }
        return id;
    }

    static ByteBuf writeVarInt(ByteBuf buf, int value) {
        while ((value & -128) != 0) {
            buf.writeByte(value & 127 | 128);
            value >>>= 7;
        }
        return buf.writeByte(value);
    }

    static int readVarInt(ByteBuf buf) {
        int value = 0;
        int shift = 0;
        byte b;
        do {
            b = buf.readByte();
            value |= (b & 127) << shift;
            shift += 7;
            if (shift > 35) {
                throw new RuntimeException("VarInt too big");
            }
        } while ((b & 128) == 128);
        return value;
    }
}
