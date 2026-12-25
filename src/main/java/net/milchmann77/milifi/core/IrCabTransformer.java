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
 * Immersive Railroading 1.10: Fuehrerstand und Kilometerzaehler (compat/ir/TrainCab, compat/ir/Odometer).
 *
 * TankContainer (Fenster der Dieselloks und Kesselwagen):
 *   draw(builder)           am Anfang: if (TrainCab.draw(this, builder)) return;  (Elektroloks: eigene Anzeige)
 *                           vor jedem return: TrainCab.drawn(this, builder)  (Dieselloks: Zeile Kilometerstand)
 * EntityMoveableRollingStock:
 *   onTick()                vor jedem return: Odometer.tick(this)  (zaehlt die gefahrene Strecke)
 * EntityBuildableRollingStock:
 *   onDamage(...)           world.dropItem(stack, pos) -> Odometer.drop(world, stack, pos, this)
 *                           (der Kilometerstand kommt mit ins Item)
 * SpawnUtil:
 *   placeStock(...)         nach def.spawn(...): Odometer.placed(stock, player, hand)  (und wieder heraus)
 *
 * Jede angepasste Klasse bekommt das Feld milifi$cab. Sieht eine Methode anders aus als erwartet,
 * bleibt diese Klasse unveraendert (die anderen nicht).
 */
