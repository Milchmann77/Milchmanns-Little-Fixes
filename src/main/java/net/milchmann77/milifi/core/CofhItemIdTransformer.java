package net.milchmann77.milifi.core;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Setzt ItemIdNetCofh in CoFH Core ein (siehe dort, warum):
 *
 *   PacketBase.writeItemStack:  addShort(Item.getIdFromItem(item))  ->  ItemIdNetCofh.addItemId(this, id)
 *   PacketBase.readItemStack:   short id = getShort()               ->  int id = ItemIdNetCofh.getItemId(this)
 *   ItemHelper.writeItemStackToNBT (beide):
 *                               nbt.setShort("id", (short) id)      ->  ItemIdNetCofh.setNbtId(nbt, "id", id)
 *   ItemHelper.readItemStackFromNBT:
 *                               Item.getItemById(nbt.getShort("id")) -> Item.getItemById(ItemIdNetCofh.getNbtId(nbt, "id"))
 *
 * Getauscht wird jeweils nur der eine Aufruf (und beim Schreiben ins NBT die
 * Umwandlung in short davor) - auf dem Stapel liegt danach dasselbe wie
 * vorher, der Rest der Methoden bleibt unberuehrt.
 *
 * Je Klasse beide Richtungen oder keine: Schriebe diese Seite das neue Format
 * und koennte sie es selbst nicht lesen, waere nichts gewonnen. Ohne CoFH Core
 * tut der Transformer nichts.
 */
