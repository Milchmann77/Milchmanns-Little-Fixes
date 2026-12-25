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
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Schwierigkeitsgrad nie null (compat/DifficultyGuard).
 *
 * Einzelspieler, IntegratedServer.tick():
 * <ul>
 * <li>Im Vergleich "clientInfo.getDifficulty() != serverInfo.getDifficulty()" wird der erste Aufruf
 * zu DifficultyGuard.client(clientInfo, serverInfo): Hat die Welt des Clients keinen
 * Schwierigkeitsgrad, bekommt sie den des Servers, und der Server aendert nichts.</li>
 * <li>Der eine Aufruf setDifficultyForAllWorlds(EnumDifficulty) in tick wird zu
 * DifficultyGuard.setAll(server, difficulty), das null nie weitergibt.</li>
 * </ul>
 * Vorher setzte der Server nach dem Betreten eines neuen Mystcraft-Zeitalters alle Welten auf
 * null, und Mo'Creatures stuerzte ab. Keine neuen Spruenge oder Frames.
 *
 * WorldInfo.setDifficulty(EnumDifficulty) beginnt mit
 * "if (difficulty == null) DifficultyGuard.nullSet(this);" - nur fuers Log (einmal die
 * Aufrufkette), geaendert wird nichts. Damit findet sich, wer der Welt des Clients null gibt.
 *
 * Findet sich eine Stelle nicht genau einmal, bleibt die Klasse, wie sie ist (Log).
 */
public class DifficultyGuardTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "net.minecraft.server.integrated.IntegratedServer";
    static final String WORLD_INFO_CLASS = "net.minecraft.world.storage.WorldInfo";
    static final String WORLD_INFO = "net/minecraft/world/storage/WorldInfo";
    static final String DIFFICULTY_DESC = "()Lnet/minecraft/world/EnumDifficulty;";
    static final String SET_ALL_DESC = "(Lnet/minecraft/world/EnumDifficulty;)V";
    static final String HOOK = "net/milchmann77/milifi/compat/DifficultyGuard";
    static final String CLIENT_DESC = "(L" + WORLD_INFO + ";L" + WORLD_INFO
            + ";)Lnet/minecraft/world/EnumDifficulty;";
    static final String SET_ALL_HOOK_DESC = "(Lnet/minecraft/server/MinecraftServer;"
            + "Lnet/minecraft/world/EnumDifficulty;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        boolean server = TARGET.equals(transformedName);
        if (!server && !WORLD_INFO_CLASS.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = server ? patch(basicClass) : patchWorldInfo(basicClass);
            if (patched != null) {
                LOG.info(server
                        ? "Einzelspieler: der eingebaute Server uebernimmt nie einen fehlenden Schwierigkeitsgrad"
                                + " von der Welt des Clients."
                        : "Schwierigkeitsgrad: wer ihn einer Welt auf null setzt, steht einmal mit Aufrufkette im"
                                + " Log.");
                return patched;
            }
            LOG.warn("Schwierigkeitsgrad: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("Schwierigkeitsgrad: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!"()V".equals(method.desc) || !("func_71217_p".equals(method.name) || "tick".equals(method.name))) {
                continue;
            }
            MethodInsnNode compare = null;
            VarInsnNode serverLoad = null;
            int compares = 0;
            MethodInsnNode setAll = null;
            int setAlls = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                AbstractInsnNode firstLoad = previous(insn);
                if (isGetDifficulty(insn) && firstLoad != null && firstLoad.getOpcode() == Opcodes.ALOAD) {
                    AbstractInsnNode secondLoad = next(insn);
                    AbstractInsnNode second = next(secondLoad);
                    AbstractInsnNode jump = next(second);
                    if (secondLoad != null && secondLoad.getOpcode() == Opcodes.ALOAD && isGetDifficulty(second)
                            && jump != null && jump.getOpcode() == Opcodes.IF_ACMPEQ
                            && storedFromClientWorld(insn, ((VarInsnNode) firstLoad).var)) {
                        compare = (MethodInsnNode) insn;
                        serverLoad = (VarInsnNode) secondLoad;
                        compares++;
                    }
                }
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && SET_ALL_DESC.equals(((MethodInsnNode) insn).desc)
                        && ("func_147139_a".equals(((MethodInsnNode) insn).name)
                                || "setDifficultyForAllWorlds".equals(((MethodInsnNode) insn).name))) {
                    setAll = (MethodInsnNode) insn;
                    setAlls++;
                }
            }
            if (compares != 1 || setAlls != 1) {
                return null;
            }
            method.instructions.insertBefore(compare, new VarInsnNode(Opcodes.ALOAD, serverLoad.var));
            method.instructions.set(compare,
                    new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "client", CLIENT_DESC, false));
            method.instructions.set(setAll, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "setAll", SET_ALL_HOOK_DESC,
                    false));
            method.maxStack = Math.max(method.maxStack, 3);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Am Anfang von WorldInfo.setDifficulty: if (difficulty == null) DifficultyGuard.nullSet(this); */
    static byte[] patchWorldInfo(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!SET_ALL_DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0
                    || !("func_176144_a".equals(method.name) || "setDifficulty".equals(method.name))
                    || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            AbstractInsnNode first = method.instructions.getFirst();
            for (; first != null && first.getOpcode() < 0; first = first.getNext()) {
                if (first instanceof FrameNode) {
                    return null;
                }
                anchor = first;
            }
            AbstractInsnNode fourth = next(next(next(first)));
            if (fourth instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) fourth).owner)) {
                return null;   // schon angepasst
            }
            LabelNode go = new LabelNode();
            InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ALOAD, 1));
            check.add(new JumpInsnNode(Opcodes.IFNONNULL, go));
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "nullSet", "(L" + WORLD_INFO + ";)V", false));
            check.add(go);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, 1);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Der vorige echte Befehl (ohne Labels, Zeilennummern, Frames). */
    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode at = insn == null ? null : insn.getPrevious();
        while (at != null && at.getOpcode() < 0) {
            at = at.getPrevious();
        }
        return at;
    }

    /** Der naechste echte Befehl. */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode at = insn == null ? null : insn.getNext();
        while (at != null && at.getOpcode() < 0) {
            at = at.getNext();
        }
        return at;
    }

    private static boolean isGetDifficulty(AbstractInsnNode insn) {
        if (insn == null || insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return WORLD_INFO.equals(call.owner) && DIFFICULTY_DESC.equals(call.desc)
                && ("func_176130_y".equals(call.name) || "getDifficulty".equals(call.name));
    }

    /**
     * Wurde die Variable zuletzt vor dieser Stelle aus WorldClient.getWorldInfo() gesetzt (die Welt
     * des Clients)? Frueher in tick() belegt javac dieselbe Nummer z. B. im synchronized-Block.
     */
    private static boolean storedFromClientWorld(AbstractInsnNode at, int var) {
        for (AbstractInsnNode insn = at.getPrevious(); insn != null; insn = insn.getPrevious()) {
            if (insn.getOpcode() != Opcodes.ASTORE || ((VarInsnNode) insn).var != var) {
                continue;
            }
            AbstractInsnNode before = previous(insn);
            if (!(before instanceof MethodInsnNode)) {
                return false;
            }
            MethodInsnNode call = (MethodInsnNode) before;
            return "net/minecraft/client/multiplayer/WorldClient".equals(call.owner)
                    && ("func_72912_H".equals(call.name) || "getWorldInfo".equals(call.name));
        }
        return false;
    }
}
