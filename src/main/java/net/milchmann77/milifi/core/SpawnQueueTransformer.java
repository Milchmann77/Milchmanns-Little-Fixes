package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Vanilla: Eine Entity, die auf dem Client nie spawnen kann, macht keine Mobs mehr unsichtbar -
 * siehe client/SpawnQueue.
 *
 * Am Anfang von WorldClient.tick() (SRG func_72835_b) kommt
 * SpawnQueue.retry(this, this.entitySpawnQueue) dazu (Feld SRG field_73036_L). Sonst aendert
 * sich nichts, auch nicht an der WorldClient von OptiFine (gleiche Methode). Finden sich Methode
 * oder Feld nicht, bleibt WorldClient, wie es ist.
 */
public class SpawnQueueTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.minecraft.client.multiplayer.WorldClient";
    static final String SET_DESC = "Ljava/util/Set;";
    static final String HOOK = "net/milchmann77/milifi/client/SpawnQueue";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Vanilla: Wartende Entities auf dem Client kommen jetzt alle an die Reihe - eine, die nie spawnen kann, macht keine Mobs mehr unsichtbar.");
                return patched;
            }
            LOG.warn("Vanilla: {} sieht anders aus als erwartet - bleibt, wie sie ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Vanilla: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
        }
        return basicClass;
    }

    /** @return die geaenderte Klasse, oder null, wenn sie nicht wie erwartet aussieht */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        FieldNode queue = null;
        for (FieldNode field : node.fields) {
            if (SET_DESC.equals(field.desc) && (field.access & Opcodes.ACC_STATIC) == 0
                    && ("field_73036_L".equals(field.name) || "entitySpawnQueue".equals(field.name))) {
                queue = field;
            }
        }
        MethodNode tick = null;
        for (MethodNode method : node.methods) {
            if ("()V".equals(method.desc) && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0
                    && ("func_72835_b".equals(method.name) || "tick".equals(method.name))) {
                tick = method;
            }
        }
        if (queue == null || tick == null) {
            return null;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
        hook.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, queue.name, queue.desc));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "retry",
                "(L" + node.name + ";" + SET_DESC + ")V", false));
        tick.instructions.insert(hook); // ganz an den Anfang, der Stack ist danach wieder leer
        tick.maxStack = Math.max(tick.maxStack, 2);

        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
