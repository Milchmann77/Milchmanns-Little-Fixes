package net.milchmann77.milifi.core;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Der Amboss kostet Erfahrungspunkte statt Level (util/AnvilXp):
 *
 *   Ausgabeplatz (ContainerRepair$2 - und der Ausgabeplatz jeder Mod, deren
 *   Container ContainerRepair erweitert und einen eigenen mitbringt)
 *     canTakeStack:  player.experienceLevel             ->  AnvilXp.affordableLevels(player)
 *     onTake:        player.addExperienceLevel(-kosten) ->  AnvilXp.payLevels(player, -kosten)
 *   Kostenanzeige (GuiRepair, alles was GuiRepair erweitert, Mekanisms Robit)
 *                    I18n.format("container.repair.cost", ...)  ->  AnvilXpClient.costText(...)
 *   JEI (Ambossrezepte)
 *                    dasselbe mit kurzem Text, und rot nach Punkten statt nach Leveln
 *   Ender IO         der Amboss im Dark-Steel-Fenster (AnvilSubContainer) wie oben; der
 *                    Enchanter (Maschine): Pruefung, Bezahlen und Anzeige ebenso
 *
 * Getauscht wird nur der eine Zugriff oder Aufruf - auf dem Stapel liegt danach
 * dasselbe wie vorher, keine Spruenge. Was Apotheosis (Grenze "Zu teuer!" weg),
 * Universal Tweaks (andere Grenze) und Anvil Patch an denselben Klassen
 * aendern, bleibt davon unberuehrt.
 */
