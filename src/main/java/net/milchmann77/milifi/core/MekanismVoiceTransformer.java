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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Mekanisms Walkie-Talkie (Mekanism 9.8.3, compat/MekanismVoice): drei Klassen des Clients.
 *
 *   VoiceInput.run (Mikrofon -> Server)
 *     MekanismKeyHandler.voiceKey.isPressed() (zweimal)  -> MekanismVoice.talking(key)
 *     AudioInputStream.available()                        -> MekanismVoice.available(stream)
 *     DataOutputStream.write(byte[])                      -> MekanismVoice.send(out, data)
 *   VoiceOutput.run (Server -> Lautsprecher)
 *     SourceDataLine.write(byte[], int, int)              -> MekanismVoice.play(line, data, off, len)
 *   ClientConnectionHandler.onConnection
 *     nach voiceServerEnabled.val()                       + MekanismVoice.connecting(wert, event)
 *
 * Gleiche Argumente und Ergebnisse auf dem Stack, keine neuen Spruenge, keine Frames. Je Klasse alles oder nichts:
 * Sieht eine Methode anders aus als erwartet, bleibt die Klasse, wie sie ist. Ruft sie MekanismVoice schon auf, ist
 * sie schon angepasst.
 */
public class MekanismVoiceTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String INPUT = "mekanism.client.voice.VoiceInput";
    static final String OUTPUT = "mekanism.client.voice.VoiceOutput";
    static final String CONNECTION = "mekanism.client.ClientConnectionHandler";

    static final String HOOK = "net/milchmann77/milifi/compat/MekanismVoice";
    static final String KEY = "net/minecraft/client/settings/KeyBinding";
    static final String KEY_HANDLER = "mekanism/client/MekanismKeyHandler";
    static final String EVENT = "net/minecraftforge/fml/common/network/FMLNetworkEvent$ClientConnectedToServerEvent";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null
                || !(INPUT.equals(transformedName) || OUTPUT.equals(transformedName)
                        || CONNECTION.equals(transformedName))) {
            return basicClass;
        }
        try {
            boolean[] already = new boolean[1];
            byte[] patched = patch(transformedName, basicClass, already);
            if (patched != null) {
                LOG.info("Mekanism-Walkie-Talkie: " + what(transformedName));
                return patched;
            }
            if (!already[0]) {
                LOG.warn("Mekanism-Walkie-Talkie: " + transformedName + " sieht anders aus als erwartet - bleibt, wie "
                        + "sie ist.");
            }
        } catch (RuntimeException e) {
            LOG.error("Mekanism-Walkie-Talkie: " + transformedName
                    + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    private static String what(String transformedName) {
        if (INPUT.equals(transformedName)) {
            return "Die Sprechtaste gilt, solange sie gedrueckt ist; der Ton geht in Stuecken von 20 ms sofort raus.";
        }
        if (OUTPUT.equals(transformedName)) {
            return "Die Wiedergabe nimmt nur ganze Abtastwerte.";
        }
        return "Im LAN braucht nur der Gastgeber den Sprechfunk in seiner Mekanism-Config.";
    }

    /**
     * Die angepasste Klasse, oder null: schon angepasst (already[0] = true) oder nicht wie erwartet. Die Namen von
     * KeyBinding.isPressed/isKeyDown gelten als SRG (func_151468_f/func_151470_d) und als MCP.
     */
    static byte[] patch(String transformedName, byte[] basicClass, boolean[] already) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean done;
        if (INPUT.equals(transformedName)) {
            done = input(method(node, "run", "()V"), already);
        } else if (OUTPUT.equals(transformedName)) {
            done = output(method(node, "run", "()V"), already);
        } else if (CONNECTION.equals(transformedName)) {
            done = connection(method(node, "onConnection", "(L" + EVENT + ";)V"), already);
        } else {
            return null;
        }
        if (!done) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) {
                return m;
            }
        }
        return null;
    }

    private static boolean input(MethodNode m, boolean[] already) {
        if (m == null) {
            return false;
        }
        if (ReachTransformer.calls(m, HOOK)) {
            already[0] = true;
            return false;
        }
        List<MethodInsnNode> keys = new ArrayList<MethodInsnNode>();
        List<MethodInsnNode> available = new ArrayList<MethodInsnNode>();
        List<MethodInsnNode> writes = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode) || insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (KEY.equals(call.owner) && "()Z".equals(call.desc)
                    && ("func_151468_f".equals(call.name) || "isPressed".equals(call.name)) && voiceKey(call)) {
                keys.add(call);
            } else if ("javax/sound/sampled/AudioInputStream".equals(call.owner) && "available".equals(call.name)
                    && "()I".equals(call.desc)) {
                available.add(call);
            } else if ("java/io/DataOutputStream".equals(call.owner) && "write".equals(call.name)
                    && "([B)V".equals(call.desc)) {
                writes.add(call);
            }
        }
        if (keys.size() != 2 || available.size() != 1 || writes.size() != 1) {
            return false;
        }
        for (MethodInsnNode call : keys) {
            m.instructions.set(call, hook("talking", "(L" + KEY + ";)Z"));
        }
        m.instructions.set(available.get(0), hook("available", "(Ljavax/sound/sampled/AudioInputStream;)I"));
        m.instructions.set(writes.get(0), hook("send", "(Ljava/io/DataOutputStream;[B)V"));
        return true;
    }

    /** Gilt der Aufruf der Taste MekanismKeyHandler.voiceKey (direkt davor GETSTATIC)? */
    private static boolean voiceKey(MethodInsnNode call) {
        AbstractInsnNode before = call.getPrevious();
        while (before != null && before.getOpcode() < 0) {
            before = before.getPrevious();
        }
        return before != null && before.getOpcode() == Opcodes.GETSTATIC
                && KEY_HANDLER.equals(((FieldInsnNode) before).owner)
                && "voiceKey".equals(((FieldInsnNode) before).name);
    }

    private static boolean output(MethodNode m, boolean[] already) {
        if (m == null) {
            return false;
        }
        if (ReachTransformer.calls(m, HOOK)) {
            already[0] = true;
            return false;
        }
        List<MethodInsnNode> writes = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEINTERFACE
                    && "javax/sound/sampled/SourceDataLine".equals(((MethodInsnNode) insn).owner)
                    && "write".equals(((MethodInsnNode) insn).name)
                    && "([BII)I".equals(((MethodInsnNode) insn).desc)) {
                writes.add((MethodInsnNode) insn);
            }
        }
        if (writes.size() != 1) {
            return false;
        }
        m.instructions.set(writes.get(0), hook("play", "(Ljavax/sound/sampled/SourceDataLine;[BII)I"));
        return true;
    }

    private static boolean connection(MethodNode m, boolean[] already) {
        if (m == null) {
            return false;
        }
        if (ReachTransformer.calls(m, HOOK)) {
            already[0] = true;
            return false;
        }
        MethodInsnNode check = null;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.GETFIELD && "voiceServerEnabled".equals(((FieldInsnNode) insn).name)) {
                AbstractInsnNode next = insn.getNext();
                while (next != null && next.getOpcode() < 0) {
                    next = next.getNext();
                }
                if (next instanceof MethodInsnNode && "val".equals(((MethodInsnNode) next).name)
                        && "()Z".equals(((MethodInsnNode) next).desc)) {
                    if (check != null) {
                        return false;
                    }
                    check = (MethodInsnNode) next;
                }
            }
        }
        if (check == null) {
            return false;
        }
        InsnList insert = new InsnList();
        insert.add(new VarInsnNode(Opcodes.ALOAD, (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1));
        insert.add(hook("connecting", "(ZL" + EVENT + ";)Z"));
        m.instructions.insert(check, insert);
        m.maxStack = Math.max(m.maxStack, 2);
        return true;
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, name, desc, false);
    }
}
