package net.milchmann77.milifi.core;

import net.minecraft.launchwrapper.IClassTransformer;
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
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge liest die Abhaengigkeiten einer Mod in FMLModContainer.bindMetadata aus
 * ihrer @Mod-Angabe:
 *
 *   this.annotationDependencies = (String) descriptor.get("dependencies");
 *
 * Dahinter haengt sich SparkDependency.fix(abhaengigkeiten, getModId()) - fuer
 * LoliASM faellt dort die feste spark-Version weg, solange dessen eigene
 * spark-Messungen aus sind. Die Angabe selbst laesst sich nicht aendern: Forge
 * liest sie direkt aus der Jar, an keinem Transformer vorbei.
 */
public class SparkDependencyTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.minecraftforge.fml.common.FMLModContainer";
    static final String OWNER = "net/minecraftforge/fml/common/FMLModContainer";
    static final String METHOD = "bindMetadata";
    static final String DESC = "(Lnet/minecraftforge/fml/common/MetadataCollection;)V";
    static final String HOOK = "net/milchmann77/milifi/core/SparkDependency";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                return patched;
            }
            LOG.warn("Forge: " + transformedName + " sieht anders aus als erwartet - LoliASM verlangt weiter spark 1.5.2.");
        } catch (RuntimeException e) {
            LOG.error("Forge: " + transformedName + " liess sich nicht anpassen - LoliASM verlangt weiter spark 1.5.2.", e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!METHOD.equals(method.name) || !DESC.equals(method.desc)) {
                continue;
            }
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof LdcInsnNode) || !"dependencies".equals(((LdcInsnNode) insn).cst)) {
                    continue;
                }
                AbstractInsnNode get = next(insn);
                AbstractInsnNode cast = next(get);
                if (!(get instanceof MethodInsnNode) || !"get".equals(((MethodInsnNode) get).name)
                        || !"java/util/Map".equals(((MethodInsnNode) get).owner)
                        || !(cast instanceof TypeInsnNode) || cast.getOpcode() != Opcodes.CHECKCAST
                        || !"java/lang/String".equals(((TypeInsnNode) cast).desc)) {
                    return null;
                }
                AbstractInsnNode third = next(next(next(cast)));
                if (third instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) third).owner)) {
                    return null;   // schon angepasst
                }
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, OWNER, "getModId", "()Ljava/lang/String;", false));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "fix",
                        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false));
                method.instructions.insert(cast, hook);
                // Ohne Verzweigung dazwischen bleiben die Stack-Map-Frames gueltig; nur
                // der Stack wird kurz um eins tiefer.
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    /** Der naechste echte Befehl - Marken, Zeilennummern und Frames zaehlen nicht. */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode next = insn == null ? null : insn.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }
}
