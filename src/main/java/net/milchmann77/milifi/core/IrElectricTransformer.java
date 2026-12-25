package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Immersive Railroading 1.10: elektrische Loks (compat/ir/ElectricTrains). IR legt E-Loks und
 * Strassenbahnen als Diesel an; diese Haken lassen sie mit Strom fahren.
 *
 * LocomotiveDiesel:
 *   isRunning()            if (ElectricTrains.electric(this)) return ElectricTrains.running(this);
 *   getEngineTemperature() if (ElectricTrains.electric(this)) return ElectricTrains.temperature(this);
 *   getFluidFilter()       if (ElectricTrains.electric(this)) return Collections.emptyList();  (kein Treibstoff)
 *   getAppliedTractiveEffort(Speed)  vor jedem return: ElectricTrains.effort(wert, this)
 *   onTick()               vor jedem return: ElectricTrains.tick(this)
 * FreightTank:
 *   initContainerFilter()  vor dem return: ElectricTrains.containerFilter(this)  (Akkus statt Eimer)
 *
 * LocomotiveDiesel bekommt das Feld milifi$electric. Sieht eine Methode anders aus als erwartet,
 * bleibt die ganze Klasse unveraendert.
 */
public class IrElectricTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String DIESEL = "cam72cam.immersiverailroading.entity.LocomotiveDiesel";
    static final String TANK = "cam72cam.immersiverailroading.entity.FreightTank";
    static final String HOOK = "net/milchmann77/milifi/compat/ir/ElectricTrains";
    static final String MARKER = "milifi$electric";
    static final String D = "Lcam72cam/immersiverailroading/entity/LocomotiveDiesel;";
    static final String T = "Lcam72cam/immersiverailroading/entity/FreightTank;";
    static final String SPEED = "Lcam72cam/immersiverailroading/util/Speed;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        boolean diesel = DIESEL.equals(transformedName);
        if (!diesel && !TANK.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;   // schon angepasst
            }
            boolean ok = diesel ? patchDiesel(node) : patchTank(node);
            if (!ok) {
                LOG.warn("Immersive Railroading: {} sieht anders aus als erwartet - elektrische Loks bleiben aus.",
                        transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Immersive Railroading: {} - Loks mit Stromabnehmer fahren elektrisch.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Immersive Railroading: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Hat die Klasse die Haken schon (Markerfeld oder Aufruf von ElectricTrains)? */
    static boolean patched(ClassNode node) {
        for (FieldNode field : node.fields) {
            if (MARKER.equals(field.name)) {
                return true;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean patchDiesel(ClassNode node) {
        for (FieldNode field : node.fields) {
            if (MARKER.equals(field.name)) {
                return false;   // schon angepasst
            }
        }
        MethodNode running = method(node, "isRunning", "()Z");
        MethodNode temperature = method(node, "getEngineTemperature", "()F");
        MethodNode fluids = method(node, "getFluidFilter", "()Ljava/util/List;");
        MethodNode effort = method(node, "getAppliedTractiveEffort", "(" + SPEED + ")D");
        MethodNode tick = method(node, "onTick", "()V");
        if (running == null || temperature == null || fluids == null || effort == null || tick == null) {
            return false;
        }
        if (!canPrefix(running) || !canPrefix(temperature) || !canPrefix(fluids)
                || count(effort, Opcodes.DRETURN) == 0 || count(tick, Opcodes.RETURN) == 0) {
            return false;
        }

        InsnList body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "running", "(" + D + ")Z", false));
        body.add(new InsnNode(Opcodes.IRETURN));
        prefix(running, body);

        body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "temperature", "(" + D + ")F", false));
        body.add(new InsnNode(Opcodes.FRETURN));
        prefix(temperature, body);

        body = new InsnList();
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Collections", "emptyList", "()Ljava/util/List;", false));
        body.add(new InsnNode(Opcodes.ARETURN));
        prefix(fluids, body);

        for (AbstractInsnNode insn = effort.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.DRETURN) {
                InsnList scale = new InsnList();
                scale.add(new VarInsnNode(Opcodes.ALOAD, 0));
                scale.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "effort", "(D" + D + ")D", false));
                effort.instructions.insertBefore(insn, scale);
            }
        }
        effort.maxStack = Math.max(effort.maxStack + 1, 3);

        beforeReturns(tick, "tick", "(" + D + ")V");

        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z", null,
                Integer.valueOf(1)));
        return true;
    }

    static boolean patchTank(ClassNode node) {
        MethodNode init = method(node, "initContainerFilter", "()V");
        if (init == null || count(init, Opcodes.RETURN) == 0) {
            return false;
        }
        for (AbstractInsnNode insn = init.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                return false;   // schon angepasst
            }
        }
        beforeReturns(init, "containerFilter", "(" + T + ")V");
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

    /** Am Anfang darf kein Frame stehen - sonst passt F_SAME hinter dem Haken nicht. */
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

    /** if (ElectricTrains.electric(this)) { body }  - body endet mit einem return. */
    static void prefix(MethodNode m, InsnList body) {
        AbstractInsnNode anchor = null;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null && insn.getOpcode() < 0; insn = insn.getNext()) {
            anchor = insn;
        }
        LabelNode go = new LabelNode();
        InsnList check = new InsnList();
        check.add(new VarInsnNode(Opcodes.ALOAD, 0));
        check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "electric", "(" + D + ")Z", false));
        check.add(new JumpInsnNode(Opcodes.IFEQ, go));
        check.add(body);
        check.add(go);
        check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        if (anchor == null) {
            m.instructions.insert(check);
        } else {
            m.instructions.insert(anchor, check);
        }
        m.maxStack = Math.max(m.maxStack, 1);
    }

    static void beforeReturns(MethodNode m, String hook, String desc) {
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, desc, false));
                m.instructions.insertBefore(insn, call);
            }
        }
        m.maxStack = Math.max(m.maxStack, 1);
    }
}
