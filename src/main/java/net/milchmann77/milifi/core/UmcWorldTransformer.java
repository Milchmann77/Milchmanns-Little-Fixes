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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Universal Mod Core: World.getEntity(net.minecraft.entity.Entity) gibt sein Ergebnis vor jedem
 * ARETURN an
 *
 *   result = UmcEntities.found(result, this, entity)
 *
 * - ein Spieler, der in der Liste der Welt fehlt, wird nachgetragen statt null (siehe
 * compat/UmcEntities). Sieht die Methode anders aus als erwartet oder ist sie schon angepasst,
 * bleibt die Klasse unveraendert.
 */
public class UmcWorldTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "cam72cam.mod.world.World";
    static final String METHOD = "getEntity";
    static final String DESC = "(Lnet/minecraft/entity/Entity;)Lcam72cam/mod/entity/Entity;";
    static final String HOOK = "net/milchmann77/milifi/compat/UmcEntities";
    static final String HOOK_DESC = "(Lcam72cam/mod/entity/Entity;Lcam72cam/mod/world/World;Lnet/minecraft/entity/Entity;)"
            + "Lcam72cam/mod/entity/Entity;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int count = patch(node);
            if (count <= 0) {
                LOG.warn("Universal Mod Core: {} sieht anders aus als erwartet - bleibt unveraendert.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Universal Mod Core: {} angepasst - ein Spieler, der in der Entity-Liste einer Welt fehlt, wird "
                    + "nachgetragen (kein Absturz in MinecraftClient.getPlayer mit BetterPortals).", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Universal Mod Core: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Haengt den Haken vor jedes ARETURN von getEntity(Entity). Liefert die Zahl der Stellen, 0 = nichts getan. */
    static int patch(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!METHOD.equals(method.name) || !DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0
                    || method.instructions.size() == 0) {
                continue;
            }
            List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) insn).owner)) {
                    return 0; // schon angepasst
                }
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    returns.add(insn);
                }
            }
            for (AbstractInsnNode ret : returns) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "found", HOOK_DESC, false));
                method.instructions.insertBefore(ret, hook);
            }
            // auf dem Stapel: Ergebnis + this + entity
            method.maxStack = Math.max(method.maxStack, 3);
            return returns.size();
        }
        return 0;
    }
}
