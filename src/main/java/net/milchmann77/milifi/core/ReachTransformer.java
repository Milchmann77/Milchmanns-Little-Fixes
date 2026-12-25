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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Wie weit man Wesen anvisieren und treffen kann - die Grenzen stehen in
 * Minecraft fest im Code, nicht in der Reichweite (REACH_DISTANCE), die fuer
 * Bloecke gilt. Damit die Verzauberung Reichweite von Cyclic auch fuer Wesen
 * zaehlt (compat/CyclicReach), geht jede dieser Zahlen durch einen Aufruf, der
 * das Dazugewonnene draufschlaegt - ohne die Verzauberung bleibt alles gleich:
 *
 *   EntityRenderer.getMouseOver (Client)
 *     3.0 (zweimal)  bis hierhin zeigt das Fadenkreuz Wesen an
 *     6.0            dasselbe im Kreativmodus
 *       -> ReachClient.entityReach(zahl)
 *   NetHandlerPlayServer.processUseEntity (Server)
 *     36.0 / 9.0     Quadrat der Entfernung, bis zu der der Server einen Schlag
 *                    oder Klick annimmt (mit / ohne Sicht)
 *       -> CyclicReach.useEntityRangeSq(zahl, this)
 *
 * OptiFine liefert ein eigenes EntityRenderer mit denselben drei Zahlen in
 * getMouseOver. Wie die anderen Transformer: ganz oder gar nicht - stimmt die
 * Zahl der Stellen nicht, bleibt die Klasse, wie sie ist (Warnung im Log).
 * Es kommen keine Spruenge dazu, Frames bleiben gueltig.
 *
 * Astral Sorcery (AstralCore) aendert beide Methoden vor milifi: Im Kreativmodus
 * gilt statt 6.0 die Reichweite fuer Bloecke, und die 3-Block-Grenze ist aus
 * (Wesen so weit wie Bloecke); der Server nimmt mit Sicht statt 36.0 fast
 * beliebig weit an (2147483647.0). Dann fehlt die 6.0 bzw. die 36.0 - die
 * uebrigen Zahlen bekommen den Aufruf trotzdem (zwei 3.0 ohne 6.0, eine 9.0
 * ohne 36.0). Bis 26w51 brach milifi hier ganz ab.
 */
