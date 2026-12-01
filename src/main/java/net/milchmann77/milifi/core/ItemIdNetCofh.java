package net.milchmann77.milifi.core;

import cofh.core.network.PacketBase;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Items mit einer Nummer ueber 32767 bei CoFH Core.
 *
 * CoFH Core - und damit Thermal Expansion, Thermal Dynamics, Thermal
 * Foundation ... - schreibt Items an zwei Stellen selbst, und beide Male die
 * Nummer als short:
 *
 * 1. In seinen eigenen Paketen (PacketBase), nicht ueber PacketBuffer -
 *    ItemIdNet hilft dort also nicht. Ein Item ueber 32767 kommt negativ an und
 *    gilt als leerer Stapel; Anzahl, Metadaten und NBT werden fuer das
 *    gehalten, was danach im Paket steht. In den Itemleitungen von Thermal
 *    Dynamics endet das mit "EOFException" im Log und einem Absturz des
 *    Clients (ArrayIndexOutOfBoundsException: -1 in
 *    BlockHelper.getAdjacentTileEntity) - auch im Einzelspieler, denn CoFH
 *    macht seine Pakete immer zu Bytes.
 *
 * 2. In ItemHelper.writeItemStackToNBT / readItemStackFromNBT - damit
 *    speichern die Servos von Thermal Dynamics ihren Inhalt und die Caches von
 *    Thermal Expansion beim Abbauen, was in ihnen lag. Ein Item ueber 32767 war
 *    danach Luft.
 *
 * Betroffen sind vor allem Milifis eigene Elemente (Erze, Staub, Barren): REID
 * vergibt ihnen Nummern ueber 32767, und der Erzfilter schickt Erze durch die
 * Leitungen.
 *
 * Abhilfe wie in ItemIdNet: bis 32767 bleibt alles Byte fuer Byte, wie es war.
 * Darueber steht im Paket der Merker -2 und danach die volle Nummer als int,
 * im NBT die Nummer als int statt als short. Gelesen wird beides - und eine
 * frueher abgeschnittene Nummer (negativer short) kommt dabei wieder heil
 * heraus, solange sie unter 65536 lag. Der CofhItemIdTransformer setzt die
 * Methoden hier an die Stelle der alten Aufrufe. Beide Seiten brauchen es -
 * Gastgeber und Gast dieselbe Milifi-Jar.
 */
public final class ItemIdNetCofh {

    /** Typnummer eines short im NBT. */
    static final int NBT_SHORT = 2;

    private ItemIdNetCofh() {
    }

    /** Statt packet.addShort(id) beim Schreiben eines Stapels. */
    public static PacketBase addItemId(PacketBase packet, int id) {
        if (id <= Short.MAX_VALUE) {
            return packet.addShort(id);   // wie bisher, Byte fuer Byte
        }
        packet.addShort(ItemIdNet.WIDE);
        return packet.addInt(id);
    }

    /** Statt packet.getShort() beim Lesen eines Stapels. */
    public static int getItemId(PacketBase packet) {
        short id = packet.getShort();
        return id == ItemIdNet.WIDE ? packet.getInt() : id;
    }

    /** Statt nbt.setShort(key, (short) id) in ItemHelper.writeItemStackToNBT. */
    public static void setNbtId(NBTTagCompound nbt, String key, int id) {
        if (id <= Short.MAX_VALUE) {
            nbt.setShort(key, (short) id);   // wie bisher
        } else {
            nbt.setInteger(key, id);
        }
    }

    /** Statt nbt.getShort(key) in ItemHelper.readItemStackFromNBT. */
    public static int getNbtId(NBTTagCompound nbt, String key) {
        int id = nbt.getInteger(key);   // short wie int
        if (id < 0 && nbt.getTagId(key) == NBT_SHORT) {
            return id & 0xFFFF;   // vor der Anpassung gespeichert: abgeschnitten, nicht verloren
        }
        return id;
    }
}
