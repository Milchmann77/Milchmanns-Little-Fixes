package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Waystones kostet Erfahrungspunkte statt Level, nach Entfernung (compat/waystones/WaystoneXp):
 *
 *   HandlerTeleportToWaystone (Server, im Lambda der Nachricht)
 *     PlayerWaystoneHelper.getTravelCostByDistance(p, w)  ->  DUP2 davor, danach WaystoneXp.cost(p, w, level)
 *     player.experienceLevel                              ->  WaystoneXp.affordable(player)
 *     player.addExperienceLevel(-kosten)                  ->  WaystoneXp.pay(player, -kosten)
 *   HandlerTeleportToGlobal (Server; rechnet die Level selbst aus)
 *     MathHelper.clamp(entfernung / bloecke, 0, max)      ->  danach WaystoneXp.levelsToPoints(level)
 *     Pruefen und Bezahlen wie oben
 *   GuiButtonWaystoneEntry (Client, Konstruktor und drawButton)
 *     getTravelCostByDistance, experienceLevel            ->  wie oben
 *     xpLevelCost vor "3" (Symbol I/II/III, "+")          ->  danach WaystoneXp.iconLevels(kosten)
 *     I18n.format(key, args)                              ->  WaystoneXpClient.format(key, args)
 *
 * Kosten, Pruefen und Bezahlen rechnen so durchgehend in derselben Einheit - je Klasse alles oder
 * nichts. Auf dem Stapel liegt danach dasselbe wie vorher (DUP2 braucht zwei Plaetze mehr,
 * maxStack waechst mit). Ein zweiter Durchlauf findet nichts mehr und laesst die Klasse, wie sie ist.
 */
