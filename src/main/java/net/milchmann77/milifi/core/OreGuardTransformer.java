package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Erze nur aus milifis Erzliste - die Haken fuer util/OreGuard:
 *
 *   World.setBlockState(BlockPos, IBlockState, int) (SRG func_180501_a): am
 *     Anfang state = OreGuard.filter(this, pos, state). Ein Erz, das gerade
 *     nicht entstehen darf, wird zum Block, der schon dasteht.
 *   GameRegistry.generateWorld: jeder Weltgenerator laeuft ueber
 *     OreGuard.generate - so weiss milifi, wer gerade Bloecke setzt.
 *   Chunk.populate: der Chunk-Generator der Dimension (IChunkGenerator.populate,
 *     SRG func_185931_b) laeuft ueber OreGuard.populate.
 *   MapGenStructure.generateStructure (SRG func_175794_a): Bauwerke duerfen
 *     Erze setzen, etwa die Erz-Stalaktiten der Hohlhuegel im Twilight Forest -
 *     OreGuard.pushAllowed am Anfang, OreGuard.pop vor jedem return und bei
 *     einer Ausnahme.
 *
 * Ohne Uebernahme (keine Dimension in der Config) aendern die Haken nichts.
 * Sieht eine Klasse anders aus als erwartet, bleibt sie, wie sie ist.
 */
