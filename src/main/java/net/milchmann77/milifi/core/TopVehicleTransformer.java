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
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * TheOneProbe (1.12, 1.4.x): Das Fenster oben zeigt nicht das Fahrzeug, in dem man sitzt
 * (client/TopVehicles). Sitzt man in einem Fahrzeug von Immersive Railroading, liegt das Auge in
 * dessen Huelle - Minecraft zielt dann immer darauf, und TheOneProbe zeigte es ununterbrochen.
 *
 * OverlayRenderer.renderHUDEntity(mode, mouseOver, sw, sh), ganz am Anfang:
 *   mouseOver = TopVehicles.filter(mouseOver)
 * filter gibt fuer das eigene Fahrzeug ein Ergebnis ohne Entity zurueck - dann hoert
 * renderHUDEntity gleich auf ("entityHit == null -> return"), fragt auch den Server nicht.
 *
 * Nur drei Befehle am Anfang, ohne Sprung - kein Frame noetig. mouseOver ist ein Parameter (Index 1
 * in der statischen Methode), den nummeriert Forge beim Laden nicht um. Die Klasse bekommt das Feld
 * milifi$vehicle; sieht die Methode anders aus als erwartet, bleibt sie unveraendert.
 */
public class TopVehicleTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String RENDERER = "mcjty.theoneprobe.rendering.OverlayRenderer";
    static final String METHOD = "renderHUDEntity";
    static final String DESC = "(Lmcjty/theoneprobe/api/ProbeMode;Lnet/minecraft/util/math/RayTraceResult;DD)V";
    static final String RESULT = "net/minecraft/util/math/RayTraceResult";
    static final String HOOK = "net/milchmann77/milifi/client/TopVehicles";
    static final String MARKER = "milifi$vehicle";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !RENDERER.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;
            }
            MethodNode method = null;
            for (MethodNode m : node.methods) {
                if (METHOD.equals(m.name) && DESC.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) != 0) {
                    method = m;
                }
            }
            if (method == null || !startsAsExpected(method)) {
                LOG.warn("TheOneProbe: {} sieht anders aus als erwartet - das Fenster zeigt weiter auch das Fahrzeug, "
                        + "in dem man sitzt.", transformedName);
                return basicClass;
            }
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "filter", "(L" + RESULT + ";)L" + RESULT + ";",
                    false));
            hook.add(new VarInsnNode(Opcodes.ASTORE, 1));
            method.instructions.insert(hook);
            method.maxStack = Math.max(method.maxStack, 1);
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z",
                    null, Boolean.TRUE));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("TheOneProbe: {} - das Fenster zeigt nicht mehr das Fahrzeug, in dem man sitzt.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("TheOneProbe: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Schon angepasst: Markerfeld oder Aufruf von TopVehicles. */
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

    /**
     * TheOneProbe 1.4.28: "Entity entity = mouseOver.entityHit; if (entity == null) return;" ganz vorn. Geprueft
     * wird, dass der erste Befehl mouseOver laedt und der zweite entityHit liest (MCP- oder SRG-Name), und dass
     * kein Sprung auf den Anfang zeigt.
     */
    static boolean startsAsExpected(MethodNode m) {
        AbstractInsnNode first = real(m.instructions.getFirst());
        AbstractInsnNode second = first == null ? null : real(first.getNext());
        if (!(first instanceof VarInsnNode) || first.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) first).var != 1) {
            return false;
        }
        if (!(second instanceof FieldInsnNode) || second.getOpcode() != Opcodes.GETFIELD
                || !RESULT.equals(((FieldInsnNode) second).owner)) {
            return false;
        }
        String field = ((FieldInsnNode) second).name;
        if (!"entityHit".equals(field) && !"field_72308_g".equals(field)) {
            return false;
        }
        AbstractInsnNode start = m.instructions.getFirst();
        for (AbstractInsnNode n = start; n != null; n = n.getNext()) {
            if (n instanceof JumpInsnNode && start instanceof LabelNode && ((JumpInsnNode) n).label == start) {
                return false;
            }
        }
        return true;
    }

    /** Der naechste echte Befehl ab n (ohne Labels, Zeilennummern, Frames). */
    private static AbstractInsnNode real(AbstractInsnNode n) {
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }
}
