package net.milchmann77.milifi.core;

import java.nio.charset.StandardCharsets;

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
 * Chunk Destroyer von QuarryPlus: die Bloecke, die er sonst loescht, auf Wunsch
 * abbauen - siehe compat/QuarryPlusDig.
 *
 * QuarryPlus (in Scala geschrieben) entscheidet in einer anonymen Funktion von
 * TileAdvQuarry: Config.content().noDigBLOCKS().exists(...) - true heisst
 * loeschen. Direkt hinter dieses exists(...) kommt
 * QuarryPlusDig.deletes(boolean), das die Antwort durchreicht oder zu false
 * macht. Der Name der anonymen Klasse (TileAdvQuarry$$anonfun$8) kann sich mit
 * jeder Version aendern, darum wird das Muster in allen Klassen von
 * TileAdvQuarry gesucht, die noDigBLOCKS ueberhaupt nennen. Findet es sich
 * nicht, bleibt QuarryPlus, wie es ist.
 */
public class QuarryPlusTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String PREFIX = "com.yogpc.qp.tile.TileAdvQuarry";
    private static final String CONTENT = "com/yogpc/qp/Config$Content";
    private static final String LIST = "noDigBLOCKS";
    private static final String HOOK = "net/milchmann77/milifi/compat/QuarryPlusDig";
    private static final byte[] MARK = LIST.getBytes(StandardCharsets.US_ASCII);
    /** So weit hinter noDigBLOCKS() darf das exists(...) stehen. */
    private static final int REACH = 12;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith(PREFIX)
                || !contains(basicClass, MARK)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int calls = 0;
            int patched = 0;
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (!isListCall(insn)) {
                        continue;
                    }
                    calls++;
                    AbstractInsnNode exists = findExists(insn);
                    if (exists != null) {
                        method.instructions.insert(exists,
                                new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "deletes", "(Z)Z", false));
                        patched++;
                        insn = exists;
                    }
                }
            }
            if (calls == 0) {
                return basicClass;
            }
            if (patched == 0) {
                LOG.warn("QuarryPlus: {} fragt noDigBLOCKS, aber anders als erwartet - Chunk Destroyer bleibt, wie er ist.",
                        transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("QuarryPlus: Chunk Destroyer fragt milifi, ob er Bloecke loescht oder abbaut ({}, {}x).",
                    transformedName, patched);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("QuarryPlus: {} liess sich nicht anpassen.", transformedName, e);
            return basicClass;
        }
    }

    private static boolean isListCall(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return CONTENT.equals(call.owner) && LIST.equals(call.name)
                && "()Lscala/collection/immutable/Set;".equals(call.desc);
    }

    /** Das exists(Function1) auf der Liste, wenige Befehle dahinter. */
    private static AbstractInsnNode findExists(AbstractInsnNode from) {
        AbstractInsnNode insn = from.getNext();
        for (int i = 0; insn != null && i < REACH; insn = insn.getNext()) {
            if (insn.getOpcode() < 0) {
                continue;
            }
            i++;
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("exists".equals(call.name) && "(Lscala/Function1;)Z".equals(call.desc)) {
                    return insn;
                }
            }
        }
        return null;
    }

    private static boolean contains(byte[] data, byte[] pattern) {
        outer:
        for (int i = 0; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
