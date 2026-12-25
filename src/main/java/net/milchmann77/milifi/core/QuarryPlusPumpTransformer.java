package net.milchmann77.milifi.core;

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
 * Pumpe von QuarryPlus: kein leerer Eintrag (0 mB) mehr im Speicher, der alles andere
 * aufhaelt; abgepumpte Fluessigkeit als eigene Kopie - siehe compat/QuarryPlusPump.
 *
 * In com.yogpc.qp.tile.TilePump:
 *   readFromNBT (SRG func_145839_a): vor jedem return
 *       QuarryPlusPump.cleanUp(this.liquids)
 *   drainBlock: direkt hinter IFluidHandler.drain(int, boolean)
 *       QuarryPlusPump.pumped(FluidStack) - gleicher Typ vorher und nachher.
 * Fehlt eine der beiden Stellen, bleibt die Pumpe, wie sie ist.
 */
public class QuarryPlusPumpTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "com.yogpc.qp.tile.TilePump";
    static final String OWNER = "com/yogpc/qp/tile/TilePump";
    static final String READ_DESC = "(Lnet/minecraft/nbt/NBTTagCompound;)V";
    static final String DRAIN_BLOCK_DESC = "(IILnet/minecraft/block/state/IBlockState;)V";
    static final String HANDLER = "net/minecraftforge/fluids/capability/IFluidHandler";
    static final String HANDLER_DRAIN_DESC = "(IZ)Lnet/minecraftforge/fluids/FluidStack;";
    static final String HOOK = "net/milchmann77/milifi/compat/QuarryPlusPump";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("QuarryPlus: Pumpe ohne leere Eintraege im Speicher, abgepumpte Fluessigkeit als eigene Kopie.");
                return patched;
            }
            LOG.warn("QuarryPlus: {} sieht anders aus als erwartet - Pumpe bleibt, wie sie ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("QuarryPlus: {} liess sich nicht anpassen - Pumpe bleibt, wie sie ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int cleanUps = 0;
        int copies = 0;
        for (MethodNode method : node.methods) {
            if (READ_DESC.equals(method.desc)
                    && ("func_145839_a".equals(method.name) || "readFromNBT".equals(method.name))) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() == Opcodes.RETURN) {
                        InsnList call = new InsnList();
                        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        call.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, "liquids", "Ljava/util/List;"));
                        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "cleanUp", "(Ljava/util/List;)V", false));
                        method.instructions.insertBefore(insn, call);
                        cleanUps++;
                    }
                }
            } else if ("drainBlock".equals(method.name) && DRAIN_BLOCK_DESC.equals(method.desc)) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() != Opcodes.INVOKEINTERFACE) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (HANDLER.equals(call.owner) && "drain".equals(call.name) && HANDLER_DRAIN_DESC.equals(call.desc)) {
                        // (FluidStack) -> FluidStack: Stack und Frames bleiben, wie sie sind
                        method.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "pumped",
                                "(Lnet/minecraftforge/fluids/FluidStack;)Lnet/minecraftforge/fluids/FluidStack;", false));
                        copies++;
                    }
                }
            }
        }
        if (cleanUps == 0 || copies == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
