package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * FarPlane 2 darf das Herunterfahren des Servers nicht mehr abbrechen - sonst
 * werden die Welten nicht gespeichert, und FP2s Datenbank haelt die Welt fest,
 * sodass sie sich nicht loeschen laesst. Die Gruende stehen in
 * compat/FarPlaneClose. Hier wird eingebaut:
 *
 * - MixinNetHandlerPlayServer.updateConfig (ein Mixin von FP2; Mixin laesst die
 *   Transformer ueber Mixin-Klassen laufen, bevor es sie einbaut):
 *   context.notifyConfigChange(config) wird FarPlaneClose.notifyConfigChange -
 *   ohne Kontext passiert nichts.
 * - AbstractFarTileProvider.close: onTickEnd() und shutdownUpdateQueue() werden
 *   FarPlaneClose.onTickEnd/shutdownUpdateQueue - wirft das Speichern, wird die
 *   Datenbank trotzdem geschlossen.
 * - ServerEvents.worldUnload und onPlayerLoggedOut: der ganze Inhalt in
 *   try/catch, ein Fehler geht an FarPlaneClose.failed.
 *
 * Sieht eine Klasse anders aus als erwartet, bleibt sie unveraendert.
 */
public class FarPlaneCloseTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String MIXIN = "net.daporkchop.fp2.asm.core.network.MixinNetHandlerPlayServer";
    static final String PROVIDER = "net.daporkchop.fp2.mode.common.server.AbstractFarTileProvider";
    static final String EVENTS = "net.daporkchop.fp2.server.ServerEvents";
    static final String HOOK = "net/milchmann77/milifi/compat/FarPlaneClose";

    static final String CONFIG_DESC = "Lnet/daporkchop/fp2/config/FP2Config;";
    static final String CONTEXT = "net/daporkchop/fp2/mode/api/ctx/IFarServerContext";
    static final String UNLOAD = "net/minecraftforge/event/world/WorldEvent$Unload";
    static final String LOGGED_OUT = "net/minecraftforge/fml/common/gameevent/PlayerEvent$PlayerLoggedOutEvent";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null
                || !(MIXIN.equals(transformedName) || PROVIDER.equals(transformedName) || EVENTS.equals(transformedName))) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int patched;
            if (MIXIN.equals(transformedName)) {
                patched = patchMixin(node);
            } else if (PROVIDER.equals(transformedName)) {
                patched = patchProvider(node);
            } else {
                patched = patchEvents(node);
            }
            if (patched == 0) {
                LOG.warn("FarPlane 2: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("FarPlane 2: {} angepasst (Stellen: {}) - FP2 bricht Abmelden und Herunterfahren nicht mehr ab.",
                    transformedName, patched);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("FarPlane 2: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** updateConfig: context.notifyConfigChange(config) ohne Kontext auslassen. */
    static int patchMixin(ClassNode node) {
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (!"updateConfig".equals(method.name) || !("(" + CONFIG_DESC + CONFIG_DESC + ")V").equals(method.desc)) {
                continue;
            }
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && CONTEXT.equals(((MethodInsnNode) insn).owner)
                        && "notifyConfigChange".equals(((MethodInsnNode) insn).name)
                        && ("(" + CONFIG_DESC + ")V").equals(((MethodInsnNode) insn).desc)) {
                    MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "notifyConfigChange",
                            "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
                    method.instructions.set(insn, hook);
                    insn = hook;
                    patched++;
                }
            }
        }
        return patched;
    }

    /** close: onTickEnd() und shutdownUpdateQueue() duerfen werfen, die Datenbank wird danach geschlossen. */
    static int patchProvider(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"close".equals(method.name) || !"()V".equals(method.desc)) {
                continue;
            }
            int found = 0;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && node.name.equals(((MethodInsnNode) insn).owner)
                        && "()V".equals(((MethodInsnNode) insn).desc)
                        && ("onTickEnd".equals(((MethodInsnNode) insn).name)
                                || "shutdownUpdateQueue".equals(((MethodInsnNode) insn).name))) {
                    found++;
                }
            }
            if (found != 2) {
                return 0;
            }
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && node.name.equals(((MethodInsnNode) insn).owner)
                        && "()V".equals(((MethodInsnNode) insn).desc)
                        && ("onTickEnd".equals(((MethodInsnNode) insn).name)
                                || "shutdownUpdateQueue".equals(((MethodInsnNode) insn).name))) {
                    MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, ((MethodInsnNode) insn).name,
                            "(Ljava/lang/Object;)V", false);
                    method.instructions.set(insn, hook);
                    insn = hook;
                }
            }
            return found;
        }
        return 0;
    }

    /** worldUnload und onPlayerLoggedOut: ein Fehler darin geht an FarPlaneClose.failed. */
    static int patchEvents(ClassNode node) {
        int patched = 0;
        for (MethodNode method : node.methods) {
            String event;
            if ("worldUnload".equals(method.name) && ("(L" + UNLOAD + ";)V").equals(method.desc)) {
                event = UNLOAD;
            } else if ("onPlayerLoggedOut".equals(method.name) && ("(L" + LOGGED_OUT + ";)V").equals(method.desc)) {
                event = LOGGED_OUT;
            } else {
                continue;
            }
            if ((method.access & Opcodes.ACC_STATIC) == 0 || method.instructions.size() == 0 || guarded(method)) {
                continue;
            }
            LabelNode start = new LabelNode();
            LabelNode end = new LabelNode();
            LabelNode handler = new LabelNode();
            method.instructions.insert(start);
            method.instructions.add(end);
            method.instructions.add(handler);
            // Nur der Parameter ist sicher belegt, auf dem Stapel liegt der Fehler.
            method.instructions.add(new FrameNode(Opcodes.F_FULL, 1, new Object[] {event}, 1,
                    new Object[] {"java/lang/Throwable"}));
            method.instructions.add(new LdcInsnNode(method.name));
            method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "failed",
                    "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
            method.instructions.add(new InsnNode(Opcodes.RETURN));
            method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
            method.maxStack = Math.max(method.maxStack, 2);
            patched++;
        }
        return patched;
    }

    /** Schon angepasst? */
    private static boolean guarded(MethodNode method) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                return true;
            }
        }
        return false;
    }
}
