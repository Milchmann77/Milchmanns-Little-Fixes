package net.milchmann77.milifi.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * FarPlane 2 (0.0.1.612 und 739) haengt sich mit einem Mixin in jedes RenderGlobal. Seinen
 * VanillaRenderabilityTracker legt es nur in RenderGlobal.loadRenderers an. Andere Mods
 * haben aber eigene RenderGlobals, die loadRenderers ueberschreiben - etwa iChunUtil fuer
 * die Portale von Portal Gun (RenderGlobalProxy, wird bei jedem Weltwechsel angelegt). Dort
 * bleibt der Tracker null, und FP2 stuerzt ab:
 *  - beim Schliessen der Welt in setWorldAndLoadRenderers(null) (onDestroyViewFrustum),
 *  - beim Blick durch ein Portal in setupTerrain und renderBlockLayer.
 *
 * Der Mixin von FP2 wird hier geaendert, bevor Mixin ihn einbaut (Mixin laesst die
 * Transformer ueber Mixin-Klassen laufen): Die vier Handler beginnen mit
 * "if (tracker == null) return;". Ein RenderGlobal ohne Tracker laesst FP2 damit ganz in
 * Ruhe - im Portal gibt es dann kein FP2-Gelaende, im normalen Bild aendert sich nichts.
 */
public class FarPlaneTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.daporkchop.fp2.asm.core.client.renderer.MixinRenderGlobal";
    static final String TRACKER_DESC = "Lnet/daporkchop/fp2/client/VanillaRenderabilityTracker;";
    static final Set<String> HANDLERS = new HashSet<>(Arrays.asList(
            "fp2_loadRenderers_onDestroyViewFrustum",
            "fp2_setupTerrain_prepare",
            "fp2_renderBlockLayer_pre",
            "fp2_renderBlockLayer_post"));

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int patched = patch(node);
            if (patched == 0) {
                LOG.warn("FarPlane 2: {} sieht anders aus als erwartet - bleibt, wie er ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("FarPlane 2: Eigene RenderGlobals anderer Mods (etwa die Portale von iChunUtil) bleiben ohne FP2 - kein Absturz mehr beim Schliessen der Welt ({} Handler).",
                    patched);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("FarPlane 2: {} liess sich nicht anpassen - bleibt, wie er ist.", transformedName, e);
            return basicClass;
        }
    }

    /** Fuegt "if (tracker == null) return;" am Anfang der Handler ein. Ergebnis: Anzahl der Handler. */
    static int patch(ClassNode node) {
        String tracker = null;
        for (FieldNode field : node.fields) {
            if (TRACKER_DESC.equals(field.desc) && (field.access & Opcodes.ACC_STATIC) == 0) {
                if (tracker != null) {
                    return 0;
                }
                tracker = field.name;
            }
        }
        if (tracker == null) {
            return 0;
        }
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (!HANDLERS.contains(method.name) || (method.access & Opcodes.ACC_STATIC) != 0
                    || Type.getReturnType(method.desc) != Type.VOID_TYPE || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            boolean frameAtStart = false;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() >= 0) {
                    break;
                }
                if (insn instanceof FrameNode) {
                    frameAtStart = true;
                }
                anchor = insn;
            }
            if (frameAtStart) {
                continue;
            }
            LabelNode go = new LabelNode();
            InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, tracker, TRACKER_DESC));
            check.add(new JumpInsnNode(Opcodes.IFNONNULL, go));
            check.add(new InsnNode(Opcodes.RETURN));
            check.add(go);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, 1);
            patched++;
        }
        return patched;
    }
}
