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
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Waystones setzt seinen Wegstein als gewoehnliches Bauteil eines Dorfes - nur wenn beim Anlegen des Dorfes zufaellig
 * ein Platz an einer Strasse dafuer ausgewuerfelt wird. In jedes Dorf kommt deshalb einer (seit 17.12.2026, siehe
 * compat/waystones/VillageWaystones).
 *
 * MapGenVillage$Start.<init>(World, Random, int, int, int) setzt ganz am Ende, wenn das Dorf fertig angelegt ist,
 *   this.hasMoreThanTwoComponents = k > 2;
 * Am PUTFIELD liegen this und der Wert auf dem Stapel; davor kommt
 *   SWAP, DUP_X1, SWAP, INVOKESTATIC VillageWaystones.ensure(Start, boolean)
 * - es wird also this.hasMoreThanTwoComponents = VillageWaystones.ensure(this, k > 2). Nur der Stapel, keine Locals:
 * Vanilla ist mit ProGuard vorverifiziert, dessen Stackmap-Frames fuehren nur noch lebende Locals - hinter dem letzten
 * Frame (am Zusammenfluss vor dem PUTFIELD) ist auch this (Local 0) tot. Die erste Fassung lud vor dem return
 * ALOAD 0 und brach so jedes Dorf mit einem VerifyError ab (Absturz vom 17.12.2026, 23:37). Neue Befehle stehen hinter
 * dem Label und Frame des Zusammenflusses, beide Zweige laufen hindurch; kein neuer Sprung, kein neuer Frame.
 * Das Feld ist das einzige boolean-Feld der Klasse (MCP hasMoreThanTwoComponents, SRG field_75076_c) und wird nach dem
 * Typ gesucht; der Konstruktor muss es genau einmal setzen. Schon gespeicherte Doerfer (der Konstruktor ohne
 * Argumente, aus dem NBT) bleiben, wie sie sind. Markerfeld milifi$waystone; sieht die Klasse anders aus als erwartet,
 * bleibt sie unveraendert.
 */
public class VillageWaystoneTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.minecraft.world.gen.structure.MapGenVillage$Start";
    static final String DESC = "(Lnet/minecraft/world/World;Ljava/util/Random;III)V";
    static final String HOOK = "net/milchmann77/milifi/compat/waystones/VillageWaystones";
    static final String MARKER = "milifi$waystone";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (patched(node)) {
                return basicClass;
            }
            MethodNode init = null;
            for (MethodNode m : node.methods) {
                if ("<init>".equals(m.name) && DESC.equals(m.desc)) {
                    init = m;
                }
            }
            String flag = null;
            int flags = 0;
            for (FieldNode f : node.fields) {
                if ("Z".equals(f.desc) && (f.access & Opcodes.ACC_STATIC) == 0) {
                    flag = f.name;
                    flags++;
                }
            }
            List<AbstractInsnNode> puts = init != null && flags == 1 ? puts(init, node.name, flag)
                    : new ArrayList<AbstractInsnNode>();
            if (init == null || flags != 1 || puts.size() != 1) {
                LOG.warn("Waystones: {} sieht anders aus als erwartet - Doerfer bekommen ihren Wegstein weiter nur, "
                        + "wenn Waystones ihn auswuerfelt.", transformedName);
                return basicClass;
            }
            // Stapel am PUTFIELD: this, Wert -> this, ensure(this, Wert)
            InsnList hook = new InsnList();
            hook.add(new InsnNode(Opcodes.SWAP));
            hook.add(new InsnNode(Opcodes.DUP_X1));
            hook.add(new InsnNode(Opcodes.SWAP));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "ensure", "(L" + node.name + ";Z)Z", false));
            init.instructions.insertBefore(puts.get(0), hook);
            init.maxStack = Math.max(init.maxStack, 3);
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, MARKER, "Z",
                    null, Boolean.TRUE));
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Waystones: {} - jedes neue Dorf bekommt seinen Wegstein.", transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Waystones: {} liess sich nicht anpassen - bleibt unveraendert.", transformedName, e);
            return basicClass;
        }
    }

    /** Wo der Konstruktor das Feld flag setzt (hasMoreThanTwoComponents - genau einmal erwartet). */
    static List<AbstractInsnNode> puts(MethodNode init, String owner, String flag) {
        List<AbstractInsnNode> out = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = init.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.PUTFIELD && owner.equals(((FieldInsnNode) n).owner)
                    && flag.equals(((FieldInsnNode) n).name)) {
                out.add(n);
            }
        }
        return out;
    }

    /** Schon angepasst: Markerfeld oder Aufruf von VillageWaystones. */
    static boolean patched(ClassNode node) {
        for (FieldNode f : node.fields) {
            if (MARKER.equals(f.name)) {
                return true;
            }
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                    return true;
                }
            }
        }
        return false;
    }
}
