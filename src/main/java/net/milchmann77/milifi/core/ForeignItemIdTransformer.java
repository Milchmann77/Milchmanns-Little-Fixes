package net.milchmann77.milifi.core;

import java.util.HashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Items mit Nummern ueber 32767 in den Paketen anderer Mods, die die Nummer
 * selbst als short schreiben statt ueber PacketBuffer (dafuer ItemIdTransformer)
 * - gefunden mit einem Durchsuchen aller Mods des Packs nach genau diesem Muster:
 *
 *   CodeChickenLib  MCDataUtils        Ender Storage, Translocators, Draconic Evolution,
 *                                      Forge Multipart, Project Red ...
 *   Galacticraft    NetworkUtil        Galacticraft und alle Planeten-Addons
 *                   ItemUtil           ... und so speichert es Items auch im NBT
 *   Extra Utilities XUPacketBuffer
 *   bdlib           ItemStackSerialize Gendustry und die anderen Mods von bdew
 *
 * Getauscht werden nur die Aufrufe selbst, ohne neue Spruenge:
 *
 *   x.writeShort(Item.getIdFromItem(item))  ->  ItemIdNet.netWriteId / cclWriteId / streamWriteId(x, item)
 *   short id = x.readShort() ... Item.getItemById(id)  ->  int id = ItemIdNet.netReadId / ... (x)
 *   nbt.setShort(key, (short) Item.getIdFromItem(item))  ->  ItemIdNet.setNbtId(nbt, key, id)
 *   Item.getItemById(nbt.getShort(key))  ->  Item.getItemById(ItemIdNet.getNbtId(nbt, key))
 *
 * Bis 32767 bleibt alles Byte fuer Byte, wie es war (siehe ItemIdNet). Je
 * Klasse beide Richtungen oder keine - sonst schriebe sie, was sie selbst
 * nicht lesen kann. Fehlt eine Mod, tut sich fuer sie nichts.
 */
