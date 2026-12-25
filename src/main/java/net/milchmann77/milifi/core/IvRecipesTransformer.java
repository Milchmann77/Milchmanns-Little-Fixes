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
 * Immersive Vehicles: die Fahrzeuge der Packs entstehen nach milifis Rezepten - siehe compat/iv/IvRecipes.
 *
 * In minecrafttransportsimulator.systems.ConfigSystem, ganz am Anfang von initOverrides():
 *     IvRecipes.apply()
 * IV ruft initOverrides am Ende von PackParser.parsePacks auf, wenn alle Packs gelesen sind. Was initOverrides
 * danach tut (eine eigene config/mtscraftingoverrides.json einsetzen oder sie schreiben), sieht schon milifis
 * Rezepte. Fehlt die Methode, bleiben die Rezepte der Packs.
 */
public class IvRecipesTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "minecrafttransportsimulator.systems.ConfigSystem";
    static final String HOOK = "net/milchmann77/milifi/compat/iv/IvRecipes";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched == basicClass) {
                return basicClass;
            }
            if (patched != null) {
                LOG.info("Immersive Vehicles: die Fahrzeuge der Packs bekommen milifis Rezepte.");
                return patched;
            }
            LOG.warn("Immersive Vehicles: {} sieht anders aus als erwartet - es bleiben die Rezepte der Packs.",
                    transformedName);
        } catch (RuntimeException e) {
            LOG.error("Immersive Vehicles: {} liess sich nicht anpassen - es bleiben die Rezepte der Packs.",
                    transformedName, e);
        }
        return basicClass;
    }

    /** Die angepasste Klasse; dieselben Bytes, wenn der Aufruf schon drin ist; null ohne initOverrides. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!"initOverrides".equals(method.name) || !"()V".equals(method.desc)
                    || (method.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() < 0) {
                    continue; // Label, Zeilennummer, Frame
                }
                if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                    return basicClass;
                }
                break;
            }
            // ()V ohne Argumente und Rueckgabe: Stack und Frames bleiben, wie sie sind
            method.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "apply", "()V", false));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
