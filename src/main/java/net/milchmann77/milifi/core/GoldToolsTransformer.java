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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Gold zwischen Eisen und Diamant (util/GoldTools): Schaden, Angriffstempo, Ruestung und Haerte gibt ein Item nur ueber
 * getAttributeModifiers heraus, gefragt wird es danach in ItemStack.getAttributeModifiers - fuer jeden Stack ohne
 * eigene Werte im NBT.
 *
 *   ItemStack.getAttributeModifiers(EntityEquipmentSlot)
 *     this.getItem().getAttributeModifiers(slot, this) -> GoldTools.attributeModifiers(item, slot, this): dieselben
 *     Werte, bei Gold-Items um den Abstand zum Mittel aus Eisen und Diamant verschoben
 *
 * Nur dieser eine Aufruf, gleiche Argumente, gleiches Ergebnis auf dem Stack - keine Spruenge, keine Frames. Was
 * danach mit den Werten geschieht (Universal Tweaks: Ruestung nutzt sich ab, per Mixin am Ende der Methode), sieht
 * schon die verschobenen. Ruft die Methode GoldTools schon auf, ist sie schon angepasst.
 */
public class GoldToolsTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "net.minecraft.item.ItemStack";

    static final String METHOD_DESC = "(Lnet/minecraft/inventory/EntityEquipmentSlot;)"
            + "Lcom/google/common/collect/Multimap;";
    static final String ITEM = "net/minecraft/item/Item";
    static final String ITEM_DESC = "(Lnet/minecraft/inventory/EntityEquipmentSlot;Lnet/minecraft/item/ItemStack;)"
            + "Lcom/google/common/collect/Multimap;";

    static final String HOOK = "net/milchmann77/milifi/util/GoldTools";
    static final String HOOK_DESC = "(Lnet/minecraft/item/Item;Lnet/minecraft/inventory/EntityEquipmentSlot;"
            + "Lnet/minecraft/item/ItemStack;)Lcom/google/common/collect/Multimap;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            boolean[] already = new boolean[1];
            byte[] patched = patch(basicClass, already);
            if (patched != null) {
                LOG.info("Gold: Schaden, Angriffstempo und Ruestung von Gold-Items kommen ab jetzt zwischen Eisen "
                        + "und Diamant heraus.");
                return patched;
            }
            if (!already[0]) {
                LOG.warn("Gold: ItemStack.getAttributeModifiers sieht anders aus als erwartet - Schaden, "
                        + "Angriffstempo und Ruestung bleiben die von Gold.");
            }
        } catch (RuntimeException e) {
            LOG.error("Gold: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /**
     * Die angepasste Klasse, oder null: schon angepasst (already[0] = true) oder nicht wie erwartet. Erwartet: in
     * getAttributeModifiers (MCP- oder SRG-Name) genau ein Aufruf Item.getAttributeModifiers(slot, stack).
     */
    static byte[] patch(byte[] basicClass, boolean[] already) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (!("func_111283_C".equals(m.name) || "getAttributeModifiers".equals(m.name))
                    || !METHOD_DESC.equals(m.desc)) {
                continue;
            }
            if (ReachTransformer.calls(m, HOOK)) {
                already[0] = true;
                return null;
            }
            List<MethodInsnNode> calls = new ArrayList<MethodInsnNode>();
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && ITEM.equals(((MethodInsnNode) insn).owner)
                        && "getAttributeModifiers".equals(((MethodInsnNode) insn).name)
                        && ITEM_DESC.equals(((MethodInsnNode) insn).desc)) {
                    calls.add((MethodInsnNode) insn);
                }
            }
            if (calls.size() != 1) {
                return null;
            }
            m.instructions.set(calls.get(0),
                    new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "attributeModifiers", HOOK_DESC, false));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
