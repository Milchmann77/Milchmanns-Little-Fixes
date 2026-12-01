package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Faelle auf Leitern und im Wasser je gemeldeter Bewegung zuruecksetzen statt
 * nur einmal pro Tick - siehe util/FallReset.
 *
 * Am Anfang von EntityPlayerMP.handleFalling(double, boolean) (SRG
 * func_71122_b) kommt ein Aufruf FallReset.beforeFalling(this). Der Rest der
 * Methode bleibt, wie er ist. Fehlt die Methode (andere Version), bleibt die
 * Klasse unveraendert.
 */
public class FallDamageTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String TARGET = "net.minecraft.entity.player.EntityPlayerMP";
    private static final String DESC = "(DZ)V";
    private static final String HOOK = "net/milchmann77/milifi/util/FallReset";
    private static final String HOOK_DESC = "(Lnet/minecraft/entity/EntityLivingBase;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            boolean patched = false;
            for (MethodNode method : node.methods) {
                if (DESC.equals(method.desc)
                        && ("handleFalling".equals(method.name) || "func_71122_b".equals(method.name))) {
                    InsnList hook = new InsnList();
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "beforeFalling", HOOK_DESC, false));
                    method.instructions.insert(hook);
                    patched = true;
                }
            }
            if (!patched) {
                LOG.warn("Fallschaden: handleFalling in {} nicht gefunden - bleibt, wie es ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("Fallschaden: Leitern und Wasser setzen den Fall jetzt bei jeder Bewegung zurueck ({}).",
                    transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Fallschaden: {} liess sich nicht anpassen.", transformedName, e);
            return basicClass;
        }
    }
}
