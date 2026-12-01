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
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Elektrolyseur von IndustrialCraft 2 ohne Tanks darueber und darunter - siehe
 * compat/ic2/ElectrolyzerBuffers:
 *
 *   TileEntityElectrolyzer   bekommt sechs Felder milifiBufferDown ... East fuer
 *                            die Puffer, am Ende des Konstruktors legt
 *                            ElectrolyzerBuffers.init sie an. canFillTank und
 *                            fillTank rufen nur noch ElectrolyzerBuffers.canFill
 *                            und .fill (ein Tank von IC2 zuerst, sonst der Puffer),
 *                            getUpgradableProperties geht durch .upgrades
 *                            (Fluid-Ejector-Upgrade).
 *   ContainerElectrolyzer    getNetworkedFields nennt auch die Puffer, damit IC2
 *                            sie bei offenem Fenster an den Client schickt.
 *   GuiElectrolyzer$1        Tooltip einer Ausgabe: dazu der Fuellstand ihres
 *                            Puffers (compat/ic2/ElectrolyzerGui). Die anonyme
 *                            Klasse wird an ihrem Feld vom Typ
 *                            ElectrolyzerFluidTank erkannt, nicht an der Nummer.
 *
 * Ganz oder gar nicht je Klasse: Sieht sie anders aus als erwartet, bleibt sie,
 * wie sie ist, mit einer Warnung im Log. Ohne angepassten TileEntityElectrolyzer
 * finden die beiden anderen keine Puffer und tun nichts.
 */