public class ForeignItemIdTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static final String ITEM = "net/minecraft/item/Item";
    private static final String NBT = "net/minecraft/nbt/NBTTagCompound";
    private static final String HOOK = "net/milchmann77/milifi/core/ItemIdNet";

    /** Klasse -> Name fuers Log. */
    static final Map<String, String> TARGETS = new HashMap<String, String>();

    static {
        TARGETS.put("codechicken.lib.data.MCDataUtils", "CodeChickenLib");
        TARGETS.put("micdoodle8.mods.galacticraft.core.network.NetworkUtil", "Galacticraft (Netz)");
        TARGETS.put("micdoodle8.mods.galacticraft.core.util.ItemUtil", "Galacticraft (NBT)");
        TARGETS.put("com.rwtema.extrautils2.network.XUPacketBuffer", "Extra Utilities 2");
        TARGETS.put("net.bdew.lib.network.ItemStackSerialize", "bdlib");
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String mod = TARGETS.get(transformedName);
        if (mod == null) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Items mit Nummern ueber 32767 gehen jetzt auch bei {} heil uebers Netz ({}).", mod,
                        transformedName);
                return patched;
            }
            LOG.warn("{}: Schreiben und Lesen der Item-Nummer nicht beide gefunden ({}) - bleibt, wie es ist.",
                    mod, transformedName);
        } catch (RuntimeException e) {
            LOG.error("{}: Item-Nummern liessen sich nicht anpassen - bleibt, wie es ist.", mod, e);
        }
        return basicClass;
    }

    /** Die angepasste Klasse - null, wenn nicht Schreiben und Lesen gefunden wurden. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int writes = 0;
        int reads = 0;
        for (MethodNode m : node.methods) {
            writes += patchWrites(m);
            reads += patchReads(m);
        }
        if (writes == 0 || reads == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static boolean isMethod(AbstractInsnNode n, String owner, String mcp, String srg) {
        if (!(n instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode m = (MethodInsnNode) n;
        return m.owner.equals(owner) && (m.name.equals(mcp) || m.name.equals(srg));
    }

    static boolean isGetId(AbstractInsnNode n) {
        return isMethod(n, ITEM, "getIdFromItem", "func_150891_b");
    }

    static boolean isGetById(AbstractInsnNode n) {
        return isMethod(n, ITEM, "getItemById", "func_150899_d");
    }

    static AbstractInsnNode next(AbstractInsnNode n) {
        n = n.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    static AbstractInsnNode previous(AbstractInsnNode n) {
        n = n.getPrevious();
        while (n != null && n.getOpcode() < 0) {
            n = n.getPrevious();
        }
        return n;
    }

    /** Getauscht: getIdFromItem + writeShort (bzw. I2S + setShort). */
    static int patchWrites(MethodNode m) {
        int count = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!isGetId(n)) {
                continue;
            }
            AbstractInsnNode after = next(n);
            if (after == null) {
                continue;
            }
            if (after.getOpcode() == Opcodes.I2S) {
                AbstractInsnNode set = next(after);
                if (isMethod(set, NBT, "setShort", "func_74777_a")) {
                    // nbt, key, item -> nbt, key, id -> setNbtId(nbt, key, id)
                    m.instructions.remove(after);
                    m.instructions.set(set, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "setNbtId",
                            "(L" + NBT + ";Ljava/lang/String;I)V", false));
                    count++;
                }
                continue;
            }
            if (!(after instanceof MethodInsnNode) || !"writeShort".equals(((MethodInsnNode) after).name)) {
                continue;
            }
            MethodInsnNode write = (MethodInsnNode) after;
            InsnList hook = writeHook(write);
            if (hook == null) {
                continue;
            }
            // x, item -> hook(x, item): getIdFromItem und writeShort raus
            AbstractInsnNode last = hook.getLast();
            m.instructions.insert(write, hook);
            m.instructions.remove(write);
            m.instructions.remove(n);
            n = last;   // weiter hinter dem Eingesetzten
            count++;
        }
        return count;
    }

    /** Was statt x.writeShort(id) kommt - je nach Art von x. null: unbekannt. */
    static InsnList writeHook(MethodInsnNode write) {
        InsnList list = new InsnList();
        if ("(I)Lio/netty/buffer/ByteBuf;".equals(write.desc)) {
            list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "netWriteId",
                    "(Lio/netty/buffer/ByteBuf;L" + ITEM + ";)Lio/netty/buffer/ByteBuf;", false));
            return list;
        }
        if ("codechicken/lib/data/MCDataOutput".equals(write.owner)) {
            list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "cclWriteId",
                    "(Ljava/lang/Object;L" + ITEM + ";)Ljava/lang/Object;", false));
            list.add(new TypeInsnNode(Opcodes.CHECKCAST, "codechicken/lib/data/MCDataOutput"));
            return list;
        }
        if ("(I)V".equals(write.desc) && write.owner.startsWith("java/io/")) {
            list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "streamWriteId",
                    "(Ljava/io/DataOutput;L" + ITEM + ";)V", false));
            return list;
        }
        return null;
    }

    /**
     * Getauscht: das readShort, dessen Wert in Item.getItemById landet - direkt
     * oder ueber eine lokale Variable (short id = readShort(); ... getItemById(id)),
     * und nbt.getShort direkt vor getItemById.
     */
    static int patchReads(MethodNode m) {
        int count = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!isGetById(n)) {
                continue;
            }
            AbstractInsnNode before = previous(n);
            if (isMethod(before, NBT, "getShort", "func_74765_d")) {
                m.instructions.set(before, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "getNbtId",
                        "(L" + NBT + ";Ljava/lang/String;)I", false));
                count++;
                continue;
            }
            AbstractInsnNode read = null;
            if (before instanceof MethodInsnNode && "readShort".equals(((MethodInsnNode) before).name)) {
                read = before;
            } else if (before instanceof VarInsnNode && before.getOpcode() == Opcodes.ILOAD) {
                int var = ((VarInsnNode) before).var;
                for (AbstractInsnNode p = previous(before); p != null; p = previous(p)) {
                    if (p instanceof VarInsnNode && p.getOpcode() == Opcodes.ISTORE && ((VarInsnNode) p).var == var) {
                        AbstractInsnNode source = previous(p);
                        if (source instanceof MethodInsnNode && "readShort".equals(((MethodInsnNode) source).name)) {
                            read = source;
                        }
                        break;
                    }
                }
            }
            if (read == null) {
                continue;
            }
            AbstractInsnNode hook = readHook((MethodInsnNode) read);
            if (hook != null) {
                m.instructions.set(read, hook);
                count++;
            }
        }
        return count;
    }

    /** Was statt x.readShort() kommt - je nach Art von x. null: unbekannt. */
    static AbstractInsnNode readHook(MethodInsnNode read) {
        if (!"()S".equals(read.desc)) {
            return null;
        }
        if ("codechicken/lib/data/MCDataInput".equals(read.owner)) {
            return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "cclReadId", "(Ljava/lang/Object;)I", false);
        }
        if (read.owner.startsWith("java/io/")) {
            return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "streamReadId", "(Ljava/io/DataInput;)I", false);
        }
        // Netty: ByteBuf und alles, was davon erbt (PacketBuffer ...).
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "netReadId", "(Lio/netty/buffer/ByteBuf;)I", false);
    }
}
