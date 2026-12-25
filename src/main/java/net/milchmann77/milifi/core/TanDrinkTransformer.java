package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Tough As Nails: Getraenke aus drink_stats.json zaehlen auch mit vollem
 * Durstbalken. In DrinkHandler.onItemUseFinish wird aus
 *
 *   if (thirstHandler.isThirsty())
 *
 * jetzt
 *
 *   if (TanDrinks.thirsty(thirstHandler.isThirsty(), event))
 *
 * (siehe compat/TanDrinks). Sieht die Methode anders aus als erwartet, bleibt
 * die Klasse unveraendert.
 */
public class TanDrinkTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "toughasnails.handler.thirst.DrinkHandler";
    static final String METHOD = "onItemUseFinish";
    static final String EVENT = "net/minecraftforge/event/entity/living/LivingEntityUseItemEvent$Finish";
    static final String DESC = "(L" + EVENT + ";)V";
    static final String HANDLER = "toughasnails/thirst/ThirstHandler";
    static final String HOOK = "net/milchmann77/milifi/compat/TanDrinks";
    static final String HOOK_DESC = "(ZL" + EVENT + ";)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!patch(node)) {
                LOG.warn("Tough As Nails: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Tough As Nails: Getraenke aus drink_stats.json zaehlen auch mit vollem Durstbalken (in die Hydration).");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Tough As Nails: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Setzt TanDrinks.thirsty hinter den einzigen Aufruf von isThirsty(). false, wenn es den nicht genau einmal gibt. */
    static boolean patch(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!METHOD.equals(method.name) || !DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            MethodInsnNode call = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode m = (MethodInsnNode) insn;
                if (HOOK.equals(m.owner)) {
                    return false;   // schon angepasst
                }
                if (m.getOpcode() == Opcodes.INVOKEVIRTUAL && HANDLER.equals(m.owner) && "isThirsty".equals(m.name)
                        && "()Z".equals(m.desc)) {
                    if (call != null) {
                        return false;   // mehr als einmal: lieber nichts aendern
                    }
                    call = m;
                }
            }
            if (call == null) {
                return false;
            }
            // Auf dem Stapel liegt das Ergebnis von isThirsty(); dazu kommt das Event (Parameter 1).
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "thirsty", HOOK_DESC, false));
            method.instructions.insert(call, hook);
            method.maxStack = Math.max(method.maxStack, 2);
            return true;
        }
        return false;
    }
}
