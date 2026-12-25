package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * FarPlane 2 (0.0.1.739): Absturz "cannot remove player ...VoxelTracker@... from non-existent tracking entry
 * at VoxelPos(...)" (crash-2026-12-21_01.56.31-server.txt, im Flug in 1100 m Hoehe).
 *
 * Jeder Spieler hat einen Tracker. Er laedt die Kacheln der Fernsicht in kleinen Schueben: updateWaiting()
 * nimmt unter seiner Sperre ein paar Positionen aus der Warteschlange, gibt die Sperre frei, traegt sie dann
 * in "waitingPositions" ein und meldet sie erst danach eine nach der anderen beim TrackerManager an
 * (beginTracking). updateWaiting laeuft auch auf FP2s Arbeits-Threads, jedes Mal, wenn eine Kachel fertig
 * ist. Hat sich der Spieler genau dann weit genug bewegt, raeumt der Tracker-Thread (doUpdate ->
 * clearWaiting) alle wartenden Positionen ab und meldet sie beim Manager ab - auch die, die noch gar nicht
 * angemeldet sind. Der Manager kennt sie nicht und wirft; FP2 reicht den Fehler an den Server-Tick weiter.
 * Dieselbe Luecke kann "load queue isn't empty?!?" ausloesen (ein Schub beginnt, waehrend doUpdate die
 * Warteschlange angehalten hat) und beim Schliessen des Trackers (Abmelden, Dimensionswechsel) Anmeldungen
 * eines geschlossenen Trackers hinterlassen.
 *
 * Hier:
 *  - AbstractTracker.updateWaiting: Der ganze Schub - eintragen und anmelden - laeuft unter der Sperre des
 *    Trackers; clearWaiting und close (synchronized) warten, bis er fertig ist. Gleich nach dem Erwerb der
 *    Sperre wird noch einmal geprueft, ob die Warteschlange angehalten oder der Tracker geschlossen ist.
 *    (Wer die Sperre haelt, wartet nie auf etwas, das seinerseits auf die Sperre wartet: Kacheln und
 *    andere Tracker greifen nur mit tryMonitorEnter danach.)
 *  - AbstractTrackerManager$2State.apply (eine Position abmelden): Gibt es dort keinen Eintrag, ist der
 *    Spieler dort auch nicht angemeldet - nichts zu tun statt zu werfen (compat/FarPlaneTracking schreibt es
 *    ins Log). Nach der ersten Aenderung kommt das nicht mehr vor; es bleibt die Absicherung.
 *
 * Ganz oder gar nicht je Klasse: Sieht eine Stelle anders aus als erwartet, bleibt die Klasse unveraendert.
 */
