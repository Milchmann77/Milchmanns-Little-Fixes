package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Der Durstloescher (Thirst Quencher) von Tough Expansion - die Arbeit macht
 * compat/ThirstQuencher, hier werden nur die Aufrufe hineingeschrieben:
 *
 *   ItemThirstQuencher$FluidHandlerItemStackSettable
 *     getFluid()          return ThirstQuencher.contents(getContainer())
 *     fill(...)           return ThirstQuencher.fill(getContainer(), capacity, ...)
 *     canFillFluidType    return ThirstQuencher.accepts(fluid)
 *     drain(int, ...)     neu: ThirstQuencher.drain(...) - bisher Forges Vorlage,
 *     drain(FluidStack..) die die Menge in einen anderen NBT-Wert schrieb (Verdopplung)
 *   ItemThirstQuencher
 *     onItemRightClick    return ThirstQuencher.rightClick(this, world, player, hand)
 *
 * Wie die anderen Transformer: ganz oder gar nicht. Fehlt eine erwartete
 * Methode, bleibt die Klasse unveraendert (Warnung im Log). Die Rumpfe haben
 * keine Spruenge und brauchen darum keine Frames.
 */
public class ThirstQuencherTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String ITEM = "p455w0rd.tanaddons.items.ItemThirstQuencher";
    static final String HANDLER = ITEM + "$FluidHandlerItemStackSettable";

    static final String HOOKS = "net/milchmann77/milifi/compat/ThirstQuencher";
    static final String TEMPLATE = "net/minecraftforge/fluids/capability/templates/FluidHandlerItemStack";
    static final String FLUID_STACK = "Lnet/minecraftforge/fluids/FluidStack;";
    static final String ITEM_STACK = "Lnet/minecraft/item/ItemStack;";
    static final String RIGHT_CLICK = "(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;"
            + "Lnet/minecraft/util/EnumHand;)Lnet/minecraft/util/ActionResult;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(ITEM.equals(transformedName) || HANDLER.equals(transformedName))) {
            return basicClass;
        }
        try {
            byte[] patched = patch(transformedName, basicClass);
            if (patched != null) {
                LOG.info(HANDLER.equals(transformedName)
                        ? "Tough Expansion: Der Durstloescher verdoppelt kein Wasser mehr beim Leeren."
                        : "Tough Expansion: Der Durstloescher fuellt sich per Rechtsklick nur noch mit erlaubtem Wasser.");
                return patched;
            }
            LOG.warn("Tough Expansion: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist.");
        } catch (RuntimeException e) {
            LOG.error("Tough Expansion: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(String target, byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok = HANDLER.equals(target) ? patchHandler(node) : patchItem(node);
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static boolean patchHandler(ClassNode node) {
        if (!TEMPLATE.equals(node.superName)) {
            return false;
        }
        MethodNode getFluid = EnergyUnitTransformer.find(node, "getFluid", "()" + FLUID_STACK);
        MethodNode fill = EnergyUnitTransformer.find(node, "fill", "(" + FLUID_STACK + "Z)I");
        MethodNode canFill = EnergyUnitTransformer.find(node, "canFillFluidType", "(" + FLUID_STACK + ")Z");
        if (getFluid == null || fill == null || canFill == null || callsHooks(getFluid)) {
            return false;
        }

        InsnList contents = new InsnList();
        contents.add(container());
        contents.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "contents", "(" + ITEM_STACK + ")" + FLUID_STACK, false));
        contents.add(new InsnNode(Opcodes.ARETURN));
        GalacticraftTransformer.replace(getFluid, contents, 1, 1);

        InsnList filling = new InsnList();
        filling.add(container());
        filling.add(new VarInsnNode(Opcodes.ALOAD, 0));
        filling.add(new FieldInsnNode(Opcodes.GETFIELD, TEMPLATE, "capacity", "I"));
        filling.add(new VarInsnNode(Opcodes.ALOAD, 1));
        filling.add(new VarInsnNode(Opcodes.ILOAD, 2));
        filling.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "fill",
                "(" + ITEM_STACK + "I" + FLUID_STACK + "Z)I", false));
        filling.add(new InsnNode(Opcodes.IRETURN));
        GalacticraftTransformer.replace(fill, filling, 4, 3);

        InsnList accepts = new InsnList();
        accepts.add(new VarInsnNode(Opcodes.ALOAD, 1));
        accepts.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "accepts", "(" + FLUID_STACK + ")Z", false));
        accepts.add(new InsnNode(Opcodes.IRETURN));
        GalacticraftTransformer.replace(canFill, accepts, 1, 2);

        InsnList drain = new InsnList();
        drain.add(container());
        drain.add(new VarInsnNode(Opcodes.ILOAD, 1));
        drain.add(new VarInsnNode(Opcodes.ILOAD, 2));
        drain.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "drain", "(" + ITEM_STACK + "IZ)" + FLUID_STACK, false));
        drain.add(new InsnNode(Opcodes.ARETURN));
        method(node, "drain", "(IZ)" + FLUID_STACK, drain, 3, 3);

        InsnList drainMatching = new InsnList();
        drainMatching.add(container());
        drainMatching.add(new VarInsnNode(Opcodes.ALOAD, 1));
        drainMatching.add(new VarInsnNode(Opcodes.ILOAD, 2));
        drainMatching.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "drainMatching",
                "(" + ITEM_STACK + FLUID_STACK + "Z)" + FLUID_STACK, false));
        drainMatching.add(new InsnNode(Opcodes.ARETURN));
        method(node, "drain", "(" + FLUID_STACK + "Z)" + FLUID_STACK, drainMatching, 3, 3);
        return true;
    }

    static boolean patchItem(ClassNode node) {
        MethodNode click = EnergyUnitTransformer.find(node, "func_77659_a", RIGHT_CLICK);
        if (click == null) {
            click = EnergyUnitTransformer.find(node, "onItemRightClick", RIGHT_CLICK);
        }
        if (click == null || callsHooks(click)) {
            return false;
        }
        InsnList body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new VarInsnNode(Opcodes.ALOAD, 1));
        body.add(new VarInsnNode(Opcodes.ALOAD, 2));
        body.add(new VarInsnNode(Opcodes.ALOAD, 3));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "rightClick",
                "(Lnet/minecraft/item/Item;" + RIGHT_CLICK.substring(1), false));
        body.add(new InsnNode(Opcodes.ARETURN));
        GalacticraftTransformer.replace(click, body, 4, 4);
        return true;
    }

    /** this.getContainer() */
    private static InsnList container() {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TEMPLATE, "getContainer", "()" + ITEM_STACK, false));
        return list;
    }

    /** Ersetzt den Rumpf der Methode oder legt sie neu an, wenn es sie noch nicht gibt. */
    private static void method(ClassNode node, String name, String desc, InsnList body, int maxStack, int maxLocals) {
        MethodNode existing = EnergyUnitTransformer.find(node, name, desc);
        if (existing != null) {
            GalacticraftTransformer.replace(existing, body, maxStack, maxLocals);
            return;
        }
        MethodNode created = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        created.instructions.add(body);
        created.maxStack = maxStack;
        created.maxLocals = maxLocals;
        node.methods.add(created);
    }

    private static boolean callsHooks(MethodNode method) {
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && HOOKS.equals(((MethodInsnNode) n).owner)) {
                return true;
            }
        }
        return false;
    }
}
