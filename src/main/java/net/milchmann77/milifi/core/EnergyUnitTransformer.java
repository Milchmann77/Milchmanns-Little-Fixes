package net.milchmann77.milifi.core;

import java.util.Arrays;
import java.util.List;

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

/**
 * In Revelation++ ist eine Energieeinheit so viel wert wie jede andere:
 * 1 RF = 1 FE = 1 EU = 1 MJ = 1 J. Mekanism, Galacticraft, Industrial Wires
 * und Energy Converters stellt das Pack per Config darauf ein. Ein paar Mods
 * haben ihr Verhaeltnis aber fest im Code - meist 1 EU = 4 RF und
 * 1 MJ = 10 RF. Zusammen mit den 1:1-Wandlern entstuende Energie aus dem
 * Nichts, etwa so:
 *
 *   Flux Point -> Mekanism-Kabel (1 RF = 1 EU) -> MFE -> Flux Plug (1 EU = 4 RF) -> ...
 *
 * Dieser Transformer setzt in genau diesen Mods die festen Faktoren auf 1:1:
 *
 *   Flux Networks          EU rein und raus, dazu die EU-Anzeige
 *   Forestry               Elektrischer Motor: so viel RF heraus, wie EU hinein
 *   QuarryPlus             EU und BuildCraft-MJ zaehlen so viel wie RF
 *   Binnie (Extra Bees/Trees, Genetics)
 *                          EU und BuildCraft-MJ zaehlen so viel wie RF
 *
 * Die interne Einheit der Mods bleibt, was sie ist (bei QuarryPlus heisst sie
 * weiterhin MJ und ist 10 RF wert) - es aendert sich nur, was EU und
 * BuildCraft-MJ beim Hineinfliessen wert sind. Die Kosten in RF bleiben also
 * ueberall gleich.
 *
 * Jede Klasse wird ganz oder gar nicht angepasst: Findet der Transformer nicht
 * genau die erwarteten Stellen (etwa nach einem Update der Mod), bleibt die
 * Klasse unveraendert und im Log steht eine Warnung.
 */
