package net.milchmann77.milifi.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Tough As Nails liest {@code block_temperature.json} und {@code drink_stats.json} und sortiert die Einträge nach der
 * Registry-ID ihres Blocks bzw. Items. Nennt ein Eintrag einen Block einer Mod, die nicht installiert ist, ist der
 * Block {@code null} und TAN stürzt beim Laden mit einer NullPointerException in {@code ModConfig.lambda$init$0} ab.
 * <p>
 * Ersetzt den Rumpf von {@code toughasnails.init.ModConfig.populateDataMap} durch einen Aufruf von
 * {@link TanConfigFix#populateDataMap}, das solche Einträge überspringt. Geprüft mit TAN 3.1.0.1 und 3.1.0.141.
 */
public class TanConfigTransformer implements IClassTransformer {

    private static final String TARGET_CLASS = "toughasnails.init.ModConfig";
    private static final String METHOD = "populateDataMap";
    private static final String DESC = "(Ljava/util/List;Ljava/util/Map;Ljava/util/function/Function;)V";
    private static final String FIX_CLASS = "net/milchmann77/milifi/core/TanConfigFix";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET_CLASS.equals(transformedName)) {
            return basicClass;
        }
        ClassNode classNode = new ClassNode();
        new ClassReader(basicClass).accept(classNode, 0);
        for (MethodNode method : classNode.methods) {
            if (METHOD.equals(method.name) && DESC.equals(method.desc)) {
                method.instructions.clear();
                method.tryCatchBlocks.clear();
                if (method.localVariables != null) {
                    method.localVariables.clear();
                }
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
                method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIX_CLASS, METHOD, DESC, false));
                method.instructions.add(new InsnNode(Opcodes.RETURN));
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                classNode.accept(writer);
                return writer.toByteArray();
            }
        }
        return basicClass;
    }
}
