package net.milchmann77.milifi.core;

import java.io.IOException;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
 *
 * Bringt REID das Netzformat irgendwann selbst in Ordnung, gehoert das hier
 * wieder raus - zwei verschiedene Loesungen fuer dieselbe Stelle vertragen
 * sich nicht.
 */
public final class ItemIdNet {

    /** Steht im short statt der Nummer, wenn die volle Nummer als VarInt folgt. */
    public static final short WIDE = -2;

    private ItemIdNet() {
    }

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
}