public class FarPlaneTrackingTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TRACKER = "net.daporkchop.fp2.mode.common.server.tracking.AbstractTracker";
    static final String REMOVE = "net.daporkchop.fp2.mode.common.server.tracking.AbstractTrackerManager$2State";
    static final String TRACKER_INTERNAL = "net/daporkchop/fp2/mode/common/server/tracking/AbstractTracker";
    static final String REMOVE_INTERNAL =
            "net/daporkchop/fp2/mode/common/server/tracking/AbstractTrackerManager$2State";
    static final String ENTRY_DESC = "Lnet/daporkchop/fp2/mode/common/server/tracking/AbstractTrackerManager$Entry;";
    static final String APPLY = "(Lnet/daporkchop/fp2/mode/api/IFarPos;" + ENTRY_DESC + ")" + ENTRY_DESC;
    static final String UNSAFE = "net/daporkchop/lib/unsafe/PUnsafe";
    static final String CHECK_STATE = "(ZLjava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V";
    static final String MISSING = "cannot remove player %s from non-existent tracking entry at %s";
    static final String HOOK = "net/milchmann77/milifi/compat/FarPlaneTracking";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(TRACKER.equals(transformedName) || REMOVE.equals(transformedName))) {
            return basicClass;
        }
        boolean tracker = TRACKER.equals(transformedName);
        try {
            byte[] patched = tracker ? patchTracker(basicClass) : patchRemove(basicClass);
            if (patched == basicClass) {
                return basicClass;   // schon angepasst
            }
            if (patched != null) {
                LOG.info(tracker
                        ? "FarPlane 2: Der Tracker meldet neue Kacheln nur noch unter seiner Sperre an - kein Absturz"
                                + " \"non-existent tracking entry\" mehr, wenn man sich schnell bewegt."
                        : "FarPlane 2: Eine Kachel ohne Eintrag abzumelden bringt den Server nicht mehr zum Absturz.");
                return patched;
            }
            LOG.warn("FarPlane 2: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
        } catch (RuntimeException e) {
            LOG.error("FarPlane 2: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
        }
        return basicClass;
    }

    /**
     * updateWaiting: Schub unter der Sperre, Pruefung nach dem Erwerb. Die angepasste Klasse; dieselben Bytes,
     * wenn sie schon angepasst ist; null, wenn etwas nicht passt.
     */
    static byte[] patchTracker(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode method = find(node, "updateWaiting", "()V");
        if (method == null || !hasField(node, "queuePaused", "Z") || !hasField(node, "closed", "Z")) {
            return null;
        }
        // "if (!PUnsafe.tryMonitorEnter(this)) return;" - genau einmal
        JumpInsnNode entered = null;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (isUnsafe(n, "tryMonitorEnter", "(Ljava/lang/Object;)Z")) {
                AbstractInsnNode next = real(n.getNext());
                if (entered != null || !isThis(realBefore(n.getPrevious())) || next == null
                        || next.getOpcode() != Opcodes.IFNE) {
                    return null;
                }
                entered = (JumpInsnNode) next;
            }
        }
        // Vor "aload this; tryMonitorEnter" steht ein Frame ohne Stapel - die neuen Frames (F_SAME) bauen darauf auf.
        if (entered == null || !emptyFrame(frameBefore(realBefore(realBefore(entered.getPrevious()).getPrevious())))) {
            return null;
        }
        LabelNode locked = entered.label;
        AbstractInsnNode first = real(locked);
        if (isThis(first) && isField(real(first.getNext()), Opcodes.GETFIELD, TRACKER_INTERNAL, "queuePaused", "Z")) {
            return basicClass;   // schon angepasst: nach dem Erwerb kommt die Pruefung
        }
        // Die Sperre gilt ab dort; ihr finally gibt sie bei einem Fehler frei.
        LabelNode handler = null;
        for (TryCatchBlockNode block : method.tryCatchBlocks) {
            if (block.start == locked && block.type == null) {
                handler = block.handler;
            }
        }
        // Der Handler (finally) kennt dieselben Variablen wie der Teil, den er kuenftig mit abdeckt.
        FrameNode handlerFrame = frameAfter(handler);
        if (handler == null || !isThis(first) || handlerFrame == null || handlerFrame.type != Opcodes.F_SAME1) {
            return null;
        }
        // Freigabe nach dem Herausnehmen: "PUnsafe.monitorExit(this); goto <eintragen und anmelden>" - genau einmal
        VarInsnNode exitThis = null;
        AbstractInsnNode exitCall = null;
        JumpInsnNode toRegister = null;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (isUnsafe(n, "monitorExit", "(Ljava/lang/Object;)V")) {
                AbstractInsnNode next = real(n.getNext());
                AbstractInsnNode prev = realBefore(n.getPrevious());
                if (next != null && next.getOpcode() == Opcodes.GOTO && isThis(prev)) {
                    if (toRegister != null) {
                        return null;
                    }
                    exitThis = (VarInsnNode) prev;
                    exitCall = n;
                    toRegister = (JumpInsnNode) next;
                }
            }
        }
        FrameNode registerFrame = toRegister == null ? null : frameAfter(toRegister.label);
        if (registerFrame == null || registerFrame.type != Opcodes.F_SAME) {
            return null;
        }
        // Danach, ohne Spruenge: waitingPositions.addAll(liste); liste.forEach(beginTracking); liste.clear()
        boolean addAll = false;
        boolean forEach = false;
        boolean lambda = false;
        AbstractInsnNode clear = null;
        int count = 0;
        for (AbstractInsnNode n = real(toRegister.label); n != null && clear == null; n = real(n.getNext())) {
            if (++count > 24 || n instanceof JumpInsnNode || isExit(n.getOpcode()) || isStore(n.getOpcode())
                    || n.getOpcode() == Opcodes.TABLESWITCH || n.getOpcode() == Opcodes.LOOKUPSWITCH) {
                return null;
            }
            if (n.getOpcode() == Opcodes.INVOKEINTERFACE) {
                MethodInsnNode m = (MethodInsnNode) n;
                if ("java/util/Set".equals(m.owner) && "addAll".equals(m.name)) {
                    addAll = true;
                } else if ("java/util/List".equals(m.owner) && "forEach".equals(m.name)) {
                    forEach = true;
                } else if ("java/util/List".equals(m.owner) && "clear".equals(m.name) && "()V".equals(m.desc)) {
                    clear = n;
                }
            } else if (n.getOpcode() == Opcodes.INVOKEDYNAMIC) {
                lambda = true;
            }
        }
        if (clear == null || !addAll || !forEach || !lambda) {
            return null;
        }

        // 1. Gleich nach dem Erwerb: angehalten (doUpdate laeuft) oder geschlossen -> freigeben, nichts tun.
        LabelNode check = new LabelNode();
        LabelNode bail = new LabelNode();
        InsnList list = new InsnList();
        list.add(check);
        list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, TRACKER_INTERNAL, "queuePaused", "Z"));
        list.add(new JumpInsnNode(Opcodes.IFNE, bail));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, TRACKER_INTERNAL, "closed", "Z"));
        list.add(new JumpInsnNode(Opcodes.IFEQ, locked));
        list.add(bail);
        list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, UNSAFE, "monitorExit", "(Ljava/lang/Object;)V", false));
        list.add(new InsnNode(Opcodes.RETURN));
        method.instructions.insertBefore(locked, list);
        entered.label = check;

        // 2. Die Sperre bleibt beim Eintragen und Anmelden; frei erst nach liste.clear().
        method.instructions.remove(exitThis);
        method.instructions.remove(exitCall);
        LabelNode registered = new LabelNode();
        InsnList unlock = new InsnList();
        unlock.add(registered);
        unlock.add(new VarInsnNode(Opcodes.ALOAD, 0));
        unlock.add(new MethodInsnNode(Opcodes.INVOKESTATIC, UNSAFE, "monitorExit", "(Ljava/lang/Object;)V", false));
        method.instructions.insert(clear, unlock);
        method.tryCatchBlocks.add(new TryCatchBlockNode(toRegister.label, registered, handler, null));

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * $2State.apply: ohne Eintrag gleich "nichts zu tun" (spin = false, null) statt checkState zu werfen.
     * Die angepasste Klasse; dieselben Bytes, wenn sie schon angepasst ist; null, wenn etwas nicht passt.
     */
    static byte[] patchRemove(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode method = find(node, "apply", APPLY);
        if (method == null || !hasField(node, "spin", "Z")) {
            return null;
        }
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                return basicClass;   // schon angepasst
            }
        }
        LdcInsnNode message = null;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof LdcInsnNode && MISSING.equals(((LdcInsnNode) n).cst)) {
                if (message != null) {
                    return null;
                }
                message = (LdcInsnNode) n;
            }
        }
        if (message == null) {
            return null;
        }
        // davor: entry != null als Wahrheitswert - aload entry; ifnull a; iconst_1; goto b; a: iconst_0; b:
        AbstractInsnNode zero = realBefore(message.getPrevious());
        AbstractInsnNode jump = zero == null ? null : realBefore(zero.getPrevious());
        AbstractInsnNode one = jump == null ? null : realBefore(jump.getPrevious());
        AbstractInsnNode ifNull = one == null ? null : realBefore(one.getPrevious());
        AbstractInsnNode load = ifNull == null ? null : realBefore(ifNull.getPrevious());
        if (load == null || zero.getOpcode() != Opcodes.ICONST_0 || jump.getOpcode() != Opcodes.GOTO
                || one.getOpcode() != Opcodes.ICONST_1 || ifNull.getOpcode() != Opcodes.IFNULL
                || load.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) load).var != 2
                || !emptyFrame(frameBefore(load))) {
            return null;
        }
        // danach: this.<tracker>, pos, PValidation.checkState(boolean, String, Object, Object)
        AbstractInsnNode self = real(message.getNext());
        AbstractInsnNode trackerField = self == null ? null : real(self.getNext());
        AbstractInsnNode pos = trackerField == null ? null : real(trackerField.getNext());
        AbstractInsnNode check = pos == null ? null : real(pos.getNext());
        if (!isThis(self) || trackerField.getOpcode() != Opcodes.GETFIELD
                || !REMOVE_INTERNAL.equals(((FieldInsnNode) trackerField).owner)
                || !("L" + TRACKER_INTERNAL + ";").equals(((FieldInsnNode) trackerField).desc)
                || pos.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) pos).var != 1
                || check.getOpcode() != Opcodes.INVOKESTATIC || !"checkState".equals(((MethodInsnNode) check).name)
                || !CHECK_STATE.equals(((MethodInsnNode) check).desc)) {
            return null;
        }

        LabelNode present = new LabelNode();
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 2));
        list.add(new JumpInsnNode(Opcodes.IFNONNULL, present));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, REMOVE_INTERNAL, ((FieldInsnNode) trackerField).name,
                ((FieldInsnNode) trackerField).desc));
        list.add(new VarInsnNode(Opcodes.ALOAD, 1));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "missingEntry",
                "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new InsnNode(Opcodes.ICONST_0));
        list.add(new FieldInsnNode(Opcodes.PUTFIELD, REMOVE_INTERNAL, "spin", "Z"));
        list.add(new InsnNode(Opcodes.ACONST_NULL));
        list.add(new InsnNode(Opcodes.ARETURN));
        list.add(present);
        list.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insertBefore(load, list);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    static MethodNode find(ClassNode node, String name, String desc) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) {
                found = m;
            }
        }
        return found;
    }

    static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode f : node.fields) {
            if (name.equals(f.name) && desc.equals(f.desc) && (f.access & Opcodes.ACC_STATIC) == 0) {
                return true;
            }
        }
        return false;
    }

    /** Der naechste echte Befehl ab n (Marken, Zeilennummern und Frames zaehlen nicht). */
    static AbstractInsnNode real(AbstractInsnNode n) {
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    /** Der naechste echte Befehl ab n rueckwaerts. */
    static AbstractInsnNode realBefore(AbstractInsnNode n) {
        while (n != null && n.getOpcode() < 0) {
            n = n.getPrevious();
        }
        return n;
    }

    static boolean isThis(AbstractInsnNode n) {
        return n != null && n.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) n).var == 0;
    }

    static boolean isUnsafe(AbstractInsnNode n, String name, String desc) {
        return n != null && n.getOpcode() == Opcodes.INVOKESTATIC && UNSAFE.equals(((MethodInsnNode) n).owner)
                && name.equals(((MethodInsnNode) n).name) && desc.equals(((MethodInsnNode) n).desc);
    }

    static boolean isField(AbstractInsnNode n, int opcode, String owner, String name, String desc) {
        return n != null && n.getOpcode() == opcode && owner.equals(((FieldInsnNode) n).owner)
                && name.equals(((FieldInsnNode) n).name) && desc.equals(((FieldInsnNode) n).desc);
    }

    static boolean isExit(int opcode) {
        return (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN) || opcode == Opcodes.ATHROW;
    }

    static boolean isStore(int opcode) {
        return opcode >= Opcodes.ISTORE && opcode <= Opcodes.ASTORE || opcode == Opcodes.IINC;
    }

    /** Der Frame direkt vor dem Befehl n (nur Marken und Zeilennummern dazwischen), sonst null. */
    static FrameNode frameBefore(AbstractInsnNode n) {
        for (AbstractInsnNode p = n == null ? null : n.getPrevious(); p != null; p = p.getPrevious()) {
            if (p instanceof FrameNode) {
                return (FrameNode) p;
            }
            if (p.getOpcode() >= 0) {
                return null;
            }
        }
        return null;
    }

    /** Der Frame direkt hinter der Marke (nur Marken und Zeilennummern dazwischen), sonst null. */
    static FrameNode frameAfter(AbstractInsnNode label) {
        for (AbstractInsnNode n = label == null ? null : label.getNext(); n != null; n = n.getNext()) {
            if (n instanceof FrameNode) {
                return (FrameNode) n;
            }
            if (n.getOpcode() >= 0) {
                return null;
            }
        }
        return null;
    }

    /** Ein Frame mit leerem Stapel. */
    static boolean emptyFrame(FrameNode f) {
        return f != null && f.type != Opcodes.F_SAME1 && (f.stack == null || f.stack.isEmpty());
    }
}
