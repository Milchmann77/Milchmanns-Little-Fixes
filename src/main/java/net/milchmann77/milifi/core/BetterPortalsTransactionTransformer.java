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
 * BetterPortals: Eine Portal-Transaktion, deren Ende nie ankommt, haelt das Spiel nicht mehr
 * fuer immer an (siehe compat/BetterPortalsTransaction), und das Hin- und Hertauschen der
 * Spieler beim Verarbeiten von Paketen ruft nicht mehr alle Mods auf den Plan (siehe
 * compat/BetterPortalsSwap). Vier Stellen:
 *
 * 1. Transaction$Handler$onMessage$1.invoke (nach START): queue.poll(Long.MAX_VALUE, NANOSECONDS)
 *    wird zu BetterPortalsTransaction.poll(queue, ...) - wartet hoechstens 5 s ohne Aufgabe.
 * 2. Transaction$Handler$onMessage$2.invoke (END) beginnt mit
 *    if (BetterPortalsTransaction.endWithoutStart()) return;
 * 3. TransactionNettyHandler.channelRead beginnt mit
 *    if (BetterPortalsTransaction.channelRead(this, ctx, msg)) return;
 * 4. ClientWorldsManagerImpl.updateState: jedes view.swapThePlayer$bp_master_view(other, posRot)
 *    wird zu BetterPortalsSwap.swap(view, other, posRot) - diese Tauschvorgaenge loesen kein
 *    EntityJoinWorldEvent mehr aus (siehe compat/BetterPortalsSwap). makeMainView bleibt.
 *
 * Sieht eine Klasse anders aus als erwartet, bleibt sie unveraendert.
 */
