package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * ForgeEssentials: Grundstuecke ab 2,1 km3 kosten ihren richtigen Preis statt nichts - siehe
 * compat/PlotSize.
 * <ul>
 * <li>Plot.getAccountedSize(WorldArea) - daraus entstehen Kaufpreis, Erstattung und belegte
 * Groesse - bekommt einen neuen Rumpf:
 * <pre>
 *   return PlotSize.blocks(area.getLowPoint().getX(), ... , area.getHighPoint().getZ(),
 *           isColumnMode(area.getDimension()));
 * </pre></li>
 * <li>CommandPlot.checkLimits(CommandParserArgs, WorldArea) - die Obergrenze je Spieler:
 * <pre>
 *   usedSize + plotSize > limitSize      wird zu
 *   PlotSize.plus(usedSize, Plot.getAccountedSize(newArea)) > PlotSize.limit(limitSize)
 * </pre></li>
 * </ul>
 * Keine neuen Spruenge, die Frames bleiben. Sieht eine der beiden Klassen anders aus als
 * erwartet, bleibt sie, wie sie ist (Log).
 */
public class PlotSizeTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String PLOT_CLASS = "com.forgeessentials.economy.plots.Plot";
    static final String COMMAND_CLASS = "com.forgeessentials.economy.plots.command.CommandPlot";
    static final String PLOT = "com/forgeessentials/economy/plots/Plot";
    static final String AREA = "com/forgeessentials/commons/selections/WorldArea";
    static final String POINT = "com/forgeessentials/commons/selections/Point";
    static final String SIZE_DESC = "(L" + AREA + ";)J";
    static final String LIMITS_DESC = "(Lcom/forgeessentials/util/CommandParserArgs;L" + AREA + ";)V";
    static final String HOOK = "net/milchmann77/milifi/compat/PlotSize";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        boolean plot = PLOT_CLASS.equals(transformedName);
        if (!plot && !COMMAND_CLASS.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = plot ? patchPlot(basicClass) : patchCommand(basicClass);
            if (patched != null) {
                LOG.info(plot
                        ? "ForgeEssentials: Grundstuecke ab 2,1 km3 kosten ihren richtigen Preis - ihre Groesse laeuft"
                                + " nicht mehr ueber."
                        : "ForgeEssentials: die Obergrenze je Spieler rechnet mit der richtigen Groesse der"
                                + " Grundstuecke.");
                return patched;
            }
            LOG.warn("ForgeEssentials: {} sieht anders aus als erwartet - bleibt, wie es ist. Riesige Grundstuecke"
                    + " koennen dort umsonst sein.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("ForgeEssentials: {} liess sich nicht anpassen - bleibt, wie es ist. Riesige Grundstuecke"
                    + " koennen dort umsonst sein.", transformedName, e);
        }
        return basicClass;
    }

    /** Neuer Rumpf fuer Plot.getAccountedSize(WorldArea). null, wenn es die Methode so nicht gibt. */
    static byte[] patchPlot(byte[] basicClass) {
        ClassNode node = read(basicClass);
        for (MethodNode method : node.methods) {
            if (!"getAccountedSize".equals(method.name) || !SIZE_DESC.equals(method.desc)
                    || (method.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            // Nur, wenn dort wirklich noch Laenge * Hoehe * Breite oder die Flaeche gerechnet wird
            if (!calls(method, "isColumnMode", "(I)Z") || !calls(method, "getXLength", "()I")
                    || !calls(method, "getYLength", "()I") || !calls(method, "getZLength", "()I")) {
                return null;
            }
            InsnList body = new InsnList();
            for (String corner : new String[] {"getLowPoint", "getHighPoint"}) {
                for (String axis : new String[] {"getX", "getY", "getZ"}) {
                    body.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, AREA, corner, "()L" + POINT + ";", false));
                    body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, POINT, axis, "()I", false));
                }
            }
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
            body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, AREA, "getDimension", "()I", false));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLOT, "isColumnMode", "(I)Z", false));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "blocks", "(IIIIIIZ)J", false));
            body.add(new InsnNode(Opcodes.LRETURN));

            method.instructions.clear();
            method.instructions.add(body);
            method.tryCatchBlocks.clear();
            if (method.localVariables != null) {
                method.localVariables.clear(); // zeigen auf Labels des alten Rumpfs
            }
            method.visibleLocalVariableAnnotations = null;
            method.invisibleLocalVariableAnnotations = null;
            return write(node);
        }
        return null;
    }

    /** Die eine Stelle usedSize + plotSize > limitSize in checkLimits. null, wenn es sie nicht genau einmal gibt. */
    static byte[] patchCommand(byte[] basicClass) {
        ClassNode node = read(basicClass);
        int changed = 0;
        for (MethodNode method : node.methods) {
            if (!"checkLimits".equals(method.name) || !LIMITS_DESC.equals(method.desc)
                    || (method.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            for (AbstractInsnNode add : method.instructions.toArray()) {
                if (add.getOpcode() != Opcodes.LADD) {
                    continue;
                }
                // ILOAD plotSize, I2L, LADD, ILOAD limitSize, I2L, LCMP
                AbstractInsnNode sizeToLong = neighbour(add, false);
                AbstractInsnNode size = neighbour(sizeToLong, false);
                AbstractInsnNode limit = neighbour(add, true);
                AbstractInsnNode limitToLong = neighbour(limit, true);
                if (opcode(size) != Opcodes.ILOAD || opcode(sizeToLong) != Opcodes.I2L
                        || opcode(limit) != Opcodes.ILOAD || opcode(limitToLong) != Opcodes.I2L
                        || opcode(neighbour(limitToLong, true)) != Opcodes.LCMP) {
                    continue;
                }
                // Der Stapel sieht nach jeder Anweisung so aus wie vorher
                method.instructions.set(size, new VarInsnNode(Opcodes.ALOAD, 1));
                method.instructions.set(sizeToLong,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, PLOT, "getAccountedSize", SIZE_DESC, false));
                method.instructions.set(add, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "plus", "(JJ)J", false));
                method.instructions.set(limitToLong,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "limit", "(I)J", false));
                changed++;
            }
        }
        return changed == 1 ? write(node) : null;
    }

    private static boolean calls(MethodNode method, String name, String desc) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && name.equals(((MethodInsnNode) insn).name)
                    && desc.equals(((MethodInsnNode) insn).desc)) {
                return true;
            }
        }
        return false;
    }

    /** Die naechste echte Anweisung davor oder danach - ohne Labels, Zeilennummern und Frames. */
    private static AbstractInsnNode neighbour(AbstractInsnNode insn, boolean forward) {
        AbstractInsnNode next = insn;
        do {
            next = next == null ? null : forward ? next.getNext() : next.getPrevious();
        } while (next != null && next.getOpcode() < 0);
        return next;
    }

    private static int opcode(AbstractInsnNode insn) {
        return insn == null ? -1 : insn.getOpcode();
    }

    private static ClassNode read(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
