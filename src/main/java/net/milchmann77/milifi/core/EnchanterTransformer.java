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
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Arcane Ensorcellator (Thermal Expansion):
 *
 *   EnchanterManager
 *     getRecipe     kennt Thermal kein Rezept, fragt es EnchanterBooks (zwei gleiche Buecher)
 *     isItemValid   ... und verzauberte Buecher duerfen hinein
 *   TileEnchanter, ContainerEnchanter$1
 *     gesperrter Arkana-Platz: auch verzauberte Buecher (sonst passte nur eins hinein)
 *   TileEnchanter (EnchanterXp: Erfahrung waehrend der Arbeit)
 *     canStart       tank >= recipe.getExperience()  ->  tank >= EnchanterXp.startNeed(recipe, this)
 *     processFinish  tank.drain(recipe.getExperience())  ->  tank.drain(EnchanterXp.finishRest(recipe, this))
 *     processTick    neu: if (!EnchanterXp.mayTick(this, curRecipe, processMax, processRem, calcEnergy(), getTank()))
 *                              return 0;
 *                         return super.processTick();
 *     read/writeToNBT  am Anfang: EnchanterXp.read/write(this, nbt)
 *
 * Je Gruppe alles oder nichts. Bis auf das neue processTick (eigene Methode mit
 * einem Sprung samt Frame) werden nur Aufrufe getauscht oder davorgesetzt.
 */
