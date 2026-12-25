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
 * Gulliver Reborn: GulliverReborn.onLivingTick beginnt jetzt mit
 *
 *   if (!GulliverCrush.check(event)) return;
 *
 * - die teure Suche nach Zerquetschten laeuft nur noch, wenn dabei etwas
 * passieren kann, und nur alle paar Ticks (siehe compat/GulliverCrush). Sonst
 * bleibt die Methode, wie sie ist. Sieht sie anders aus als erwartet, bleibt
 * die Klasse unveraendert.
 */
public class GulliverTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "com.camellias.gulliverreborn.GulliverReborn";
    static final String METHOD = "onLivingTick";
    static final String DESC = "(Lnet/minecraftforge/event/entity/living/LivingEvent$LivingUpdateEvent;)V";
    static final String HOOK = "net/milchmann77/milifi/compat/GulliverCrush";
    static final String HOOK_DESC = "(Lnet/minecraftforge/event/entity/living/LivingEvent$LivingUpdateEvent;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!patch(node)) {
                LOG.warn("Gulliver Reborn: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Gulliver Reborn: sucht nach Zerquetschten nur noch beim Server, wenn etwas passieren kann, "
                    + "und alle paar Ticks.");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Gulliver Reborn: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
            return basicClass;
        }
    }

    /** Setzt die Abfrage an den Anfang von onLivingTick. false, wenn die Methode fehlt oder anders beginnt. */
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
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "check", HOOK_DESC, false));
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
