package net.milchmann77.milifi.core;

import java.util.ArrayList;
import java.util.HashMap;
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
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Zentrifugalseparator von Thermal Expansion (5.5.7): zwei Ausgaben und ein Tank mehr, beide Tanks 32.000 mB. Die
 * Logik steht in compat/te/CentrifugeExtras, hier nur die Haken:
 *
 *   TileCentrifuge
 *     implements CentrifugeAccess, neues Feld milifi$tank2, neue Methoden milifi$... und getChargeSlot() = 5
 *     Konstruktor      new ItemStack[6] -> [8], new FluidTankCore(4000) -> (32000), milifi$tank2 = (32000)
 *     canStart         vor jedem ireturn: CentrifugeExtras.canStart(ergebnis, this)
 *     processFinish    vor dem letzten return: CentrifugeExtras.finish(this)
 *     transferOutput   nach transferOutputFluid(): Tanks tauschen, transferOutputFluid(), zurueck tauschen;
 *                      nach den Ausgaben 1 bis 4 je Seite auch 6 und 7 (flag |= transferItem(6/7, ...))
 *     read/writeToNBT, getGuiPacket, handleGuiPacket: am Ende CentrifugeExtras.read/write/addPacket/readPacket
 *     getCapability    Thermals Fluessigkeitshandler -> CentrifugeExtras.fluidHandler(handler, this, seite)
 *   ContainerCentrifuge   am Ende des Konstruktors die Ausgaben 6 und 7 unter den vier anderen
 *   CentrifugeRecipeCategory (JEI)  getRecipeList() -> CentrifugeExtras.teRecipeList()
 *
 * Nur gerade Stuecke Code ohne Spruenge, die Frames bleiben, wie sie sind. Die Maschine nur ganz oder gar nicht; das
 * Fenster nur, wenn die Maschine umgebaut ist - sonst gaebe es die Plaetze nicht. Lokale Variablen nie nach ihrer
 * Nummer suchen: Forge nummeriert sie beim Laden jeder Klasse neu (siehe itemLoop).
 */
