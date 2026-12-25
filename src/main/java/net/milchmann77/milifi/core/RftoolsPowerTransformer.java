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
import org.objectweb.asm.tree.FieldInsnNode;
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
 * RFTools-Dimensionen im RF-Betrieb (compat/cubic/RftoolsEnergy): Ohne Abrechnung
 * fragen die Haken nur nach und RFTools Dimensions arbeitet wie immer.
 * <ul>
 * <li>DimensionTickEvent.handlePower: ganz vorn "if (RftoolsEnergy.noUpkeep()) return
 * RftoolsEnergy.fullPower();" - kein Unterhalt, keine Folgen wenig Energie, die Effekte
 * der Dimension wie bei vollem Speicher.</li>
 * <li>DimensionStorage.setEnergyLevel: der neue Stand, mit dem RFTools entscheidet, ob
 * die Dimension bei 0 RF einfriert, geht durch RftoolsEnergy.effective (Auftauen
 * bleibt).</li>
 * <li>ForgeEventHandlers.onEntitySpawnEvent (keine Mobs ohne Energie),
 * GenericWorldProvider.getRespawnDimension (Wiedereinstieg woanders unter 1000 RF) und
 * calculatePowerBlackout (dunkler Himmel): der gelesene Stand geht durch
 * RftoolsEnergy.effective.</li>
 * <li>DimensionBuilderTileEntity.maintainDimensionTick: die Obergrenze des Speichers
 * (PowerConfiguration.MAX_DIMENSION_POWER) geht durch RftoolsEnergy.capacity.</li>
 * <li>RfToolsDimensionManager.touchSpawnChunk: was beim Anlegen am Spawn entsteht
 * (Plattform mit Materieempfaenger), ist kostenlose Erstausstattung
 * (CubeBilling.starterBegin/starterEnd).</li>
 * </ul>
 * Bis auf den einen Sprung in handlePower (mit eigenem Frame) nur Stapel-Umbauten.
 * Findet sich eine Stelle nicht genau einmal oder ist die Klasse schon angepasst, bleibt
 * sie, wie sie ist (Log).
 */
