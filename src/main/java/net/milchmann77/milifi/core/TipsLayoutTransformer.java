package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Tips (Darkhax, 1.0.9): Der Tipp auf den Ladebildschirmen ist unten buendig - lange Tipps wachsen nach oben statt
 * unten aus dem Bild zu laufen (client/TipsLayout, seit 17.12.2026).
 *
 * TipsAPI.renderTip() bekommt einen neuen Koerper:
 *   TipsLayout.render(currentTip, Config.xOffset, Config.yOffset, Config.titleColor, Config.textColor); return;
 * Das Original rechnet nur Lage und Farben aus und zeichnet Titel und Text - TipsLayout tut dasselbe, nur mit der
 * Hoehe nach der Zahl der Zeilen. Geprueft wird vorher, dass renderTip currentTip liest und drawSplitString aufruft
 * (MCP- oder SRG-Name). Ohne Spruenge, ohne Locals. Markerfeld milifi$tips; sieht die Klasse anders aus als erwartet,
 * bleibt sie unveraendert.
 */
public class TipsLayoutTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.darkhax.tips.TipsAPI";
    static final String API = "net/darkhax/tips/TipsAPI";
    static final String CONFIG = "net/darkhax/tips/config/Config";
    static final String HOOK = "net/milchmann77/milifi/client/TipsLayout";
    static final String MARKER = "milifi$tips";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;
            }
            MethodNode render = null;
            for (MethodNode m : node.methods) {
                if ("renderTip".equals(m.name) && "()V".equals(m.desc) && (m.access & Opcodes.ACC_STATIC) != 0) {
                    render = m;
                }
            }
            if (render == null || !asExpected(render) || !hasField(node, "currentTip", "Ljava/lang/String;")) {
                LOG.warn("Tipps: {} sieht anders aus als erwartet - lange Tipps laufen weiter unten aus dem Bild.",
                        transformedName);
                return basicClass;
            }
            InsnList body = new InsnList();
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, API, "currentTip", "Ljava/lang/String;"));
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, CONFIG, "xOffset", "I"));
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, CONFIG, "yOffset", "I"));
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, CONFIG, "titleColor", "I"));
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, CONFIG, "textColor", "I"));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "render", "(Ljava/lang/String;IIII)V", false));
            body.add(new InsnNode(Opcodes.RETURN));
            render.instructions.clear();
            render.instructions.add(body);
            render.tryCatchBlocks.clear();
            if (render.localVariables != null) {
                render.localVariables.clear();
            }
            render.maxStack = Math.max(render.maxStack, 5);
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z",
                    null, Boolean.TRUE));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Tipps: {} - der Tipp steht unten buendig, lange wachsen nach oben.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Tipps: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Tips 1.0.9: renderTip liest currentTip und die vier Einstellungen und ruft drawSplitString. */
    static boolean asExpected(MethodNode m) {
        boolean tip = false, split = false;
        int config = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof FieldInsnNode && n.getOpcode() == Opcodes.GETSTATIC) {
                FieldInsnNode f = (FieldInsnNode) n;
                tip |= API.equals(f.owner) && "currentTip".equals(f.name);
                if (CONFIG.equals(f.owner) && ("xOffset".equals(f.name) || "yOffset".equals(f.name)
                        || "titleColor".equals(f.name) || "textColor".equals(f.name)) && "I".equals(f.desc)) {
                    config++;
                }
            }
            if (n instanceof MethodInsnNode) {
                String name = ((MethodInsnNode) n).name;
                split |= "drawSplitString".equals(name) || "func_78279_b".equals(name);
            }
        }
        return tip && split && config >= 4;
    }

    static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode f : node.fields) {
            if (name.equals(f.name) && desc.equals(f.desc)) {
                return true;
            }
        }
        return false;
    }

    /** Schon angepasst: Markerfeld oder Aufruf von TipsLayout. */
    static boolean patched(ClassNode node) {
        for (FieldNode f : node.fields) {
            if (MARKER.equals(f.name)) {
                return true;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                    return true;
                }
            }
        }
        return false;
    }
}