public class OreGuardTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String GUARD = "net/milchmann77/milifi/util/OreGuard";

    static final String WORLD = "net.minecraft.world.World";
    static final String SET_BLOCK_STATE_DESC = "(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)Z";
    static final String FILTER_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/block/state/IBlockState;";

    static final String GAME_REGISTRY = "net.minecraftforge.fml.common.registry.GameRegistry";
    static final String WORLD_GENERATOR = "net/minecraftforge/fml/common/IWorldGenerator";
    static final String GENERATE_DESC = "(Ljava/util/Random;IILnet/minecraft/world/World;"
            + "Lnet/minecraft/world/gen/IChunkGenerator;Lnet/minecraft/world/chunk/IChunkProvider;)V";
    static final String GUARD_GENERATE_DESC = "(L" + WORLD_GENERATOR + ";" + GENERATE_DESC.substring(1);

    static final String CHUNK = "net.minecraft.world.chunk.Chunk";
    static final String CHUNK_GENERATOR = "net/minecraft/world/gen/IChunkGenerator";
    static final String POPULATE_DESC = "(II)V";
    static final String GUARD_POPULATE_DESC = "(L" + CHUNK_GENERATOR + ";IILnet/minecraft/world/chunk/Chunk;)V";

    static final String STRUCTURE = "net.minecraft.world.gen.structure.MapGenStructure";
    static final String GENERATE_STRUCTURE_DESC = "(Lnet/minecraft/world/World;Ljava/util/Random;"
            + "Lnet/minecraft/util/math/ChunkPos;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String what;
        if (WORLD.equals(transformedName)) {
            what = "World.setBlockState";
        } else if (GAME_REGISTRY.equals(transformedName)) {
            what = "GameRegistry.generateWorld";
        } else if (CHUNK.equals(transformedName)) {
            what = "Chunk.populate";
        } else if (STRUCTURE.equals(transformedName)) {
            what = "MapGenStructure.generateStructure";
        } else {
            return basicClass;
        }
        boolean structure = STRUCTURE.equals(transformedName);
        String done = structure ? "Bauwerke duerfen in den Dimensionen der Erzuebernahme Erze setzen"
                : "in den Dimensionen der Erzuebernahme zaehlt nur milifis Erzliste";
        String without = structure ? "ohne diesen Haken setzen Bauwerke in den Dimensionen der Erzuebernahme keine Erze"
                : "ohne diesen Haken entstehen dort weiter fremde Erze";
        try {
            byte[] patched = patch(transformedName, basicClass);
            if (patched != null) {
                LOG.info("Erze: Haken in {} - {}.", what, done);
                return patched;
            }
            LOG.warn("Erze: {} sieht anders aus als erwartet - {}.", what, without);
        } catch (RuntimeException e) {
            LOG.error("Erze: {} liess sich nicht anpassen - {}.", what, without, e);
        }
        return basicClass;
    }

    /** @return die geaenderte Klasse oder null, wenn die Stelle fehlt */
    static byte[] patch(String transformedName, byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int patched;
        if (WORLD.equals(transformedName)) {
            patched = patchWorld(node);
        } else if (GAME_REGISTRY.equals(transformedName)) {
            patched = patchGameRegistry(node);
        } else if (CHUNK.equals(transformedName)) {
            patched = patchChunk(node);
        } else if (STRUCTURE.equals(transformedName)) {
            patched = patchStructure(node);
        } else {
            return null;
        }
        if (patched == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** state = OreGuard.filter(this, pos, state) am Anfang von setBlockState(BlockPos, IBlockState, int). */
    static int patchWorld(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            if (SET_BLOCK_STATE_DESC.equals(method.desc) && (method.access & Opcodes.ACC_STATIC) == 0
                    && ("setBlockState".equals(method.name) || "func_180501_a".equals(method.name))) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "filter", FILTER_DESC, false));
                hook.add(new VarInsnNode(Opcodes.ASTORE, 2));
                method.instructions.insert(hook);
                count++;
            }
        }
        return count;
    }

    /** generator.generate(...) in generateWorld wird OreGuard.generate(generator, ...). */
    static int patchGameRegistry(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            if (!"generateWorld".equals(method.name)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && WORLD_GENERATOR.equals(((MethodInsnNode) insn).owner)
                        && "generate".equals(((MethodInsnNode) insn).name)
                        && GENERATE_DESC.equals(((MethodInsnNode) insn).desc)) {
                    method.instructions.set(insn,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "generate", GUARD_GENERATE_DESC, false));
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * In generateStructure(World, Random, ChunkPos): OreGuard.pushAllowed() am
     * Anfang, OreGuard.pop() vor jedem return und - ueber einen Handler fuer
     * alles - bei einer Ausnahme, die dann weiterfliegt.
     */
    static int patchStructure(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            if (!GENERATE_STRUCTURE_DESC.equals(method.desc)
                    || (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0
                    || !("generateStructure".equals(method.name) || "func_175794_a".equals(method.name))) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.IRETURN) {
                    method.instructions.insertBefore(insn,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "pop", "()V", false));
                }
            }
            LabelNode start = new LabelNode();
            LabelNode end = new LabelNode();
            LabelNode handler = new LabelNode();
            InsnList head = new InsnList();
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "pushAllowed", "()V", false));
            head.add(start);
            method.instructions.insert(head);
            InsnList tail = new InsnList();
            tail.add(end);
            tail.add(handler);
            // die Parameter bleiben in der ganzen Methode, was sie sind - mehr braucht der Handler nicht
            tail.add(new FrameNode(Opcodes.F_FULL, 4, new Object[] {node.name, "net/minecraft/world/World",
                    "java/util/Random", "net/minecraft/util/math/ChunkPos"}, 1, new Object[] {"java/lang/Throwable"}));
            tail.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "pop", "()V", false));
            tail.add(new InsnNode(Opcodes.ATHROW));
            method.instructions.add(tail);
            method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, null));
            count++;
        }
        return count;
    }

    /** generator.populate(x, z) in Chunk wird OreGuard.populate(generator, x, z, this). */
    static int patchChunk(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && CHUNK_GENERATOR.equals(((MethodInsnNode) insn).owner)
                        && POPULATE_DESC.equals(((MethodInsnNode) insn).desc)
                        && ("populate".equals(((MethodInsnNode) insn).name)
                        || "func_185931_b".equals(((MethodInsnNode) insn).name))) {
                    method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                    method.instructions.set(insn,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "populate", GUARD_POPULATE_DESC, false));
                    count++;
                }
            }
        }
        return count;
    }
}
