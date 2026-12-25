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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Mineralien in den Kompressoren von Galacticraft 4.0.6 (compat/gc/MineralCompression). Je Maschine drei Haken, nur
 * alle oder keiner - sonst kaeme ein Mineral heraus und die Maschine zoege je Platz ein Stueck ab, auch die Tanks:
 *
 *   TileEntityIngotCompressor (Kompressor), TileEntityElectricIngotCompressor (Elektrischer und Fortgeschrittener)
 *     updateInput            nach CompressorRecipes.findMatchingRecipe(raster, welt):
 *                            MineralCompression.orMineral(ergebnis, raster)
 *     smeltItem / compressIntoSlot
 *                            in der Schleife, die nach einem Durchgang je Platz ein Stueck abzieht, statt
 *                            raster.getSizeInventory(): MineralCompression.loopSize(raster, this, i)
 *     isItemCompressorInput  vor jedem ireturn: MineralCompression.orIngredient(ergebnis, stack)
 *
 * Nur gerade Stuecke Code ohne Spruenge, die Frames bleiben, wie sie sind.
 */
public class CompressorMineralsTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String COAL = "micdoodle8.mods.galacticraft.core.tile.TileEntityIngotCompressor";
    static final String ELECTRIC = "micdoodle8.mods.galacticraft.core.tile.TileEntityElectricIngotCompressor";

    private static final String MATRIX_I = "micdoodle8/mods/galacticraft/core/inventory/PersistantInventoryCrafting";
    private static final String MATRIX = "L" + MATRIX_I + ";";
    private static final String MATRIX_FIELD = "compressingCraftMatrix";
    private static final String RECIPES_I = "micdoodle8/mods/galacticraft/api/recipe/CompressorRecipes";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String CRAFTING = "Lnet/minecraft/inventory/InventoryCrafting;";
    private static final String FIND = "(" + CRAFTING + "Lnet/minecraft/world/World;)" + STACK;
    private static final String HOOK = "net/milchmann77/milifi/compat/gc/MineralCompression";
    private static final String OR_MINERAL = "(" + STACK + CRAFTING + ")" + STACK;
    private static final String LOOP_SIZE = "(" + CRAFTING + "Lnet/minecraft/tileentity/TileEntity;I)I";
    private static final String OR_INGREDIENT = "(Z" + STACK + ")Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        try {
            if (COAL.equals(transformedName)) {
                return patch(basicClass, "Kompressor", "smeltItem", "()V", "(" + STACK + ")Z", true);
            }
            if (ELECTRIC.equals(transformedName)) {
                return patch(basicClass, "Elektrischer Kompressor", "compressIntoSlot", "(I)V",
                        "(" + STACK + "I)Z", false);
            }
        } catch (RuntimeException e) {
            LOG.error("Kompressor: {} liess sich nicht anpassen - bleibt, wie er ist.", transformedName, e);
        }
        return basicClass;
    }

    /** Die Stellen einer Maschine - alle muessen da sein. */
    static final class Spots {
        MethodNode update;
        MethodInsnNode find;
        MethodNode loop;
        MethodInsnNode size;
        int index = -1;
        MethodNode input;
        List<AbstractInsnNode> returns = new ArrayList<>();
    }

    static byte[] patch(byte[] basicClass, String label, String loopName, String loopDesc, String inputDesc,
            boolean staticInput) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        if (patched(node)) {
            return basicClass;
        }
        Spots spots = find(node, loopName, loopDesc, inputDesc, staticInput);
        if (spots == null) {
            LOG.warn("Kompressor: {} sieht anders aus als erwartet - bleibt, wie er ist (keine Mineralien).",
                    node.name);
            return basicClass;
        }
        // updateInput: [this, ergebnis] -> [this, orMineral(ergebnis, raster)]
        InsnList after = new InsnList();
        after.add(new VarInsnNode(Opcodes.ALOAD, 0));
        after.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, MATRIX_FIELD, MATRIX));
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "orMineral", OR_MINERAL, false));
        spots.update.instructions.insert(spots.find, after);
        spots.update.maxStack += 2;
        // Schleife: [i, raster] -> [i, loopSize(raster, this, i)]
        InsnList bound = new InsnList();
        bound.add(new VarInsnNode(Opcodes.ALOAD, 0));
        bound.add(new VarInsnNode(Opcodes.ILOAD, spots.index));
        bound.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "loopSize", LOOP_SIZE, false));
        spots.loop.instructions.insertBefore(spots.size, bound);
        spots.loop.instructions.remove(spots.size);
        spots.loop.maxStack += 2;
        // isItemCompressorInput: [ergebnis] -> [orIngredient(ergebnis, stack)]
        int stackLocal = staticInput ? 0 : 1;
        for (AbstractInsnNode ret : spots.returns) {
            InsnList or = new InsnList();
            or.add(new VarInsnNode(Opcodes.ALOAD, stackLocal));
            or.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "orIngredient", OR_INGREDIENT, false));
            spots.input.instructions.insertBefore(ret, or);
        }
        spots.input.maxStack += 1;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        LOG.info("Kompressor: {} setzt Mineralien aus ihren Elementen zusammen.", label);
        return writer.toByteArray();
    }

    /** Schon angepasst? Dann nichts doppelt. */
    static boolean patched(ClassNode node) {
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                    return true;
                }
            }
        }
        return false;
    }

    static Spots find(ClassNode node, String loopName, String loopDesc, String inputDesc, boolean staticInput) {
        Spots spots = new Spots();
        for (MethodNode m : node.methods) {
            if ("updateInput".equals(m.name) && "()V".equals(m.desc)) {
                spots.update = m;
            } else if (loopName.equals(m.name) && loopDesc.equals(m.desc)) {
                spots.loop = m;
            } else if ("isItemCompressorInput".equals(m.name) && inputDesc.equals(m.desc)
                    && ((m.access & Opcodes.ACC_STATIC) != 0) == staticInput) {
                spots.input = m;
            }
        }
        if (spots.update == null || spots.loop == null || spots.input == null) {
            return null;
        }
        // findMatchingRecipe genau einmal in updateInput
        for (AbstractInsnNode n = spots.update.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) n;
            if (RECIPES_I.equals(call.owner) && "findMatchingRecipe".equals(call.name) && FIND.equals(call.desc)) {
                if (spots.find != null) {
                    return null;
                }
                spots.find = call;
            }
        }
        // iload i; aload_0; getfield raster; invokevirtual getSizeInventory - genau einmal in der Schleife
        for (AbstractInsnNode n = spots.loop.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != Opcodes.INVOKEVIRTUAL || !MATRIX_I.equals(((MethodInsnNode) n).owner)
                    || !"()I".equals(((MethodInsnNode) n).desc)) {
                continue;
            }
            String called = ((MethodInsnNode) n).name;
            if (!"func_70302_i_".equals(called) && !"getSizeInventory".equals(called)) {
                continue;
            }
            AbstractInsnNode field = previous(n);
            AbstractInsnNode self = previous(field);
            AbstractInsnNode index = previous(self);
            if (!(field instanceof FieldInsnNode) || field.getOpcode() != Opcodes.GETFIELD
                    || !MATRIX_FIELD.equals(((FieldInsnNode) field).name)
                    || !(self instanceof VarInsnNode) || self.getOpcode() != Opcodes.ALOAD
                    || ((VarInsnNode) self).var != 0
                    || !(index instanceof VarInsnNode) || index.getOpcode() != Opcodes.ILOAD) {
                continue;
            }
            if (spots.size != null) {
                return null;
            }
            spots.size = (MethodInsnNode) n;
            spots.index = ((VarInsnNode) index).var;
        }
        for (AbstractInsnNode n = spots.input.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.IRETURN) {
                spots.returns.add(n);
            }
        }
        if (spots.find == null || spots.size == null || spots.returns.isEmpty()) {
            return null;
        }
        return spots;
    }

    /** Voriger echter Befehl (ohne Labels, Zeilennummern, Frames). */
    static AbstractInsnNode previous(AbstractInsnNode n) {
        if (n == null) {
            return null;
        }
        n = n.getPrevious();
        while (n != null && n.getOpcode() < 0) {
            n = n.getPrevious();
        }
        return n;
    }
}
