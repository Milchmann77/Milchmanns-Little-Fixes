package net.milchmann77.milifi.core;

import java.util.ArrayList;
import java.util.List;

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
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Immersive Railroading (1.10.0) und BetterPortals: ganze Zuege fahren durch Portale, siehe
 * compat/ir/PortalTrains. Drei Klassen bekommen Haken:
 *
 * 1. MovementTrack.findTrack - die Gleissuche. Am Anfang
 *      if (PortalTrains.portalFindTrack(world, pos, yaw, gauge)) return PortalTrains.portalTrack();
 *    (ein Wagen jenseits des Portals: sein Gleis liegt in der anderen Welt), und statt
 *    "return null" am Ende
 *      return PortalTrains.fallbackFindTrack(world, pos, yaw, gauge);
 *    (ein Drehgestell hinter der Portalebene findet das Gleis drueben).
 * 2. Simulation - die Zugphysik einer Welt. In simulateTick wird
 *      this.loaded = PortalTrains.filterLoaded(world.getEntities(...))
 *    (Wagen, die eine andere Welt rechnet, bleiben draussen), vor den Kupplungen kommt
 *      PortalTrains.beforeCouplers(world, startTickID, iteration, stateMaps)
 *    (die Wagen jenseits des Portals kommen dazu) und am Ende des Konstruktors
 *      PortalTrains.afterSimulation(world, startTickID, stateMaps, loaded)
 *    (ihre neuen Positionen gehen hinueber).
 * 3. SimulationState - next(distance, ...) meldet sich an und ab (enterState/exitState), damit
 *    die Gleissuche weiss, fuer welchen Wagen sie sucht; calculateBlockCollisions endet mit
 *    PortalTrains.afterBlockCollisions(this) - am Portal bricht kein Zug Bloecke.
 *
 * Nur mit BetterPortals. Jede angepasste Klasse bekommt das Feld milifi$portals; PortalTrains
 * schaltet sich nur ein, wenn alle drei es haben. Sieht etwas anders aus als erwartet, bleibt die
 * Klasse unveraendert.
 */
