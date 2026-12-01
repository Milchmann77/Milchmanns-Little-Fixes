package net.milchmann77.milifi.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.12.2 baut für jede {@code @SubscribeEvent}-Methode eine kleine Klasse ({@code ASMEventHandler.createWrapper}).
 * Der Zähler für den Klassennamen ({@code IDs++}) und der Zwischenspeicher ({@code HashMap cache}) sind dabei nicht
 * threadsicher. Melden zwei Threads gleichzeitig dieselbe Methode zum ersten Mal an, bekommen beide denselben
 * Klassennamen, und der zweite stirbt mit {@code LinkageError: attempted duplicate class definition}.
 * <p>
 * Im Einzelspieler passiert das mit Immersive Vehicles (MTS 22.10.0): Der Client legt beim Betreten der Welt seine
 * {@code WrapperWorld} an, schickt dem Server {@code PacketWorldSavedDataRequest} und meldet sie danach am Event-Bus
 * an. Der Server bearbeitet dieses Paket im Netzwerk-Thread, legt dort seine eigene {@code WrapperWorld} an und meldet
 * sie ebenfalls an. Kommt es dabei zum LinkageError, trennt FML die Verbindung ("A fatal error has occurred, this
 * connection is terminated") und der Einzelspieler-Server fährt herunter.
 * <p>
 * Macht aus dem alten Rumpf von {@code createWrapper} die Methode {@code private static synchronized
 * milifi$createWrapper(ASMEventHandler, Method)} und lässt {@code createWrapper} nur noch diese aufrufen. Damit legen
 * alle Threads diese Klassen nacheinander an. Das gilt für jede Mod, nicht nur für Immersive Vehicles; Kosten fallen
 * nur beim Anmelden an, nicht beim Auslösen von Events.
 */
public class ForgeEventBusTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.minecraftforge.fml.common.eventhandler.ASMEventHandler";
    static final String OWNER = "net/minecraftforge/fml/common/eventhandler/ASMEventHandler";
    static final String METHOD = "createWrapper";
    static final String DESC = "(Ljava/lang/reflect/Method;)Ljava/lang/Class;";
    static final String LOCKED = "milifi$createWrapper";
    static final String LOCKED_DESC = "(L" + OWNER + ";Ljava/lang/reflect/Method;)Ljava/lang/Class;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Forge: Event-Empfaenger werden nacheinander angelegt - kein LinkageError mehr, wenn sich zwei Threads gleichzeitig anmelden (z. B. Immersive Vehicles im Einzelspieler).");
                return patched;
            }
            LOG.warn("Forge: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist.");
        } catch (RuntimeException e) {
            LOG.error("Forge: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode original = null;
        for (MethodNode m : node.methods) {
            if (LOCKED.equals(m.name)) {
                return null;
            }
            if (METHOD.equals(m.name) && DESC.equals(m.desc)
                    && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0) {
                original = m;
            }
        }
        if (original == null) {
            return null;
        }

        String[] exceptions = original.exceptions == null ? null : original.exceptions.toArray(new String[0]);
        MethodNode entry = new MethodNode(original.access, METHOD, DESC, original.signature, exceptions);
        entry.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        entry.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        entry.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, LOCKED, LOCKED_DESC, false));
        entry.instructions.add(new InsnNode(Opcodes.ARETURN));
        entry.maxStack = 2;
        entry.maxLocals = 2;

        // Statisch mit dem bisherigen "this" als erstem Parameter: Die lokalen Variablen behalten ihre Plätze, Rumpf und
        // Stack-Map-Frames bleiben unverändert gültig. Eine static synchronized Methode sperrt ASMEventHandler.class.
        original.name = LOCKED;
        original.desc = LOCKED_DESC;
        original.signature = null;
        original.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_SYNTHETIC;
        if (original.localVariables != null) {
            for (LocalVariableNode local : original.localVariables) {
                if (local.index == 0 && "this".equals(local.name)) {
                    local.name = "handler";
                }
            }
        }
        node.methods.add(entry);

        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
