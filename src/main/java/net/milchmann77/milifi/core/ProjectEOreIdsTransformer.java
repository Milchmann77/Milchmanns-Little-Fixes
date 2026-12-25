package net.milchmann77.milifi.core;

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
 * ProjectE: OreDictionary.getOreIDs(ItemStack) wird in PEToolBase und ItemHelper zu
 * compat/ProjectEOreIds.of(ItemStack) - gleiche Signatur, leere Stapel ergeben keine
 * Eintraege statt eines Absturzes (Rechtsklick mit einer Materie-Axt neben einem Block
 * ohne eigenes Item). Nur der Aufruf wird getauscht, sonst nichts.
 */
public class ProjectEOreIdsTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TOOL_BASE = "moze_intel.projecte.gameObjs.items.tools.PEToolBase";
    static final String ITEM_HELPER = "moze_intel.projecte.utils.ItemHelper";
    static final String ORE_DICTIONARY = "net/minecraftforge/oredict/OreDictionary";
    static final String HOOK = "net/milchmann77/milifi/compat/ProjectEOreIds";
    static final String DESC = "(Lnet/minecraft/item/ItemStack;)[I";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TOOL_BASE.equals(transformedName) && !ITEM_HELPER.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("ProjectE: {} fragt das OreDict nicht mehr nach leeren Stapeln (kein Absturz mit der "
                        + "Materie-Axt).", transformedName);
                return patched;
            }
            LOG.warn("ProjectE: in {} kein OreDictionary.getOreIDs gefunden - bleibt, wie es ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("ProjectE: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    /** Jeden Aufruf von getOreIDs(ItemStack) tauschen; null, wenn es keinen gibt. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int changed = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && ORE_DICTIONARY.equals(((MethodInsnNode) insn).owner)
                        && "getOreIDs".equals(((MethodInsnNode) insn).name)
                        && DESC.equals(((MethodInsnNode) insn).desc)) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "of", DESC, false));
                    changed++;
                }
            }
        }
        if (changed == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
