package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Bilderrahmen von LittleFrames zeigen SVG-Dateien und Bilder in der Adresse selbst (client/FramePictures,
 * util/FrameAddress), seit 25.12.2026. Geprueft mit LittleFrames 1.1.4 fuer 1.12.2 ("NO WATERMEDIA").
 *
 *   TextureSeeker           laedt in einem eigenen Thread
 *     Konstruktor             Name des Threads mit FrameAddress.brief(cache.url)
 *     load                    am Anfang: byte[] b = FramePictures.embedded(url); if (b != null) return b;
 *                             getContentType() geht durch FramePictures.contentType(typ, url)
 *     readType(byte[])        am Anfang: String s = FramePictures.type(b); if (s != null) return s;
 *     run                     FramePictures.read(in) statt ImageIO.read(in)
 *   TextureCache
 *     uploadFrame             am Anfang: int id = FramePictures.upload(bild); if (id != 0) return id;
 *     remove                  FramePictures.delete(id) statt GlStateManager.deleteTexture(id)
 *   CreativeFrameTileRenderer.render, LittleFrame.renderTick (der Rahmen aus LittleTiles)
 *                             FramePictures.texture(display.texture()); FramePictures.draw(tessellator) statt draw()
 *   LittleFrame.getUrl      am Anfang: if (FrameAddress.fixed(url)) return url; - sonst suchte es in jedem Bild
 *                           zweimal im ganzen Base64 nach $(name) und $(uuid)
 *   GuiUrlTextfield         writeText: was FramePictures.pasted(text) daraus macht
 *     getTooltip              am Anfang: ArrayList l = FramePictures.tooltip(text); if (l != null) return l;
 *   SubGuiCreativeFrame, SubGuiLittleFrame
 *     createControls          Laenge der Adresse FramePictures.addressLength() statt 512
 *     isValidURL              am Anfang: if (FrameAddress.embedded(url)) return true; (Liste eigener Links)
 *   LittleFramesConfig.canUse  keine Warnung vor einer fremden Seite, wo gar keine ist; die Liste erlaubter Seiten gilt
 *
 * Jede Klasse fuer sich: Sieht eine anders aus als erwartet, bleibt sie, wie sie ist.
 */