public class EnergyUnitTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String FLUX_TILE = "sonar.fluxnetworks.common.tileentity.energy.TileIC2Energy";
    static final String FLUX_HANDLER = "sonar.fluxnetworks.common.integration.energy.IC2EnergyHandler";
    static final String FLUX_UTILS = "sonar.fluxnetworks.common.core.FluxUtils";
    static final String FORESTRY_ENGINE = "forestry.energy.tiles.TileEngineElectric";
    static final String QUARRY_TILE = "com.yogpc.qp.tile.APowerTile";
    static final String QUARRY_MJ = "com.yogpc.qp.tile.MjReceiver";
    static final String BINNIE_POWER = "binnie.core.machines.power.PowerSystem";
    static final String BINNIE_MJ = "binnie.core.util.MjHelper";

    /** Alle Klassen, die dieser Transformer anfasst. */
    static final List<String> TARGETS = Arrays.asList(FLUX_TILE, FLUX_HANDLER, FLUX_UTILS,
            FORESTRY_ENGINE, QUARRY_TILE, QUARRY_MJ, BINNIE_POWER, BINNIE_MJ);

    private static final String FACING = "Lnet/minecraft/util/EnumFacing;";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String TILE = "Lnet/minecraft/tileentity/TileEntity;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGETS.contains(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(transformedName, basicClass);
            if (patched != null) {
                LOG.info("Energie 1:1: " + describe(transformedName));
                return patched;
            }
            LOG.warn("Energie 1:1: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist. "
                    + "Dort gilt weiter das alte Verhaeltnis (meist 1 EU = 4 RF, 1 MJ = 10 RF).");
        } catch (RuntimeException e) {
            LOG.error("Energie 1:1: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static String describe(String target) {
        if (FLUX_TILE.equals(target)) {
            return "Flux Plugs nehmen 1 EU als 1 RF an (statt 4 RF).";
        }
        if (FLUX_HANDLER.equals(target)) {
            return "Flux Points geben 1 RF als 1 EU ab (statt 4 RF fuer 1 EU).";
        }
        if (FLUX_UTILS.equals(target)) {
            return "Flux Networks zeigt EU so an, wie es sie umrechnet.";
        }
        if (FORESTRY_ENGINE.equals(target)) {
            return "Der elektrische Motor von Forestry macht aus 1 EU 1 RF (statt 4 RF).";
        }
        if (QUARRY_TILE.equals(target)) {
            return "QuarryPlus rechnet 1 EU wie 1 RF (statt 4 RF).";
        }
        if (QUARRY_MJ.equals(target)) {
            return "QuarryPlus rechnet 1 BuildCraft-MJ wie 1 RF (statt 10 RF).";
        }
        if (BINNIE_POWER.equals(target)) {
            return "Binnies Maschinen rechnen 1 EU wie 1 RF (statt 4 RF).";
        }
        return "Binnies Maschinen rechnen 1 BuildCraft-MJ wie 1 RF (statt 10 RF).";
    }

    /** Die angepasste Klasse - oder null, wenn nicht alle erwarteten Stellen da sind. */
    static byte[] patch(String target, byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok;
        if (FLUX_TILE.equals(target)) {
            ok = patchFluxTile(node);
        } else if (FLUX_HANDLER.equals(target)) {
            ok = patchFluxHandler(node);
        } else if (FLUX_UTILS.equals(target)) {
            ok = patchFluxUtils(node);
        } else if (FORESTRY_ENGINE.equals(target)) {
            ok = patchForestryEngine(node);
        } else if (QUARRY_TILE.equals(target)) {
            ok = patchQuarryTile(node);
        } else if (QUARRY_MJ.equals(target)) {
            ok = patchQuarryMj(node);
        } else if (BINNIE_POWER.equals(target)) {
            ok = patchBinniePower(node);
        } else if (BINNIE_MJ.equals(target)) {
            ok = patchBinnieMj(node);
        } else {
            ok = false;
        }
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    // ------------------------------------------------------------------
    // Flux Networks 4.1: 1 EU = 4 FE, als "* 4", "/ 4.0", ">> 2" und "<< 2"

    /** Flux Plug als IC2-Senke: amount * 4L und / 4.0 werden zu * 1L und / 1.0. */
    static boolean patchFluxTile(ClassNode node) {
        MethodNode inject = find(node, "injectEnergy", "(" + FACING + "DD)D");
        if (inject == null) {
            return false;
        }
        return replaceLdc(inject, 4L, Opcodes.LMUL, new InsnNode(Opcodes.LCONST_1), 1)
                & replaceLdc(inject, 4.0, Opcodes.DDIV, new InsnNode(Opcodes.DCONST_1), 1);
    }

    /** Flux Point an IC2-Maschinen und -Items: ">> 2" und "<< 2" werden zu ">> 0" und "<< 0". */
    static boolean patchFluxHandler(ClassNode node) {
        MethodNode toTile = find(node, "addEnergy", "(J" + TILE + FACING + "Z)J");
        MethodNode toItem = find(node, "addEnergy", "(J" + STACK + "Z)J");
        MethodNode fromItem = find(node, "removeEnergy", "(J" + STACK + ")J");
        if (toTile == null || toItem == null || fromItem == null) {
            return false;
        }
        return replaceShiftByTwo(toTile, 7) & replaceShiftByTwo(toItem, 2) & replaceShiftByTwo(fromItem, 2);
    }

    /** Die Anzeige in EU teilt durch 4 - jetzt durch 1. */
    static boolean patchFluxUtils(ClassNode node) {
        MethodNode format = find(node, "format",
                "(JLsonar/fluxnetworks/common/core/FluxUtils$TypeNumberFormat;"
                        + "Lsonar/fluxnetworks/api/utils/EnergyType;Z)Ljava/lang/String;");
        return format != null && replaceLdc(format, 4L, Opcodes.LDIV, new InsnNode(Opcodes.LCONST_1), 1);
    }

    // ------------------------------------------------------------------
    // Forestry 5.8: Elektrischer Motor, 5 EU ergeben 20 RF (mit Schaltkreisen bis 1:5)

    /** In burn() liefert der Motor euForCycle RF statt rfPerCycle RF. */
    static boolean patchForestryEngine(ClassNode node) {
        MethodNode burn = find(node, "burn", "()V");
        if (burn == null) {
            return false;
        }
        String owner = "forestry/energy/tiles/TileEngineElectric$EuConfig";
        int found = 0;
        for (AbstractInsnNode n = burn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.GETFIELD) {
                FieldInsnNode f = (FieldInsnNode) n;
                if (owner.equals(f.owner) && "rfPerCycle".equals(f.name) && "I".equals(f.desc)) {
                    found++;
                }
            }
        }
        if (found != 2) {
            return false;
        }
        for (AbstractInsnNode n = burn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.GETFIELD) {
                FieldInsnNode f = (FieldInsnNode) n;
                if (owner.equals(f.owner) && "rfPerCycle".equals(f.name)) {
                    f.name = "euForCycle";
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // QuarryPlus 12.5: intern Mikro-MJ; 1 RF = 100000, 1 EU = 400000, 1 BuildCraft-MJ = 1000000

    /** 1 EU zaehlt jetzt 100000 Mikro-MJ, so viel wie 1 RF. */
    static boolean patchQuarryTile(ClassNode node) {
        MethodNode inject = find(node, "injectEnergy", "(" + FACING + "DD)D");
        MethodNode demanded = find(node, "getDemandedEnergy", "()D");
        if (inject == null || demanded == null) {
            return false;
        }
        return replaceLdc(inject, 400000.0, Opcodes.DMUL, new LdcInsnNode(100000.0), 1)
                & replaceLdc(demanded, 400000.0, Opcodes.DDIV, new LdcInsnNode(100000.0), 1);
    }

    /**
     * BuildCraft-MJ: Von dem, was hereinkommt, zaehlt ein Zehntel; der Bedarf
     * wird zehnmal so gross gemeldet. Aus
     *   return microJoules - tile.getEnergy(microJoules, !simulate);
     * wird
     *   return microJoules - tile.getEnergy(microJoules / 10, !simulate) * 10;
     */
    static boolean patchQuarryMj(ClassNode node) {
        MethodNode receive = find(node, "receivePower", "(JZ)J");
        MethodNode requested = find(node, "getPowerRequested", "()J");
        if (receive == null || requested == null) {
            return false;
        }
        String tileOwner = "com/yogpc/qp/tile/APowerTile";
        AbstractInsnNode amount = null;
        AbstractInsnNode call = null;
        int amounts = 0;
        int calls = 0;
        for (AbstractInsnNode n = receive.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.LLOAD && ((VarInsnNode) n).var == 1) {
                AbstractInsnNode before = previous(n);
                // Steht dahinter schon "/ 10", ist die Klasse bereits angepasst.
                if (before != null && before.getOpcode() == Opcodes.GETFIELD
                        && "tile".equals(((FieldInsnNode) before).name) && !isLdc(next(n), 10L)) {
                    amount = n;
                    amounts++;
                }
            } else if (n.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (tileOwner.equals(m.owner) && "getEnergy".equals(m.name) && "(JZ)J".equals(m.desc)) {
                    call = n;
                    calls++;
                }
            }
        }
        AbstractInsnNode back = null;
        int returns = 0;
        for (AbstractInsnNode n = requested.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.LRETURN) {
                back = n;
                returns++;
            }
        }
        if (amounts != 1 || calls != 1 || returns != 1) {
            return false;
        }
        receive.instructions.insert(amount, times(Opcodes.LDIV));
        receive.instructions.insert(call, times(Opcodes.LMUL));
        receive.maxStack += 2;
        requested.instructions.insertBefore(back, times(Opcodes.LMUL));
        requested.maxStack += 2;
        return true;
    }

    private static InsnList times(int opcode) {
        InsnList list = new InsnList();
        list.add(new LdcInsnNode(10L));
        list.add(new InsnNode(opcode));
        return list;
    }

    // ------------------------------------------------------------------
    // Binnie 2.5: intern 10 Einheiten je RF, 40 je EU, BuildCraft-MJ ueber MjHelper (1 MJ = 10 RF)

    /** EU zaehlt 10 statt 40 Einheiten, die MJ-Anzeige 10 statt 100 - wie RF. */
    static boolean patchBinniePower(ClassNode node) {
        MethodNode clinit = find(node, "<clinit>", "()V");
        return clinit != null
                && replaceLdc(clinit, 40.0, Opcodes.INVOKESPECIAL, new LdcInsnNode(10.0), 1)
                & replaceLdc(clinit, 100.0, Opcodes.INVOKESPECIAL, new LdcInsnNode(10.0), 1);
    }

    /** rfToMj teilt und mjToRf malt mit 1 statt mit 10. */
    static boolean patchBinnieMj(ClassNode node) {
        MethodNode rfToMj = find(node, "rfToMj", "(I)I");
        MethodNode mjToRf = find(node, "mjToRf", "(I)I");
        if (rfToMj == null || mjToRf == null) {
            return false;
        }
        return replaceTen(rfToMj, Opcodes.IDIV) & replaceTen(mjToRf, Opcodes.IMUL);
    }

    // ------------------------------------------------------------------
    // Werkzeuge

    static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) {
                return m;
            }
        }
        return null;
    }

    /**
     * Ersetzt jede Konstante {@code value}, auf die direkt {@code nextOpcode}
     * folgt - aber nur, wenn es genau {@code expected} Stellen sind.
     */
    static boolean replaceLdc(MethodNode m, Object value, int nextOpcode, AbstractInsnNode replacement,
            int expected) {
        int found = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (isLdc(n, value) && opcode(next(n)) == nextOpcode) {
                found++;
            }
        }
        if (found != expected) {
            return false;
        }
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (isLdc(n, value) && opcode(next(n)) == nextOpcode) {
                AbstractInsnNode copy = replacement.clone(null);
                m.instructions.set(n, copy);
                n = copy;
            }
        }
        return true;
    }

    /** ICONST_2 vor einer Verschiebung (>> 2, << 2) wird ICONST_0. */
    static boolean replaceShiftByTwo(MethodNode m, int expected) {
        int found = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ICONST_2 && isShift(opcode(next(n)))) {
                found++;
            }
        }
        if (found != expected) {
            return false;
        }
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ICONST_2 && isShift(opcode(next(n)))) {
                InsnNode zero = new InsnNode(Opcodes.ICONST_0);
                m.instructions.set(n, zero);
                n = zero;
            }
        }
        return true;
    }

    /** BIPUSH 10 vor {@code nextOpcode} wird ICONST_1 - genau einmal. */
    static boolean replaceTen(MethodNode m, int nextOpcode) {
        AbstractInsnNode hit = null;
        int found = 0;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) n).operand == 10
                    && opcode(next(n)) == nextOpcode) {
                hit = n;
                found++;
            }
        }
        if (found != 1) {
            return false;
        }
        m.instructions.set(hit, new InsnNode(Opcodes.ICONST_1));
        return true;
    }

    private static boolean isLdc(AbstractInsnNode n, Object value) {
        return n instanceof LdcInsnNode && value.equals(((LdcInsnNode) n).cst);
    }

    private static boolean isShift(int opcode) {
        return opcode == Opcodes.LSHR || opcode == Opcodes.LSHL || opcode == Opcodes.LUSHR;
    }

    private static int opcode(AbstractInsnNode n) {
        return n == null ? -1 : n.getOpcode();
    }

    /** Die naechste echte Anweisung (Labels, Zeilennummern und Frames zaehlen nicht). */
    private static AbstractInsnNode next(AbstractInsnNode n) {
        AbstractInsnNode x = n.getNext();
        while (x != null && x.getOpcode() < 0) {
            x = x.getNext();
        }
        return x;
    }

    /** Die vorige echte Anweisung. */
    private static AbstractInsnNode previous(AbstractInsnNode n) {
        AbstractInsnNode x = n.getPrevious();
        while (x != null && x.getOpcode() < 0) {
            x = x.getPrevious();
        }
        return x;
    }
}
