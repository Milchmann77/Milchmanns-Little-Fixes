package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Setzt ItemIdNet an den Anfang von PacketBuffer.writeItemStack und
 * readItemStack:
 *
 *   if (ItemIdNet.writeWide(this, stack)) return this;
 *   if (ItemIdNet.isWide(this)) return ItemIdNet.readWide(this);
 *
 * Der Code von Minecraft dahinter bleibt, wie er ist - es kommt nur ein
 * Abzweig davor. Was andere Mods in diese Methoden einhaengen, findet dort
 * also alles wieder, was es erwartet.
 *
 * Beide Stellen oder keine: Schriebe diese Seite das neue Format und koennte
 * sie es selbst nicht lesen, waere nichts gewonnen.
 */
public class ItemIdTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "net.minecraft.network.PacketBuffer";
    /** Hier wird jedes Paket zu Bytes - am Kanal steht, ob der Empfaenger lange Nummern lesen kann. */
    static final String ENCODER = "net.minecraft.network.NettyPacketEncoder";

    /**
     * Ist PacketBuffer in diesem Spiel angepasst? Wird gesetzt, sobald Minecraft
     * die Klasse laedt - also lange bevor jemand beitritt. util/ItemIdCheck
     * vergleicht das beim Beitritt mit der Gegenseite.
     */
    public static volatile boolean active;

    private static final String BUF = "net/minecraft/network/PacketBuffer";
    private static final String STACK = "net/minecraft/item/ItemStack";
    private static final String HOOK = "net/milchmann77/milifi/core/ItemIdNet";

    /** Name in der Entwicklungsumgebung, Name im fertigen Spiel, Signatur. */
    static final String[] WRITE = {"writeItemStack", "func_150788_a", "(L" + STACK + ";)L" + BUF + ";"};
    static final String[] READ = {"readItemStack", "func_150791_c", "()L" + STACK + ";"};

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass != null && ENCODER.equals(transformedName)) {
            try {
                byte[] patched = patchEncoder(basicClass);
                if (patched != null) {
                    return patched;
                }
                LOG.warn("NettyPacketEncoder.encode nicht gefunden - Gaeste ohne die Anpassung fuer Items "
                        + "ueber 32767 bekommen keine Platzhalter.");
            } catch (RuntimeException e) {
                LOG.error("NettyPacketEncoder liess sich nicht anpassen - bleibt, wie er ist.", e);
            }
            return basicClass;
        }
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Items mit Nummern ueber 32767 gehen jetzt heil uebers Netz (PacketBuffer angepasst).");
                active = true;
                return patched;
            }
            LOG.warn("PacketBuffer: writeItemStack/readItemStack nicht gefunden - Items mit Nummern "
                    + "ueber 32767 bleiben fuer LAN-Gaeste kaputt.");
        } catch (RuntimeException e) {
            LOG.error("PacketBuffer liess sich nicht anpassen - bleibt, wie er ist.", e);
        }
        return basicClass;
    }

    /** Die angepasste Klasse - oder null, wenn nicht beide Methoden da sind. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode write = find(node, WRITE);
        MethodNode read = find(node, READ);
        if (write == null || read == null) {
            return null;
        }

        // if (ItemIdNet.writeWide(this, stack)) return this;
        InsnList w = new InsnList();
        LabelNode wOn = new LabelNode();
        w.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.add(new VarInsnNode(Opcodes.ALOAD, 1));
        w.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "writeWide",
                "(L" + BUF + ";L" + STACK + ";)Z", false));
        w.add(new JumpInsnNode(Opcodes.IFEQ, wOn));
        w.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.add(new InsnNode(Opcodes.ARETURN));
        prepend(write, w, wOn, 2);

        // if (ItemIdNet.isWide(this)) return ItemIdNet.readWide(this);
        InsnList r = new InsnList();
        LabelNode rOn = new LabelNode();
        r.add(new VarInsnNode(Opcodes.ALOAD, 0));
        r.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isWide", "(L" + BUF + ";)Z", false));
        r.add(new JumpInsnNode(Opcodes.IFEQ, rOn));
        r.add(new VarInsnNode(Opcodes.ALOAD, 0));
        r.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "readWide",
                "(L" + BUF + ";)L" + STACK + ";", false));
        r.add(new InsnNode(Opcodes.ARETURN));
        prepend(read, r, rOn, 1);

        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * NettyPacketEncoder.encode(ctx, packet, out): vorne ItemIdNet.encoding(ctx),
     * vor jedem return ItemIdNet.encoded() - so weiss writeWide, fuer wen es
     * schreibt. Nur Aufrufe ohne Spruenge, der Rest bleibt, wie er ist.
     */
    static byte[] patchEncoder(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode encode = null;
        for (MethodNode m : node.methods) {
            if ("encode".equals(m.name) && ENCODE_DESC.equals(m.desc)) {
                encode = m;
            }
        }
        if (encode == null) {
            return null;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "encoding",
                "(Lio/netty/channel/ChannelHandlerContext;)V", false));
        encode.instructions.insert(head);
        for (AbstractInsnNode n = encode.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.RETURN) {
                encode.instructions.insertBefore(n, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "encoded", "()V", false));
            }
        }
        encode.maxStack = Math.max(encode.maxStack, 1);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static final String ENCODE_DESC =
            "(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;Lio/netty/buffer/ByteBuf;)V";

    static MethodNode find(ClassNode node, String[] names) {
        for (MethodNode m : node.methods) {
            if ((names[0].equals(m.name) || names[1].equals(m.name)) && names[2].equals(m.desc)
                    && (m.access & Opcodes.ACC_STATIC) == 0) {
                return m;
            }
        }
        return null;
    }

    /**
     * Stellt den Abzweig vor den alten Code. Wo er hinspringt, beginnt der
     * alte Code - dort will die JVM einen Frame sehen, und der ist derselbe wie
     * beim Eintritt in die Methode: nur die Parameter, nichts auf dem Stapel.
     */
    private static void prepend(MethodNode m, InsnList head, LabelNode on, int stack) {
        boolean hasFrame = startsWithFrame(m.instructions);
        head.add(on);
        if (!hasFrame) {
            head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        }
        m.instructions.insert(head);
        m.maxStack = Math.max(m.maxStack, stack);
    }

    /** Steht vor der ersten Anweisung des alten Codes schon ein Frame? */
    private static boolean startsWithFrame(InsnList list) {
        for (AbstractInsnNode n = list.getFirst(); n != null; n = n.getNext()) {
            if (n.getType() == AbstractInsnNode.FRAME) {
                return true;
            }
            if (n.getOpcode() >= 0) {
                return false;
            }
        }
        return false;
    }
}