public class CentrifugeTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TILE = "cofh.thermalexpansion.block.machine.TileCentrifuge";
    static final String CONTAINER = "cofh.thermalexpansion.gui.container.machine.ContainerCentrifuge";
    static final String CATEGORY = "cofh.thermalexpansion.plugins.jei.machine.centrifuge.CentrifugeRecipeCategory";

    private static final String TILE_I = "cofh/thermalexpansion/block/machine/TileCentrifuge";
    private static final String HANDLER_I = TILE_I + "$1";
    private static final String CONTAINER_I = "cofh/thermalexpansion/gui/container/machine/ContainerCentrifuge";
    private static final String MANAGER_I = "cofh/thermalexpansion/util/managers/machine/CentrifugeManager";
    private static final String RECIPE = "L" + MANAGER_I + "$CentrifugeRecipe;";
    private static final String TANK_I = "cofh/core/fluid/FluidTankCore";
    private static final String TANK = "L" + TANK_I + ";";
    private static final String SIDES = "Lcofh/core/util/core/SideConfig;";
    private static final String SLOT_I = "cofh/core/gui/slot/SlotRemoveOnly";
    private static final String STACK_I = "net/minecraft/item/ItemStack";
    private static final String TE = "Lnet/minecraft/tileentity/TileEntity;";
    private static final String NBT = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String PACKET = "Lcofh/core/network/PacketBase;";
    private static final String FLUIDS = "Lnet/minecraftforge/fluids/capability/IFluidHandler;";
    private static final String FACING = "Lnet/minecraft/util/EnumFacing;";
    private static final String EXTRAS = "net/milchmann77/milifi/compat/te/CentrifugeExtras";
    private static final String ACCESS = "net/milchmann77/milifi/compat/te/CentrifugeAccess";
    private static final String TANK2 = "milifi$tank2";

    /** Wie CentrifugeExtras - die Klasse selbst darf hier nicht geladen werden (sie braucht Thermal). */
    static final int TANK_SIZE = 32000;
    static final int SLOTS = 8;
    static final int CHARGE_SLOT = 5;
    static final int[] EXTRA = {6, 7};
    /** Wo die Ausgaben 6 und 7 im Fenster liegen: unter den Ausgaben 1 bis 4 (107/26, 125/26, 107/44, 125/44). */
    static final int[][] EXTRA_AT = {{107, 62}, {125, 62}};

    /** Ist die Maschine umgebaut? Erst dann bekommt das Fenster die Plaetze. */
    static volatile boolean tilePatched;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        try {
            if (TILE.equals(transformedName)) {
                return patchTile(basicClass);
            }
            if (CONTAINER.equals(transformedName)) {
                return patchContainer(basicClass);
            }
            if (CATEGORY.equals(transformedName)) {
                return patchCategory(basicClass);
            }
        } catch (RuntimeException e) {
            LOG.error("Zentrifuge: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    static ClassNode read(byte[] b) {
        ClassNode node = new ClassNode();
        new ClassReader(b).accept(node, 0);
        return node;
    }

    static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static MethodNode method(ClassNode node, String mcp, String srg, String desc) {
        for (MethodNode m : node.methods) {
            if ((m.name.equals(mcp) || m.name.equals(srg)) && m.desc.equals(desc)) {
                return m;
            }
        }
        return null;
    }

    static boolean isCall(AbstractInsnNode n, int opcode, String owner, String name, String desc) {
        if (!(n instanceof MethodInsnNode) || n.getOpcode() != opcode) {
            return false;
        }
        MethodInsnNode m = (MethodInsnNode) n;
        return m.owner.equals(owner) && m.name.equals(name) && (desc == null || m.desc.equals(desc));
    }

    /** Naechster echter Befehl (ohne Labels, Zeilennummern, Frames). */
    static AbstractInsnNode next(AbstractInsnNode n) {
        n = n.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    static List<AbstractInsnNode> all(MethodNode m, int opcode) {
        List<AbstractInsnNode> found = new ArrayList<>();
        if (m != null) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == opcode) {
                    found.add(n);
                }
            }
        }
        return found;
    }

    static AbstractInsnNode last(MethodNode m, int opcode) {
        List<AbstractInsnNode> found = all(m, opcode);
        return found.isEmpty() ? null : found.get(found.size() - 1);
    }

    static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode f : node.fields) {
            if (f.name.equals(name) && f.desc.equals(desc)) {
                return true;
            }
        }
        return false;
    }

    static MethodInsnNode extras(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, EXTRAS, name, desc, false);
    }

    // --- TileCentrifuge ---------------------------------------------------------------------------------------

    /** Die Stellen in TileCentrifuge - alle muessen da sein, sonst bleibt die Maschine, wie sie ist. */
    static final class TileSpots {
        AbstractInsnNode tankSize;
        AbstractInsnNode slotCount;
        AbstractInsnNode tankField;
        MethodNode init;
        MethodNode canStart;
        List<AbstractInsnNode> canStartReturns;
        MethodNode finish;
        AbstractInsnNode finishReturn;
        MethodNode transfer;
        MethodInsnNode fluidTransfer;
        AbstractInsnNode loopEnd;
        List<AbstractInsnNode> itemArgs;
        /** Die lokale Variable "flag" in transferOutput - im Spiel eine andere Nummer als in Thermals Jar. */
        int flag = -1;
        MethodInsnNode transferItem;
        MethodNode readNbt;
        AbstractInsnNode readReturn;
        MethodNode writeNbt;
        AbstractInsnNode writeReturn;
        MethodNode packetOut;
        AbstractInsnNode packetOutReturn;
        MethodNode packetIn;
        AbstractInsnNode packetInReturn;
        MethodNode capability;
        AbstractInsnNode handlerNew;

        /** Was fehlt; leer, wenn alles da ist. */
        String missing() {
            StringBuilder s = new StringBuilder();
            append(s, this.tankSize, "Tankgroesse");
            append(s, this.slotCount, "Inventar");
            append(s, this.tankField, "Tankfeld");
            boolean noReturn = this.canStartReturns == null || this.canStartReturns.isEmpty();
            append(s, noReturn ? null : this.canStart, "canStart");
            append(s, this.finishReturn, "processFinish");
            append(s, this.fluidTransfer, "transferOutputFluid");
            append(s, this.loopEnd, "Ausgabeschleife");
            append(s, this.transferItem, "transferItem");
            append(s, this.readReturn, "readFromNBT");
            append(s, this.writeReturn, "writeToNBT");
            append(s, this.packetOutReturn, "getGuiPacket");
            append(s, this.packetInReturn, "handleGuiPacket");
            append(s, this.handlerNew, "getCapability");
            return s.toString();
        }

        private static void append(StringBuilder s, Object o, String what) {
            if (o == null) {
                s.append(s.length() == 0 ? "" : ", ").append(what);
            }
        }
    }

    static byte[] patchTile(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (node.interfaces.contains(ACCESS)) {
            return basicClass;
        }
        TileSpots spots = find(node);
        String missing = spots.missing();
        if (!missing.isEmpty() || !hasField(node, "tank", TANK) || !hasField(node, "curRecipe", RECIPE)
                || method(node, "getChargeSlot", "getChargeSlot", "()I") != null) {
            LOG.warn("Zentrifuge: Thermal Expansion sieht anders aus als erwartet (fehlt: {}) - keine zusaetzlichen "
                    + "Plaetze, kein zweiter Tank.", missing.isEmpty() ? "Felder" : missing);
            return basicClass;
        }
        apply(node, spots);
        tilePatched = true;
        LOG.info("Zentrifuge: zwei Ausgaben und ein zweiter Tank dazu, Tanks {} mB.", TANK_SIZE);
        return write(node);
    }

    static TileSpots find(ClassNode node) {
        TileSpots s = new TileSpots();
        s.init = method(node, "<init>", "<init>", "()V");
        if (s.init != null) {
            for (AbstractInsnNode n = s.init.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) n).operand == 4000
                        && isCall(next(n), Opcodes.INVOKESPECIAL, TANK_I, "<init>", "(I)V")) {
                    s.tankSize = n;
                }
                if (n.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) n).operand == 6 && next(n) != null
                        && next(n).getOpcode() == Opcodes.ANEWARRAY && ((TypeInsnNode) next(n)).desc.equals(STACK_I)) {
                    s.slotCount = n;
                }
                if (n.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) n).name.equals("tank")
                        && ((FieldInsnNode) n).desc.equals(TANK)) {
                    s.tankField = n;
                }
            }
        }
        s.canStart = method(node, "canStart", "canStart", "()Z");
        s.canStartReturns = all(s.canStart, Opcodes.IRETURN);
        s.finish = method(node, "processFinish", "processFinish", "()V");
        s.finishReturn = last(s.finish, Opcodes.RETURN);

        s.transfer = method(node, "transferOutput", "transferOutput", "()V");
        if (s.transfer != null) {
            int calls = 0;
            for (AbstractInsnNode n = s.transfer.instructions.getFirst(); n != null; n = n.getNext()) {
                if (isCall(n, Opcodes.INVOKESPECIAL, TILE_I, "transferOutputFluid", "()V")) {
                    s.fluidTransfer = (MethodInsnNode) n;
                }
                if (n instanceof MethodInsnNode && ((MethodInsnNode) n).name.equals("transferItem")
                        && ((MethodInsnNode) n).desc.equals("(II" + FACING + ")Z")) {
                    s.transferItem = (MethodInsnNode) n;
                    calls++;
                }
            }
            if (calls != 1) {
                s.transferItem = null;
            }
            if (s.transferItem != null) {
                itemLoop(s);
            }
        }

        s.readNbt = method(node, "readFromNBT", "func_145839_a", "(" + NBT + ")V");
        s.readReturn = last(s.readNbt, Opcodes.RETURN);
        s.writeNbt = method(node, "writeToNBT", "func_189515_b", "(" + NBT + ")" + NBT);
        s.writeReturn = last(s.writeNbt, Opcodes.ARETURN);
        s.packetOut = method(node, "getGuiPacket", "getGuiPacket", "()" + PACKET);
        s.packetOutReturn = last(s.packetOut, Opcodes.ARETURN);
        s.packetIn = method(node, "handleGuiPacket", "handleGuiPacket", "(" + PACKET + ")V");
        s.packetInReturn = last(s.packetIn, Opcodes.RETURN);
        s.capability = method(node, "getCapability", "getCapability",
                "(Lnet/minecraftforge/common/capabilities/Capability;" + FACING + ")Ljava/lang/Object;");
        if (s.capability != null) {
            for (AbstractInsnNode n = s.capability.instructions.getFirst(); n != null; n = n.getNext()) {
                if (isCall(n, Opcodes.INVOKESPECIAL, HANDLER_I, "<init>", "(L" + TILE_I + ";" + FACING + ")V")) {
                    s.handlerNew = n;
                }
            }
        }
        return s;
    }

    /**
     * Die Schleife ueber die Ausgaben 1 bis 4: "for (j = 1; j < 5; j++) if (transferItem(j, ITEM_TRANSFER[level],
     * EnumFacing.VALUES[side])) flag = true". Gesucht: der Zaehler j (iload j, iconst_5, if_icmpge), die Argumente
     * nach dem j (zum Abschreiben), das flag (ifeq, iconst_1, istore flag hinter dem Aufruf) und das Ende der Schleife
     * (Ziel des Sprungs bei j >= 5) - dort kommen die Ausgaben 6 und 7 dazu.
     * <p>
     * Nur nach dem Aufbau, nie nach den Nummern der lokalen Variablen: Forges DeobfuscationTransformer laeuft vor
     * milifi und nummeriert sie in jeder Klasse neu (RemappingMethodAdapter ist ein LocalVariablesSorter). In Thermals
     * Jar ist flag die 2, im Spiel die 1 - daran scheiterte die erste Fassung ("fehlt: Ausgabeschleife").
     */
    static void itemLoop(TileSpots s) {
        // Zaehler: iload j, iconst_5, if_icmpge - genau eine solche Stelle
        JumpInsnNode exit = null;
        int counter = -1;
        for (AbstractInsnNode i = s.transfer.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() != Opcodes.IF_ICMPGE) {
                continue;
            }
            AbstractInsnNode five = previous(i);
            AbstractInsnNode load = five == null ? null : previous(five);
            if (five != null && five.getOpcode() == Opcodes.ICONST_5 && load != null
                    && load.getOpcode() == Opcodes.ILOAD) {
                if (exit != null) {
                    return;
                }
                exit = (JumpInsnNode) i;
                counter = ((VarInsnNode) load).var;
            }
        }
        if (exit == null) {
            return;
        }
        // aload_0, iload j, <getstatic ITEM_TRANSFER ... aaload>, invokevirtual transferItem
        List<AbstractInsnNode> args = new ArrayList<>();
        AbstractInsnNode n = previous(s.transferItem);
        while (n != null && !(n.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) n).var == counter)) {
            if (n instanceof JumpInsnNode || n.getOpcode() == Opcodes.ISTORE || args.size() > 7) {
                return;
            }
            args.add(0, n);
            n = previous(n);
        }
        AbstractInsnNode self = n == null ? null : previous(n);
        if (n == null || args.size() != 7 || self == null || self.getOpcode() != Opcodes.ALOAD
                || ((VarInsnNode) self).var != 0) {
            return;
        }
        // flag: hinter dem Aufruf ifeq, iconst_1, istore flag
        AbstractInsnNode test = next(s.transferItem);
        AbstractInsnNode one = test == null ? null : next(test);
        AbstractInsnNode store = one == null ? null : next(one);
        if (test == null || test.getOpcode() != Opcodes.IFEQ || one == null || one.getOpcode() != Opcodes.ICONST_1
                || store == null || store.getOpcode() != Opcodes.ISTORE) {
            return;
        }
        int flag = ((VarInsnNode) store).var;
        // hinter Label, Zeilennummer und Frame: Dort steht der erste Befehl nach der Schleife - erwartet: iload flag.
        AbstractInsnNode at = exit.label;
        while (at.getNext() != null && at.getNext().getOpcode() < 0) {
            at = at.getNext();
        }
        AbstractInsnNode first = at.getNext();
        if (first != null && first.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) first).var == flag) {
            s.loopEnd = at;
            s.itemArgs = args;
            s.flag = flag;
        }
    }

    /** Vorheriger echter Befehl (ohne Labels, Zeilennummern, Frames). */
    static AbstractInsnNode previous(AbstractInsnNode n) {
        n = n.getPrevious();
        while (n != null && n.getOpcode() < 0) {
            n = n.getPrevious();
        }
        return n;
    }

    static void apply(ClassNode node, TileSpots s) {
        node.interfaces.add(ACCESS);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, TANK2, TANK, null, null));

        // Konstruktor: Tank, Inventar, zweiter Tank
        s.init.instructions.set(s.tankSize, new LdcInsnNode(TANK_SIZE));
        ((IntInsnNode) s.slotCount).operand = SLOTS;
        InsnList tank2 = new InsnList();
        tank2.add(new VarInsnNode(Opcodes.ALOAD, 0));
        tank2.add(new TypeInsnNode(Opcodes.NEW, TANK_I));
        tank2.add(new InsnNode(Opcodes.DUP));
        tank2.add(new LdcInsnNode(TANK_SIZE));
        tank2.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, TANK_I, "<init>", "(I)V", false));
        tank2.add(new FieldInsnNode(Opcodes.PUTFIELD, TILE_I, TANK2, TANK));
        s.init.instructions.insert(s.tankField, tank2);
        s.init.maxStack = Math.max(s.init.maxStack, 4);

        // canStart
        for (AbstractInsnNode ret : s.canStartReturns) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(extras("canStart", "(Z" + TE + ")Z"));
            s.canStart.instructions.insertBefore(ret, hook);
        }
        s.canStart.maxStack += 1;

        // processFinish
        InsnList finish = new InsnList();
        finish.add(new VarInsnNode(Opcodes.ALOAD, 0));
        finish.add(extras("finish", "(" + TE + ")V"));
        s.finish.instructions.insertBefore(s.finishReturn, finish);
        s.finish.maxStack = Math.max(s.finish.maxStack, 1);

        // transferOutput: zweiter Tank mit Thermals eigenem Ausgeben, Ausgaben 6 und 7
        InsnList fluid = new InsnList();
        fluid.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fluid.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TILE_I, "milifi$swapTanks", "()V", false));
        fluid.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fluid.add(s.fluidTransfer.clone(new HashMap<LabelNode, LabelNode>()));
        fluid.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fluid.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TILE_I, "milifi$swapTanks", "()V", false));
        s.transfer.instructions.insert(s.fluidTransfer, fluid);
        InsnList items = new InsnList();
        for (int slot : EXTRA) {
            items.add(new VarInsnNode(Opcodes.ILOAD, s.flag));
            items.add(new VarInsnNode(Opcodes.ALOAD, 0));
            items.add(new IntInsnNode(Opcodes.BIPUSH, slot));
            for (AbstractInsnNode arg : s.itemArgs) {
                items.add(arg.clone(new HashMap<LabelNode, LabelNode>()));
            }
            items.add(s.transferItem.clone(new HashMap<LabelNode, LabelNode>()));
            items.add(new InsnNode(Opcodes.IOR));
            items.add(new VarInsnNode(Opcodes.ISTORE, s.flag));
        }
        s.transfer.instructions.insert(s.loopEnd, items);
        s.transfer.maxStack = Math.max(s.transfer.maxStack, 6);

        // NBT, Fenster
        InsnList read = new InsnList();
        read.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.add(new VarInsnNode(Opcodes.ALOAD, 1));
        read.add(extras("read", "(" + TE + NBT + ")V"));
        s.readNbt.instructions.insertBefore(s.readReturn, read);
        s.readNbt.maxStack = Math.max(s.readNbt.maxStack, 2);
        InsnList write = new InsnList();
        write.add(new VarInsnNode(Opcodes.ALOAD, 0));
        write.add(new VarInsnNode(Opcodes.ALOAD, 1));
        write.add(extras("write", "(" + TE + NBT + ")V"));
        s.writeNbt.instructions.insertBefore(s.writeReturn, write);
        s.writeNbt.maxStack += 2;
        InsnList out = new InsnList();
        out.add(new InsnNode(Opcodes.DUP));
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(extras("addPacket", "(" + PACKET + TE + ")V"));
        s.packetOut.instructions.insertBefore(s.packetOutReturn, out);
        s.packetOut.maxStack += 2;
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new VarInsnNode(Opcodes.ALOAD, 1));
        in.add(extras("readPacket", "(" + TE + PACKET + ")V"));
        s.packetIn.instructions.insertBefore(s.packetInReturn, in);
        s.packetIn.maxStack = Math.max(s.packetIn.maxStack, 2);

        // Rohre und Pumpen: beide Tanks
        InsnList handler = new InsnList();
        handler.add(new VarInsnNode(Opcodes.ALOAD, 0));
        handler.add(new VarInsnNode(Opcodes.ALOAD, 2));
        handler.add(extras("fluidHandler", "(" + FLUIDS + TE + FACING + ")" + FLUIDS));
        s.capability.instructions.insert(s.handlerNew, handler);
        s.capability.maxStack = Math.max(s.capability.maxStack, 4);

        node.methods.add(getter("milifi$tank", TANK, Opcodes.GETFIELD, TILE_I, "tank"));
        node.methods.add(getter("milifi$tank2", TANK, Opcodes.GETFIELD, TILE_I, TANK2));
        node.methods.add(getter("milifi$recipe", RECIPE, Opcodes.GETFIELD, TILE_I, "curRecipe"));
        node.methods.add(getter("milifi$sideConfig", SIDES, Opcodes.GETFIELD, TILE_I, "sideConfig"));
        node.methods.add(getter("milifi$secondaryNull", "Z", Opcodes.GETFIELD, TILE_I, "augmentSecondaryNull"));
        node.methods.add(swap());
        MethodNode charge = new MethodNode(Opcodes.ACC_PUBLIC, "getChargeSlot", "()I", null, null);
        charge.instructions.add(new IntInsnNode(Opcodes.BIPUSH, CHARGE_SLOT));
        charge.instructions.add(new InsnNode(Opcodes.IRETURN));
        charge.maxStack = 1;
        charge.maxLocals = 1;
        node.methods.add(charge);
    }

    /** public T name() { return this.field; } */
    static MethodNode getter(String name, String desc, int opcode, String owner, String field) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, "()" + desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(opcode, owner, field, desc));
        m.instructions.add(new InsnNode(desc.equals("Z") ? Opcodes.IRETURN : Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        return m;
    }

    /** public void milifi$swapTanks() { FluidTankCore t = tank; tank = milifi$tank2; milifi$tank2 = t; } */
    static MethodNode swap() {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "milifi$swapTanks", "()V", null, null);
        InsnList i = m.instructions;
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TILE_I, "tank", TANK));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TILE_I, TANK2, TANK));
        i.add(new FieldInsnNode(Opcodes.PUTFIELD, TILE_I, "tank", TANK));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new InsnNode(Opcodes.SWAP));
        i.add(new FieldInsnNode(Opcodes.PUTFIELD, TILE_I, TANK2, TANK));
        i.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 1;
        return m;
    }

    // --- ContainerCentrifuge ----------------------------------------------------------------------------------

    static byte[] patchContainer(byte[] basicClass) {
        if (!tilePatched) {
            LOG.warn("Zentrifuge: Fenster ohne die Ausgaben 6 und 7 - die Maschine ist nicht umgebaut.");
            return basicClass;
        }
        ClassNode node = read(basicClass);
        MethodNode init = method(node, "<init>", "<init>",
                "(Lnet/minecraft/entity/player/InventoryPlayer;Lnet/minecraft/tileentity/TileEntity;)V");
        AbstractInsnNode ret = last(init, Opcodes.RETURN);
        MethodInsnNode addSlot = null;
        FieldInsnNode tile = null;
        int slots = 0;
        if (init != null) {
            for (AbstractInsnNode n = init.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && n.getOpcode() == Opcodes.INVOKEVIRTUAL
                        && (((MethodInsnNode) n).name.equals("addSlotToContainer")
                        || ((MethodInsnNode) n).name.equals("func_75146_a"))) {
                    addSlot = (MethodInsnNode) n;
                    slots++;
                }
                if (n.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) n).name.equals("myTile")) {
                    tile = (FieldInsnNode) n;
                }
            }
        }
        if (ret == null || addSlot == null || tile == null || slots != 6) {
            LOG.warn("Zentrifuge: Fenster sieht anders aus als erwartet ({} Plaetze) - ohne die Ausgaben 6 und 7.",
                    slots);
            return basicClass;
        }
        InsnList add = new InsnList();
        for (int i = 0; i < EXTRA.length; i++) {
            add.add(new VarInsnNode(Opcodes.ALOAD, 0));
            add.add(new TypeInsnNode(Opcodes.NEW, SLOT_I));
            add.add(new InsnNode(Opcodes.DUP));
            add.add(new VarInsnNode(Opcodes.ALOAD, 0));
            add.add(tile.clone(new HashMap<LabelNode, LabelNode>()));
            add.add(new IntInsnNode(Opcodes.BIPUSH, EXTRA[i]));
            add.add(new IntInsnNode(Opcodes.BIPUSH, EXTRA_AT[i][0]));
            add.add(new IntInsnNode(Opcodes.BIPUSH, EXTRA_AT[i][1]));
            add.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, SLOT_I, "<init>",
                    "(Lnet/minecraft/inventory/IInventory;III)V", false));
            add.add(addSlot.clone(new HashMap<LabelNode, LabelNode>()));
            add.add(new InsnNode(Opcodes.POP));
        }
        init.instructions.insertBefore(ret, add);
        init.maxStack = Math.max(init.maxStack, 7);
        LOG.info("Zentrifuge: Fenster mit den Ausgaben 6 und 7.");
        return write(node);
    }

    // --- JEI ----------------------------------------------------------------------------------------------------

    static byte[] patchCategory(byte[] basicClass) {
        ClassNode node = read(basicClass);
        int done = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (isCall(n, Opcodes.INVOKESTATIC, MANAGER_I, "getRecipeList", "()[" + RECIPE)) {
                    MethodInsnNode call = extras("teRecipeList", "()[" + RECIPE);
                    m.instructions.set(n, call);
                    n = call;
                    done++;
                }
            }
        }
        if (done == 0) {
            LOG.warn("Zentrifuge: Thermals JEI-Seite nicht gefunden - milifis Rezepte stehen dort zusaetzlich.");
            return basicClass;
        }
        return write(node);
    }
}
