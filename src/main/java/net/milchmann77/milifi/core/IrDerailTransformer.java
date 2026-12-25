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
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Immersive Railroading 1.10: Entgleisungen (compat/ir/DerailTrains).
 *
 * EntityMoveableRollingStock:
 *   onTick()                vor jedem return: DerailTrains.tick(this)  (pruefen; ein Wrack liegen lassen)
 * Simulation:
 *   simulateTick(int)       loaded = DerailTrains.withoutWrecks(world.getEntities(...))  (Wracks rechnet IR nicht)
 * StockModel (nur der Client zeichnet):
 *   renderEntity(stock, state, partialTicks)      am Anfang: DerailClient.transform(stock, state, partialTicks)
 *   postRenderEntity(stock, state, partialTicks)  ebenso (Lichter, Anzeigen kippen mit)
 *
 * Jede angepasste Klasse bekommt das Feld milifi$derail. Sieht eine Methode anders aus als
 * erwartet, bleibt die Klasse unveraendert.
 */
public class IrDerailTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String STOCK = "cam72cam.immersiverailroading.entity.EntityMoveableRollingStock";
    static final String SIMULATION = "cam72cam.immersiverailroading.entity.physics.Simulation";
    static final String MODEL = "cam72cam.immersiverailroading.model.StockModel";
    static final String HOOK = "net/milchmann77/milifi/compat/ir/DerailTrains";
    static final String CLIENT_HOOK = "net/milchmann77/milifi/compat/ir/DerailClient";
    static final String MARKER = "milifi$derail";
    static final String S = "Lcam72cam/immersiverailroading/entity/EntityMoveableRollingStock;";
    static final String RS = "Lcam72cam/mod/render/opengl/RenderState;";
    static final String LIST = "Ljava/util/List;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        int kind = STOCK.equals(transformedName) ? 0 : SIMULATION.equals(transformedName) ? 1 : MODEL.equals(transformedName) ? 2 : -1;
        if (kind < 0) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;   // schon angepasst
            }
            boolean ok = kind == 0 ? patchStock(node) : kind == 1 ? patchSimulation(node) : patchModel(node);
            if (!ok) {
                LOG.warn("Immersive Railroading: {} sieht anders aus als erwartet - Entgleisungen bleiben aus.", transformedName);
                return basicClass;
            }
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z", null,
                    Integer.valueOf(1)));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Immersive Railroading: {} - Entgleisungen.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Immersive Railroading: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Hat die Klasse die Haken schon (Markerfeld oder Aufruf von DerailTrains/DerailClient)? */
    static boolean patched(ClassNode node) {
        for (FieldNode field : node.fields) {
            if (MARKER.equals(field.name)) {
                return true;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && (HOOK.equals(((MethodInsnNode) insn).owner)
                        || CLIENT_HOOK.equals(((MethodInsnNode) insn).owner))) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean patchStock(ClassNode node) {
        MethodNode tick = method(node, "onTick", "()V");
        if (tick == null || count(tick, Opcodes.RETURN) == 0) {
            return false;
        }
        for (AbstractInsnNode insn = tick.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "tick", "(" + S + ")V", false));
                tick.instructions.insertBefore(insn, call);
            }
        }
        tick.maxStack = Math.max(tick.maxStack, 1);
        return true;
    }

    static boolean patchSimulation(ClassNode node) {
        MethodNode step = method(node, "simulateTick", "(I)V");
        if (step == null) {
            return false;
        }
        String owner = node.name;
        int n = 0;
        for (AbstractInsnNode insn = step.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && owner.equals(((FieldInsnNode) insn).owner)
                    && "loaded".equals(((FieldInsnNode) insn).name) && LIST.equals(((FieldInsnNode) insn).desc)) {
                step.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "withoutWrecks",
                        "(" + LIST + ")" + LIST, false));
                n++;
            }
        }
        return n > 0;
    }

    static boolean patchModel(ClassNode node) {
        String desc = "(" + S + RS + "F)V";
        MethodNode render = method(node, "renderEntity", desc);
        MethodNode post = method(node, "postRenderEntity", desc);
        if (render == null || post == null || !canPrefix(render) || !canPrefix(post)) {
            return false;
        }
        for (MethodNode m : new MethodNode[] {render, post}) {
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.ALOAD, 2));
            call.add(new VarInsnNode(Opcodes.FLOAD, 3));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK, "transform", desc, false));
            AbstractInsnNode anchor = null;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null && insn.getOpcode() < 0; insn = insn.getNext()) {
                anchor = insn;
            }
            if (anchor == null) {
                m.instructions.insert(call);
            } else {
                m.instructions.insert(anchor, call);
            }
            m.maxStack = Math.max(m.maxStack, 3);
        }
        return true;
    }

    static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) == 0
                    && (m.access & Opcodes.ACC_ABSTRACT) == 0 && m.instructions.size() > 0) {
                return m;
            }
        }
        return null;
    }

    static int count(MethodNode m, int opcode) {
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == opcode) {
                n++;
            }
        }
        return n;
    }

    /** Am Anfang darf kein Frame stehen (ein Sprungziel) - sonst liefe der Haken in einer Schleife mit. */
    static boolean canPrefix(MethodNode m) {
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() >= 0) {
                return true;
            }
            if (insn instanceof FrameNode) {
                return false;
            }
        }
        return false;
    }
}
