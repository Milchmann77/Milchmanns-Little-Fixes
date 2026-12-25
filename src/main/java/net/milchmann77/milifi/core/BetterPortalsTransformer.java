package net.milchmann77.milifi.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * BetterPortals (0.3.7.7) bringt Mixin 0.7 mit und rechnet mit dessen Verhalten. Im
 * Modpack laeuft aber Mixin 0.8 von MixinBooter, und zwei Stellen passen nicht dazu.
 * Seine Mixin-Configs sind "required" - jeder Fehler laesst das Spiel abstuerzen.
 *
 * 1. MixinEntityRenderer_OF (mit OptiFine) und _NoOF lenken in renderWorldPass das
 *    "new Frustum(...)" um, mit @At("NEW") ohne Ziel. Mixin 0.7 nahm dann jedes NEW und
 *    pruefte die Signatur der Methode. Mixin 0.8 verlangt ein Ziel und stuerzt schon
 *    beim Start ab (NullPointerException in TargetSelector.parse, Absturzbericht vom
 *    6.12.2026). Jedes @At("NEW") ohne Ziel in BetterPortals' Mixins bekommt deshalb das
 *    Ziel, das seine Methode ohnehin verlangt: ihre Signatur, etwa
 *    (ClippingHelper)Frustum fuer "new Frustum(clippingHelper)" - genau das ruft OptiFine
 *    HD U G6 dort auf.
 * 2. MixinPlayerCubeMap_CC ruft PlayerCubeMap.setNeedSort() auf (@Shadow). Cubic Chunks
 *    0.0.1301 hat die Methode nicht mehr - seine Listen sortieren sich bei jedem Tick
 *    selbst. Das Laden einer Cubic-Chunks-Welt wuerde abstuerzen ("@Shadow method ...
 *    was not located"). Fehlt setNeedSort in PlayerCubeMap, fallen Shadow und Aufruf weg.
 * 3. ClientState.restoreState setzt beim Wechsel in eine Ansicht deren Kamera - die eine
 *    neue Ansicht erst hat, wenn sie einmal gezeichnet wurde. Ein Geraeusch aus ihrer Welt
 *    liess das Spiel vorher abstuerzen (WorldClient.playSound, Bericht vom 7.12.2026). Jetzt
 *    geht die Kamera ueber compat/BetterPortalsCamera: ohne Kamera nimmt die Ansicht ihren
 *    eigenen Spieler.
 *
 * Mixin laesst die Transformer ueber Mixin-Klassen laufen, bevor es sie einbaut (wie
 * beim FarPlaneTransformer). Laeuft noch Mixin 0.7, bleibt Punkt 1 aus.
 */
public class BetterPortalsTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String PREFIX = "de.johni0702.minecraft.";
    static final String CUBE_MAP_MIXIN = "de.johni0702.minecraft.view.impl.mixin.MixinPlayerCubeMap_CC";
    static final String PLAYER_CUBE_MAP = "io/github/opencubicchunks/cubicchunks/core/server/PlayerCubeMap.class";
    static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    static final String CLIENT_STATE = "de.johni0702.minecraft.view.impl.client.ClientState";
    static final String CAMERA_HOOK = "net/milchmann77/milifi/compat/BetterPortalsCamera";
    static final String ENTITY = "Lnet/minecraft/entity/Entity;";

    /** Mixin 0.8 oder neuer? null = noch nicht nachgesehen. */
    private Boolean mixin08;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith(PREFIX)) {
            return basicClass;
        }
        boolean clientState = CLIENT_STATE.equals(transformedName);
        if (!clientState && !transformedName.contains(".mixin.")) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int targets = !clientState && isMixin08() ? addNewTargets(node) : 0;
            int sorts = CUBE_MAP_MIXIN.equals(transformedName) && !cubeMapHasSetNeedSort() ? dropSetNeedSort(node) : 0;
            int cameras = clientState ? cameraFallback(node) : 0;
            if (targets + sorts + cameras == 0) {
                if (clientState) {
                    LOG.warn("BetterPortals: {} sieht anders aus als erwartet - Ansichten ohne Kamera koennen bei "
                            + "Geraeuschen weiter abstuerzen.", transformedName);
                }
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            if (targets > 0) {
                LOG.info("BetterPortals: {} - {} @At(\"NEW\") ohne Ziel bekommen ihr Ziel (Mixin 0.8 stuerzt sonst ab).",
                        transformedName, targets);
            }
            if (sorts > 0) {
                LOG.info("BetterPortals: {} - PlayerCubeMap.setNeedSort() gibt es in Cubic Chunks nicht mehr, der Aufruf "
                        + "faellt weg (Cubic Chunks sortiert selbst).", transformedName);
            }
            if (cameras > 0) {
                LOG.info("BetterPortals: {} - eine Ansicht ohne Kamera nimmt ihren Spieler (kein Absturz bei "
                        + "Geraeuschen aus der Welt hinter dem Portal).", transformedName);
            }
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("BetterPortals: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** @Redirect mit @At("NEW") ohne target/args: target = Signatur der Methode, z.B. (Lx;)Ly;. */
    static int addNewTargets(ClassNode node) {
        int added = 0;
        for (MethodNode method : node.methods) {
            Type returns = Type.getReturnType(method.desc);
            if (returns.getSort() != Type.OBJECT) {
                continue;
            }
            for (AnnotationNode redirect : annotations(method)) {
                if (!REDIRECT.equals(redirect.desc)) {
                    continue;
                }
                Object at = value(redirect, "at");
                if (!(at instanceof AnnotationNode)) {
                    continue;
                }
                AnnotationNode point = (AnnotationNode) at;
                if (!"NEW".equals(value(point, "value")) || value(point, "target") != null || value(point, "args") != null) {
                    continue;
                }
                if (point.values == null) {
                    point.values = new ArrayList<Object>();
                }
                point.values.add("target");
                point.values.add(method.desc);
                added++;
            }
        }
        return added;
    }

    /** Entfernt den @Shadow setNeedSort()V und ersetzt seine Aufrufe durch POP (das this). */
    static int dropSetNeedSort(ClassNode node) {
        MethodNode shadow = null;
        for (MethodNode method : node.methods) {
            if ("setNeedSort".equals(method.name) && "()V".equals(method.desc)) {
                for (AnnotationNode an : annotations(method)) {
                    if (SHADOW.equals(an.desc)) {
                        shadow = method;
                    }
                }
            }
        }
        if (shadow == null) {
            return 0;
        }
        node.methods.remove(shadow);
        int calls = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if ((insn.getOpcode() == Opcodes.INVOKEVIRTUAL || insn.getOpcode() == Opcodes.INVOKESPECIAL)
                        && node.name.equals(((MethodInsnNode) insn).owner) && "setNeedSort".equals(((MethodInsnNode) insn).name)
                        && "()V".equals(((MethodInsnNode) insn).desc)) {
                    InsnNode pop = new InsnNode(Opcodes.POP);
                    method.instructions.set(insn, pop);
                    insn = pop;
                    calls++;
                }
            }
        }
        return 1 + calls;
    }

    /**
     * restoreState: mc.setRenderViewEntity(this.renderViewEntity) wird zu
     * mc.setRenderViewEntity(BetterPortalsCamera.camera(this.renderViewEntity, this.thePlayer)).
     * 1, wenn angepasst; 0, wenn die Stelle fehlt oder schon angepasst ist.
     */
    static int cameraFallback(ClassNode node) {
        boolean player = false;
        for (FieldNode field : node.fields) {
            player |= "thePlayer".equals(field.name) && "Lnet/minecraft/client/entity/EntityPlayerSP;".equals(field.desc);
        }
        if (!player) {
            return 0;
        }
        for (MethodNode method : node.methods) {
            if (!"restoreState$bp_master_view".equals(method.name) || !"(Lnet/minecraft/client/Minecraft;)V".equals(method.desc)) {
                continue;
            }
            AbstractInsnNode found = null;
            int count = 0;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && CAMERA_HOOK.equals(((MethodInsnNode) insn).owner)) {
                    return 0;   // schon angepasst
                }
                if (insn.getOpcode() == Opcodes.GETFIELD && node.name.equals(((FieldInsnNode) insn).owner)
                        && "renderViewEntity".equals(((FieldInsnNode) insn).name) && ENTITY.equals(((FieldInsnNode) insn).desc)) {
                    AbstractInsnNode next = insn.getNext();
                    while (next != null && next.getOpcode() < 0) {
                        next = next.getNext();
                    }
                    if (next instanceof MethodInsnNode && next.getOpcode() == Opcodes.INVOKEVIRTUAL
                            && "net/minecraft/client/Minecraft".equals(((MethodInsnNode) next).owner)
                            && ("func_175607_a".equals(((MethodInsnNode) next).name)
                                    || "setRenderViewEntity".equals(((MethodInsnNode) next).name))
                            && ("(" + ENTITY + ")V").equals(((MethodInsnNode) next).desc)) {
                        found = insn;
                        count++;
                    }
                }
            }
            if (count != 1) {
                return 0;
            }
            InsnList fallback = new InsnList();
            fallback.add(new VarInsnNode(Opcodes.ALOAD, 0));
            fallback.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "thePlayer", "Lnet/minecraft/client/entity/EntityPlayerSP;"));
            fallback.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CAMERA_HOOK, "camera", "(" + ENTITY + ENTITY + ")" + ENTITY, false));
            method.instructions.insert(found, fallback);
            method.maxStack = Math.max(method.maxStack, 3);
            return 1;
        }
        return 0;
    }

    /**
     * Mixin 0.8 oder neuer? Unter 0.7 ist @At("NEW") ohne Ziel richtig, dort nichts aendern.
     * Gelesen wird MixinBootstrap.VERSION aus der Klassendatei - die Klasse selbst zu laden,
     * wuerde Mixin hier womoeglich zu frueh starten. Unbekannt: 0.8 (wie mit MixinBooter).
     */
    private boolean isMixin08() {
        if (mixin08 == null) {
            ClassNode boot = classFile("org/spongepowered/asm/launch/MixinBootstrap.class");
            String version = null;
            if (boot != null) {
                for (FieldNode field : boot.fields) {
                    if ("VERSION".equals(field.name) && field.value instanceof String) {
                        version = (String) field.value;
                    }
                }
            }
            mixin08 = version == null || !(version.startsWith("0.7") || version.startsWith("0.6") || version.startsWith("0.5"));
        }
        return mixin08;
    }

    /** Hat PlayerCubeMap (Cubic Chunks) noch setNeedSort()? Ohne Cubic Chunks: ja (dann nichts aendern). */
    private static boolean cubeMapHasSetNeedSort() {
        ClassNode cubeMap = classFile(PLAYER_CUBE_MAP);
        if (cubeMap == null) {
            return true;
        }
        for (MethodNode method : cubeMap.methods) {
            if ("setNeedSort".equals(method.name) && "()V".equals(method.desc)) {
                return true;
            }
        }
        return false;
    }

    /** Die Klassendatei, ohne die Klasse zu laden; null, wenn es sie nicht gibt. */
    private static ClassNode classFile(String resource) {
        // Im Spiel ist das der LaunchClassLoader - FML laedt die Transformer ueber ihn.
        ClassLoader loader = BetterPortalsTransformer.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            return node;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static List<AnnotationNode> annotations(MethodNode method) {
        List<AnnotationNode> all = new ArrayList<AnnotationNode>();
        if (method.visibleAnnotations != null) {
            all.addAll(method.visibleAnnotations);
        }
        if (method.invisibleAnnotations != null) {
            all.addAll(method.invisibleAnnotations);
        }
        return all;
    }

    private static Object value(AnnotationNode an, String key) {
        if (an.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < an.values.size(); i += 2) {
            if (key.equals(an.values.get(i))) {
                return an.values.get(i + 1);
            }
        }
        return null;
    }
}
