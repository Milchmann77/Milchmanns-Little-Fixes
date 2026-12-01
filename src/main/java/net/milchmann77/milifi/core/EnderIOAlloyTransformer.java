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
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Rohes Desh im Alloy Smelter von EnderIO (compat/eio/DeshAlloy): Der Behaelter
 * mit dem Wasserstoff soll bleiben. EnderIO kennt keine Reste - wenn ein
 * Durchgang beginnt, zieht AbstractPoweredTaskEntity.startNextTask jede Zutat,
 * die recipe.getQuantitiesConsumed nennt, von ihrem Platz ab.
 *
 * Dieser Aufruf geht darum durch DeshAlloy.consume(recipe, inputs, this): Bei
 * jedem anderen Rezept gibt sie genau zurueck, was EnderIO selbst berechnet;
 * beim Desh nimmt sie den Behaelter selbst heraus und legt ihn mit dem Rest
 * zurueck. Sieht die Methode anders aus als erwartet, bleibt sie, wie sie ist
 * - dann verbraucht der Alloy Smelter den Behaelter mit.
 */
public class EnderIOAlloyTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "crazypants.enderio.base.machine.baselegacy.AbstractPoweredTaskEntity";
    static final String TASK_ENTITY = "crazypants/enderio/base/machine/baselegacy/AbstractPoweredTaskEntity";
    static final String RECIPE = "crazypants/enderio/base/recipe/IMachineRecipe";
    static final String NNLIST = "com/enderio/core/common/util/NNList";
    static final String CONSUMED = "(L" + NNLIST + ";)Ljava/util/List;";
    static final String HOOK = "net/milchmann77/milifi/compat/eio/DeshAlloy";
    static final String HOOK_DESC = "(L" + RECIPE + ";L" + NNLIST + ";L" + TASK_ENTITY + ";)Ljava/util/List;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            Boolean ok = patch(node);
            if (ok == null) {
                return basicClass;
            }
            if (!ok) {
                LOG.warn("EnderIO: {} sieht anders aus als erwartet - bleibt, wie sie ist. Der Alloy Smelter "
                        + "verbraucht beim Desh dann den Behaelter mit dem Wasserstoff.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("EnderIO: Alloy Smelter gibt beim Desh den Behaelter des Wasserstoffs zurueck.");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("EnderIO: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
            return basicClass;
        }
    }

    /** null: schon angepasst. */
    static Boolean patch(ClassNode node) {
        MethodNode start = null;
        for (MethodNode method : node.methods) {
            if ("startNextTask".equals(method.name) && ("(L" + RECIPE + ";J)Z").equals(method.desc)) {
                start = method;
            }
        }
        if (start == null) {
            return false;
        }
        MethodInsnNode call = null;
        for (AbstractInsnNode insn = start.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) insn;
            if (m.getOpcode() == Opcodes.INVOKESTATIC && HOOK.equals(m.owner) && "consume".equals(m.name)) {
                return null;
            }
            if (m.getOpcode() == Opcodes.INVOKEINTERFACE && RECIPE.equals(m.owner)
                    && "getQuantitiesConsumed".equals(m.name) && CONSUMED.equals(m.desc)) {
                if (call != null) {
                    return false;   // zweimal - dann lieber nichts anfassen
                }
                call = m;
            }
        }
        if (call == null) {
            return false;
        }
        start.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
        start.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "consume", HOOK_DESC, false));
        return true;
    }
}
