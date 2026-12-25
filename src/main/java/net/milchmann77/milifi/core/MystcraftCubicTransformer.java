package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Mystcraft in Cubic-Chunks-Welten (compat/MystcraftCubic):
 * <ul>
 * <li>ChunkProviderMyst.generateChunk(int, int): Der Aufruf Chunk.setLightFor(EnumSkyBlock,
 * BlockPos, int) - die Schleife, die das Blocklicht der frischen Spalte von y 0 bis 127 auf 0
 * setzt - wird zu MystcraftCubic.setLightFor(Chunk, EnumSkyBlock, BlockPos, int). Das laesst
 * ihn in Wuerfelwelten weg; dort holte jeder Aufruf den Wuerfel aus der Welt, liess ihn mit
 * derselben Spalte erzeugen und endete in einem StackOverflowError. Gleicher Stapel, keine
 * neuen Spruenge.</li>
 * <li>AgeController.updateProfiledInstability(): beginnt mit
 * <pre>
 *   if (MystcraftCubic.noBlockProfile(this.world)) {
 *       if (this.blockinstability == null) this.blockinstability = Integer.valueOf(0);
 *       return;
 *   }
 * </pre>
 * Sonst vermisst Mystcraft vor der ersten Instabilitaet 400 Chunks rund um den Spawn und holt
 * dafuer so lange Chunks, bis genug fertig bevoelkert sind. Mit Cubic Chunks entstehen dabei
 * nur leere Saeulen ohne Wuerfel - die Schleife lief endlos, das Spiel fror beim Betreten
 * eines neuen Zeitalters ein.</li>
 * </ul>
 * Findet sich eine Stelle nicht genau einmal, bleibt die Klasse, wie sie ist (Log).
 */
public class MystcraftCubicTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "com.xcompwiz.mystcraft.world.ChunkProviderMyst";
    static final String GENERATE_DESC = "(II)Lnet/minecraft/world/chunk/Chunk;";
    static final String CHUNK = "net/minecraft/world/chunk/Chunk";
    static final String SET_LIGHT_DESC = "(Lnet/minecraft/world/EnumSkyBlock;Lnet/minecraft/util/math/BlockPos;I)V";
    static final String HOOK_OWNER = "net/milchmann77/milifi/compat/MystcraftCubic";
    static final String HOOK_DESC = "(L" + CHUNK + ";Lnet/minecraft/world/EnumSkyBlock;"
            + "Lnet/minecraft/util/math/BlockPos;I)V";

    static final String AGE_CONTROLLER = "com.xcompwiz.mystcraft.world.AgeController";
    static final String AGE_OWNER = "com/xcompwiz/mystcraft/world/AgeController";
    static final String PROFILE_METHOD = "updateProfiledInstability";
    static final String WORLD_DESC = "Lnet/minecraft/world/World;";
    static final String INTEGER_DESC = "Ljava/lang/Integer;";
    static final String NO_PROFILE = "noBlockProfile";
    static final String NO_PROFILE_DESC = "(" + WORLD_DESC + ")Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        boolean light = TARGET.equals(transformedName);
        if (!light && !AGE_CONTROLLER.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = light ? patch(basicClass) : patchAge(basicClass);
            if (patched != null) {
                LOG.info(light
                        ? "Mystcraft: neue Zeitalter in Cubic-Chunks-Welten ohne Endlosschleife beim Blocklicht der"
                                + " frischen Spalten."
                        : "Mystcraft: in Cubic-Chunks-Zeitaltern keine Vermessung von 400 Chunks fuer die Instabilitaet"
                                + " (endet dort nie) - die Instabilitaet kommt dort nur aus den Symbolen.");
                return patched;
            }
            LOG.warn("Mystcraft: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Mystcraft: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    /** INVOKEVIRTUAL Chunk.setLightFor in generateChunk -> INVOKESTATIC MystcraftCubic.setLightFor. */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (!GENERATE_DESC.equals(method.desc)
                    || !("func_185932_a".equals(method.name) || "generateChunk".equals(method.name))) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (CHUNK.equals(call.owner) && SET_LIGHT_DESC.equals(call.desc)
                        && ("func_177431_a".equals(call.name) || "setLightFor".equals(call.name))) {
                    method.instructions.set(call,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "setLightFor", HOOK_DESC, false));
                    patched++;
                }
            }
        }
        return patched == 1 ? write(node) : null;
    }

    /** Abfrage an den Anfang von AgeController.updateProfiledInstability. null, wenn etwas nicht passt. */
    static byte[] patchAge(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        if (!hasField(node, "world", WORLD_DESC) || !hasField(node, "blockinstability", INTEGER_DESC)) {
            return null;
        }
        for (MethodNode method : node.methods) {
            if (!PROFILE_METHOD.equals(method.name) || !"()V".equals(method.desc)
                    || (method.access & Opcodes.ACC_STATIC) != 0 || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            AbstractInsnNode first = method.instructions.getFirst();
            for (; first != null && first.getOpcode() < 0; first = first.getNext()) {
                if (first instanceof FrameNode) {
                    return null;   // ein Frame am Anfang: dann passt F_SAME nicht
                }
                anchor = first;
            }
            if (alreadyPatched(first)) {
                return null;
            }
            LabelNode done = new LabelNode();
            LabelNode go = new LabelNode();
            InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new FieldInsnNode(Opcodes.GETFIELD, AGE_OWNER, "world", WORLD_DESC));
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, NO_PROFILE, NO_PROFILE_DESC, false));
            check.add(new JumpInsnNode(Opcodes.IFEQ, go));
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new FieldInsnNode(Opcodes.GETFIELD, AGE_OWNER, "blockinstability", INTEGER_DESC));
            check.add(new JumpInsnNode(Opcodes.IFNONNULL, done));
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new InsnNode(Opcodes.ICONST_0));
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                    "(I)" + INTEGER_DESC, false));
            check.add(new FieldInsnNode(Opcodes.PUTFIELD, AGE_OWNER, "blockinstability", INTEGER_DESC));
            check.add(done);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            check.add(new InsnNode(Opcodes.RETURN));
            check.add(go);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, 2);
            return write(node);
        }
        return null;
    }

    /** Beginnt die Methode schon mit ALOAD 0, GETFIELD world, INVOKESTATIC noBlockProfile? */
    private static boolean alreadyPatched(AbstractInsnNode first) {
        AbstractInsnNode second = first == null ? null : first.getNext();
        AbstractInsnNode third = second == null ? null : second.getNext();
        return third instanceof MethodInsnNode && HOOK_OWNER.equals(((MethodInsnNode) third).owner)
                && NO_PROFILE.equals(((MethodInsnNode) third).name);
    }

    private static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode field : node.fields) {
            if (name.equals(field.name) && desc.equals(field.desc)) {
                return true;
            }
        }
        return false;
    }

    /** Frames bringt die Methode selbst mit (die neuen als F_SAME); nur die Stapelhoehe ist geprueft. */
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
