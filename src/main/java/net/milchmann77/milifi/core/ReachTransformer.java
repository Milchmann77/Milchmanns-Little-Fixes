package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Wie weit man Wesen anvisieren und treffen kann - die Grenzen stehen in
 * Minecraft fest im Code, nicht in der Reichweite (REACH_DISTANCE), die fuer
 * Bloecke gilt. Damit die Verzauberung Reichweite von Cyclic auch fuer Wesen
 * zaehlt (compat/CyclicReach), geht jede dieser Zahlen durch einen Aufruf, der
 * das Dazugewonnene draufschlaegt - ohne die Verzauberung bleibt alles gleich:
 *
 *   EntityRenderer.getMouseOver (Client)
 *     3.0 (zweimal)  bis hierhin zeigt das Fadenkreuz Wesen an
 *     6.0            dasselbe im Kreativmodus
 *       -> ReachClient.entityReach(zahl)
 *   NetHandlerPlayServer.processUseEntity (Server)
 *     36.0 / 9.0     Quadrat der Entfernung, bis zu der der Server einen Schlag
 *                    oder Klick annimmt (mit / ohne Sicht)
 *       -> CyclicReach.useEntityRangeSq(zahl, this)
 *
 * OptiFine liefert ein eigenes EntityRenderer mit denselben drei Zahlen in
 * getMouseOver. Wie die anderen Transformer: ganz oder gar nicht - stimmt die
 * Zahl der Stellen nicht, bleibt die Klasse, wie sie ist (Warnung im Log).
 * Es kommen keine Spruenge dazu, Frames bleiben gueltig.
 */
public class ReachTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String RENDERER = "net.minecraft.client.renderer.EntityRenderer";
    static final String SERVER = "net.minecraft.network.NetHandlerPlayServer";

    static final String CLIENT_HOOK = "net/milchmann77/milifi/client/ReachClient";
    static final String SERVER_HOOK = "net/milchmann77/milifi/compat/CyclicReach";
    static final String HANDLER = "net/minecraft/network/NetHandlerPlayServer";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(RENDERER.equals(transformedName) || SERVER.equals(transformedName))) {
            return basicClass;
        }
        boolean client = RENDERER.equals(transformedName);
        try {
            byte[] patched = patch(basicClass, client);
            if (patched != null) {
                LOG.info(client
                        ? "Reichweite: Wesen lassen sich so weit anvisieren, wie die Reichweite-Verzauberung reicht."
                        : "Reichweite: Der Server nimmt Schlaege und Klicks auf Wesen so weit an, wie die Reichweite-Verzauberung reicht.");
                return patched;
            }
            LOG.warn("Reichweite: " + transformedName + " sieht anders aus als erwartet - Wesen bleiben bei der "
                    + "Reichweite von Minecraft.");
        } catch (RuntimeException e) {
            LOG.error("Reichweite: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass, boolean client) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok = false;
        for (MethodNode m : node.methods) {
            if (client && ("func_78473_a".equals(m.name) || "getMouseOver".equals(m.name)) && "(F)V".equals(m.desc)) {
                ok = patchMouseOver(m);
            } else if (!client && ("func_147340_a".equals(m.name) || "processUseEntity".equals(m.name))
                    && "(Lnet/minecraft/network/play/client/CPacketUseEntity;)V".equals(m.desc)) {
                ok = patchUseEntity(m);
            }
        }
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Hinter jede 3.0 und 6.0: ReachClient.entityReach(zahl). Erwartet: zwei 3.0, eine 6.0. */
    static boolean patchMouseOver(MethodNode m) {
        int threes = 0;
        int sixes = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode) || !(((LdcInsnNode) insn).cst instanceof Double)) {
                continue;
            }
            double value = (Double) ((LdcInsnNode) insn).cst;
            if (value != 3.0D && value != 6.0D) {
                continue;
            }
            if (value == 3.0D) {
                threes++;
            } else {
                sixes++;
            }
            m.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK, "entityReach", "(D)D", false));
        }
        return threes == 2 && sixes == 1;
    }

    /** Hinter 36.0 und 9.0: this, CyclicReach.useEntityRangeSq(zahl, this). */
    static boolean patchUseEntity(MethodNode m) {
        int found = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode) || !(((LdcInsnNode) insn).cst instanceof Double)) {
                continue;
            }
            double value = (Double) ((LdcInsnNode) insn).cst;
            if (value != 36.0D && value != 9.0D) {
                continue;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SERVER_HOOK, "useEntityRangeSq",
                    "(DL" + HANDLER + ";)D", false));
            m.instructions.insert(insn, call);
            found++;
        }
        if (found != 2) {
            return false;
        }
        m.maxStack += 1;
        return true;
    }
}