public class ElectrolyzerTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TILE = "ic2.core.block.machine.tileentity.TileEntityElectrolyzer";
    static final String CONTAINER = "ic2.core.block.machine.container.ContainerElectrolyzer";
    static final String GUI_PREFIX = "ic2.core.block.machine.gui.GuiElectrolyzer$";

    static final String TILE_TYPE = "ic2/core/block/machine/tileentity/TileEntityElectrolyzer";
    static final String IC2_TANK = "ic2/core/block/machine/tileentity/TileEntityTank";
    static final String LIQUID_UTIL = "ic2/core/util/LiquidUtil";
    static final String HOOKS = "net/milchmann77/milifi/compat/ic2/ElectrolyzerBuffers";
    static final String GUI_HOOKS = "net/milchmann77/milifi/compat/ic2/ElectrolyzerGui";

    static final String FILL_ARGS = "Lnet/minecraft/util/EnumFacing;Lnet/minecraftforge/fluids/FluidStack;";
    static final String TANK = "Lnet/minecraftforge/fluids/FluidTank;";
    static final String SLOT_TANK = "Lic2/core/block/machine/gui/GuiElectrolyzer$ElectrolyzerFluidTank;";

    /** Gleiche Namen und Reihenfolge (EnumFacing.getIndex) wie in compat/ic2/ElectrolyzerBuffers. */
    static final String[] FIELDS = {"milifiBufferDown", "milifiBufferUp", "milifiBufferNorth",
            "milifiBufferSouth", "milifiBufferWest", "milifiBufferEast"};

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        boolean tile = TILE.equals(transformedName);
        boolean container = CONTAINER.equals(transformedName);
        if (!tile && !container && !transformedName.startsWith(GUI_PREFIX)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            Boolean ok = tile ? patchTile(node) : container ? patchContainer(node) : patchGui(node);
            if (ok == null) {
                return basicClass;
            }
            if (!ok) {
                LOG.warn("IC2: {} sieht anders aus als erwartet - bleibt, wie sie ist.{}", transformedName,
                        tile ? " Der Elektrolyseur braucht dann weiter IC2s Tanks darueber und darunter." : "");
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info(tile ? "IC2: Elektrolyseur arbeitet mit milifis Puffern, Ein- und Ausgabe an allen Seiten."
                    : container ? "IC2: Elektrolyseur schickt seine Puffer an den Client."
                    : "IC2: Elektrolyseur zeigt den Fuellstand der Puffer im Tooltip ({}).", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("IC2: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
            return basicClass;
        }
    }

    /** null: schon angepasst. */
    static Boolean patchTile(ClassNode node) {
        MethodNode init = find(node, "<init>", "()V");
        MethodNode canFill = find(node, "canFillTank", "(" + FILL_ARGS + ")Z");
        MethodNode fill = find(node, "fillTank", "(" + FILL_ARGS + ")V");
        MethodNode upgrades = find(node, "getUpgradableProperties", "()Ljava/util/Set;");
        if (init == null || canFill == null || fill == null || upgrades == null) {
            return false;
        }
        for (FieldNode field : node.fields) {
            if (FIELDS[0].equals(field.name)) {
                return null;
            }
        }
        if (!asksIc2Tank(canFill) || !asksIc2Tank(fill)
                || count(init, Opcodes.RETURN) == 0 || count(upgrades, Opcodes.ARETURN) == 0) {
            return false;
        }
        for (String field : FIELDS) {
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, field, TANK, null, null));
        }
        for (AbstractInsnNode n = init.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.RETURN) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "init", "(L" + TILE_TYPE + ";)V", false));
                init.instructions.insertBefore(n, hook);
            }
        }
        replaceBody(canFill, "canFill", "(L" + TILE_TYPE + ";" + FILL_ARGS + ")Z", Opcodes.IRETURN);
        replaceBody(fill, "fill", "(L" + TILE_TYPE + ";" + FILL_ARGS + ")V", Opcodes.RETURN);
        for (AbstractInsnNode n = upgrades.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ARETURN) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "upgrades",
                        "(Ljava/util/Set;L" + TILE_TYPE + ";)Ljava/util/Set;", false));
                upgrades.instructions.insertBefore(n, hook);
            }
        }
        return true;
    }

    /** return list  wird zu  ElectrolyzerBuffers.networkedFields(list, this); return list. null: schon angepasst. */
    static Boolean patchContainer(ClassNode node) {
        MethodNode fields = find(node, "getNetworkedFields", "()Ljava/util/List;");
        if (fields == null || count(fields, Opcodes.ARETURN) == 0) {
            return false;
        }
        if (calls(fields, HOOKS)) {
            return null;
        }
        for (AbstractInsnNode n = fields.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ARETURN) {
                InsnList hook = new InsnList();
                hook.add(new InsnNode(Opcodes.DUP));
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "networkedFields",
                        "(Ljava/util/List;Lic2/core/ContainerBase;)V", false));
                fields.instructions.insertBefore(n, hook);
            }
        }
        return true;
    }

    /**
     * Die anonyme FluidSlot-Klasse der Ausgaben: return lines  wird zu
     * ElectrolyzerGui.tooltip(lines, this.val$tank); return lines.
     * null: eine andere innere Klasse von GuiElectrolyzer oder schon angepasst.
     */
    static Boolean patchGui(ClassNode node) {
        FieldNode slot = null;
        for (FieldNode field : node.fields) {
            if (SLOT_TANK.equals(field.desc) && (field.access & Opcodes.ACC_STATIC) == 0) {
                slot = field;
            }
        }
        MethodNode tip = find(node, "getToolTip", "()Ljava/util/List;");
        if (slot == null || tip == null || calls(tip, GUI_HOOKS)) {
            return null;
        }
        if (count(tip, Opcodes.ARETURN) == 0) {
            return false;
        }
        for (AbstractInsnNode n = tip.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ARETURN) {
                InsnList hook = new InsnList();
                hook.add(new InsnNode(Opcodes.DUP));
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, slot.name, SLOT_TANK));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUI_HOOKS, "tooltip",
                        "(Ljava/util/List;" + SLOT_TANK + ")V", false));
                tip.instructions.insertBefore(n, hook);
            }
        }
        return true;
    }

    /** canFillTank und fillTank von IC2: nur "instanceof TileEntityTank" und LiquidUtil.fillTile. */
    static boolean asksIc2Tank(MethodNode method) {
        boolean tank = false;
        boolean fill = false;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.INSTANCEOF && IC2_TANK.equals(((TypeInsnNode) n).desc)) {
                tank = true;
            } else if (n.getOpcode() == Opcodes.INVOKESTATIC) {
                MethodInsnNode call = (MethodInsnNode) n;
                fill |= LIQUID_UTIL.equals(call.owner) && "fillTile".equals(call.name);
            }
        }
        return tank && fill;
    }

    /** Der ganze Rumpf wird zu: return Hook(this, side, fluid). */
    static void replaceBody(MethodNode method, String hook, String desc, int returnOpcode) {
        method.instructions.clear();
        method.tryCatchBlocks.clear();
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, desc, false));
        method.instructions.add(new InsnNode(returnOpcode));
        method.maxStack = 3;
        method.maxLocals = 3;
    }

    static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    static int count(MethodNode method, int opcode) {
        int found = 0;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == opcode) {
                found++;
            }
        }
        return found;
    }

    static boolean calls(MethodNode method, String owner) {
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && owner.equals(((MethodInsnNode) n).owner)) {
                return true;
            }
        }
        return false;
    }
}
