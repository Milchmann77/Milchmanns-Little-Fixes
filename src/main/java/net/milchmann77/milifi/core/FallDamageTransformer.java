package net.milchmann77.milifi.core;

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
 * Faelle:
 *
 *   EntityPlayerMP.handleFalling(double, boolean) (SRG func_71122_b): Am Anfang kommt ein Aufruf
 *     FallReset.beforeFalling(this) - Faelle auf Leitern und im Wasser je gemeldeter Bewegung zuruecksetzen statt nur
 *     einmal pro Tick, siehe util/FallReset.
 *   Entity.onEntityUpdate() (SRG func_70030_z): Hinter die -64.0, unter der die Leere schadet, kommt
 *     V10verlapSync.voidY(wert, this) - in Dimensionen, die V10verlap nach unten verlinkt, erst unter dessen Grenze
 *     (compat/V10verlapSync). Cubic Chunks ersetzt die -64.0 per Mixin durch den Boden der Welt minus 64; steht dessen
 *     Aufruf schon dahinter, kommt der Haken nach ihm, sonst setzt Mixin ihn spaeter davor.
 *
 * Fehlt eine Stelle (andere Version), bleibt die Klasse unveraendert.
 */
public class FallDamageTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String TARGET = "net.minecraft.entity.player.EntityPlayerMP";
    private static final String DESC = "(DZ)V";
    private static final String HOOK = "net/milchmann77/milifi/util/FallReset";
    private static final String HOOK_DESC = "(Lnet/minecraft/entity/EntityLivingBase;)V";
    private static final String ENTITY = "net.minecraft.entity.Entity";
    private static final String VOID_HOOK = "net/milchmann77/milifi/compat/V10verlapSync";
    private static final String VOID_DESC = "(DLnet/minecraft/entity/Entity;)D";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (ENTITY.equals(transformedName)) {
            return this.voidDepth(transformedName, basicClass);
        }
        if (!TARGET.equals(transformedName)) {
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

    private byte[] voidDepth(String transformedName, byte[] basicClass) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!voidDepth(node)) {
                LOG.warn("Void-Schaden: die Grenze in {} nicht gefunden - bleibt, wie sie ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("Void-Schaden: faengt in Dimensionen, die V10verlap nach unten verlinkt, erst unter dessen Grenze an "
                    + "({}).", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Void-Schaden: {} liess sich nicht anpassen.", transformedName, e);
            return basicClass;
        }
    }

    /** onEntityUpdate: hinter die -64.0 (oder hinter den Ersatz von Cubic Chunks) V10verlapSync.voidY(wert, this). */
    static boolean voidDepth(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"()V".equals(method.desc)
                    || !("onEntityUpdate".equals(method.name) || "func_70030_z".equals(method.name))) {
                continue;
            }
            AbstractInsnNode limit = null;
            int found = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof LdcInsnNode && Double.valueOf(-64.0D).equals(((LdcInsnNode) insn).cst)) {
                    limit = insn;
                    found++;
                }
            }
            if (found != 1) {
                return false;
            }
            AbstractInsnNode after = limit.getNext();
            while (after != null && after.getOpcode() < 0) {
                after = after.getNext();
            }
            if (after instanceof MethodInsnNode && "(D)D".equals(((MethodInsnNode) after).desc)) {
                limit = after;
            }
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, VOID_HOOK, "voidY", VOID_DESC, false));
            method.instructions.insert(limit, hook);
            return true;
        }
        return false;
    }
}
