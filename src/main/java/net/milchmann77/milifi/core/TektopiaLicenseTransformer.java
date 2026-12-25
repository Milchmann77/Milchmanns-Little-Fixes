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
 * TekTopia: LicenseTracker.onEntityJoinWorld beginnt jetzt mit
 *
 *   if (!TektopiaLicense.firstJoin(event)) return;
 *
 * - die Lizenzdatei wird je Client-Welt und Spieler nur noch einmal gesucht, statt
 * bei jedem Betreten (mit BetterPortals rund 80-mal pro Sekunde, siehe
 * compat/TektopiaLicense). Sieht die Methode anders aus als erwartet, bleibt die
 * Klasse unveraendert.
 */
public class TektopiaLicenseTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.tangotek.tektopia.LicenseTracker";
    static final String METHOD = "onEntityJoinWorld";
    static final String DESC = "(Lnet/minecraftforge/event/entity/EntityJoinWorldEvent;)V";
    static final String HOOK = "net/milchmann77/milifi/compat/TektopiaLicense";
    static final String HOOK_DESC = "(Lnet/minecraftforge/event/entity/EntityJoinWorldEvent;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!patch(node)) {
                LOG.warn("TekTopia: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("TekTopia: sucht die Lizenzdatei nur noch einmal je Welt (keine Flut von \"Missing or invalid TekTopia "
                    + "licence file\" mehr).");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("TekTopia: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Setzt die Abfrage an den Anfang von onEntityJoinWorld. false, wenn die Methode fehlt oder anders beginnt. */
    static boolean patch(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!METHOD.equals(method.name) || !DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0
                    || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() >= 0) {
                    if (insn.getOpcode() == Opcodes.ALOAD && insn.getNext() instanceof MethodInsnNode
                            && HOOK.equals(((MethodInsnNode) insn.getNext()).owner)) {
                        return false;   // schon angepasst
                    }
                    break;
                }
                if (insn instanceof FrameNode) {
                    return false;   // ein Frame am Anfang: dann passt F_SAME nicht
                }
                anchor = insn;
            }
            LabelNode go = new LabelNode();
            InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ALOAD, 1));
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "firstJoin", HOOK_DESC, false));
            check.add(new JumpInsnNode(Opcodes.IFNE, go));
            check.add(new InsnNode(Opcodes.RETURN));
            check.add(go);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, 1);
            return true;
        }
        return false;
    }
}
