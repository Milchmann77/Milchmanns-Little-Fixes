package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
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
 * SVG statt PNG fuer Texturen (client/SvgTextures): Jede Textur holt Minecraft ueber
 * FallbackResourceManager.getResource - ein Manager je Namensraum (minecraft, milifi, ...), mit allen
 * Ressourcenpaketen in ihrer Reihenfolge.
 *
 *   FallbackResourceManager.getResource(ResourceLocation)
 *     am Anfang: IResource r = SvgTextures.resource(this.resourcePacks, this.frmMetadataSerializer, location);
 *     if (r != null) return r; - sonst sucht Minecraft wie immer
 *
 * Die beiden Felder werden ueber ihren Typ gefunden (List, MetadataSerializer - je genau eines), die Methode ueber
 * MCP- oder SRG-Namen. Eingefuegt wird ein Sprung mit einem Frame (gleiche Locals, IResource auf dem Stack); sonst
 * bleibt die Methode unveraendert. Universal Tweaks gibt der Klasse per Mixin nur eine neue Methode (hasResource) und
 * beruehrt getResource nicht. Ruft die Methode SvgTextures schon auf, ist sie schon angepasst.
 */
public class SvgTextureTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "net.minecraft.client.resources.FallbackResourceManager";
    static final String OWNER = "net/minecraft/client/resources/FallbackResourceManager";
    static final String METHOD_DESC = "(Lnet/minecraft/util/ResourceLocation;)"
            + "Lnet/minecraft/client/resources/IResource;";
    static final String LIST_DESC = "Ljava/util/List;";
    static final String SERIALIZER_DESC = "Lnet/minecraft/client/resources/data/MetadataSerializer;";
    static final String RESOURCE = "net/minecraft/client/resources/IResource";

    static final String HOOK = "net/milchmann77/milifi/client/SvgTextures";
    static final String HOOK_DESC = "(Ljava/util/List;" + SERIALIZER_DESC
            + "Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/client/resources/IResource;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            boolean[] already = new boolean[1];
            byte[] patched = patch(basicClass, already);
            if (patched != null) {
                LOG.info("SVG-Texturen: Liegt neben einer angefragten .png eine .svg im selben oder einem hoeheren "
                        + "Ressourcenpaket, zeichnet milifi die SVG.");
                return patched;
            }
            if (!already[0]) {
                LOG.warn("SVG-Texturen: FallbackResourceManager sieht anders aus als erwartet - Texturen bleiben PNG.");
            }
        } catch (RuntimeException e) {
            LOG.error("SVG-Texturen: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /** Die angepasste Klasse, oder null: schon angepasst (already[0] = true) oder nicht wie erwartet. */
    static byte[] patch(byte[] basicClass, boolean[] already) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        FieldNode packs = field(node, LIST_DESC);
        FieldNode serializer = field(node, SERIALIZER_DESC);
        for (MethodNode m : node.methods) {
            if (!("func_110536_a".equals(m.name) || "getResource".equals(m.name)) || !METHOD_DESC.equals(m.desc)) {
                continue;
            }
            if (ReachTransformer.calls(m, HOOK)) {
                already[0] = true;
                return null;
            }
            if (packs == null || serializer == null || (m.access & Opcodes.ACC_STATIC) != 0) {
                return null;
            }
            LabelNode minecraft = new LabelNode();
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, packs.name, LIST_DESC));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, serializer.name, SERIALIZER_DESC));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "resource", HOOK_DESC, false));
            hook.add(new InsnNode(Opcodes.DUP));
            hook.add(new JumpInsnNode(Opcodes.IFNULL, minecraft));
            hook.add(new InsnNode(Opcodes.ARETURN));
            hook.add(minecraft);
            // dieselben Locals wie beim Eintritt (this, location), auf dem Stack das null
            hook.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {RESOURCE}));
            hook.add(new InsnNode(Opcodes.POP));
            m.instructions.insert(hook);
            m.maxStack = Math.max(m.maxStack, 3);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Das einzige nicht statische Feld mit diesem Typ, sonst null. */
    static FieldNode field(ClassNode node, String desc) {
        FieldNode found = null;
        for (FieldNode f : node.fields) {
            if (desc.equals(f.desc) && (f.access & Opcodes.ACC_STATIC) == 0) {
                if (found != null) {
                    return null;
                }
                found = f;
            }
        }
        return found;
    }
}