public class EnchanterTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TILE = "cofh.thermalexpansion.block.machine.TileEnchanter";
    static final String MANAGER = "cofh.thermalexpansion.util.managers.machine.EnchanterManager";
    static final String SLOT = "cofh.thermalexpansion.gui.container.machine.ContainerEnchanter$1";

    private static final String TILE_I = "cofh/thermalexpansion/block/machine/TileEnchanter";
    private static final String BASE_I = "cofh/thermalexpansion/block/machine/TileMachineBase";
    private static final String MANAGER_I = "cofh/thermalexpansion/util/managers/machine/EnchanterManager";
    private static final String RECIPE_I = MANAGER_I + "$EnchanterRecipe";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    /** Die Haken nehmen die Maschine als TileEntity - siehe EnchanterXp. */
    private static final String TE = "Lnet/minecraft/tileentity/TileEntity;";
    private static final String TANK = "Lnet/minecraftforge/fluids/IFluidTank;";
    private static final String NBT = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String BOOKS = "net/milchmann77/milifi/compat/te/EnchanterBooks";
    private static final String XP = "net/milchmann77/milifi/compat/te/EnchanterXp";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        try {
            if (TILE.equals(transformedName)) {
                return patchTile(basicClass);
            }
            if (MANAGER.equals(transformedName)) {
                return patchManager(basicClass);
            }
            if (SLOT.equals(transformedName)) {
                return patchSlot(basicClass);
            }
        } catch (RuntimeException e) {
            LOG.error("Arcane Ensorcellator: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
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

    static boolean is(AbstractInsnNode n, int opcode, String owner, String name) {
        return n instanceof MethodInsnNode && n.getOpcode() == opcode && ((MethodInsnNode) n).owner.equals(owner)
                && ((MethodInsnNode) n).name.equals(name);
    }

    static AbstractInsnNode next(AbstractInsnNode n) {
        n = n.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    static MethodNode method(ClassNode node, String mcp, String srg, String desc) {
        for (MethodNode m : node.methods) {
            if ((m.name.equals(mcp) || m.name.equals(srg)) && m.desc.equals(desc)) {
                return m;
            }
        }
        return null;
    }

    /** "return isItemArcana(stack)" -> "return EnchanterBooks.arcanaOrBook(stack)". */
    static int arcanaSlot(MethodNode m) {
        int count = 0;
        if (m == null) {
            return 0;
        }
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (is(n, Opcodes.INVOKESTATIC, MANAGER_I, "isItemArcana") && next(n) != null
                    && next(n).getOpcode() == Opcodes.IRETURN) {
                MethodInsnNode hook = new MethodInsnNode(Opcodes.INVOKESTATIC, BOOKS, "arcanaOrBook", "(" + STACK + ")Z", false);
                m.instructions.set(n, hook);
                n = hook;
                count++;
            }
        }
        return count;
    }

    /** recipe.getExperience() -> EnchanterXp.<hook>(recipe, this). */
    static int experienceCall(MethodNode m, String hook) {
        int count = 0;
        if (m == null) {
            return 0;
        }
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (is(n, Opcodes.INVOKEVIRTUAL, RECIPE_I, "getExperience")) {
                MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, XP, hook,
                        "(L" + RECIPE_I + ";" + TE + ")I", false);
                m.instructions.insertBefore(n, new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.set(n, call);
                n = call;
                count++;
            }
        }
        if (count > 0) {
            m.maxStack += 1;
        }
        return count;
    }

    /** Am Anfang: EnchanterXp.read/write(this, nbt). */
    static boolean nbtHook(MethodNode m, String hook) {
        if (m == null) {
            return false;
        }
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new VarInsnNode(Opcodes.ALOAD, 1));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, XP, hook, "(" + TE + NBT + ")V", false));
        m.instructions.insert(list);
        m.maxStack = Math.max(m.maxStack, 2);
        return true;
    }

    /** Das neue processTick - Thermals eigenes laeuft weiter, nur nicht ohne Erfahrung im Tank. */
    static MethodNode processTick() {
        MethodNode m = new MethodNode(Opcodes.ACC_PROTECTED, "processTick", "()I", null, null);
        LabelNode pause = new LabelNode();
        InsnList i = m.instructions;
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TILE_I, "curRecipe", "L" + RECIPE_I + ";"));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TILE_I, "processMax", "I"));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TILE_I, "processRem", "I"));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TILE_I, "calcEnergy", "()I", false));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TILE_I, "getTank", "()Lcofh/core/fluid/FluidTankCore;", false));
        i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, XP, "mayTick", "(" + TE + "L" + RECIPE_I + ";III" + TANK + ")Z", false));
        i.add(new JumpInsnNode(Opcodes.IFEQ, pause));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, BASE_I, "processTick", "()I", false));
        i.add(new InsnNode(Opcodes.IRETURN));
        i.add(pause);
        i.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        i.add(new InsnNode(Opcodes.ICONST_0));
        i.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 7;
        m.maxLocals = 1;
        return m;
    }

    static byte[] patchTile(byte[] basicClass) {
        ClassNode node = read(basicClass);
        boolean changed = false;

        // Buecher auch am gesperrten Arkana-Platz
        int arcana = arcanaSlot(method(node, "isItemValidForSlot", "func_94041_b", "(I" + STACK + ")Z"));
        changed |= arcana > 0;

        // Erfahrung waehrend der Arbeit - nur, wenn alles da ist, was dazu gehoert
        boolean fields = false;
        int fieldCount = 0;
        for (org.objectweb.asm.tree.FieldNode f : node.fields) {
            if (f.name.equals("curRecipe") && f.desc.equals("L" + RECIPE_I + ";")) {
                fieldCount++;
            }
        }
        fields = fieldCount == 1;
        boolean hasTick = method(node, "processTick", "processTick", "()I") != null;
        MethodNode canStart = method(node, "canStart", "canStart", "()Z");
        MethodNode finish = method(node, "processFinish", "processFinish", "()V");
        MethodNode readNbt = method(node, "readFromNBT", "func_145839_a", "(" + NBT + ")V");
        MethodNode writeNbt = method(node, "writeToNBT", "func_189515_b", "(" + NBT + ")" + NBT);
        if (fields && !hasTick && count(canStart) == 1 && count(finish) == 1 && readNbt != null && writeNbt != null) {
            experienceCall(canStart, "startNeed");
            experienceCall(finish, "finishRest");
            nbtHook(readNbt, "read");
            nbtHook(writeNbt, "write");
            node.methods.add(processTick());
            changed = true;
            LOG.info("Arcane Ensorcellator: verbraucht Erfahrung jetzt waehrend der Arbeit.");
        } else {
            LOG.warn("Arcane Ensorcellator: nicht wie erwartet (Rezeptfeld {}, eigenes processTick {}, canStart {}, "
                    + "processFinish {}) - Erfahrung weiter erst am Ende.", fields, hasTick, count(canStart), count(finish));
        }
        if (arcana == 0) {
            LOG.warn("Arcane Ensorcellator: gesperrter Arkana-Platz nicht gefunden - dort weiter keine Buecher.");
        }
        return changed ? write(node) : basicClass;
    }

    /** Wie oft recipe.getExperience() vorkommt. */
    static int count(MethodNode m) {
        int c = 0;
        if (m != null) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (is(n, Opcodes.INVOKEVIRTUAL, RECIPE_I, "getExperience")) {
                    c++;
                }
            }
        }
        return c;
    }

    static AbstractInsnNode last(MethodNode m, int opcode) {
        for (AbstractInsnNode n = m.instructions.getLast(); n != null; n = n.getPrevious()) {
            if (n.getOpcode() == opcode) {
                return n;
            }
        }
        return null;
    }

    static byte[] patchManager(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodNode valid = method(node, "isItemValid", "isItemValid", "(" + STACK + ")Z");
        MethodNode recipe = method(node, "getRecipe", "getRecipe", "(" + STACK + STACK + ")L" + RECIPE_I + ";");
        AbstractInsnNode validReturn = valid == null ? null : last(valid, Opcodes.IRETURN);
        AbstractInsnNode recipeReturn = recipe == null ? null : last(recipe, Opcodes.ARETURN);
        if (validReturn == null || recipeReturn == null) {
            LOG.warn("Arcane Ensorcellator: Rezepte nicht wie erwartet - keine Buecher-Rezepte.");
            return basicClass;
        }
        InsnList v = new InsnList();
        v.add(new VarInsnNode(Opcodes.ALOAD, 0));
        v.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BOOKS, "validOrBook", "(Z" + STACK + ")Z", false));
        valid.instructions.insertBefore(validReturn, v);
        valid.maxStack = Math.max(valid.maxStack, 2);

        InsnList r = new InsnList();
        r.add(new VarInsnNode(Opcodes.ALOAD, 0));
        r.add(new VarInsnNode(Opcodes.ALOAD, 1));
        r.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BOOKS, "recipe",
                "(L" + RECIPE_I + ";" + STACK + STACK + ")L" + RECIPE_I + ";", false));
        recipe.instructions.insertBefore(recipeReturn, r);
        recipe.maxStack = Math.max(recipe.maxStack, 3);
        LOG.info("Arcane Ensorcellator: zwei gleiche verzauberte Buecher ergeben die naechste Stufe.");
        return write(node);
    }

    static byte[] patchSlot(byte[] basicClass) {
        ClassNode node = read(basicClass);
        int done = arcanaSlot(method(node, "isItemValid", "isItemValid", "(" + STACK + ")Z"));
        return done > 0 ? write(node) : basicClass;
    }
}
