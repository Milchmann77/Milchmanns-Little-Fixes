package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;

/**
 * Das Ende mit den Ringen der neueren Versionen (util/EndRings) und, in einer Cubic-Chunks-Welt, als Planet mit Ringen
 * (compat/cubic/EndPlanetGenerator), auf dem oben der Drachenkampf stattfindet (util/EndShift):
 *
 *   ChunkGeneratorEnd.getIslandHeightValue(int, int, int, int) (SRG func_185960_a): Die erste Wurzel
 *     (MathHelper.sqrt, SRG func_76129_c) - der Abstand zur Hauptinsel - kommt aus EndRings.mainIslandDistance, mit
 *     dem int-Ueberlauf von 1.14 bis 26.2.
 *
 * Nur mit Cubic Chunks - ohne gibt es keinen Planeten:
 *   WorldProviderEnd bekommt createCubeGenerator(): Generator von Cubic Chunks holen (super) und durch
 *     EndPlanetGenerator.wrap reichen. getSpawnCoordinate (func_177496_h) geht durch EndShift.spawn.
 *   DragonFightManager: EntitySelectors.withinRange (func_188443_a) im statischen Initialisierer wird
 *     EndShift.fightRange; in createNewDragon (func_192445_m) die 128, in spawnNewGateway (func_186097_l) die 75 und
 *     jeder Kasten aus EndSpike.getTopBoundingBox (func_186153_f) laufen durch EndShift.
 *   DragonSpawnManager$1 bis $5, process (func_186079_a): jedes BlockPos(0, 128, 0) und jedes EndSpike.getHeight
 *     (func_186149_d).
 *   WorldGenSpikes.generate (func_180709_b): jedes EndSpike.getHeight, die Untergrenze 0 und die 65, ueber der die Saeule
 *     freiraeumt.
 *   BiomeEndDecorator.genDecorations (func_150513_a): hinter EndSpike.doesStartInChunk (func_186154_a) kommt
 *     EndShift.decorate - auf dem Planeten stellt EndPlanetGenerator die Saeulen auf, nicht das Bevoelkern von Y=0 bis 255.
 *   PhaseTakeoff, PhaseLandingApproach: die 105.0, nach der der Drache seinen Wegpunkt waehlt.
 *   TileEntityEndGateway.findHighestBlock (func_184308_a): die 255, ab der abwaerts gesucht wird; findExitPortal
 *     (func_184311_k): die 1024, so weit draussen der Austritt liegt (EndShift.exitDistance).
 *   DragonFightManager.findExitPortal: BlockPattern.match (func_177681_a) wird EndShift.match.
 *   DragonFightManager, EntityDragon, PhaseHoldingPattern, PhaseLanding, PhaseLandingApproach, PhaseTakeoff, PhaseDying:
 *     hinter jedes World.getTopSolidOrLiquidBlock (func_175672_r) und World.getHeight(BlockPos) (func_175645_m) kommt
 *     EndShift.top - auch hinter den Ersatz, den Cubic Chunks dafuer einsetzt (MixinCubicEndWorkaround).
 *   Cubic Chunks' CommonEventHandler.onWorldAttachCapabilities: jedes Lesen von minHeight und maxHeight aus
 *     WorldSavedCubicChunksData laeuft durch EndShift.minHeight/maxHeight - die Hoehe, die das Ende bekommt.
 *
 * Jede Klasse wird ganz oder gar nicht angepasst: Sieht sie anders aus als erwartet, bleibt sie, wie sie ist.
 */