public class BetterPortalsTransactionTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String START_LAMBDA = "de.johni0702.minecraft.view.impl.net.Transaction$Handler$onMessage$1";
    static final String END_LAMBDA = "de.johni0702.minecraft.view.impl.net.Transaction$Handler$onMessage$2";
    static final String NETTY = "de.johni0702.minecraft.view.impl.client.TransactionNettyHandler";
    static final String HOOK = "net/milchmann77/milifi/compat/BetterPortalsTransaction";
    static final String QUEUE = "java/util/concurrent/LinkedBlockingQueue";
    static final String POLL_DESC = "(JLjava/util/concurrent/TimeUnit;)Ljava/lang/Object;";
    static final String HOOK_POLL_DESC = "(Ljava/util/concurrent/LinkedBlockingQueue;JLjava/util/concurrent/TimeUnit;)Ljava/lang/Object;";
    static final String READ_DESC = "(Lio/netty/channel/ChannelHandlerContext;Ljava/lang/Object;)V";
    static final String HOOK_READ_DESC = "(Ljava/lang/Object;Lio/netty/channel/ChannelHandlerContext;Ljava/lang/Object;)Z";
    static final String MANAGER = "de.johni0702.minecraft.view.impl.client.ClientWorldsManagerImpl";
    static final String CLIENT_STATE = "de/johni0702/minecraft/view/impl/client/ClientState";
    static final String SWAP = "swapThePlayer$bp_master_view";
    static final String SWAP_DESC = "(Lde/johni0702/minecraft/view/impl/client/ClientState;Z)V";
    static final String UPDATE_DESC = "(Lde/johni0702/minecraft/view/impl/client/ClientState;Lkotlin/jvm/functions/Function0;)Ljava/lang/Object;";
    static final String SWAP_HOOK = "net/milchmann77/milifi/compat/BetterPortalsSwap";
    static final String SWAP_HOOK_DESC = "(Ljava/lang/Object;Ljava/lang/Object;Z)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith("de.johni0702.minecraft.view.impl.")) {
            return basicClass;
        }
        int which = START_LAMBDA.equals(transformedName) ? 1 : END_LAMBDA.equals(transformedName) ? 2
                : NETTY.equals(transformedName) ? 3 : MANAGER.equals(transformedName) ? 4 : 0;
        if (which == 0) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int swaps = which == 4 ? patchSwaps(node) : 0;
            boolean done = which == 1 ? patchPoll(node)
                    : which == 2 ? patchHead(node, "invoke", "()V", new int[0], "endWithoutStart", "()Z")
                    : which == 3 ? patchHead(node, "channelRead", READ_DESC, new int[] {0, 1, 2}, "channelRead", HOOK_READ_DESC)
                    : swaps > 0;
            if (!done) {
                LOG.warn("BetterPortals: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            if (which == 4) {
                LOG.info("BetterPortals: {} angepasst ({} Stellen) - Spielerwechsel beim Verarbeiten von Paketen loesen "
                        + "kein EntityJoinWorldEvent mehr aus.", transformedName, swaps);
            } else {
                LOG.info("BetterPortals: {} angepasst - eine Transaktion ohne Ende haelt das Spiel nicht mehr an.",
                        transformedName);
            }
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("BetterPortals: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Punkt 1: genau ein LinkedBlockingQueue.poll(long, TimeUnit) in invoke()V wird zum Haken. */
    static boolean patchPoll(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"invoke".equals(method.name) || !"()V".equals(method.desc)) {
                continue;
            }
            MethodInsnNode poll = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (HOOK.equals(call.owner)) {
                    return false; // schon angepasst
                }
                if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && QUEUE.equals(call.owner) && "poll".equals(call.name)
                        && POLL_DESC.equals(call.desc)) {
                    if (poll != null) {
                        return false; // mehr als eine Stelle
                    }
                    poll = call;
                }
            }
            if (poll == null) {
                return false;
            }
            method.instructions.set(poll, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "poll", HOOK_POLL_DESC, false));
            return true;
        }
        return false;
    }

    /**
     * Punkt 4: in updateState jedes ClientState.swapThePlayer$bp_master_view zu BetterPortalsSwap.swap
     * (gleiche Werte auf dem Stapel). Liefert die Zahl der Stellen; 0, wenn keine da ist oder die
     * Klasse schon angepasst ist.
     */
    static int patchSwaps(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"updateState".equals(method.name) || !UPDATE_DESC.equals(method.desc)) {
                continue;
            }
            List<MethodInsnNode> calls = new ArrayList<MethodInsnNode>();
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (SWAP_HOOK.equals(call.owner)) {
                    return 0; // schon angepasst
                }
                if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && CLIENT_STATE.equals(call.owner) && SWAP.equals(call.name)
                        && SWAP_DESC.equals(call.desc)) {
                    calls.add(call);
                }
            }
            for (MethodInsnNode call : calls) {
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, SWAP_HOOK, "swap", SWAP_HOOK_DESC, false));
            }
            return calls.size();
        }
        return 0;
    }

    /**
     * Punkte 2 und 3: an den Anfang der Methode
     * "if (Haken(args)) return;" - nur wenn sie ohne Frame beginnt und noch nicht angepasst ist.
     */
    static boolean patchHead(ClassNode node, String name, String desc, int[] args, String hook, String hookDesc) {
        for (MethodNode method : node.methods) {
            if (!name.equals(method.name) || !desc.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0
                    || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() >= 0) {
                    break;
                }
                if (insn instanceof FrameNode) {
                    return false; // ein Frame am Anfang: dann passt F_SAME nicht
                }
                anchor = insn;
            }
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                    return false; // schon angepasst
                }
            }
            LabelNode go = new LabelNode();
            InsnList check = new InsnList();
            for (int arg : args) {
                check.add(new VarInsnNode(Opcodes.ALOAD, arg));
            }
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, hookDesc, false));
            check.add(new JumpInsnNode(Opcodes.IFEQ, go));
            check.add(new InsnNode(Opcodes.RETURN));
            check.add(go);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, Math.max(1, args.length));
            return true;
        }
        return false;
    }
}
