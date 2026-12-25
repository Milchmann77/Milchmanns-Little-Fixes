package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Fluidlogged API: In zwei Haken, die fuer jedes Wesen jeden Tick laufen, wird aus
 *
 *   new ChunkCache(world, von, bis, 0)
 *
 * ein FluidloggedView.of(world, von, bis, 0) - eine billige Ansicht der Welt vom Typ
 * ChunkCache (compat/FluidloggedView). NEW und DUP fallen weg, aus INVOKESPECIAL
 * &lt;init&gt; wird INVOKESTATIC of; der Stapel danach ist derselbe, Typen und Frames
 * bleiben, wie sie sind.
 * <ul>
 * <li>PluginWorld$Hooks.handleMaterialAcceleration(World, AxisAlignedBB, Material, Entity)</li>
 * <li>PluginEntity$Hooks.doBlockCollisions(Entity, double)</li>
 * </ul>
 * Findet sich die Stelle nicht genau einmal (oder liegt ein Sprung dazwischen), bleibt
 * die Klasse unveraendert.
 */
public class FluidloggedCacheTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String WORLD_HOOKS = "git.jbredwards.fluidlogged_api.mod.asm.plugins.vanilla.world.PluginWorld$Hooks";
    static final String ENTITY_HOOKS =
            "git.jbredwards.fluidlogged_api.mod.asm.plugins.vanilla.entity.PluginEntity$Hooks";
    static final String MATERIAL_METHOD = "handleMaterialAcceleration";
    static final String MATERIAL_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/AxisAlignedBB;"
            + "Lnet/minecraft/block/material/Material;Lnet/minecraft/entity/Entity;)Z";
    static final String COLLISION_METHOD = "doBlockCollisions";
    static final String COLLISION_DESC = "(Lnet/minecraft/entity/Entity;D)V";
    static final String CHUNK_CACHE = "net/minecraft/world/ChunkCache";
    static final String INIT_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/util/math/BlockPos;I)V";
    static final String VIEW = "net/milchmann77/milifi/compat/FluidloggedView";
    static final String OF_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/util/math/BlockPos;I)Lnet/minecraft/world/ChunkCache;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        String method;
        String desc;
        if (WORLD_HOOKS.equals(transformedName)) {
            method = MATERIAL_METHOD;
            desc = MATERIAL_DESC;
        } else if (ENTITY_HOOKS.equals(transformedName)) {
            method = COLLISION_METHOD;
            desc = COLLISION_DESC;
        } else {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass, method, desc);
            if (patched != null) {
                LOG.info("Fluidlogged API: {} fragt die Welt direkt statt jedes Mal einen ChunkCache zu bauen.",
                        method);
                return patched;
            }
            LOG.warn("Fluidlogged API: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Fluidlogged API: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass, String methodName, String methodDesc) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (!methodName.equals(method.name) || !methodDesc.equals(method.desc)) {
                continue;
            }
            int n = replace(method);
            if (n < 0) {
                return null;
            }
            patched += n;
        }
        if (patched != 1) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Ersetzt jedes new ChunkCache(World, BlockPos, BlockPos, int). -1: unerwarteter Aufbau. */
    static int replace(MethodNode method) {
        int done = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.NEW || !CHUNK_CACHE.equals(((TypeInsnNode) insn).desc)) {
                continue;
            }
            AbstractInsnNode dup = insn.getNext();
            while (dup != null && dup.getOpcode() < 0 && !(dup instanceof FrameNode)) {
                dup = dup.getNext();
            }
            if (dup == null || dup.getOpcode() != Opcodes.DUP) {
                return -1;
            }
            MethodInsnNode init = null;
            for (AbstractInsnNode n = dup.getNext(); n != null; n = n.getNext()) {
                if (n instanceof FrameNode || n instanceof JumpInsnNode || n instanceof TableSwitchInsnNode
                        || n instanceof LookupSwitchInsnNode) {
                    return -1;   // Sprung zwischen NEW und <init>: lieber nichts anfassen
                }
                if (n.getOpcode() == Opcodes.NEW && CHUNK_CACHE.equals(((TypeInsnNode) n).desc)) {
                    return -1;
                }
                if (n.getOpcode() == Opcodes.INVOKESPECIAL && CHUNK_CACHE.equals(((MethodInsnNode) n).owner)
                        && "<init>".equals(((MethodInsnNode) n).name)) {
                    init = (MethodInsnNode) n;
                    break;
                }
            }
            if (init == null || !INIT_DESC.equals(init.desc)) {
                return -1;
            }
            method.instructions.remove(insn);
            method.instructions.remove(dup);
            method.instructions.set(init, new MethodInsnNode(Opcodes.INVOKESTATIC, VIEW, "of", OF_DESC, false));
            done++;
        }
        return done;
    }
}