public class CofhItemIdTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "cofh.core.network.PacketBase";
    static final String TARGET_HELPER = "cofh.core.util.helpers.ItemHelper";

    private static final String PACKET = "cofh/core/network/PacketBase";
    private static final String ITEM = "net/minecraft/item/Item";
    private static final String STACK = "net/minecraft/item/ItemStack";
    private static final String NBT = "net/minecraft/nbt/NBTTagCompound";
    private static final String HOOK = "net/milchmann77/milifi/core/ItemIdNetCofh";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (TARGET.equals(transformedName)) {
            try {
                byte[] patched = patch(basicClass);
                if (patched != null) {
                    LOG.info("Items mit Nummern ueber 32767 gehen jetzt auch in CoFH-Paketen heil uebers Netz "
                            + "(Thermal Dynamics, Thermal Expansion ...).");
                    return patched;
                }
                LOG.warn("CoFH PacketBase: writeItemStack/readItemStack nicht wie erwartet - Items mit Nummern "
                        + "ueber 32767 bleiben in Thermal-Leitungen kaputt.");
            } catch (RuntimeException e) {
                LOG.error("CoFH PacketBase liess sich nicht anpassen - bleibt, wie er ist.", e);
            }
        } else if (TARGET_HELPER.equals(transformedName)) {
            try {
                byte[] patched = patchHelper(basicClass);
                if (patched != null) {
                    LOG.info("Items mit Nummern ueber 32767 bleiben jetzt auch in Servos und Caches erhalten "
                            + "(CoFH ItemHelper).");
                    return patched;
                }
                LOG.warn("CoFH ItemHelper: writeItemStackToNBT/readItemStackFromNBT nicht wie erwartet - Items mit "
                        + "Nummern ueber 32767 gehen in Servos und Caches weiter verloren.");
            } catch (RuntimeException e) {
                LOG.error("CoFH ItemHelper liess sich nicht anpassen - bleibt, wie er ist.", e);
            }
        }
        return basicClass;
    }

    // ------------------------------------------------------------------
    // PacketBase
    // ------------------------------------------------------------------

    /** Die angepasste PacketBase - oder null, wenn nicht beide Stellen da sind. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodInsnNode write = null;
        MethodInsnNode read = null;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            if ("writeItemStack".equals(m.name) && ("(L" + STACK + ";)V").equals(m.desc)) {
                write = idWrite(m);
            } else if ("readItemStack".equals(m.name) && ("()L" + STACK + ";").equals(m.desc)) {
                read = idRead(m);
            }
        }
        if (write == null || read == null) {
            return null;
        }
        swap(write, "addItemId", "(L" + PACKET + ";I)L" + PACKET + ";");
        swap(read, "getItemId", "(L" + PACKET + ";)I");
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Das addShort direkt hinter Item.getIdFromItem - dort wird die Nummer geschrieben. */
    static MethodInsnNode idWrite(MethodNode m) {
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && isGetIdFromItem((MethodInsnNode) n)) {
                AbstractInsnNode next = nextReal(n);
                if (next instanceof MethodInsnNode && isCall((MethodInsnNode) next, Opcodes.INVOKEVIRTUAL, PACKET,
                        "addShort", null, "(I)L" + PACKET + ";")) {
                    return (MethodInsnNode) next;
                }
                return null;
            }
        }
        return null;
    }

    /** Das erste getShort in readItemStack - dort wird die Nummer gelesen. */
    static MethodInsnNode idRead(MethodNode m) {
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && isCall((MethodInsnNode) n, Opcodes.INVOKEVIRTUAL, PACKET,
                    "getShort", null, "()S")) {
                return (MethodInsnNode) n;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // ItemHelper
    // ------------------------------------------------------------------

    /**
     * Der angepasste ItemHelper - oder null, wenn das Lesen nicht zu finden ist.
     * Das Lesen allein lohnt schon (es holt frueher abgeschnittene Nummern
     * zurueck), das Schreiben nur zusammen mit dem Lesen.
     */
    static byte[] patchHelper(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodInsnNode read = null;
        List<Object[]> writes = new ArrayList<Object[]>();   // je {Methode, i2s, setShort}
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            if ("readItemStackFromNBT".equals(m.name) && ("(L" + NBT + ";)L" + STACK + ";").equals(m.desc)) {
                read = nbtRead(m);
            } else if ("writeItemStackToNBT".equals(m.name) && m.desc.endsWith(")L" + NBT + ";")) {
                Object[] site = nbtWrite(m);
                if (site != null) {
                    writes.add(site);
                }
            }
        }
        if (read == null) {
            return null;
        }
        swap(read, "getNbtId", "(L" + NBT + ";Ljava/lang/String;)I");
        for (Object[] site : writes) {
            ((MethodNode) site[0]).instructions.remove((AbstractInsnNode) site[1]);
            swap((MethodInsnNode) site[2], "setNbtId", "(L" + NBT + ";Ljava/lang/String;I)V");
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Item.getIdFromItem, i2s, setShort - dort wird die Nummer ins NBT geschrieben. */
    static Object[] nbtWrite(MethodNode m) {
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && isGetIdFromItem((MethodInsnNode) n)) {
                AbstractInsnNode cast = nextReal(n);
                AbstractInsnNode set = cast == null ? null : nextReal(cast);
                if (cast != null && cast.getOpcode() == Opcodes.I2S && set instanceof MethodInsnNode
                        && isCall((MethodInsnNode) set, Opcodes.INVOKEVIRTUAL, NBT, "setShort", "func_74777_a",
                                "(Ljava/lang/String;S)V")) {
                    return new Object[] {m, cast, set};
                }
                return null;
            }
        }
        return null;
    }

    /** Das getShort direkt vor Item.getItemById - dort wird die Nummer aus dem NBT gelesen. */
    static MethodInsnNode nbtRead(MethodNode m) {
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && isCall((MethodInsnNode) n, Opcodes.INVOKEVIRTUAL, NBT, "getShort",
                    "func_74765_d", "(Ljava/lang/String;)S")) {
                AbstractInsnNode next = nextReal(n);
                if (next instanceof MethodInsnNode && isCall((MethodInsnNode) next, Opcodes.INVOKESTATIC, ITEM,
                        "getItemById", "func_150899_d", "(I)L" + ITEM + ";")) {
                    return (MethodInsnNode) n;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------

    private static boolean isGetIdFromItem(MethodInsnNode call) {
        return isCall(call, Opcodes.INVOKESTATIC, ITEM, "getIdFromItem", "func_150891_b", "(L" + ITEM + ";)I");
    }

    /** srg: der Name im fertigen Spiel (null, wenn der Name nicht umbenannt wird). */
    private static boolean isCall(MethodInsnNode call, int opcode, String owner, String name, String srg,
                                  String desc) {
        return call.getOpcode() == opcode && owner.equals(call.owner)
                && (name.equals(call.name) || srg != null && srg.equals(call.name)) && desc.equals(call.desc);
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode n) {
        AbstractInsnNode next = n.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();   // Labels, Zeilennummern, Frames
        }
        return next;
    }

    /** Aus dem Aufruf wird einer an ItemIdNetCofh, mit dem Objekt als erstem Argument. */
    private static void swap(MethodInsnNode call, String name, String desc) {
        call.setOpcode(Opcodes.INVOKESTATIC);
        call.owner = HOOK;
        call.name = name;
        call.desc = desc;
        call.itf = false;
    }
}
