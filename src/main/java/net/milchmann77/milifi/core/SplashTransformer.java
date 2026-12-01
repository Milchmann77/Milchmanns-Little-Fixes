package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Haengt den Ladezeit-Balken (client/SplashLoadTime) in Forges Ladebildschirm.
 *
 * Der Ladebildschirm zeichnet in einer inneren Klasse von SplashProgress (ein
 * Runnable, je nach Forge-Version SplashProgress$2 oder $3) Bild fuer Bild in
 * seiner Schleife. Am Ende jedes Bildes holt er sich die Sperre
 * (SplashProgress.mutex.acquireUninterruptibly()) und zeigt das Bild an. Genau
 * davor kommt der Aufruf SplashLoadTime.render() - der Stapel ist dort leer,
 * es aendert sich also nichts an der Logik drumherum.
 *
 * Gesucht wird nach diesem Muster, nicht nach dem Namen der inneren Klasse.
 * Fehlt es, bleibt der Ladebildschirm, wie er ist.
 */
public class SplashTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String PREFIX = "net.minecraftforge.fml.client.SplashProgress$";
    private static final String SPLASH = "net/minecraftforge/fml/client/SplashProgress";
    private static final String HOOK = "net/milchmann77/milifi/client/SplashLoadTime";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith(PREFIX)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            boolean patched = false;
            for (MethodNode method : node.methods) {
                if ("run".equals(method.name) && "()V".equals(method.desc) && patch(method)) {
                    patched = true;
                }
            }
            if (!patched) {
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("Ladebildschirm: Ladezeit-Balken eingehaengt ({}).", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Ladebildschirm: {} liess sich nicht anpassen - ohne Ladezeit-Balken.", transformedName, e);
            return basicClass;
        }
    }

    /** Vor dem ersten mutex.acquireUninterruptibly() der Methode; true, wenn gefunden. */
    private static boolean patch(MethodNode method) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.GETSTATIC) {
                continue;
            }
            FieldInsnNode field = (FieldInsnNode) insn;
            AbstractInsnNode next = insn.getNext();
            if (SPLASH.equals(field.owner) && "mutex".equals(field.name) && next instanceof MethodInsnNode
                    && "acquireUninterruptibly".equals(((MethodInsnNode) next).name)) {
                method.instructions.insertBefore(insn,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "render", "()V", false));
                return true;
            }
        }
        return false;
    }
}