public class EndTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String GENERATOR = "net.minecraft.world.gen.ChunkGeneratorEnd";
    static final String ISLAND_DESC = "(IIII)F";
    static final String MATH = "net/minecraft/util/math/MathHelper";
    static final String SQRT_DESC = "(F)F";
    static final String RINGS = "net/milchmann77/milifi/util/EndRings";
    static final String DISTANCE_DESC = "(FIIII)F";

    static final String PROVIDER = "net.minecraft.world.WorldProviderEnd";
    static final String CUBIC_PROVIDER = "io/github/opencubicchunks/cubicchunks/core/world/provider/ICubicWorldProvider.class";
    static final String CUBE_GENERATOR = "Lio/github/opencubicchunks/cubicchunks/api/worldgen/ICubeGenerator;";
    static final String PLANET = "net/milchmann77/milifi/compat/cubic/EndPlanetGenerator";
    static final String WRAP_DESC = "(Lnet/minecraft/world/WorldProvider;" + CUBE_GENERATOR + ")" + CUBE_GENERATOR;

    static final String FIGHT = "net.minecraft.world.end.DragonFightManager";
    static final String RESPAWN = "net.minecraft.world.end.DragonSpawnManager$";
    static final String SPIKES = "net.minecraft.world.gen.feature.WorldGenSpikes";
    static final String DECORATOR = "net.minecraft.world.biome.BiomeEndDecorator";
    static final String TAKEOFF = "net.minecraft.entity.boss.dragon.phase.PhaseTakeoff";
    static final String APPROACH = "net.minecraft.entity.boss.dragon.phase.PhaseLandingApproach";
    static final String GATEWAY = "net.minecraft.tileentity.TileEntityEndGateway";
    static final String DRAGON = "net.minecraft.entity.boss.EntityDragon";
    static final String PHASES = "net.minecraft.entity.boss.dragon.phase.";
    static final String CUBIC_EVENTS = "io.github.opencubicchunks.cubicchunks.core.CommonEventHandler";
    static final String SAVED_DATA = "io/github/opencubicchunks/cubicchunks/core/world/WorldSavedCubicChunksData";

    static final String SHIFT = "net/milchmann77/milifi/util/EndShift";
    static final String WORLD = "Lnet/minecraft/world/World;";
    static final String POS = "net/minecraft/util/math/BlockPos";
    static final String BOX = "Lnet/minecraft/util/math/AxisAlignedBB;";
    static final String SPIKE = "net/minecraft/world/gen/feature/WorldGenSpikes$EndSpike";
    static final String Y_INT = "(I" + WORLD + ")I";
    static final String Y_DOUBLE = "(D" + WORLD + ")D";
    static final String Y_ENTITY = "(DLnet/minecraft/entity/Entity;)D";
    static final String BOX_DESC = "(" + BOX + WORLD + ")" + BOX;
    static final String RANGE_DESC = "(DDDD)Lcom/google/common/base/Predicate;";
    static final String SPAWN_DESC = "(L" + POS + ";" + WORLD + ")L" + POS + ";";
    static final String SCAN_DESC = "(I" + WORLD + "L" + POS + ";)I";
    static final String PROCESS_DESC = "(Lnet/minecraft/world/WorldServer;Lnet/minecraft/world/end/DragonFightManager;"
            + "Ljava/util/List;IL" + POS + ";)V";
    static final String GENERATE_DESC = "(" + WORLD + "Ljava/util/Random;L" + POS + ";)Z";
    static final String DECORATE_DESC = "(Lnet/minecraft/world/biome/Biome;" + WORLD + "Ljava/util/Random;)V";
    static final String STARTS_DESC = "(L" + POS + ";)Z";
    static final String HIGHEST_DESC = "(" + WORLD + "L" + POS + ";IZ)L" + POS + ";";
    static final String LOOKUP_DESC = "(L" + POS + ";)L" + POS + ";";
    static final String TOP_WORLD = "(L" + POS + ";" + WORLD + ")L" + POS + ";";
    static final String TOP_ENTITY = "(L" + POS + ";Lnet/minecraft/entity/Entity;)L" + POS + ";";
    static final String EVENT = "Lnet/minecraftforge/event/AttachCapabilitiesEvent;";
    static final String HEIGHT_DESC = "(I" + EVENT + ")I";
    static final String PATTERN = "net/minecraft/block/state/pattern/BlockPattern";
    static final String HELPER = "L" + PATTERN + "$PatternHelper;";
    static final String MATCH_DESC = "(" + WORLD + "L" + POS + ";)" + HELPER;
    static final String MATCH_HOOK = "(L" + PATTERN + ";" + WORLD + "L" + POS + ";)" + HELPER;

    private Boolean cubic;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        if (GENERATOR.equals(transformedName)) {
            return this.patch(transformedName, basicClass, Patch.RINGS);
        }
        Patch patch = PROVIDER.equals(transformedName) ? Patch.PROVIDER
                : FIGHT.equals(transformedName) ? Patch.FIGHT
                : transformedName.startsWith(RESPAWN) ? Patch.RESPAWN
                : SPIKES.equals(transformedName) ? Patch.SPIKES
                : DECORATOR.equals(transformedName) ? Patch.DECORATOR
                : TAKEOFF.equals(transformedName) || APPROACH.equals(transformedName) ? Patch.FLIGHT
                : GATEWAY.equals(transformedName) ? Patch.GATEWAY
                : DRAGON.equals(transformedName) ? Patch.DRAGON
                : (PHASES + "PhaseHoldingPattern").equals(transformedName) || (PHASES + "PhaseLanding").equals(transformedName)
                        || (PHASES + "PhaseDying").equals(transformedName) ? Patch.PHASE
                : CUBIC_EVENTS.equals(transformedName) ? Patch.HEIGHT : null;
        if (patch == null) {
            return basicClass;
        }
        if (this.cubic == null) {
            this.cubic = Launch.classLoader.getResource(CUBIC_PROVIDER) != null;
        }
        return this.cubic ? this.patch(transformedName, basicClass, patch) : basicClass;
    }

    private enum Patch {
        RINGS, PROVIDER, FIGHT, RESPAWN, SPIKES, DECORATOR, FLIGHT, GATEWAY, DRAGON, PHASE, HEIGHT
    }

    private byte[] patch(String transformedName, byte[] basicClass, Patch patch) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            boolean done;
            switch (patch) {
                case RINGS: done = rings(node); break;
                case PROVIDER: done = planet(node) && spawn(node); break;
                case FIGHT: done = fight(node) && tops(node, transformedName); break;
                case RESPAWN: done = respawn(node, transformedName); break;
                case SPIKES: done = spikes(node); break;
                case DECORATOR: done = decorator(node); break;
                case FLIGHT: done = flight(node) && tops(node, transformedName); break;
                case DRAGON: case PHASE: done = tops(node, transformedName); break;
                case HEIGHT: done = height(node); break;
                default: done = gateway(node); break;
            }
            if (done) {
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                LOG.info(patch == Patch.RINGS
                        ? "Ende: Ab 370.728 Bloecken wechseln sich Inseln und Leere in Ringen ab, wie in 1.14 bis 26.2 ({})."
                        : "Ende: {} angepasst - in einer Cubic-Chunks-Welt ein Planet mit dem Drachenkampf oben drauf.",
                        transformedName);
                return writer.toByteArray();
            }
            LOG.warn("Ende: {} sieht anders aus als erwartet - bleibt, wie sie ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Ende: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
        }
        return basicClass;
    }

    /** Erste Wurzel in getIslandHeightValue ueber EndRings: die vier Parameter dazulegen, Ziel austauschen. */
    static boolean rings(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!ISLAND_DESC.equals(method.desc) || !named(method, "getIslandHeightValue", "func_185960_a")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (call(insn, Opcodes.INVOKESTATIC, MATH, "sqrt", "func_76129_c", SQRT_DESC)) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    InsnList cells = new InsnList();
                    for (int parameter = 1; parameter <= 4; parameter++) {
                        cells.add(new VarInsnNode(Opcodes.ILOAD, parameter));
                    }
                    method.instructions.insertBefore(call, cells);
                    call.owner = RINGS;
                    call.name = "mainIslandDistance";
                    call.desc = DISTANCE_DESC;
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    /** createCubeGenerator() { return EndPlanetGenerator.wrap(this, super.createCubeGenerator()); } */
    static boolean planet(ClassNode node) {
        for (MethodNode method : node.methods) {
            if ("createCubeGenerator".equals(method.name)) {
                return false;
            }
        }
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "createCubeGenerator", "()" + CUBE_GENERATOR, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, "createCubeGenerator",
                "()" + CUBE_GENERATOR, false));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLANET, "wrap", WRAP_DESC, false));
        method.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(method);
        return true;
    }

    /** getSpawnCoordinate: return EndShift.spawn(new BlockPos(100, 50, 0), this.world); */
    static boolean spawn(ClassNode node) {
        FieldInsnNode world = field(node, WORLD);
        if (world == null) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (!("()L" + POS + ";").equals(method.desc) || !named(method, "getSpawnCoordinate", "func_177496_h")) {
                continue;
            }
            int found = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(insn, shift(self(world), "spawn", SPAWN_DESC));
                    found++;
                }
            }
            return found == 1;
        }
        return false;
    }

    /** DragonFightManager: Mitte des Kampfs, Drache, Gateways und die Kaesten, in denen die Kristalle gezaehlt werden. */
    static boolean fight(ClassNode node) {
        FieldInsnNode world = field(node, "Lnet/minecraft/world/WorldServer;");
        if (world == null) {
            return false;
        }
        int range = 0;
        int dragon = 0;
        int gateway = 0;
        int boxes = 0;
        int matches = 0;
        for (MethodNode method : node.methods) {
            boolean create = named(method, "createNewDragon", "func_192445_m");
            boolean gateways = named(method, "spawnNewGateway", "func_186097_l");
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if ("<clinit>".equals(method.name)
                        && call(insn, Opcodes.INVOKESTATIC, "net/minecraft/util/EntitySelectors", "withinRange",
                        "func_188443_a", RANGE_DESC)) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    call.owner = SHIFT;
                    call.name = "fightRange";
                    range++;
                } else if (create && integer(insn, 128)) {
                    method.instructions.insert(insn, shift(self(world), "y", Y_INT));
                    dragon++;
                } else if (create && number(insn, 128.0D)) {
                    method.instructions.insert(insn, shift(self(world), "y", Y_DOUBLE));
                    dragon++;
                } else if (gateways && integer(insn, 75)) {
                    method.instructions.insert(insn, shift(self(world), "y", Y_INT));
                    gateway++;
                } else if (call(insn, Opcodes.INVOKEVIRTUAL, SPIKE, "getTopBoundingBox", "func_186153_f", "()" + BOX)) {
                    method.instructions.insert(insn, shift(self(world), "box", BOX_DESC));
                    boxes++;
                } else if (call(insn, Opcodes.INVOKEVIRTUAL, PATTERN, "match", "func_177681_a", MATCH_DESC)) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    call.setOpcode(Opcodes.INVOKESTATIC);
                    call.owner = SHIFT;
                    call.name = "match";
                    call.desc = MATCH_HOOK;
                    call.itf = false;
                    matches++;
                }
            }
        }
        return range == 1 && dragon == 2 && gateway == 1 && boxes == 2 && matches == 2;
    }

    /**
     * DragonSpawnManager$1 bis $5 (die Schritte beim Wiederbeleben): BlockPos(0, 128, 0) und die Saeulenhoehen.
     * Die Welt kommt hier nicht aus Local 1: Vanilla ist mit ProGuard vorverifiziert, dessen Stackmap-Frames fuehren
     * nur lebende Locals - in den Schleifen von $3 und $4 ist die Welt tot, ALOAD 1 dort warf einen VerifyError, sobald
     * das Wiederbeleben begann (gefunden 17.12.2026). Am Anfang von process (alle Parameter leben) merkt sich
     * EndShift.respawnWorld die Welt, an den Stellen rechnet EndShift.respawnY mit ihr - nur der Stapel.
     */
    static boolean respawn(ClassNode node, String transformedName) {
        int expected;
        switch (transformedName.substring(RESPAWN.length())) {
            case "1": case "2": expected = 1; break;
            case "3": expected = 5; break;
            case "4": expected = 3; break;
            case "5": expected = 0; break;
            default: return false;
        }
        for (MethodNode method : node.methods) {
            if (!PROCESS_DESC.equals(method.desc) || !named(method, "process", "func_186079_a")) {
                continue;
            }
            int found = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (centre(insn) || call(insn, Opcodes.INVOKEVIRTUAL, SPIKE, "getHeight", "func_186149_d", "()I")) {
                    method.instructions.insert(insn, shift(new InsnList(), "respawnY", "(I)I"));
                    found++;
                }
            }
            if (found > 0) {
                method.instructions.insert(shift(argument(1), "respawnWorld", "(" + WORLD + ")V"));
            }
            return found == expected;
        }
        return false;
    }

    /** WorldGenSpikes.generate: Saeulenhoehe, Untergrenze 0 und die 65, ueber der freigeraeumt wird. */
    static boolean spikes(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!GENERATE_DESC.equals(method.desc) || !named(method, "generate", "func_180709_b")) {
                continue;
            }
            int heights = 0;
            int floor = 0;
            int clear = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (call(insn, Opcodes.INVOKEVIRTUAL, SPIKE, "getHeight", "func_186149_d", "()I")) {
                    method.instructions.insert(insn, shift(argument(1), "y", Y_INT));
                    heights++;
                } else if (insn.getOpcode() == Opcodes.ICONST_0 && floor(insn)) {
                    method.instructions.insert(insn, shift(argument(1), "y", Y_INT));
                    floor++;
                } else if (insn.getOpcode() == Opcodes.BIPUSH && integer(insn, 65)) {
                    method.instructions.insert(insn, shift(argument(1), "y", Y_INT));
                    clear++;
                }
            }
            return heights == 8 && floor == 1 && clear == 1;
        }
        return false;
    }

    /** BiomeEndDecorator.genDecorations: hinter EndSpike.doesStartInChunk EndShift.decorate(..., Welt). */
    static boolean decorator(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!DECORATE_DESC.equals(method.desc) || !named(method, "genDecorations", "func_150513_a")) {
                continue;
            }
            int found = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (call(insn, Opcodes.INVOKEVIRTUAL, SPIKE, "doesStartInChunk", "func_186154_a", STARTS_DESC)) {
                    method.instructions.insert(insn, shift(argument(2), "decorate", "(Z" + WORLD + ")Z"));
                    found++;
                }
            }
            return found == 1;
        }
        return false;
    }

    /** PhaseTakeoff, PhaseLandingApproach: die Hoehe 105, nach der der Drache seinen naechsten Wegpunkt waehlt. */
    static boolean flight(ClassNode node) {
        FieldInsnNode dragon = field(node, "Lnet/minecraft/entity/boss/EntityDragon;");
        if (dragon == null) {
            return false;
        }
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (number(insn, 105.0D)) {
                    method.instructions.insert(insn, shift(self(dragon), "y", Y_ENTITY));
                    found++;
                }
            }
        }
        return found == 1;
    }

    /**
     * TileEntityEndGateway: in findHighestBlock(World, BlockPos, int, boolean) die 255, ab der abwaerts gesucht wird, und
     * in findExitPortal (func_184311_k) die 1024, so weit draussen der Austritt gesucht wird.
     */
    static boolean gateway(ClassNode node) {
        FieldInsnNode world = field(node, WORLD);
        if (world == null) {
            return false;
        }
        int scans = 0;
        int distances = 0;
        for (MethodNode method : node.methods) {
            boolean highest = HIGHEST_DESC.equals(method.desc) && (method.access & Opcodes.ACC_STATIC) != 0
                    && named(method, "findHighestBlock", "func_184308_a");
            boolean exit = "()V".equals(method.desc) && named(method, "findExitPortal", "func_184311_k");
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (highest && integer(insn, 255)) {
                    InsnList shift = new InsnList();
                    shift.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    shift.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    shift.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SHIFT, "scanTop", SCAN_DESC, false));
                    method.instructions.insert(insn, shift);
                    scans++;
                } else if (exit && number(insn, 1024.0D)) {
                    method.instructions.insert(insn, shift(self(world), "exitDistance", Y_DOUBLE));
                    distances++;
                }
            }
        }
        return scans == 1 && distances == 1;
    }

    /**
     * Hinter jede Abfrage des hoechsten Blocks EndShift.top: im Drachenkampf (DragonFightManager, mit seiner Welt), im
     * Drachen (EntityDragon, mit sich selbst) und in seinen Phasen (mit ihrem Drachen).
     */
    static boolean tops(ClassNode node, String transformedName) {
        boolean fight = FIGHT.equals(transformedName);
        boolean dragon = DRAGON.equals(transformedName);
        // DragonFightManager: seine Welt; Phasen: ihr Drache; EntityDragon: er selbst
        FieldInsnNode field = dragon ? null
                : field(node, fight ? "Lnet/minecraft/world/WorldServer;" : "Lnet/minecraft/entity/boss/EntityDragon;");
        if (!dragon && field == null) {
            return false;
        }
        int expected = fight || dragon ? 3 : 1;
        String desc = fight ? TOP_WORLD : TOP_ENTITY;
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (lookup(insn)) {
                    method.instructions.insert(insn, shift(dragon ? argument(0) : self(field), "top", desc));
                    found++;
                }
            }
        }
        return found == expected;
    }

    /** Eine Abfrage des hoechsten Blocks: Vanilla oder der Ersatz, den Cubic Chunks per Mixin dafuer einsetzt. */
    private static boolean lookup(AbstractInsnNode insn) {
        if (!(insn instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && LOOKUP_DESC.equals(call.desc)
                && ("net/minecraft/world/World".equals(call.owner) || "net/minecraft/world/WorldServer".equals(call.owner))) {
            return "getTopSolidOrLiquidBlock".equals(call.name) || "func_175672_r".equals(call.name)
                    || "getHeight".equals(call.name) || "func_175645_m".equals(call.name);
        }
        return call.name.endsWith("getTopSolidOrLiquidBlockRedirect") && call.desc.endsWith(")L" + POS + ";");
    }

    /** Cubic Chunks: minHeight und maxHeight, so wie sie beim Laden einer Welt aus den gespeicherten Daten kommen. */
    static boolean height(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"onWorldAttachCapabilities".equals(method.name) || !("(" + EVENT + ")V").equals(method.desc)) {
                continue;
            }
            int min = 0;
            int max = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.GETFIELD || !SAVED_DATA.equals(((FieldInsnNode) insn).owner)
                        || !"I".equals(((FieldInsnNode) insn).desc)) {
                    continue;
                }
                String name = ((FieldInsnNode) insn).name;
                if ("minHeight".equals(name) || "maxHeight".equals(name)) {
                    method.instructions.insert(insn, shift(argument(1), name, HEIGHT_DESC));
                    if ("minHeight".equals(name)) {
                        min++;
                    } else {
                        max++;
                    }
                }
            }
            return min == 2 && max == 2;
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static boolean named(MethodNode method, String mcp, String srg) {
        return mcp.equals(method.name) || srg.equals(method.name);
    }

    private static boolean call(AbstractInsnNode insn, int opcode, String owner, String mcp, String srg, String desc) {
        if (insn.getOpcode() != opcode) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return owner.equals(call.owner) && desc.equals(call.desc) && (mcp.equals(call.name) || srg.equals(call.name));
    }

    private static boolean integer(AbstractInsnNode insn, int value) {
        if (insn instanceof IntInsnNode && insn.getOpcode() != Opcodes.NEWARRAY) {
            return ((IntInsnNode) insn).operand == value;
        }
        if (insn.getOpcode() >= Opcodes.ICONST_M1 && insn.getOpcode() <= Opcodes.ICONST_5) {
            return insn.getOpcode() - Opcodes.ICONST_0 == value;
        }
        return insn instanceof LdcInsnNode && Integer.valueOf(value).equals(((LdcInsnNode) insn).cst);
    }

    private static boolean number(AbstractInsnNode insn, double value) {
        return insn instanceof LdcInsnNode && Double.valueOf(value).equals(((LdcInsnNode) insn).cst);
    }

    /** Die 128 in new BlockPos(0, 128, 0). */
    private static boolean centre(AbstractInsnNode insn) {
        AbstractInsnNode after = next(insn);
        return integer(insn, 128) && integer(previous(insn), 0) && after != null && integer(after, 0)
                && call(next(after), Opcodes.INVOKESPECIAL, POS, "<init>", "<init>", "(III)V");
    }

    /** Die 0 in new BlockPos(position.getX() - radius, 0, position.getZ() - radius). */
    private static boolean floor(AbstractInsnNode insn) {
        AbstractInsnNode load = next(insn);
        if (load == null || load.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) load).var != 3) {
            return false;
        }
        AbstractInsnNode get = next(load);
        if (get == null || get.getOpcode() != Opcodes.INVOKEVIRTUAL) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) get;
        return "()I".equals(call.desc) && ("getZ".equals(call.name) || "func_177952_p".equals(call.name));
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode next = insn.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode previous = insn.getPrevious();
        while (previous != null && previous.getOpcode() < 0) {
            previous = previous.getPrevious();
        }
        return previous;
    }

    /** Ein vorhandenes GETFIELD dieser Klasse mit diesem Typ, damit Name und Besitzer stimmen (SRG oder MCP). */
    private static FieldInsnNode field(ClassNode node, String desc) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && desc.equals(((FieldInsnNode) insn).desc)
                        && previous(insn) != null && previous(insn).getOpcode() == Opcodes.ALOAD
                        && ((VarInsnNode) previous(insn)).var == 0) {
                    return (FieldInsnNode) insn;
                }
            }
        }
        return null;
    }

    /** this.feld */
    private static InsnList self(FieldInsnNode field) {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, field.owner, field.name, field.desc));
        return list;
    }

    private static InsnList argument(int index) {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, index));
        return list;
    }

    /** Welt (oder Drache) laden und den Haken in EndShift rufen. */
    private static InsnList shift(InsnList load, String name, String desc) {
        load.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SHIFT, name, desc, false));
        return load;
    }
}
