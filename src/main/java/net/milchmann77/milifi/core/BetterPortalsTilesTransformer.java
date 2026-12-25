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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * BetterPortals: PortalTileEntityAccessor.getTileEntitiesList() sucht nur noch neu,
 * wenn sich die Lage geaendert hat (compat/BetterPortalsTiles). Die Methode beginnt
 * jetzt mit
 *
 *   if (this.milifi$tick == BetterPortalsTiles.key(this.world)) return this.tileEntitiesList;
 *   this.milifi$tick = BetterPortalsTiles.key(this.world);
 *
 * und das neue Feld long milifi$tick (anfangs 0, key() ist nie 0). Danach laeuft sie
 * wie bisher. Sieht die Klasse anders aus als erwartet, bleibt sie unveraendert.
 */
public class BetterPortalsTilesTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "de.johni0702.minecraft.betterportals.common.tile.PortalTileEntityAccessor";
    static final String OWNER = "de/johni0702/minecraft/betterportals/common/tile/PortalTileEntityAccessor";
    static final String METHOD = "getTileEntitiesList";
    static final String DESC = "()Ljava/util/List;";
    static final String FIELD = "milifi$tick";
    static final String HOOK = "net/milchmann77/milifi/compat/BetterPortalsTiles";
    static final String HOOK_DESC = "(Lnet/minecraft/world/World;)J";
    static final String WORLD_DESC = "Lnet/minecraft/world/World;";
    static final String LIST_DESC = "Ljava/util/List;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!patch(node)) {
                LOG.warn("BetterPortals: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("BetterPortals: Portal-TileEntities (Mekanism-Teleporter) werden nur noch neu gesucht, wenn sich"
                    + " die geladenen TileEntities aendern oder ein neuer Tick beginnt - nicht bei jeder"
                    + " Kollisionspruefung.");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("BetterPortals: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
            return basicClass;
        }
    }

    /** Feld und Abfrage an den Anfang von getTileEntitiesList. false, wenn etwas nicht passt. */
    static boolean patch(ClassNode node) {
        if (!hasField(node, "world", WORLD_DESC) || !hasField(node, "tileEntitiesList", LIST_DESC)
                || hasField(node, FIELD, "J")) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (!METHOD.equals(method.name) || !DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) != 0
                    || method.instructions.size() == 0) {
                continue;
            }
            AbstractInsnNode anchor = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() >= 0) {
                    break;
                }
                if (insn instanceof FrameNode) {
                    return false;   // ein Frame am Anfang: dann passt F_SAME nicht
                }
                anchor = insn;
            }
            LabelNode search = new LabelNode();
            InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, FIELD, "J"));
            check.add(key());
            check.add(new InsnNode(Opcodes.LCMP));
            check.add(new JumpInsnNode(Opcodes.IFNE, search));
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, "tileEntitiesList", LIST_DESC));
            check.add(new InsnNode(Opcodes.ARETURN));
            check.add(search);
            check.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            check.add(new VarInsnNode(Opcodes.ALOAD, 0));
            check.add(key());
            check.add(new FieldInsnNode(Opcodes.PUTFIELD, OWNER, FIELD, "J"));
            if (anchor == null) {
                method.instructions.insert(check);
            } else {
                method.instructions.insert(anchor, check);
            }
            method.maxStack = Math.max(method.maxStack, 4);
            node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, FIELD, "J", null, null));
            return true;
        }
        return false;
    }

    /** BetterPortalsTiles.key(this.world) - legt einen long auf den Stapel. */
    private static InsnList key() {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, "world", WORLD_DESC));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "key", HOOK_DESC, false));
        return list;
    }

    private static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode field : node.fields) {
            if (name.equals(field.name) && desc.equals(field.desc)) {
                return true;
            }
        }
        return false;
    }
}