public class WaystoneXpTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TELEPORT = "net.blay09.mods.waystones.network.handler.HandlerTeleportToWaystone";
    static final String GLOBAL = "net.blay09.mods.waystones.network.handler.HandlerTeleportToGlobal";
    static final String BUTTON = "net.blay09.mods.waystones.client.gui.GuiButtonWaystoneEntry";

    private static final String PLAYER = "net/minecraft/entity/player/EntityPlayer";
    private static final String HOOK = "net/milchmann77/milifi/compat/waystones/WaystoneXp";
    private static final String CLIENT_HOOK = "net/milchmann77/milifi/client/WaystoneXpClient";
    private static final String I18N = "net/minecraft/client/resources/I18n";
    private static final String FORMAT_DESC = "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;";
    private static final String HELPER = "net/blay09/mods/waystones/PlayerWaystoneHelper";
    private static final String TRAVEL_DESC = "(L" + PLAYER + ";Lnet/blay09/mods/waystones/util/WaystoneEntry;)I";
    private static final String BUTTON_INTERNAL = "net/blay09/mods/waystones/client/gui/GuiButtonWaystoneEntry";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        int kind = TELEPORT.equals(transformedName) ? 0 : GLOBAL.equals(transformedName) ? 1
                : BUTTON.equals(transformedName) ? 2 : -1;
        if (kind < 0) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass, kind);
            if (patched == null) {
                if (!alreadyPatched(basicClass)) {
                    LOG.warn("Waystones: {} nicht wie erwartet - kostet weiter Level.", transformedName);
                }
                return basicClass;
            }
            LOG.info("Waystones: {} rechnet jetzt mit Erfahrungspunkten statt Leveln.", transformedName);
            return patched;
        } catch (RuntimeException e) {
            LOG.error("Waystones: {} konnte nicht angepasst werden - kostet weiter Level.", transformedName, e);
            return basicClass;
        }
    }

    /** kind 0: HandlerTeleportToWaystone, 1: HandlerTeleportToGlobal, 2: GuiButtonWaystoneEntry. */
    static byte[] patch(byte[] basicClass, int kind) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int check = 0;
        int pay = 0;
        int cost = 0;
        int clamp = 0;
        for (MethodNode m : node.methods) {
            boolean grown = false;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (AnvilXpTransformer.isLevelField(n)) {
                    AbstractInsnNode hook = call(HOOK, "affordable", "(L" + PLAYER + ";)I");
                    m.instructions.set(n, hook);
                    n = hook;
                    check++;
                } else if (kind != 2 && isAddLevel(n)) {
                    AbstractInsnNode hook = call(HOOK, "pay", "(L" + PLAYER + ";I)V");
                    m.instructions.set(n, hook);
                    n = hook;
                    pay++;
                } else if (kind != 1 && isTravelCost(n)) {
                    m.instructions.insertBefore(n, new InsnNode(Opcodes.DUP2));
                    AbstractInsnNode hook = call(HOOK, "cost", "(L" + PLAYER + ";Ljava/lang/Object;I)I");
                    m.instructions.insert(n, hook);
                    n = hook;
                    grown = true;
                    cost++;
                } else if (kind == 1 && isClamp(n)) {
                    AbstractInsnNode hook = call(HOOK, "levelsToPoints", "(I)I");
                    m.instructions.insert(n, hook);
                    n = hook;
                    clamp++;
                } else if (kind == 2 && isIconCost(n)) {
                    AbstractInsnNode hook = call(HOOK, "iconLevels", "(I)I");
                    m.instructions.insert(n, hook);
                    n = hook;
                } else if (kind == 2 && isFormat(n)) {
                    AbstractInsnNode hook = call(CLIENT_HOOK, "format", FORMAT_DESC);
                    m.instructions.set(n, hook);
                    n = hook;
                }
            }
            if (grown) {
                m.maxStack += 2;
            }
        }
        boolean complete = kind == 0 ? check > 0 && pay > 0 && cost > 0
                : kind == 1 ? check > 0 && pay > 0 && clamp > 0
                : check > 0 && cost > 0;
        if (!complete) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static MethodInsnNode call(String owner, String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, desc, false);
    }

    /** player.addExperienceLevel(int) - mit MCP- oder SRG-Namen. */
    static boolean isAddLevel(AbstractInsnNode n) {
        if (n.getOpcode() != Opcodes.INVOKEVIRTUAL || !(n instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) n;
        return ("addExperienceLevel".equals(call.name) || "func_82242_a".equals(call.name)) && "(I)V".equals(call.desc)
                && call.owner.startsWith(PLAYER);
    }

    /** PlayerWaystoneHelper.getTravelCostByDistance(EntityPlayer, WaystoneEntry). */
    static boolean isTravelCost(AbstractInsnNode n) {
        return n.getOpcode() == Opcodes.INVOKESTATIC && n instanceof MethodInsnNode
                && HELPER.equals(((MethodInsnNode) n).owner)
                && "getTravelCostByDistance".equals(((MethodInsnNode) n).name)
                && TRAVEL_DESC.equals(((MethodInsnNode) n).desc);
    }

    /** MathHelper.clamp(int, int, int) - mit MCP- oder SRG-Namen. */
    static boolean isClamp(AbstractInsnNode n) {
        if (n.getOpcode() != Opcodes.INVOKESTATIC || !(n instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) n;
        return "net/minecraft/util/math/MathHelper".equals(call.owner)
                && ("clamp".equals(call.name) || "func_76125_a".equals(call.name)) && "(III)I".equals(call.desc);
    }

    /** GETFIELD xpLevelCost direkt vor ICONST_3 - Math.min(kosten, 3) und kosten > 3 fuer das Symbol. */
    static boolean isIconCost(AbstractInsnNode n) {
        if (n.getOpcode() != Opcodes.GETFIELD || !(n instanceof FieldInsnNode)) {
            return false;
        }
        FieldInsnNode f = (FieldInsnNode) n;
        if (!BUTTON_INTERNAL.equals(f.owner) || !"xpLevelCost".equals(f.name) || !"I".equals(f.desc)) {
            return false;
        }
        AbstractInsnNode next = n.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next != null && next.getOpcode() == Opcodes.ICONST_3;
    }

    /** I18n.format(String, Object...) - mit MCP- oder SRG-Namen. */
    static boolean isFormat(AbstractInsnNode n) {
        if (n.getOpcode() != Opcodes.INVOKESTATIC || !(n instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) n;
        return I18N.equals(call.owner) && ("format".equals(call.name) || "func_135052_a".equals(call.name))
                && FORMAT_DESC.equals(call.desc);
    }

    /** Ruft die Klasse schon die Haken (zweiter Durchlauf)? */
    static boolean alreadyPatched(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, ClassReader.SKIP_FRAMES);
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