public class ReachTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String RENDERER = "net.minecraft.client.renderer.EntityRenderer";
    static final String SERVER = "net.minecraft.network.NetHandlerPlayServer";

    static final String CLIENT_HOOK = "net/milchmann77/milifi/client/ReachClient";
    static final String SERVER_HOOK = "net/milchmann77/milifi/compat/CyclicReach";
    static final String HANDLER = "net/minecraft/network/NetHandlerPlayServer";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(RENDERER.equals(transformedName) || SERVER.equals(transformedName))) {
            return basicClass;
        }
        boolean client = RENDERER.equals(transformedName);
        try {
            Result result = new Result();
            byte[] patched = patch(basicClass, client, result);
            if (result.already) {
                return basicClass;
            }
            if (patched != null) {
                LOG.info(client
                        ? "Reichweite: Wesen lassen sich so weit anvisieren, wie die Reichweite-Verzauberung reicht."
                        : "Reichweite: Der Server nimmt Schlaege und Klicks auf Wesen so weit an, wie die Reichweite-Verzauberung reicht.");
                if (result.partial) {
                    LOG.info(client
                            ? "Reichweite: In getMouseOver fehlt die 6.0 schon (Astral Sorcery: Wesen so weit wie "
                                    + "Bloecke) - nur die beiden 3.0 bekommen den Aufruf."
                            : "Reichweite: In processUseEntity fehlt die 36.0 schon (Astral Sorcery: mit Sicht fast "
                                    + "unbegrenzt) - nur die 9.0 (ohne Sicht) bekommt den Aufruf.");
                }
                return patched;
            }
            LOG.warn("Reichweite: " + transformedName + " sieht anders aus als erwartet - Wesen bleiben bei der "
                    + "Reichweite von Minecraft.");
        } catch (RuntimeException e) {
            LOG.error("Reichweite: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /**
     * Was patch gefunden hat: partial = eine der Zahlen fehlte schon (Astral Sorcery), die anderen sind dran;
     * already = die Methode ruft milifis Haken schon auf (zweiter Durchlauf) - dann bleibt alles, wie es ist.
     */
    static final class Result {
        boolean partial;
        boolean already;
    }

    static byte[] patch(byte[] basicClass, boolean client) {
        return patch(basicClass, client, new Result());
    }

    static byte[] patch(byte[] basicClass, boolean client, Result result) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok = false;
        for (MethodNode m : node.methods) {
            if (client && ("func_78473_a".equals(m.name) || "getMouseOver".equals(m.name)) && "(F)V".equals(m.desc)) {
                ok = patchMouseOver(m, result);
            } else if (!client && ("func_147340_a".equals(m.name) || "processUseEntity".equals(m.name))
                    && "(Lnet/minecraft/network/play/client/CPacketUseEntity;)V".equals(m.desc)) {
                ok = patchUseEntity(m, result);
            }
        }
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * Hinter jede 3.0 und 6.0: ReachClient.entityReach(zahl). Erwartet: zwei 3.0 und eine 6.0 - oder nur die zwei
     * 3.0, wenn Astral Sorcery die 6.0 schon ersetzt hat. Sonst nichts (die Methode bleibt dann unberuehrt, patch
     * schreibt die Klasse nicht).
     */
    static boolean patchMouseOver(MethodNode m, Result result) {
        if (calls(m, CLIENT_HOOK)) {
            result.already = true;
            return false;
        }
        List<AbstractInsnNode> threes = constants(m, 3.0D);
        List<AbstractInsnNode> sixes = constants(m, 6.0D);
        if (threes.size() != 2 || sixes.size() > 1) {
            return false;
        }
        List<AbstractInsnNode> all = new ArrayList<AbstractInsnNode>(threes);
        all.addAll(sixes);
        for (AbstractInsnNode insn : all) {
            m.instructions.insert(insn,
                    new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK, "entityReach", "(D)D", false));
        }
        result.partial = sixes.isEmpty();
        return true;
    }

    /**
     * Hinter 36.0 und 9.0: this, CyclicReach.useEntityRangeSq(zahl, this). Erwartet: je eine - oder nur die 9.0, wenn
     * Astral Sorcery die 36.0 schon ersetzt hat.
     */
    static boolean patchUseEntity(MethodNode m, Result result) {
        if (calls(m, SERVER_HOOK)) {
            result.already = true;
            return false;
        }
        List<AbstractInsnNode> sight = constants(m, 36.0D);
        List<AbstractInsnNode> blind = constants(m, 9.0D);
        if (blind.size() != 1 || sight.size() > 1) {
            return false;
        }
        List<AbstractInsnNode> all = new ArrayList<AbstractInsnNode>(sight);
        all.addAll(blind);
        for (AbstractInsnNode insn : all) {
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SERVER_HOOK, "useEntityRangeSq",
                    "(DL" + HANDLER + ";)D", false));
            m.instructions.insert(insn, call);
        }
        m.maxStack += 1;
        result.partial = sight.isEmpty();
        return true;
    }

    /** Ruft die Methode schon etwas von owner auf? */
    static boolean calls(MethodNode m, String owner) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && owner.equals(((MethodInsnNode) insn).owner)) {
                return true;
            }
        }
        return false;
    }

    /** Alle ldc mit genau dieser Kommazahl (double). */
    static List<AbstractInsnNode> constants(MethodNode m, double value) {
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Double
                    && (Double) ((LdcInsnNode) insn).cst == value) {
                found.add(insn);
            }
        }
        return found;
    }
}