public class RftoolsPowerTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TICK_EVENT = "mcjty.rftoolsdim.dimensions.DimensionTickEvent";
    static final String STORAGE = "mcjty.rftoolsdim.dimensions.DimensionStorage";
    static final String EVENTS = "mcjty.rftoolsdim.ForgeEventHandlers";
    static final String PROVIDER = "mcjty.rftoolsdim.dimensions.world.GenericWorldProvider";
    static final String BUILDER = "mcjty.rftoolsdim.blocks.builder.DimensionBuilderTileEntity";
    static final String MANAGER = "mcjty.rftoolsdim.dimensions.RfToolsDimensionManager";

    static final String STORAGE_INTERNAL = "mcjty/rftoolsdim/dimensions/DimensionStorage";
    static final String MANAGER_INTERNAL = "mcjty/rftoolsdim/dimensions/RfToolsDimensionManager";
    static final String POWER_CONFIG = "mcjty/rftoolsdim/config/PowerConfiguration";
    static final String HANDLE_POWER_DESC = "(ZL" + STORAGE_INTERNAL + ";Ljava/util/Map$Entry;Ljava/lang/Integer;"
            + "Lmcjty/rftoolsdim/dimensions/DimensionInformation;)J";
    static final String SPAWN_DESC = "(Lnet/minecraftforge/event/entity/living/LivingSpawnEvent$CheckSpawn;)V";

    static final String ENERGY = "net/milchmann77/milifi/compat/cubic/RftoolsEnergy";
    static final String BILLING = "net/milchmann77/milifi/compat/cubic/CubeBilling";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        try {
            if (TICK_EVENT.equals(transformedName)) {
                return done(transformedName, basicClass, patchTickEvent(basicClass),
                        "kein Unterhalt, keine Folgen wenig Energie");
            }
            if (STORAGE.equals(transformedName)) {
                return done(transformedName, basicClass, patchStorage(basicClass), "kein Einfrieren bei 0 RF");
            }
            if (EVENTS.equals(transformedName)) {
                return done(transformedName, basicClass, patchEvents(basicClass), "Mobs auch bei 0 RF");
            }
            if (PROVIDER.equals(transformedName)) {
                return done(transformedName, basicClass, patchProvider(basicClass),
                        "kein dunkler Himmel, Wiedereinstieg wie bei vollem Speicher");
            }
            if (BUILDER.equals(transformedName)) {
                return done(transformedName, basicClass, patchBuilder(basicClass), "Speicher ohne Obergrenze");
            }
            if (MANAGER.equals(transformedName)) {
                return done(transformedName, basicClass, patchManager(basicClass),
                        "Spawn-Plattform neuer Dimensionen kostenlos");
            }
        } catch (RuntimeException e) {
            LOG.error("RFTools Dimensions: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    private static byte[] done(String transformedName, byte[] basicClass, byte[] patched, String what) {
        if (patched != null) {
            LOG.info("RFTools Dimensions: {} - im RF-Betrieb eigener Dimensionen {}.",
                    transformedName.substring(transformedName.lastIndexOf('.') + 1), what);
            return patched;
        }
        LOG.warn("RFTools Dimensions: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        return basicClass;
    }

    /** handlePower: vorn "if (noUpkeep()) return fullPower();". */
    static byte[] patchTickEvent(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode method = method(node, "handlePower", HANDLE_POWER_DESC);
        if (method == null || startsWithFrame(method)) {
            return null;
        }
        LabelNode go = new LabelNode();
        InsnList hook = new InsnList();
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ENERGY, "noUpkeep", "()Z", false));
        hook.add(new JumpInsnNode(Opcodes.IFEQ, go));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ENERGY, "fullPower", "()J", false));
        hook.add(new InsnNode(Opcodes.LRETURN));
        hook.add(go);
        hook.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(hook);
        return write(node);
    }

    /** setEnergyLevel: LLOAD 2 vor "== 0 -> freezeDimension" durch effective(J)J. */
    static byte[] patchStorage(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode method = method(node, "setEnergyLevel", "(IJ)V");
        if (method == null) {
            return null;
        }
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.LLOAD || ((VarInsnNode) insn).var != 2) {
                continue;
            }
            AbstractInsnNode zero = next(insn.getNext());
            AbstractInsnNode cmp = zero == null ? null : next(zero.getNext());
            AbstractInsnNode jump = cmp == null ? null : next(cmp.getNext());
            AbstractInsnNode world = jump == null ? null : next(jump.getNext());
            AbstractInsnNode freeze = world == null ? null : next(world.getNext());
            if (zero != null && zero.getOpcode() == Opcodes.LCONST_0 && cmp.getOpcode() == Opcodes.LCMP
                    && jump.getOpcode() == Opcodes.IFNE && world.getOpcode() == Opcodes.ALOAD
                    && freeze.getOpcode() == Opcodes.INVOKESTATIC
                    && MANAGER_INTERNAL.equals(((MethodInsnNode) freeze).owner)
                    && "freezeDimension".equals(((MethodInsnNode) freeze).name)) {
                found.add(insn);
            }
        }
        if (found.size() != 1) {
            return null;
        }
        method.instructions.insert(found.get(0), effective());
        return write(node);
    }

    /** onEntitySpawnEvent: der gelesene Stand durch effective(J)J. */
    static byte[] patchEvents(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode method = method(node, "onEntitySpawnEvent", SPAWN_DESC);
        return method != null && filterLevel(method) ? write(node) : null;
    }

    /** getRespawnDimension und calculatePowerBlackout: der gelesene Stand durch effective(J)J. */
    static byte[] patchProvider(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode respawn = method(node, "getRespawnDimension", "(Lnet/minecraft/entity/player/EntityPlayerMP;)I");
        MethodNode blackout = method(node, "calculatePowerBlackout", "(I)F");
        boolean a = respawn != null && filterLevel(respawn);
        boolean b = blackout != null && filterLevel(blackout);
        if (!a) {
            LOG.warn("RFTools Dimensions: GenericWorldProvider.getRespawnDimension liest den Stand nicht genau"
                    + " einmal.");
        }
        if (!b) {
            LOG.warn("RFTools Dimensions: GenericWorldProvider.calculatePowerBlackout liest den Stand nicht genau"
                    + " einmal.");
        }
        return a || b ? write(node) : null;
    }

    /** maintainDimensionTick: GETSTATIC MAX_DIMENSION_POWER, I2L - danach capacity(J)J. */
    static byte[] patchBuilder(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode method = method(node, "maintainDimensionTick", "(Lnet/minecraft/nbt/NBTTagCompound;)V");
        if (method == null) {
            return null;
        }
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.GETSTATIC && POWER_CONFIG.equals(((FieldInsnNode) insn).owner)
                    && "MAX_DIMENSION_POWER".equals(((FieldInsnNode) insn).name)) {
                AbstractInsnNode widen = next(insn.getNext());
                if (widen != null && widen.getOpcode() == Opcodes.I2L) {
                    found.add(widen);
                }
            }
        }
        if (found.size() != 1) {
            return null;
        }
        method.instructions.insert(found.get(0),
                new MethodInsnNode(Opcodes.INVOKESTATIC, ENERGY, "capacity", "(J)J", false));
        return write(node);
    }

    /** touchSpawnChunk: vorn starterBegin(Dimension), vor jedem RETURN starterEnd(). */
    static byte[] patchManager(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (touched(node)) {
            return null;
        }
        MethodNode method = method(node, "touchSpawnChunk", "(Lnet/minecraft/world/World;I)V");
        if (method == null) {
            return null;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                returns.add(insn);
            }
        }
        if (returns.isEmpty()) {
            return null;
        }
        for (AbstractInsnNode ret : returns) {
            method.instructions.insertBefore(ret,
                    new MethodInsnNode(Opcodes.INVOKESTATIC, BILLING, "starterEnd", "()V", false));
        }
        InsnList begin = new InsnList();
        begin.add(new VarInsnNode(Opcodes.ILOAD, 2));
        begin.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BILLING, "starterBegin", "(I)V", false));
        method.instructions.insert(begin);
        return write(node);
    }

    // ------------------------------------------------------------------

    /** Hinter dem einen DimensionStorage.getEnergyLevel(I)J der Methode: effective(J)J. */
    private static boolean filterLevel(MethodNode method) {
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && STORAGE_INTERNAL.equals(((MethodInsnNode) insn).owner)
                    && "getEnergyLevel".equals(((MethodInsnNode) insn).name)
                    && "(I)J".equals(((MethodInsnNode) insn).desc)) {
                found.add(insn);
            }
        }
        if (found.size() != 1) {
            return false;
        }
        method.instructions.insert(found.get(0), effective());
        return true;
    }

    private static MethodInsnNode effective() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, ENERGY, "effective", "(J)J", false);
    }

    /** Ruft die Klasse schon RftoolsEnergy oder CubeBilling auf (zweimal angepasst)? */
    private static boolean touched(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && (ENERGY.equals(((MethodInsnNode) insn).owner)
                        || BILLING.equals(((MethodInsnNode) insn).owner))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Steht schon vor der ersten echten Anweisung ein Frame (Sprungziel am Anfang)? */
    private static boolean startsWithFrame(MethodNode method) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null && insn.getOpcode() < 0;
                insn = insn.getNext()) {
            if (insn instanceof FrameNode) {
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

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getNext();
        }
        return insn;
    }

    /** Frames bringt der eine neue Sprung selbst mit; sonst aendert sich nur die Stapelhoehe. */
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
