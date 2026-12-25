package net.milchmann77.milifi.core;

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
 * Echte Vektoren aus SVG-Texturen (client/SvgVectors), seit 25.12.2026 - Minecrafts und OptiFines Fassung:
 *
 *   RenderGlobal.renderBlockLayer(BlockRenderLayer), die private, die nur noch zeichnet
 *     SvgVectors.beginTerrain(); this.renderContainer.renderChunkLayer(layer); SvgVectors.end();
 *
 *   RenderItem.renderModel(IBakedModel, ItemStack) - jedes Item, ausser dem Verzauberungsglanz
 *     am Anfang SvgVectors.beginItem(model), vor jedem return SvgVectors.end()
 *
 *   ItemLayerModel.getQuadsForSprite(tint, sprite, format, transform) von Forge - baut flache Items
 *     am Anfang: ImmutableList q = SvgItemModel.quads(tint, sprite, format, transform); if (q != null) return q;
 *     (die Raender folgen dem Umriss der SVG statt den Pixeln)
 *
 * Keine neuen Locals, nur in der letzten ein Sprung mit einem Frame. Sieht eine Klasse anders aus als erwartet, bleibt
 * sie, wie sie ist, und dort gilt weiter die Pixeltextur.
 */
public class SvgVectorTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TERRAIN = "net.minecraft.client.renderer.RenderGlobal";
    static final String ITEMS = "net.minecraft.client.renderer.RenderItem";
    static final String CONTAINER = "net/minecraft/client/renderer/ChunkRenderContainer";
    static final String LAYER_DESC = "(Lnet/minecraft/util/BlockRenderLayer;)V";
    static final String MODEL = "Lnet/minecraft/client/renderer/block/model/IBakedModel;";
    static final String ITEM_DESC = "(" + MODEL + "Lnet/minecraft/item/ItemStack;)V";
    static final String HOOK = "net/milchmann77/milifi/client/SvgVectors";

    static final String FLAT = "net.minecraftforge.client.model.ItemLayerModel";
    static final String LIST = "com/google/common/collect/ImmutableList";
    static final String FLAT_DESC = "(ILnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
            + "Lnet/minecraft/client/renderer/vertex/VertexFormat;Ljava/util/Optional;)L" + LIST + ";";
    static final String FLAT_HOOK = "net/milchmann77/milifi/client/SvgItemModel";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(TERRAIN.equals(transformedName) || ITEMS.equals(transformedName)
                || FLAT.equals(transformedName))) {
            return basicClass;
        }
        boolean terrain = TERRAIN.equals(transformedName);
        boolean flat = FLAT.equals(transformedName);
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            for (MethodNode m : node.methods) {
                if (ReachTransformer.calls(m, flat ? FLAT_HOOK : HOOK)) {
                    return basicClass;
                }
            }
            if (!(flat ? patchFlat(node) : terrain ? patchTerrain(node) : patchItems(node))) {
                LOG.warn("SVG-Vektoren: {} sieht anders aus als erwartet - {}.", transformedName, flat
                        ? "die Raender flacher Items folgen weiter den Pixeln" : terrain
                        ? "auf Bloecken gilt weiter die Pixeltextur" : "auf Items gilt weiter die Pixeltextur");
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("SVG-Vektoren: {} angepasst - {}.", transformedName, flat
                    ? "die Raender flacher Items folgen dem Umriss ihrer SVG" : terrain
                    ? "die Grafikkarte zeichnet SVG-Texturen auf Bloecken aus ihren Formen"
                    : "die Grafikkarte zeichnet SVG-Texturen auf Items aus ihren Formen");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("SVG-Vektoren: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
            return basicClass;
        }
    }

    private static boolean patchTerrain(ClassNode node) {
        MethodInsnNode call = null;
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (!LAYER_DESC.equals(m.desc)) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.INVOKEVIRTUAL && CONTAINER.equals(((MethodInsnNode) n).owner)
                        && LAYER_DESC.equals(((MethodInsnNode) n).desc)) {
                    if (call != null) {
                        return false;
                    }
                    call = (MethodInsnNode) n;
                    method = m;
                }
            }
        }
        if (call == null) {
            return false;
        }
        // Auf dem Stapel liegen schon renderContainer und die Ebene - die Haken nehmen und geben nichts.
        method.instructions.insertBefore(call, hook("beginTerrain", "()V"));
        method.instructions.insert(call, hook("end", "()V"));
        return true;
    }

    private static boolean patchItems(ClassNode node) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (ITEM_DESC.equals(m.desc) && (m.access & Opcodes.ACC_STATIC) == 0
                    && ("func_191961_a".equals(m.name) || "renderModel".equals(m.name))) {
                if (found != null) {
                    return false;
                }
                found = m;
            }
        }
        if (found == null) {
            return false;
        }
        for (AbstractInsnNode n = found.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.RETURN) {
                found.instructions.insertBefore(n, hook("end", "()V"));
            }
        }
        InsnList start = new InsnList();
        start.add(new VarInsnNode(Opcodes.ALOAD, 1));
        start.add(hook("beginItem", "(" + MODEL + ")V"));
        found.instructions.insert(start);
        found.maxStack = Math.max(found.maxStack, 1);
        return true;
    }

    private static boolean patchFlat(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!"getQuadsForSprite".equals(m.name) || !FLAT_DESC.equals(m.desc)
                    || (m.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            LabelNode forge = new LabelNode();
            InsnList start = new InsnList();
            start.add(new VarInsnNode(Opcodes.ILOAD, 0));
            start.add(new VarInsnNode(Opcodes.ALOAD, 1));
            start.add(new VarInsnNode(Opcodes.ALOAD, 2));
            start.add(new VarInsnNode(Opcodes.ALOAD, 3));
            start.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FLAT_HOOK, "quads", FLAT_DESC, false));
            start.add(new InsnNode(Opcodes.DUP));
            start.add(new JumpInsnNode(Opcodes.IFNULL, forge));
            start.add(new InsnNode(Opcodes.ARETURN));
            start.add(forge);
            // dieselben Locals wie beim Eintritt, auf dem Stapel das null
            start.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {LIST}));
            start.add(new InsnNode(Opcodes.POP));
            m.instructions.insert(start);
            m.maxStack = Math.max(m.maxStack, 4);
            return true;
        }
        return false;
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, name, desc, false);
    }
}
