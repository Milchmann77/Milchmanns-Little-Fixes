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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Verzauberte Buecher im Amboss auf jedem Item, das sich nicht stapelt (util/AnvilBooks):
 * <ul>
 * <li>ContainerRepair.updateRepairOutput: Hinter Enchantment.canApply(links) und
 * Item.isBookEnchantable(Ergebnis, Buch) kommt je ALOAD 0 (der Amboss) und
 * AnvilBooks.canApply bzw. bookEnchantable(boolean, Container) - die lesen links und
 * rechts aus den Plaetzen 0 und 1.</li>
 * <li>Anvil Patch, AnvilEventHandler.onAnvilUpdate (rechnet den Amboss selbst nach):
 * dasselbe mit ALOAD links, ALOAD rechts - den Variablen, in die getLeft() und getRight()
 * des Ereignisses gespeichert werden.</li>
 * </ul>
 * Nur Stapel-Umbauten (der Wahrheitswert wird gefiltert), keine neuen Spruenge.
 * Findet sich eine Stelle nicht genau einmal oder ist sie schon angepasst, bleibt die
 * Klasse, wie sie ist (Log). Was Apotheosis (hoechste Stufen, keine Grenze "Zu teuer!"),
 * Universal Tweaks und der AnvilXpTransformer an denselben Klassen aendern, bleibt davon
 * unberuehrt.
 */
public class AnvilBooksTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String CONTAINER = "net.minecraft.inventory.ContainerRepair";
    static final String ANVIL_PATCH = "lumberwizard.anvilpatch.common.AnvilEventHandler";

    static final String ENCHANTMENT = "net/minecraft/enchantment/Enchantment";
    static final String ITEM = "net/minecraft/item/Item";
    static final String EVENT = "net/minecraftforge/event/AnvilUpdateEvent";
    static final String CAN_APPLY_DESC = "(Lnet/minecraft/item/ItemStack;)Z";
    static final String BOOK_DESC = "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)Z";
    static final String UPDATE_DESC = "(L" + EVENT + ";)V";

    static final String HOOK = "net/milchmann77/milifi/util/AnvilBooks";
    static final String CONTAINER_HOOK_DESC = "(ZLnet/minecraft/inventory/Container;)Z";
    static final String STACKS_HOOK_DESC = "(ZLnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        boolean vanilla = CONTAINER.equals(transformedName);
        if (!vanilla && !ANVIL_PATCH.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = vanilla ? patchContainer(basicClass) : patchAnvilPatch(basicClass);
            if (patched != null) {
                LOG.info(vanilla ? "Amboss: verzauberte Buecher gehen auf jedes Item, das sich nicht stapelt."
                        : "Anvil Patch: verzauberte Buecher gehen auf jedes Item, das sich nicht stapelt.");
                return patched;
            }
            LOG.warn("Amboss: {} sieht anders aus als erwartet - Buecher bleiben dort bei den ueblichen Regeln.",
                    transformedName);
        } catch (RuntimeException e) {
            LOG.error("Amboss: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    /** updateRepairOutput: hinter canApply und isBookEnchantable je ALOAD 0 und der Haken. */
    static byte[] patchContainer(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (("updateRepairOutput".equals(m.name) || "func_82848_d".equals(m.name)) && "()V".equals(m.desc)) {
                method = m;
            }
        }
        if (method == null || calls(method, HOOK)) {
            return null;
        }
        AbstractInsnNode apply = single(method, ENCHANTMENT, "canApply", "func_92089_a", CAN_APPLY_DESC);
        AbstractInsnNode book = single(method, ITEM, "isBookEnchantable", "isBookEnchantable", BOOK_DESC);
        if (apply == null || book == null) {
            return null;
        }
        method.instructions.insert(apply, hook(new VarInsnNode(Opcodes.ALOAD, 0), null, "canApply",
                CONTAINER_HOOK_DESC));
        method.instructions.insert(book, hook(new VarInsnNode(Opcodes.ALOAD, 0), null, "bookEnchantable",
                CONTAINER_HOOK_DESC));
        return write(node);
    }

    /** onAnvilUpdate: hinter canApply und isBookEnchantable je ALOAD links, ALOAD rechts und der Haken. */
    static byte[] patchAnvilPatch(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if ("onAnvilUpdate".equals(m.name) && UPDATE_DESC.equals(m.desc)) {
                method = m;
            }
        }
        if (method == null || calls(method, HOOK)) {
            return null;
        }
        int left = stored(method, "getLeft");
        int right = stored(method, "getRight");
        AbstractInsnNode apply = single(method, ENCHANTMENT, "canApply", "func_92089_a", CAN_APPLY_DESC);
        AbstractInsnNode book = single(method, ITEM, "isBookEnchantable", "isBookEnchantable", BOOK_DESC);
        if (left < 0 || right < 0 || apply == null || book == null) {
            return null;
        }
        method.instructions.insert(apply, hook(new VarInsnNode(Opcodes.ALOAD, left),
                new VarInsnNode(Opcodes.ALOAD, right), "canApply", STACKS_HOOK_DESC));
        method.instructions.insert(book, hook(new VarInsnNode(Opcodes.ALOAD, left),
                new VarInsnNode(Opcodes.ALOAD, right), "bookEnchantable", STACKS_HOOK_DESC));
        return write(node);
    }

    private static InsnList hook(AbstractInsnNode first, AbstractInsnNode second, String name, String desc) {
        InsnList list = new InsnList();
        list.add(first);
        if (second != null) {
            list.add(second);
        }
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, name, desc, false));
        return list;
    }

    /** Der eine Aufruf owner.name (SRG oder MCP) mit desc in der Methode - null, wenn nicht genau einer. */
    private static AbstractInsnNode single(MethodNode method, String owner, String mcp, String srg, String desc) {
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && owner.equals(((MethodInsnNode) insn).owner)
                    && desc.equals(((MethodInsnNode) insn).desc)
                    && (mcp.equals(((MethodInsnNode) insn).name) || srg.equals(((MethodInsnNode) insn).name))) {
                found.add(insn);
            }
        }
        return found.size() == 1 ? found.get(0) : null;
    }

    /** Die Variable, in die event.getLeft()/getRight() gespeichert wird; -1, wenn nicht genau eine. */
    private static int stored(MethodNode method, String getter) {
        int var = -1;
        int count = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && EVENT.equals(((MethodInsnNode) insn).owner)
                    && getter.equals(((MethodInsnNode) insn).name)) {
                AbstractInsnNode store = insn.getNext();
                while (store != null && store.getOpcode() < 0) {
                    store = store.getNext();
                }
                if (store == null || store.getOpcode() != Opcodes.ASTORE) {
                    return -1;
                }
                var = ((VarInsnNode) store).var;
                count++;
            }
        }
        return count == 1 ? var : -1;
    }

    /** Ruft die Methode schon etwas aus owner auf (zweimal angepasst)? */
    private static boolean calls(MethodNode method, String owner) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && owner.equals(((MethodInsnNode) insn).owner)) {
                return true;
            }
        }
        return false;
    }

    private static ClassNode read(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        return node;
    }

    /** Nur die Stapelhoehe aendert sich - neue Spruenge oder Frames gibt es nicht. */
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
