package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Fluidlogged API: Fluessigkeitsbloecke geben beim Leeren eine Kopie ihres Inhalts heraus,
 * nicht ihren eigenen FluidStack - siehe compat/FluidloggedDrain.
 *
 * Fluidlogged API leitet BlockFluidClassic.drain auf die statische Methode
 * PluginBlockFluidClassic$Hooks.drain(block, world, pos, doDrain, stack) um, stack ist der
 * FluidStack des Blocks. Vor jedes areturn dieser Methode kommt
 * FluidloggedDrain.copy(FluidStack) - gleicher Typ vorher und nachher, keine neuen Spruenge.
 * Findet sich die Methode nicht, bleibt Fluidlogged API, wie es ist.
 */
public class FluidloggedTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "git.jbredwards.fluidlogged_api.mod.asm.plugins.forge.PluginBlockFluidClassic$Hooks";
    static final String DRAIN_DESC = "(Lnet/minecraftforge/fluids/IFluidBlock;Lnet/minecraft/world/World;"
            + "Lnet/minecraft/util/math/BlockPos;ZLnet/minecraftforge/fluids/FluidStack;)"
            + "Lnet/minecraftforge/fluids/FluidStack;";
    static final String HOOK = "net/milchmann77/milifi/compat/FluidloggedDrain";
    static final String HOOK_DESC = "(Lnet/minecraftforge/fluids/FluidStack;)Lnet/minecraftforge/fluids/FluidStack;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Fluidlogged API: Fluessigkeitsbloecke geben beim Leeren eine Kopie ihres Inhalts heraus"
                        + " (sonst zaehlte die Pumpe von QuarryPlus auf den Block selbst und loeschte z. B. Oel).");
                return patched;
            }
            LOG.warn("Fluidlogged API: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Fluidlogged API: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (!"drain".equals(method.name) || !DRAIN_DESC.equals(method.desc)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    // (FluidStack) -> FluidStack: Stack und Frames bleiben, wie sie sind
                    method.instructions.insertBefore(insn,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "copy", HOOK_DESC, false));
                    patched++;
                }
            }
        }
        if (patched == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
