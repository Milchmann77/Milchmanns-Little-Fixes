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
 * /dank/null: Veraltete Pakete fuer Plaetze im Fenster lassen den Client nicht mehr
 * abstuerzen - siehe compat/DankNullSlots.
 *
 * PacketUpdateSlot$Handler legt den Stapel in einer Lambda mit
 * Minecraft.getMinecraft().player.openContainer.putStackInSlot(slot, stack) ab. Dieser
 * Aufruf (Container.putStackInSlot, SRG func_75141_a) wird durch
 * DankNullSlots.putStackInSlot(container, slot, stack) ersetzt - dieselben Werte auf dem
 * Stack, nur statisch. Findet er sich nicht, bleibt /dank/null, wie es ist.
 */
public class DankNullTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "p455w0rd.danknull.network.PacketUpdateSlot$Handler";
    static final String CONTAINER = "net/minecraft/inventory/Container";
    static final String PUT_DESC = "(ILnet/minecraft/item/ItemStack;)V";
    static final String HOOK = "net/milchmann77/milifi/compat/DankNullSlots";
    static final String HOOK_DESC = "(Lnet/minecraft/inventory/Container;ILnet/minecraft/item/ItemStack;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("/dank/null: Veraltete Pakete fuer Plaetze im Fenster (PacketUpdateSlot) lassen den Client nicht mehr abstuerzen.");
                return patched;
            }
            LOG.warn("/dank/null: {} sieht anders aus als erwartet - bleibt, wie sie ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("/dank/null: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int replaced = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (CONTAINER.equals(call.owner) && PUT_DESC.equals(call.desc)
                        && ("func_75141_a".equals(call.name) || "putStackInSlot".equals(call.name))) {
                    // Gleiche Wirkung auf den Stack: (Container, int, ItemStack) -> nichts
                    method.instructions.set(call,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "putStackInSlot", HOOK_DESC, false));
                    replaced++;
                }
            }
        }
        if (replaced == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