public class ImmersiveRailroadingTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String MOVEMENT_TRACK = "cam72cam.immersiverailroading.physics.MovementTrack";
    static final String SIMULATION = "cam72cam.immersiverailroading.entity.physics.Simulation";
    static final String STATE = "cam72cam.immersiverailroading.entity.physics.SimulationState";
    static final String BETTER_PORTALS = "de/johni0702/minecraft/betterportals/common/BetterPortalsAPI.class";
    static final String HOOK = "net/milchmann77/milifi/compat/ir/PortalTrains";
    static final String MARKER = "milifi$portals";

    static final String WORLD = "Lcam72cam/mod/world/World;";
    static final String ITRACK = "Lcam72cam/immersiverailroading/thirdparty/trackapi/ITrack;";
    static final String FIND = "(" + WORLD + "Lcam72cam/mod/math/Vec3d;FD)";
    static final String SIM = "cam72cam/immersiverailroading/entity/physics/Simulation";
    static final String SS = "cam72cam/immersiverailroading/entity/physics/SimulationState";
    static final String LIST = "Ljava/util/List;";

    /** BetterPortals vorhanden? null = noch nicht nachgesehen. */
    private Boolean betterPortals;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith("cam72cam.immersiverailroading.")) {
            return basicClass;
        }
        int which = MOVEMENT_TRACK.equals(transformedName) ? 1 : SIMULATION.equals(transformedName) ? 2
                : STATE.equals(transformedName) ? 3 : 0;
        if (which == 0 || !hasBetterPortals()) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            for (FieldNode field : node.fields) {
                if (MARKER.equals(field.name)) {
                    return basicClass;   // schon angepasst
                }
            }
            boolean done = which == 1 ? patchMovementTrack(node) : which == 2 ? patchSimulation(node) : patchState(node);
            if (!done) {
                LOG.warn("Immersive Railroading: {} sieht anders aus als erwartet - bleibt unveraendert, Zuege fahren "
                        + "nicht durch Portale.", transformedName);
                return basicClass;
            }
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z", null,
                    Integer.valueOf(1)));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Immersive Railroading: {} angepasst - Zuege fahren durch BetterPortals-Portale.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Immersive Railroading: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Gibt es BetterPortals? Nachgesehen wird die Klassendatei, ohne die Klasse zu laden. */
    private boolean hasBetterPortals() {
        if (betterPortals == null) {
            // Im Spiel ist das der LaunchClassLoader - FML laedt die Transformer ueber ihn.
            betterPortals = ImmersiveRailroadingTransformer.class.getClassLoader().getResource(BETTER_PORTALS) != null;
        }
        return betterPortals;
    }

    /** findTrack: Haken am Anfang und statt "return null" am Ende. */
    static boolean patchMovementTrack(ClassNode node) {
        MethodNode method = method(node, "findTrack", FIND + ITRACK);
        if (method == null || (method.access & Opcodes.ACC_STATIC) == 0) {
            return false;
        }
        AbstractInsnNode first = firstCode(method);
        if (first == null) {
            return false;
        }
        List<AbstractInsnNode> nulls = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ACONST_NULL && nextCode(insn) != null && nextCode(insn).getOpcode() == Opcodes.ARETURN) {
                nulls.add(insn);
            }
        }
        if (nulls.size() != 1) {
            return false;
        }
        AbstractInsnNode empty = nulls.get(0);
        InsnList fallback = arguments();
        fallback.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "fallbackFindTrack", FIND + ITRACK, false));
        method.instructions.insertBefore(empty, fallback);
        method.instructions.remove(empty);

        LabelNode search = new LabelNode();
        InsnList head = arguments();
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "portalFindTrack", FIND + "Z", false));
        head.add(new JumpInsnNode(Opcodes.IFEQ, search));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "portalTrack", "()" + ITRACK, false));
        head.add(new InsnNode(Opcodes.ARETURN));
        head.add(search);
        head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insertBefore(first, head);
        method.maxStack = Math.max(method.maxStack, 5);
        return true;
    }

    /** world, pos, yaw, gauge - die Argumente von findTrack. */
    private static InsnList arguments() {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new VarInsnNode(Opcodes.ALOAD, 1));
        list.add(new VarInsnNode(Opcodes.FLOAD, 2));
        list.add(new VarInsnNode(Opcodes.DLOAD, 3));
        return list;
    }

    /** Simulation: filterLoaded, beforeCouplers, afterSimulation. */
    static boolean patchSimulation(ClassNode node) {
        if (!hasField(node, "world", WORLD) || !hasField(node, "startTickID", "I") || !hasField(node, "stateMaps", LIST)
                || !hasField(node, "loaded", LIST)) {
            return false;
        }
        MethodNode tick = method(node, "simulateTick", "(I)V");
        MethodNode init = method(node, "<init>", "(" + WORLD + ")V");
        if (tick == null || init == null) {
            return false;
        }
        // this.loaded = world.getEntities(...)  ->  this.loaded = PortalTrains.filterLoaded(world.getEntities(...))
        int filters = 0;
        for (AbstractInsnNode insn = tick.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && isField(insn, SIM, "loaded", LIST)) {
                AbstractInsnNode before = previousCode(insn);
                if (before instanceof MethodInsnNode && ((MethodInsnNode) before).name.equals("getEntities")) {
                    tick.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "filterLoaded",
                            "(" + LIST + ")" + LIST, false));
                    filters++;
                }
            }
        }
        if (filters == 0) {
            return false;
        }
        // vor "List<SimulationState> states = new ArrayList(stateMap.values())"
        AbstractInsnNode anchor = null;
        for (AbstractInsnNode insn = tick.instructions.getFirst(); insn != null && anchor == null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.NEW && "java/util/ArrayList".equals(((TypeInsnNode) insn).desc)) {
                AbstractInsnNode dup = nextCode(insn);
                AbstractInsnNode load = dup == null ? null : nextCode(dup);
                AbstractInsnNode values = load == null ? null : nextCode(load);
                if (dup != null && dup.getOpcode() == Opcodes.DUP && load != null && load.getOpcode() == Opcodes.ALOAD
                        && values instanceof MethodInsnNode && ((MethodInsnNode) values).name.equals("values")
                        && ((MethodInsnNode) values).owner.equals("java/util/Map")) {
                    anchor = insn;
                }
            }
        }
        if (anchor == null) {
            return false;
        }
        InsnList before = new InsnList();
        before.add(field(SIM, "world", WORLD));
        before.add(field(SIM, "startTickID", "I"));
        before.add(new VarInsnNode(Opcodes.ILOAD, 1));
        before.add(field(SIM, "stateMaps", LIST));
        before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "beforeCouplers", "(" + WORLD + "II" + LIST + ")V", false));
        tick.instructions.insertBefore(anchor, before);
        tick.maxStack = Math.max(tick.maxStack, 4);
        // Ende des Konstruktors
        int returns = 0;
        for (AbstractInsnNode insn = init.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList after = new InsnList();
                after.add(field(SIM, "world", WORLD));
                after.add(field(SIM, "startTickID", "I"));
                after.add(field(SIM, "stateMaps", LIST));
                after.add(field(SIM, "loaded", LIST));
                after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "afterSimulation", "(" + WORLD + "I" + LIST + LIST + ")V",
                        false));
                init.instructions.insertBefore(insn, after);
                returns++;
            }
        }
        if (returns == 0) {
            return false;
        }
        init.maxStack = Math.max(init.maxStack, 4);
        return true;
    }

    /** SimulationState: next(distance, ...) mit enterState/exitState, calculateBlockCollisions mit afterBlockCollisions. */
    static boolean patchState(ClassNode node) {
        MethodNode next = method(node, "next", "(D" + LIST + ")L" + SS + ";");
        MethodNode collisions = method(node, "calculateBlockCollisions", "(" + LIST + ")V");
        if (next == null || collisions == null) {
            return false;
        }
        AbstractInsnNode first = firstCode(next);
        if (first == null) {
            return false;
        }
        int exits = 0;
        for (AbstractInsnNode insn = next.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                next.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "exitState", "()V", false));
                exits++;
            }
        }
        if (exits == 0) {
            return false;
        }
        InsnList enter = new InsnList();
        enter.add(new VarInsnNode(Opcodes.ALOAD, 0));
        enter.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "enterState", "(L" + SS + ";)V", false));
        next.instructions.insertBefore(first, enter);
        next.maxStack = Math.max(next.maxStack, 1);
        int returns = 0;
        for (AbstractInsnNode insn = collisions.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList after = new InsnList();
                after.add(new VarInsnNode(Opcodes.ALOAD, 0));
                after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "afterBlockCollisions", "(L" + SS + ";)V", false));
                collisions.instructions.insertBefore(insn, after);
                returns++;
            }
        }
        if (returns == 0) {
            return false;
        }
        collisions.maxStack = Math.max(collisions.maxStack, 1);
        return true;
    }

    /** this.name - als ALOAD 0; GETFIELD. */
    private static InsnList field(String owner, String name, String desc) {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, owner, name, desc));
        return list;
    }

    private static boolean isField(AbstractInsnNode insn, String owner, String name, String desc) {
        FieldInsnNode field = (FieldInsnNode) insn;
        return field.owner.equals(owner) && field.name.equals(name) && field.desc.equals(desc);
    }

    private static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode field : node.fields) {
            if (field.name.equals(name) && field.desc.equals(desc) && (field.access & Opcodes.ACC_STATIC) == 0) {
                return true;
            }
        }
        return false;
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc) && method.instructions.size() > 0) {
                return method;
            }
        }
        return null;
    }

    /** Der erste echte Befehl - null, wenn davor schon ein Frame steht (dann passt F_SAME nicht). */
    private static AbstractInsnNode firstCode(MethodNode method) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof FrameNode) {
                return null;
            }
            if (insn.getOpcode() >= 0) {
                return insn;
            }
        }
        return null;
    }

    private static AbstractInsnNode nextCode(AbstractInsnNode insn) {
        for (AbstractInsnNode next = insn.getNext(); next != null; next = next.getNext()) {
            if (next.getOpcode() >= 0) {
                return next;
            }
        }
        return null;
    }

    private static AbstractInsnNode previousCode(AbstractInsnNode insn) {
        for (AbstractInsnNode previous = insn.getPrevious(); previous != null; previous = previous.getPrevious()) {
            if (previous.getOpcode() >= 0) {
                return previous;
            }
        }
        return null;
    }
}
