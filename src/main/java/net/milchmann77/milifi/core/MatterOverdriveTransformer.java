package net.milchmann77.milifi.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Matter Overdrive (0.7.1.0) berechnet in einer neuen Welt die Materie-Werte im Hintergrund (in Revelation++ rund sechs
 * Minuten). Verlässt man die Welt vorher, läuft {@code MatterRegistry.unload()} über die HashMaps, in die der
 * Rechen-Thread gerade schreibt, und wirft eine {@code ConcurrentModificationException}. Die bricht
 * {@code MinecraftServer.stopServer} ab ("Exception stopping the server"): Alle Empfänger von {@code WorldEvent.Unload}
 * nach Matter Overdrive fallen aus, und keine Welt wird mehr geschlossen ({@code WorldServer.flush}).
 * <p>
 * Ersetzt in {@code unload()} die Aufrufe von {@code Collection.forEach} durch {@link MatterOverdriveFix#forEach}, das
 * die Ausnahme abfängt. Ohne laufende Berechnung verhält sich {@code unload()} wie vorher.
 */
public class MatterOverdriveTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "matteroverdrive.handler.MatterRegistry";
    static final String FIX_CLASS = "net/milchmann77/milifi/core/MatterOverdriveFix";
    static final String FIX_DESC = "(Ljava/lang/Iterable;Ljava/util/function/Consumer;)V";
    static final String FOR_EACH_DESC = "(Ljava/util/function/Consumer;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Matter Overdrive: Wer eine neue Welt verlaesst, waehrend die Materie-Berechnung noch laeuft, bricht das Herunterfahren des Servers nicht mehr ab.");
                return patched;
            }
            LOG.warn("Matter Overdrive: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist.");
        } catch (RuntimeException e) {
            LOG.error("Matter Overdrive: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int replaced = 0;
        for (MethodNode m : node.methods) {
            if (!"unload".equals(m.name) || !"()V".equals(m.desc)) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEINTERFACE) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if ("forEach".equals(call.name) && FOR_EACH_DESC.equals(call.desc)
                        && ("java/util/Collection".equals(call.owner) || "java/lang/Iterable".equals(call.owner))) {
                    // Gleiche Wirkung auf den Stack: (Collection, Consumer) -> nichts
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, FIX_CLASS, "forEach", FIX_DESC, false));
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
