package net.milchmann77.milifi.core;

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
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * OpenStreetCraft: Ortsnamen ohne Fragezeichen (util/PlaceNames), seit 25.12.2026.
 *
 *   OsmDaten.besterName(JsonObject tags) sucht aus den Angaben eines Orts den Namen heraus; vor jedem return
 *     return PlaceNames.clean(name, tags);
 *
 * Keine neuen Locals, keine Spruenge. Sieht die Methode anders aus als erwartet, bleibt alles, wie es ist.
 */
public class PlaceNameTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "de.karlscraft.openstreetcraft.OsmDaten";
    static final String METHOD = "besterName";
    static final String DESC = "(Lcom/google/gson/JsonObject;)Ljava/lang/String;";
    static final String HOOK = "net/milchmann77/milifi/util/PlaceNames";
    static final String HOOK_DESC = "(Ljava/lang/String;Lcom/google/gson/JsonObject;)Ljava/lang/String;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            for (MethodNode m : node.methods) {
                if (ReachTransformer.calls(m, HOOK)) {
                    return basicClass;
                }
            }
            int returns = 0;
            for (MethodNode m : node.methods) {
                if (METHOD.equals(m.name) && DESC.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) != 0) {
                    returns += patch(m);
                }
            }
            if (returns == 0) {
                LOG.warn("Ortsnamen: {} sieht anders aus als erwartet - Fragezeichen in Ortsnamen bleiben.",
                        transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Ortsnamen: OpenStreetCraft angepasst - statt Fragezeichen gilt der Name aus einer anderen Sprache.");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Ortsnamen: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
            return basicClass;
        }
    }

    private static int patch(MethodNode m) {
        int returns = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) n).var == 0) {
                return 0;
            }
        }
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ARETURN) {
                InsnList clean = new InsnList();
                clean.add(new VarInsnNode(Opcodes.ALOAD, 0));
                clean.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "clean", HOOK_DESC, false));
                m.instructions.insertBefore(n, clean);
                returns++;
            }
        }
        m.maxStack = Math.max(m.maxStack, 2);
        return returns;
    }
}
