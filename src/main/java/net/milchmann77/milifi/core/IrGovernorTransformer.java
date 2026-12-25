package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Immersive Railroading 1.10: Hoechstgeschwindigkeit laut Hersteller fuer alle Fahrzeuge
 * (compat/ir/SpeedGovernor).
 *
 * Consist$Particle (IRs Physik, je Fahrzeug und Teilschritt):
 *   computePosition(dt)   am Anfang: SpeedGovernor.limit(this)
 *                         - nach Zugkraft und Reibung, bevor das Tempo zu Weg wird
 *
 * Nur ein Aufruf am Anfang einer Methode ohne Sprung dorthin - kein Frame noetig. Lokale Variablen
 * werden nicht angefasst (Forge nummeriert sie beim Laden neu). Die Klasse bekommt das Feld
 * milifi$governor; sieht computePosition anders aus als erwartet, bleibt sie unveraendert.
 */
public class IrGovernorTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String PARTICLE = "cam72cam.immersiverailroading.entity.physics.Consist$Particle";
    static final String PARTICLE_I = "cam72cam/immersiverailroading/entity/physics/Consist$Particle";
    static final String HOOK = "net/milchmann77/milifi/compat/ir/SpeedGovernor";
    static final String MARKER = "milifi$governor";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !PARTICLE.equals(transformedName)) {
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
                if ("computePosition".equals(m.name) && "(D)V".equals(m.desc) && (m.access & Opcodes.ACC_STATIC) == 0) {
                    method = m;
                }
            }
            if (method == null || !startsAsExpected(method)) {
                LOG.warn("Immersive Railroading: {} sieht anders aus als erwartet - kein Geschwindigkeitsbegrenzer.",
                        transformedName);
                return basicClass;
            }
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "limit", "(L" + PARTICLE_I + ";)V", false));
            method.instructions.insert(hook);
            method.maxStack = Math.max(method.maxStack, 1);
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z",
                    null, Boolean.TRUE));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Immersive Railroading: {} - Zuege halten die Hoechstgeschwindigkeit ihrer Loks.",
                    transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Immersive Railroading: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Schon angepasst: Markerfeld oder Aufruf des Begrenzers. */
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
     * IR 1.10: "position_M += velocity_M_S * dt" ganz vorn - das Tempo wird erst hier zu Weg. Geprueft wird, dass
     * velocity_M_S in der Methode gelesen wird und kein Sprung auf ihren Anfang zeigt.
     */
    static boolean startsAsExpected(MethodNode m) {
        boolean readsVelocity = false;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.GETFIELD
                    && "velocity_M_S".equals(((org.objectweb.asm.tree.FieldInsnNode) n).name)) {
                readsVelocity = true;
            }
            if (n instanceof org.objectweb.asm.tree.JumpInsnNode
                    && ((org.objectweb.asm.tree.JumpInsnNode) n).label == firstLabel(m)) {
                return false;
            }
        }
        return readsVelocity;
    }

    private static AbstractInsnNode firstLabel(MethodNode m) {
        AbstractInsnNode n = m.instructions.getFirst();
        return n instanceof org.objectweb.asm.tree.LabelNode ? n : null;
    }
}
