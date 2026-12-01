package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Der Gasverfluessiger von Galacticraft bekommt milifis Arbeitsweise (siehe
 * compat/gc/GasLiquefierHooks):
 *
 *   TileEntityGasLiquefier
 *     update()          Galacticrafts Grundarbeit (super.update(): Akku,
 *                       Energie), dann GasLiquefierHooks.update - der Rest
 *                       seines alten update() entfaellt
 *     shouldUseEnergy() false: Energie verbraucht milifi selbst, so viel er
 *                       gerade umsetzen kann
 *     canTubeConnect    Mekanism-Leitungen auch auf der Ausgabeseite
 *     canDrawGas,       Mekanism darf das Gas herausziehen, das er gemacht hat
 *     drawGas
 *   MarsModuleClient
 *     getGuiElement     statt GuiGasLiquefier das Fenster von milifi
 *                       (compat/gc/GuiLiquefier) mit der Liste der Gase
 *
 * Wie die anderen Transformer: ganz oder gar nicht. Fehlt eine erwartete
 * Stelle, bleibt die Klasse unveraendert (Warnung im Log). Die Namen der
 * Minecraft-Methoden passen sich der Umgebung an (update/func_73660_a).
 */
public class GalacticraftTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String LIQUEFIER = "micdoodle8.mods.galacticraft.planets.mars.tile.TileEntityGasLiquefier";
    static final String MARS_CLIENT = "micdoodle8.mods.galacticraft.planets.mars.MarsModuleClient";

    static final String HOOKS = "net/milchmann77/milifi/compat/gc/GasLiquefierHooks";
    static final String GC_GUI = "micdoodle8/mods/galacticraft/planets/mars/client/gui/GuiGasLiquefier";
    static final String OUR_GUI = "net/milchmann77/milifi/compat/gc/GuiLiquefier";
    static final String GUI_INIT = "(Lnet/minecraft/entity/player/InventoryPlayer;"
            + "Lmicdoodle8/mods/galacticraft/planets/mars/tile/TileEntityGasLiquefier;)V";
    static final String FACING = "Lnet/minecraft/util/EnumFacing;";
    static final String GAS = "Lmekanism/api/gas/Gas;";
    static final String GAS_STACK = "Lmekanism/api/gas/GasStack;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(LIQUEFIER.equals(transformedName) || MARS_CLIENT.equals(transformedName))) {
            return basicClass;
        }
        try {
            byte[] patched = patch(transformedName, basicClass);
            if (patched != null) {
                LOG.info(LIQUEFIER.equals(transformedName)
                        ? "Galacticraft: Der Gasverfluessiger waehlt Gase aus der Atmosphaere und nimmt beliebig Energie."
                        : "Galacticraft: Der Gasverfluessiger bekommt milifis Fenster.");
                return patched;
            }
            LOG.warn("Galacticraft: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist.");
        } catch (RuntimeException e) {
            LOG.error("Galacticraft: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(String target, byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok = LIQUEFIER.equals(target) ? patchLiquefier(node) : patchClient(node);
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static boolean patchLiquefier(ClassNode node) {
        MethodNode update = EnergyUnitTransformer.find(node, "func_73660_a", "()V");
        if (update == null) {
            update = EnergyUnitTransformer.find(node, "update", "()V");
        }
        MethodNode useEnergy = EnergyUnitTransformer.find(node, "shouldUseEnergy", "()Z");
        MethodNode tube = EnergyUnitTransformer.find(node, "canTubeConnect", "(" + FACING + ")Z");
        MethodNode canDraw = EnergyUnitTransformer.find(node, "canDrawGas", "(" + FACING + GAS + ")Z");
        MethodNode draw = EnergyUnitTransformer.find(node, "drawGas", "(" + FACING + "IZ)" + GAS_STACK);
        if (update == null || useEnergy == null || tube == null || canDraw == null || draw == null) {
            return false;
        }
        // Der Aufruf von super.update() ganz am Anfang - sein Name gilt auch fuer unseren.
        MethodInsnNode superCall = null;
        for (AbstractInsnNode n = update.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.INVOKESPECIAL) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (m.name.equals(update.name) && "()V".equals(m.desc) && !m.owner.equals(node.name)) {
                    superCall = m;
                }
                break;
            }
            if (n.getOpcode() >= 0 && n.getOpcode() != Opcodes.ALOAD) {
                break;
            }
        }
        if (superCall == null) {
            return false;
        }
        for (AbstractInsnNode n = update.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && HOOKS.equals(((MethodInsnNode) n).owner)) {
                return false;   // schon angepasst
            }
        }

        InsnList body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, superCall.owner, superCall.name, "()V", false));
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "update", "(Ljava/lang/Object;)V", false));
        body.add(new InsnNode(Opcodes.RETURN));
        replace(update, body, 1, 1);

        InsnList never = new InsnList();
        never.add(new InsnNode(Opcodes.ICONST_0));
        never.add(new InsnNode(Opcodes.IRETURN));
        replace(useEnergy, never, 1, 1);

        InsnList connect = new InsnList();
        connect.add(new VarInsnNode(Opcodes.ALOAD, 0));
        connect.add(new VarInsnNode(Opcodes.ALOAD, 1));
        connect.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "canTubeConnect",
                "(Ljava/lang/Object;" + FACING + ")Z", false));
        connect.add(new InsnNode(Opcodes.IRETURN));
        replace(tube, connect, 2, 2);

        InsnList may = new InsnList();
        may.add(new VarInsnNode(Opcodes.ALOAD, 0));
        may.add(new VarInsnNode(Opcodes.ALOAD, 1));
        may.add(new VarInsnNode(Opcodes.ALOAD, 2));
        may.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "canDrawGas",
                "(Ljava/lang/Object;" + FACING + "Ljava/lang/Object;)Z", false));
        may.add(new InsnNode(Opcodes.IRETURN));
        replace(canDraw, may, 3, 3);

        InsnList give = new InsnList();
        give.add(new VarInsnNode(Opcodes.ALOAD, 0));
        give.add(new VarInsnNode(Opcodes.ALOAD, 1));
        give.add(new VarInsnNode(Opcodes.ILOAD, 2));
        give.add(new VarInsnNode(Opcodes.ILOAD, 3));
        give.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "drawGas",
                "(Ljava/lang/Object;" + FACING + "IZ)" + GAS_STACK, false));
        give.add(new InsnNode(Opcodes.ARETURN));
        replace(draw, give, 4, 4);
        return true;
    }

    /** Ersetzt den ganzen Rumpf einer Methode - ohne Sprungmarken braucht er keine Frames. */
    static void replace(MethodNode method, InsnList body, int maxStack, int maxLocals) {
        method.instructions.clear();
        method.instructions.add(body);
        method.tryCatchBlocks.clear();
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        method.maxStack = Math.max(maxStack, 1);
        method.maxLocals = Math.max(method.maxLocals, maxLocals);
    }

    /** new GuiGasLiquefier(inv, te) wird zu new GuiLiquefier(inv, te). */
    static boolean patchClient(ClassNode node) {
        TypeInsnNode create = null;
        MethodInsnNode init = null;
        int creates = 0;
        int inits = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.NEW && GC_GUI.equals(((TypeInsnNode) n).desc)) {
                    create = (TypeInsnNode) n;
                    creates++;
                } else if (n.getOpcode() == Opcodes.INVOKESPECIAL) {
                    MethodInsnNode call = (MethodInsnNode) n;
                    if (GC_GUI.equals(call.owner) && "<init>".equals(call.name) && GUI_INIT.equals(call.desc)) {
                        init = call;
                        inits++;
                    }
                }
            }
        }
        if (creates != 1 || inits != 1) {
            return false;
        }
        create.desc = OUR_GUI;
        init.owner = OUR_GUI;
        return true;
    }
}