public class LittleFramesTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String BASE = "team.creative.littleframes.";
    static final String SEEKER = BASE + "client.texture.TextureSeeker";
    static final String CACHE = BASE + "client.texture.TextureCache";
    static final String RENDERER = BASE + "client.CreativeFrameTileRenderer";
    static final String FRAME = BASE + "common.structure.LittleFrame";
    static final String FIELD = BASE + "client.gui.GuiUrlTextfield";
    static final String GUI = BASE + "client.gui.SubGuiCreativeFrame";
    static final String LITTLE_GUI = BASE + "client.gui.SubGuiLittleFrame";
    static final String CONFIG = BASE + "LittleFramesConfig";

    static final String PICTURES = "net/milchmann77/milifi/client/FramePictures";
    static final String ADDRESS = "net/milchmann77/milifi/util/FrameAddress";

    private static final String STRING = "java/lang/String";
    private static final String L_STRING = "Ljava/lang/String;";
    private static final String LIST = "java/util/ArrayList";
    private static final String IMAGE = "Ljava/awt/image/BufferedImage;";
    private static final String DISPLAY = "team/creative/littleframes/client/display/FrameDisplay";
    private static final String TESSELLATOR = "net/minecraft/client/renderer/Tessellator";
    private static final String GL_STATE = "net/minecraft/client/renderer/GlStateManager";
    private static final String TEXT_FIELD = "com/creativemd/creativecore/common/gui/controls/gui/GuiTextfield";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !transformedName.startsWith(BASE)) {
            return basicClass;
        }
        String simple = transformedName.substring(BASE.length());
        String what = what(transformedName);
        if (what == null) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            for (MethodNode m : node.methods) {
                if (ReachTransformer.calls(m, PICTURES) || ReachTransformer.calls(m, ADDRESS)) {
                    return basicClass;
                }
            }
            if (FRAME.equals(transformedName) && method(node, "getUrl", "(" + L_STRING + ")" + L_STRING) == null) {
                return basicClass;  // auf einem Server gibt es das alles nicht
            }
            if (!patch(transformedName, node)) {
                LOG.warn("Bilderrahmen: {} sieht anders aus als erwartet und bleibt, wie sie ist - {} geht nicht.",
                        simple, what);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.debug("Bilderrahmen: {} angepasst - {}.", simple, what);
            if (SEEKER.equals(transformedName)) {
                LOG.info("Bilderrahmen: LittleFrames laedt jetzt auch SVG-Dateien und Bilder als Base64.");
            }
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Bilderrahmen: " + simple + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
            return basicClass;
        }
    }

    /** Was an dieser Klasse haengt, fuer das Log; null = keine von diesen. */
    private static String what(String name) {
        switch (name) {
            case SEEKER:
                return "SVG und Base64";
            case CACHE:
            case RENDERER:
            case FRAME:
                return "echte Vektoren in Bilderrahmen";
            case FIELD:
                return "das Einfuegen von Bildern ins Adressfeld";
            case GUI:
            case LITTLE_GUI:
                return "eine lange Adresse im Fenster des Rahmens";
            case CONFIG:
                return "Base64 ohne Warnung im Fenster des Rahmens";
            default:
                return null;
        }
    }

    private static boolean patch(String name, ClassNode node) {
        switch (name) {
            case SEEKER:
                return seeker(node);
            case CACHE:
                return cache(node);
            case RENDERER:
                return renderer(node);
            case FRAME:
                return renderer(node) & urlOf(node);
            case FIELD:
                return field(node);
            case CONFIG:
                return config(node);
            default:
                return gui(node);
        }
    }

    // ------------------------------------------------------------------
    // Laden und Textur
    // ------------------------------------------------------------------

    private static boolean seeker(ClassNode node) {
        MethodNode init = method(node, "<init>", null);
        MethodNode load = method(node, "load", "(" + L_STRING + ")[B");
        MethodNode type = method(node, "readType", "([B)" + L_STRING);
        MethodNode run = method(node, "run", "()V");
        if (init == null || load == null || type == null || run == null) {
            return false;
        }
        AbstractInsnNode url = only(init, Opcodes.GETFIELD, CACHE.replace('.', '/'), "url", L_STRING);
        AbstractInsnNode content = only(load, Opcodes.INVOKEVIRTUAL, null, "getContentType", "()" + L_STRING);
        AbstractInsnNode read = only(run, Opcodes.INVOKESTATIC, "javax/imageio/ImageIO", "read",
                "(Ljava/io/InputStream;)" + IMAGE);
        if (url == null || content == null || read == null) {
            return false;
        }
        init.instructions.insert(url, hook(ADDRESS, "brief", "(" + L_STRING + ")" + L_STRING));

        InsnList checked = new InsnList();
        checked.add(new VarInsnNode(Opcodes.ALOAD, 0));
        checked.add(hook(PICTURES, "contentType", "(" + L_STRING + L_STRING + ")" + L_STRING));
        load.instructions.insert(content, checked);
        load.maxStack++;
        returnIfFound(load, new VarInsnNode(Opcodes.ALOAD, 0), null,
                hook(PICTURES, "embedded", "(" + L_STRING + ")[B"), "[B");
        returnIfFound(type, new VarInsnNode(Opcodes.ALOAD, 0), null, hook(PICTURES, "type", "([B)" + L_STRING), STRING);
        run.instructions.set(read, hook(PICTURES, "read", "(Ljava/io/InputStream;)" + IMAGE));
        return true;
    }

    private static boolean cache(ClassNode node) {
        MethodNode upload = method(node, "uploadFrame", "(" + IMAGE + "II)I");
        MethodNode remove = method(node, "remove", "()V");
        AbstractInsnNode delete = remove == null ? null : only(remove, Opcodes.INVOKESTATIC, GL_STATE, null, "(I)V");
        if (upload == null || (upload.access & Opcodes.ACC_STATIC) == 0 || delete == null) {
            return false;
        }
        LabelNode original = new LabelNode();
        InsnList start = new InsnList();
        start.add(new VarInsnNode(Opcodes.ALOAD, 0));
        start.add(hook(PICTURES, "upload", "(" + IMAGE + ")I"));
        start.add(new InsnNode(Opcodes.DUP));
        start.add(new JumpInsnNode(Opcodes.IFEQ, original));
        start.add(new InsnNode(Opcodes.IRETURN));
        start.add(original);
        start.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER}));
        start.add(new InsnNode(Opcodes.POP));
        upload.instructions.insert(start);
        upload.maxStack = Math.max(upload.maxStack, 2);
        remove.instructions.set(delete, hook(PICTURES, "delete", "(I)V"));
        return true;
    }

    /** Beide Renderer: texture() der Anzeige, danach ein- oder zweimal Tessellator.draw(). */
    private static boolean renderer(ClassNode node) {
        for (MethodNode m : node.methods) {
            AbstractInsnNode texture = only(m, Opcodes.INVOKEVIRTUAL, DISPLAY, "texture", "()I");
            if (texture == null) {
                continue;
            }
            int draws = 0;
            for (AbstractInsnNode n = texture.getNext(); n != null; n = n.getNext()) {
                if (is(n, Opcodes.INVOKEVIRTUAL, TESSELLATOR, null, "()V")) {
                    AbstractInsnNode draw = hook(PICTURES, "draw", "(L" + TESSELLATOR + ";)V");
                    m.instructions.set(n, draw);
                    n = draw;
                    draws++;
                }
            }
            m.instructions.insert(texture, hook(PICTURES, "texture", "(I)I"));
            return draws > 0;
        }
        return false;
    }

    private static boolean urlOf(ClassNode node) {
        MethodNode m = method(node, "getUrl", "(" + L_STRING + ")" + L_STRING);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            return false;
        }
        LabelNode original = new LabelNode();
        InsnList start = new InsnList();
        start.add(new VarInsnNode(Opcodes.ALOAD, 0));
        start.add(hook(ADDRESS, "fixed", "(" + L_STRING + ")Z"));
        start.add(new JumpInsnNode(Opcodes.IFEQ, original));
        start.add(new VarInsnNode(Opcodes.ALOAD, 0));
        start.add(new InsnNode(Opcodes.ARETURN));
        start.add(original);
        start.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(start);
        m.maxStack = Math.max(m.maxStack, 1);
        return true;
    }

    // ------------------------------------------------------------------
    // Fenster
    // ------------------------------------------------------------------

    private static boolean field(ClassNode node) {
        MethodNode tooltip = method(node, "getTooltip", "()L" + LIST + ";");
        if (tooltip == null || !TEXT_FIELD.equals(node.superName) || method(node, "writeText", null) != null) {
            return false;
        }
        returnIfFound(tooltip, new VarInsnNode(Opcodes.ALOAD, 0),
                new FieldInsnNode(Opcodes.GETFIELD, node.name, "text", L_STRING),
                hook(PICTURES, "tooltip", "(" + L_STRING + ")L" + LIST + ";"), LIST);

        // public void writeText(String text) {
        //     String s = FramePictures.pasted(text);
        //     if (s == null) return;
        //     if (s != text) { setCursorPositionZero(); setSelectionPos(this.text.length()); }
        //     super.writeText(s);
        // }
        MethodNode write = new MethodNode(Opcodes.ACC_PUBLIC, "writeText", "(" + L_STRING + ")V", null, null);
        LabelNode some = new LabelNode();
        LabelNode insert = new LabelNode();
        InsnList code = write.instructions;
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(hook(PICTURES, "pasted", "(" + L_STRING + ")" + L_STRING));
        code.add(new VarInsnNode(Opcodes.ASTORE, 2));
        code.add(new VarInsnNode(Opcodes.ALOAD, 2));
        code.add(new JumpInsnNode(Opcodes.IFNONNULL, some));
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(some);
        code.add(new FrameNode(Opcodes.F_APPEND, 1, new Object[] {STRING}, 0, null));
        code.add(new VarInsnNode(Opcodes.ALOAD, 2));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new JumpInsnNode(Opcodes.IF_ACMPEQ, insert));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "setCursorPositionZero", "()V", false));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "text", L_STRING));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, STRING, "length", "()I", false));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "setSelectionPos", "(I)V", false));
        code.add(insert);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 2));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, TEXT_FIELD, "writeText", "(" + L_STRING + ")V", false));
        code.add(new InsnNode(Opcodes.RETURN));
        write.maxStack = 2;
        write.maxLocals = 3;
        node.methods.add(write);
        return true;
    }

    private static boolean gui(ClassNode node) {
        MethodNode controls = method(node, "createControls", "()V");
        MethodNode valid = method(node, "isValidURL", "(" + L_STRING + ")Z");
        AbstractInsnNode length = controls == null ? null
                : only(controls, Opcodes.PUTFIELD, TEXT_FIELD, "maxLength", "I");
        AbstractInsnNode number = length == null ? null : length.getPrevious();
        if (!(number instanceof IntInsnNode) || ((IntInsnNode) number).operand != 512 || valid == null
                || (valid.access & Opcodes.ACC_STATIC) == 0) {
            return false;
        }
        controls.instructions.set(number, hook(PICTURES, "addressLength", "()I"));

        LabelNode original = new LabelNode();
        InsnList start = new InsnList();
        start.add(new VarInsnNode(Opcodes.ALOAD, 0));
        start.add(hook(ADDRESS, "embedded", "(" + L_STRING + ")Z"));
        start.add(new JumpInsnNode(Opcodes.IFEQ, original));
        start.add(new InsnNode(Opcodes.ICONST_1));
        start.add(new InsnNode(Opcodes.IRETURN));
        start.add(original);
        start.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        valid.instructions.insert(start);
        return true;
    }

    private static boolean config(ClassNode node) {
        MethodNode use = method(node, "canUse", "(Lnet/minecraft/entity/player/EntityPlayer;" + L_STRING + "Z)Z");
        if (use == null) {
            return false;
        }
        VarInsnNode warn = null;
        for (AbstractInsnNode n = use.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) n).var == 3) {
                if (warn != null) {
                    return false;
                }
                warn = (VarInsnNode) n;
            }
        }
        if (warn == null) {
            return false;
        }
        InsnList checked = new InsnList();
        checked.add(new VarInsnNode(Opcodes.ALOAD, 2));
        checked.add(hook(ADDRESS, "warn", "(Z" + L_STRING + ")Z"));
        use.instructions.insert(warn, checked);
        use.maxStack++;
        return true;
    }

    // ------------------------------------------------------------------
    // Bausteine
    // ------------------------------------------------------------------

    /** Am Anfang: T t = hook(wert); if (t != null) return t; - wert ist first, bei Bedarf mit getfield danach. */
    private static void returnIfFound(MethodNode m, AbstractInsnNode first, AbstractInsnNode second,
            MethodInsnNode hook, String type) {
        LabelNode original = new LabelNode();
        InsnList start = new InsnList();
        start.add(first);
        if (second != null) {
            start.add(second);
        }
        start.add(hook);
        start.add(new InsnNode(Opcodes.DUP));
        start.add(new JumpInsnNode(Opcodes.IFNULL, original));
        start.add(new InsnNode(Opcodes.ARETURN));
        start.add(original);
        // dieselben Locals wie beim Eintritt, auf dem Stapel das null
        start.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {type}));
        start.add(new InsnNode(Opcodes.POP));
        m.instructions.insert(start);
        m.maxStack = Math.max(m.maxStack, 2);
    }

    private static MethodInsnNode hook(String owner, String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, desc, false);
    }

    /** Die Methode mit diesem Namen (desc null = egal); null, wenn es sie nicht oder mehrmals gibt. */
    private static MethodNode method(ClassNode node, String name, String desc) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && (desc == null || desc.equals(m.desc))) {
                if (found != null) {
                    return null;
                }
                found = m;
            }
        }
        return found;
    }

    /** Die einzige solche Anweisung der Methode (owner oder name null = egal); null, wenn keine oder mehrere. */
    private static AbstractInsnNode only(MethodNode m, int opcode, String owner, String name, String desc) {
        AbstractInsnNode found = null;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (is(n, opcode, owner, name, desc)) {
                if (found != null) {
                    return null;
                }
                found = n;
            }
        }
        return found;
    }

    private static boolean is(AbstractInsnNode n, int opcode, String owner, String name, String desc) {
        if (n.getOpcode() != opcode) {
            return false;
        }
        if (n instanceof MethodInsnNode) {
            MethodInsnNode call = (MethodInsnNode) n;
            return (owner == null || owner.equals(call.owner)) && (name == null || name.equals(call.name))
                    && desc.equals(call.desc);
        }
        if (n instanceof FieldInsnNode) {
            FieldInsnNode field = (FieldInsnNode) n;
            return (owner == null || owner.equals(field.owner)) && (name == null || name.equals(field.name))
                    && desc.equals(field.desc);
        }
        return false;
    }
}