public class AnvilXpTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private static final String CONTAINER = "net/minecraft/inventory/ContainerRepair";
    private static final String GUI = "net/minecraft/client/gui/GuiRepair";
    private static final String SLOT = "net/minecraft/inventory/Slot";
    static final String MEKANISM_GUI = "mekanism.client.gui.robit.GuiRobitRepair";
    static final String JEI = "mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper";
    static final String EIO_ANVIL_SLOT = "crazypants.enderio.base.handler.darksteel.gui.AnvilSubContainer$OutputSlot";
    static final String EIO_ANVIL_GUI = "crazypants.enderio.base.handler.darksteel.gui.AnvilSubGui";
    static final String EIO_ENCHANTER = "crazypants.enderio.machines.machine.enchanter.ContainerEnchanter";
    static final String EIO_ENCHANTER_GUI = "crazypants.enderio.machines.machine.enchanter.GuiEnchanter";
    private static final String EIO_LANG = "crazypants/enderio/machines/lang/Lang";

    private static final String PLAYER = "net/minecraft/entity/player/EntityPlayer";
    private static final String HOOK = "net/milchmann77/milifi/util/AnvilXp";
    private static final String CLIENT_HOOK = "net/milchmann77/milifi/client/AnvilXpClient";
    private static final String FORMAT_DESC = "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;";

    /** ContainerRepair und alles, was davon erbt - deren eigene Ausgabeplaetze werden mit angepasst. */
    static final Set<String> CONTAINERS = ConcurrentHashMap.newKeySet();

    /** Container, deren Ausgabeplatz nur bezahlt (die Pruefung steht im Container selbst). */
    static final Set<String> PAY_ONLY = ConcurrentHashMap.newKeySet();

    static {
        CONTAINERS.add(CONTAINER);
        PAY_ONLY.add(EIO_ENCHANTER.replace('.', '/'));
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null
                || transformedName.startsWith("net.milchmann77.milifi.")) {
            return basicClass;
        }
        String superName;
        try {
            superName = new ClassReader(basicClass).getSuperName();
        } catch (RuntimeException e) {
            return basicClass;
        }
        if (superName == null) {
            return basicClass;
        }
        try {
            byte[] special = special(transformedName, basicClass);
            if (special != null) {
                return special;
            }
            if (CONTAINERS.contains(superName)) {
                // Erst merken, dann laden sich seine Ausgabeplaetze (innere Klassen).
                CONTAINERS.add(transformedName.replace('.', '/'));
                return basicClass;
            }
            if (SLOT.equals(superName)) {
                return slot(transformedName, basicClass);
            }
            if (GUI.equals(superName) || "net.minecraft.client.gui.GuiRepair".equals(transformedName)
                    || MEKANISM_GUI.equals(transformedName)) {
                byte[] patched = patchGui(basicClass, false);
                if (patched != null) {
                    LOG.info("Amboss: Kosten in {} jetzt in Erfahrungspunkten.", transformedName);
                    return patched;
                }
                if (!GUI.equals(superName)) {
                    LOG.warn("Amboss: Kostenanzeige in {} nicht gefunden - zeigt weiter Level.", transformedName);
                }
                return basicClass;
            }
            if (JEI.equals(transformedName)) {
                byte[] patched = patchGui(basicClass, true);
                if (patched != null) {
                    LOG.info("Amboss: JEI zeigt die Kosten jetzt in Erfahrungspunkten.");
                    return patched;
                }
                LOG.warn("Amboss: Kostenanzeige in JEI nicht gefunden - zeigt weiter Level.");
            }
        } catch (RuntimeException e) {
            LOG.error("Amboss: {} liess sich nicht anpassen - bleibt bei Leveln.", transformedName, e);
        }
        return basicClass;
    }

    /** Ender IO: kein ContainerRepair, aber dasselbe Spiel mit Leveln. null: nicht gemeint. */
    private static byte[] special(String transformedName, byte[] basicClass) {
        byte[] patched;
        String what;
        if (EIO_ANVIL_SLOT.equals(transformedName)) {
            patched = patchSlot(basicClass);
            what = "Ender IO: Amboss im Dark-Steel-Fenster";
        } else if (EIO_ANVIL_GUI.equals(transformedName)) {
            patched = patchGui(basicClass, false);
            what = "Ender IO: Kostenanzeige des Dark-Steel-Ambosses";
        } else if (EIO_ENCHANTER.equals(transformedName)) {
            patched = patchLevelCheck(basicClass, "playerHasEnoughLevels");
            what = "Ender IO: Enchanter prueft Erfahrungspunkte";
        } else if (EIO_ENCHANTER_GUI.equals(transformedName)) {
            patched = patchEnderLang(basicClass);
            what = "Ender IO: Kostenanzeige des Enchanters";
        } else {
            return null;
        }
        if (patched == null) {
            LOG.warn("Amboss: {} nicht wie erwartet - bleibt bei Leveln.", what);
            return basicClass;
        }
        LOG.info("Amboss: {} - jetzt in Erfahrungspunkten.", what);
        return patched;
    }

    /** In dieser Methode: player.experienceLevel -> AnvilXp.affordableLevels(player). */
    static byte[] patchLevelCheck(byte[] basicClass, String method) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int done = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (isLevelField(n)) {
                    MethodInsnNode hook = affordable();
                    m.instructions.set(n, hook);
                    n = hook;
                    done++;
                }
            }
        }
        if (done == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Ender IO schreibt "Erfahrungskosten" ueber seine eigene Lang-Klasse: Lang.GUI_VANILLA_REPAIR_COST.get(level). */
    static byte[] patchEnderLang(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int done = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != Opcodes.GETSTATIC || !(n instanceof FieldInsnNode)
                        || !((FieldInsnNode) n).owner.equals(EIO_LANG)
                        || !((FieldInsnNode) n).name.equals("GUI_VANILLA_REPAIR_COST")) {
                    continue;
                }
                for (AbstractInsnNode f = n.getNext(); f != null; f = f.getNext()) {
                    if (f instanceof MethodInsnNode && "get".equals(((MethodInsnNode) f).name)
                            && "([Ljava/lang/Object;)Ljava/lang/String;".equals(((MethodInsnNode) f).desc)
                            && (f.getOpcode() == Opcodes.INVOKEVIRTUAL || f.getOpcode() == Opcodes.INVOKEINTERFACE)) {
                        m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK, "langCostText",
                                "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/String;", false));
                        done++;
                        break;
                    }
                }
            }
        }
        if (done == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Nur das Bezahlen: player.addExperienceLevel(-kosten) -> AnvilXp.payLevels(player, -kosten). */
    static byte[] patchPay(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int pay = 0;
        for (MethodNode m : node.methods) {
            if (!("onTake".equals(m.name) || "func_190901_a".equals(m.name))) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && ("addExperienceLevel".equals(((MethodInsnNode) n).name)
                        || "func_82242_a".equals(((MethodInsnNode) n).name)) && "(I)V".equals(((MethodInsnNode) n).desc)) {
                    MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "payLevels",
                            "(L" + PLAYER + ";I)V", false);
                    m.instructions.set(n, hook);
                    n = hook;
                    pay++;
                }
            }
        }
        if (pay == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Ein Ausgabeplatz - wenn er zu einem Amboss-Container gehoert. */
    private static byte[] slot(String transformedName, byte[] basicClass) {
        ClassNode head = new ClassNode();
        new ClassReader(basicClass).accept(head, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        String outer = outer(head);
        if (outer != null && PAY_ONLY.contains(outer)) {
            byte[] paid = patchPay(basicClass);
            if (paid != null) {
                LOG.info("Amboss: {} bezahlt jetzt mit Erfahrungspunkten.", transformedName);
                return paid;
            }
            return basicClass;
        }
        if (outer == null || !CONTAINERS.contains(outer)) {
            return basicClass;
        }
        byte[] patched = patchSlot(basicClass);
        if (patched != null) {
            LOG.info("Amboss: {} kostet jetzt Erfahrungspunkte statt Level.", transformedName);
            return patched;
        }
        if ((CONTAINER + "$2").equals(head.name)) {
            LOG.warn("Amboss: Ausgabeplatz nicht wie erwartet - kostet weiter Level.");
        }
        return basicClass;
    }

    /** Die Klasse, in der eine innere oder anonyme Klasse steht. */
    static String outer(ClassNode node) {
        if (node.outerClass != null) {
            return node.outerClass;
        }
        for (InnerClassNode inner : node.innerClasses) {
            if (inner.name.equals(node.name) && inner.outerName != null) {
                return inner.outerName;
            }
        }
        int dollar = node.name.lastIndexOf('$');
        return dollar > 0 ? node.name.substring(0, dollar) : null;
    }

    static boolean isLevelField(AbstractInsnNode n) {
        if (n.getOpcode() != Opcodes.GETFIELD || !(n instanceof FieldInsnNode)) {
            return false;
        }
        FieldInsnNode f = (FieldInsnNode) n;
        return ("experienceLevel".equals(f.name) || "field_71068_ca".equals(f.name)) && "I".equals(f.desc)
                && (f.owner.equals(PLAYER) || f.owner.startsWith("net/minecraft/entity/player/EntityPlayer")
                        || f.owner.startsWith("net/minecraft/client/entity/"));
    }

    static MethodInsnNode affordable() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "affordableLevels", "(L" + PLAYER + ";)I", false);
    }

    /** Beide Stellen oder keine - sonst zeigte er Punkte an und zoege Level ab. */
    static byte[] patchSlot(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int check = 0;
        int pay = 0;
        for (MethodNode m : node.methods) {
            boolean canTake = ("canTakeStack".equals(m.name) || "func_82869_a".equals(m.name))
                    && ("(L" + PLAYER + ";)Z").equals(m.desc);
            boolean onTake = ("onTake".equals(m.name) || "func_190901_a".equals(m.name))
                    && ("(L" + PLAYER + ";Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;").equals(m.desc);
            if (!canTake && !onTake) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (canTake && isLevelField(n)) {
                    MethodInsnNode hook = affordable();
                    m.instructions.set(n, hook);
                    n = hook;
                    check++;
                }
                if (onTake && n instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) n;
                    if (("addExperienceLevel".equals(call.name) || "func_82242_a".equals(call.name)) && "(I)V".equals(call.desc)) {
                        MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "payLevels",
                                "(L" + PLAYER + ";I)V", false);
                        m.instructions.set(n, hook);
                        n = hook;
                        pay++;
                    }
                }
            }
        }
        if (check == 0 || pay == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * I18n.format("container.repair.cost", ...) -> AnvilXpClient.costText(...).
     * jei: kurzer Text (das Rezeptfeld ist schmal), und dort entscheidet ein
     * Vergleich mit player.experienceLevel ueber Rot - der rechnet dann in Punkten.
     */
    static byte[] patchGui(byte[] basicClass, boolean jei) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int done = 0;
        for (MethodNode m : node.methods) {
            boolean here = false;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof LdcInsnNode) || !"container.repair.cost".equals(((LdcInsnNode) n).cst)) {
                    continue;
                }
                for (AbstractInsnNode f = n.getNext(); f != null; f = f.getNext()) {
                    if (f instanceof MethodInsnNode && f.getOpcode() == Opcodes.INVOKESTATIC
                            && FORMAT_DESC.equals(((MethodInsnNode) f).desc)
                            && ((MethodInsnNode) f).owner.equals("net/minecraft/client/resources/I18n")) {
                        m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK,
                                jei ? "shortCostText" : "costText", FORMAT_DESC, false));
                        done++;
                        here = true;
                        break;
                    }
                }
            }
            if (jei && here) {
                for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                    if (isLevelField(n)) {
                        MethodInsnNode hook = affordable();
                        m.instructions.set(n, hook);
                        n = hook;
                    }
                }
            }
        }
        if (done == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