public class IrCabTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String CONTAINER = "cam72cam.immersiverailroading.gui.container.TankContainer";
    static final String STOCK = "cam72cam.immersiverailroading.entity.EntityMoveableRollingStock";
    static final String BUILDABLE = "cam72cam.immersiverailroading.entity.EntityBuildableRollingStock";
    static final String SPAWN = "cam72cam.immersiverailroading.util.SpawnUtil";
    static final String CAB = "net/milchmann77/milifi/compat/ir/TrainCab";
    static final String ODOMETER = "net/milchmann77/milifi/compat/ir/Odometer";
    static final String MARKER = "milifi$cab";

    static final String TC = "Lcam72cam/immersiverailroading/gui/container/TankContainer;";
    static final String BUILDER = "Lcam72cam/mod/gui/container/IContainerBuilder;";
    static final String MOVEABLE = "Lcam72cam/immersiverailroading/entity/EntityMoveableRollingStock;";
    static final String BUILDABLE_D = "Lcam72cam/immersiverailroading/entity/EntityBuildableRollingStock;";
    static final String ROLLING = "Lcam72cam/immersiverailroading/entity/EntityRollingStock;";
    static final String WORLD = "cam72cam/mod/world/World";
    static final String ITEM = "Lcam72cam/mod/item/ItemStack;";
    static final String VEC3I = "Lcam72cam/mod/math/Vec3i;";
    static final String PLAYER = "Lcam72cam/mod/entity/Player;";
    static final String HAND = "Lcam72cam/mod/entity/Player$Hand;";
    static final String DEFINITION = "cam72cam/immersiverailroading/registry/EntityRollingStockDefinition";
    static final String SPAWN_DESC = "(Lcam72cam/mod/world/World;Lcam72cam/mod/math/Vec3d;F"
            + "Lcam72cam/immersiverailroading/library/Gauge;Ljava/lang/String;)" + ROLLING;
    static final String PLACE_DESC = "(" + PLAYER + HAND + "L" + WORLD + ";" + VEC3I + "L" + DEFINITION + ";"
            + "Ljava/util/List;)Lcam72cam/mod/item/ClickResult;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        int kind = CONTAINER.equals(transformedName) ? 0 : STOCK.equals(transformedName) ? 1
                : BUILDABLE.equals(transformedName) ? 2 : SPAWN.equals(transformedName) ? 3 : -1;
        if (kind < 0) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;   // schon angepasst
            }
            boolean ok = kind == 0 ? patchContainer(node) : kind == 1 ? patchStock(node)
                    : kind == 2 ? patchBuildable(node) : patchSpawn(node);
            if (!ok) {
                LOG.warn("Immersive Railroading: {} sieht anders aus als erwartet - {} bleibt aus.", transformedName,
                        kind == 0 ? "der Fuehrerstand" : kind == 1 ? "der Kilometerzaehler"
                                : "der Kilometerstand im Item");
                return basicClass;
            }
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z",
                    null, Integer.valueOf(1)));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Immersive Railroading: {} - Fuehrerstand und Kilometerzaehler.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Immersive Railroading: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Hat die Klasse die Haken schon (Markerfeld oder Aufruf von TrainCab/Odometer)? */
    static boolean patched(ClassNode node) {
        for (FieldNode field : node.fields) {
            if (MARKER.equals(field.name)) {
                return true;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && (CAB.equals(((MethodInsnNode) insn).owner)
                        || ODOMETER.equals(((MethodInsnNode) insn).owner))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** TankContainer.draw: eigene Anzeige vorneweg, Kilometerstand am Ende. */
    static boolean patchContainer(ClassNode node) {
        MethodNode draw = method(node, "draw", "(" + BUILDER + ")V", false);
        if (draw == null || !canPrefix(draw) || count(draw, Opcodes.RETURN) == 0) {
            return false;
        }
        // Erst die returns von IR merken - der Haken vorneweg bringt ein eigenes mit.
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn = draw.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                returns.add(insn);
            }
        }
        for (AbstractInsnNode ret : returns) {
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CAB, "drawn", "(" + TC + BUILDER + ")V", false));
            draw.instructions.insertBefore(ret, call);
        }
        AbstractInsnNode anchor = null;
        for (AbstractInsnNode insn = draw.instructions.getFirst(); insn != null && insn.getOpcode() < 0;
                insn = insn.getNext()) {
            anchor = insn;
        }
        LabelNode go = new LabelNode();
        InsnList check = new InsnList();
        check.add(new VarInsnNode(Opcodes.ALOAD, 0));
        check.add(new VarInsnNode(Opcodes.ALOAD, 1));
        check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CAB, "draw", "(" + TC + BUILDER + ")Z", false));
        check.add(new JumpInsnNode(Opcodes.IFEQ, go));
        check.add(new InsnNode(Opcodes.RETURN));
        check.add(go);
        check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        if (anchor == null) {
            draw.instructions.insert(check);
        } else {
            draw.instructions.insert(anchor, check);
        }
        draw.maxStack = Math.max(draw.maxStack, 2);
        return true;
    }

    /** EntityMoveableRollingStock.onTick: vor jedem return zaehlen. */
    static boolean patchStock(ClassNode node) {
        MethodNode tick = method(node, "onTick", "()V", false);
        if (tick == null || count(tick, Opcodes.RETURN) == 0) {
            return false;
        }
        for (AbstractInsnNode insn = tick.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ODOMETER, "tick", "(" + MOVEABLE + ")V", false));
                tick.instructions.insertBefore(insn, call);
            }
        }
        tick.maxStack = Math.max(tick.maxStack, 1);
        return true;
    }

    /** EntityBuildableRollingStock.onDamage: jedes world.dropItem(stack, pos) geht ueber Odometer.drop. */
    static boolean patchBuildable(ClassNode node) {
        MethodNode damage = method(node, "onDamage",
                "(Lcam72cam/mod/entity/DamageType;Lcam72cam/mod/entity/Entity;FZ)V", false);
        if (damage == null) {
            return false;
        }
        String dropDesc = "(" + ITEM + VEC3I + ")V";
        List<MethodInsnNode> drops = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn = damage.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL
                    && calls((MethodInsnNode) insn, WORLD, "dropItem", dropDesc)) {
                drops.add((MethodInsnNode) insn);
            }
        }
        if (drops.isEmpty()) {
            return false;
        }
        for (MethodInsnNode drop : drops) {
            damage.instructions.insertBefore(drop, new VarInsnNode(Opcodes.ALOAD, 0));
            damage.instructions.set(drop, new MethodInsnNode(Opcodes.INVOKESTATIC, ODOMETER, "drop",
                    "(L" + WORLD + ";" + ITEM + VEC3I + BUILDABLE_D + ")V", false));
        }
        damage.maxStack += 1;
        return true;
    }

    /** SpawnUtil.placeStock: gleich nach def.spawn(...) den Kilometerstand aus dem Item uebernehmen. */
    static boolean patchSpawn(ClassNode node) {
        MethodNode place = method(node, "placeStock", PLACE_DESC, true);
        if (place == null) {
            return false;
        }
        MethodInsnNode spawn = null;
        int found = 0;
        for (AbstractInsnNode insn = place.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL
                    && calls((MethodInsnNode) insn, DEFINITION, "spawn", SPAWN_DESC)) {
                spawn = (MethodInsnNode) insn;
                found++;
            }
        }
        if (found != 1) {
            return false;
        }
        InsnList call = new InsnList();
        call.add(new InsnNode(Opcodes.DUP));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new VarInsnNode(Opcodes.ALOAD, 1));
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ODOMETER, "placed", "(" + ROLLING + PLAYER + HAND + ")V",
                false));
        place.instructions.insert(spawn, call);
        place.maxStack += 3;
        return true;
    }

    static boolean calls(MethodInsnNode insn, String owner, String name, String desc) {
        return owner.equals(insn.owner) && name.equals(insn.name) && desc.equals(insn.desc);
    }

    static MethodNode method(ClassNode node, String name, String desc, boolean isStatic) {
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc) && ((m.access & Opcodes.ACC_STATIC) != 0) == isStatic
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
}
