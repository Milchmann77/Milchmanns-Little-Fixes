package net.milchmann77.milifi.core;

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
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Zwei Stellen in IndustrialCraft 2:
 *
 *   Ic2WorldDecorator         Die Erzadern (Kupfer, Zinn, Blei, Uran) baut
 *                             statt Minecrafts WorldGenMinable milifis
 *                             StoneOnlyMinable - nur noch in minecraft:stone,
 *                             nicht mehr im Gestein der Planeten von
 *                             Galacticraft (siehe util/StoneOnlyMinable).
 *   TileEntityNuclearReactor- Der Reaktor teilt, was er je Tick erzeugt,
 *   Electric                  zwischen IC2s Energienetz und Forge Energy
 *                             (siehe compat/ic2/ReactorEnergy):
 *                             getOfferedEnergy bietet nur, was uebrig ist,
 *                             drawEnergy meldet, was das Netz genommen hat,
 *                             getReactorEUEnergyOutput zeigt weiter alles.
 *                             Wird er zum Fluid-Reaktor, vergisst er die Hitze
 *                             aus dem Strombetrieb (enableFluidMode).
 *
 *   CableType, Tile-           Kabel ohne Verluste (siehe compat/ic2/CableLoss):
 *   EntityClassicCable,       jeder Verlust, den IC2 je Kabelblock oder Knoten
 *   energy(.grid).Node        des Netzes ausgibt, geht durch CableLoss.loss.
 *
 * Wie beim EnergyUnitTransformer: ganz oder gar nicht. Findet er nicht genau
 * die erwarteten Stellen, bleibt die Klasse wie sie ist, mit einer Warnung im Log.
 */
public class Ic2Transformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String DECORATOR = "ic2.core.Ic2WorldDecorator";
    static final String REACTOR = "ic2.core.block.reactor.tileentity.TileEntityNuclearReactorElectric";

    static final String MINABLE = "net/minecraft/world/gen/feature/WorldGenMinable";
    static final String STONE_ONLY = "net/milchmann77/milifi/util/StoneOnlyMinable";
    static final String MINABLE_INIT = "(Lnet/minecraft/block/state/IBlockState;I)V";
    static final String GEN_ORE = "(Ljava/util/Random;JLnet/minecraft/world/chunk/Chunk;"
            + "Lnet/minecraft/block/state/IBlockState;Ljava/lang/String;Lic2/core/util/Config;IIF)V";

    static final String HOOKS = "net/milchmann77/milifi/compat/ic2/ReactorEnergy";

    static final String CABLE_TYPE = "ic2.core.block.wiring.CableType";
    static final String CLASSIC_CABLE = "ic2.core.block.wiring.TileEntityClassicCable";
    static final String GRID_NODE = "ic2.core.energy.grid.Node";
    static final String OLD_NODE = "ic2.core.energy.Node";
    static final String CABLE_LOSS = "net/milchmann77/milifi/compat/ic2/CableLoss";

    static boolean isLossTarget(String name) {
        return CABLE_TYPE.equals(name) || CLASSIC_CABLE.equals(name) || GRID_NODE.equals(name) || OLD_NODE.equals(name);
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (isLossTarget(transformedName)) {
            return patchLoss(transformedName, basicClass);
        }
        if (!(DECORATOR.equals(transformedName) || REACTOR.equals(transformedName))) {
            return basicClass;
        }
        try {
            byte[] patched = patch(transformedName, basicClass);
            if (patched != null) {
                LOG.info(DECORATOR.equals(transformedName)
                        ? "IC2: Erzadern nur noch in Stein (minecraft:stone)."
                        : "IC2: Der Reaktor teilt seine Energie zwischen EU und FE und startet im Druckkessel ohne alte Hitze.");
                return patched;
            }
            LOG.warn("IC2: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist."
                    + (DECORATOR.equals(transformedName)
                    ? " IC2-Erze entstehen weiter auch im Gestein anderer Planeten."
                    : " EU und FE aus dem Reaktor koennen sich dann doppeln."));
        } catch (RuntimeException e) {
            LOG.error("IC2: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    static byte[] patch(String target, byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        boolean ok = DECORATOR.equals(target) ? patchDecorator(node) : patchReactor(node);
        if (!ok) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static byte[] patchLoss(String target, byte[] basicClass) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            boolean ok;
            if (CABLE_TYPE.equals(target)) {
                ok = patchCableType(node);
            } else if (CLASSIC_CABLE.equals(target)) {
                ok = filterReturns(EnergyUnitTransformer.find(node, "getConductionLoss", "(Lic2/core/block/wiring/CableType;I)D"));
            } else {
                ok = filterReturns(EnergyUnitTransformer.find(node, "getInnerLoss", "()D"));
            }
            if (ok) {
                ClassWriter writer = new ClassWriter(0);
                node.accept(writer);
                LOG.info("IC2: " + target + " - Verluste gehen durch milifi (IC2 cables without loss?).");
                return writer.toByteArray();
            }
            LOG.warn("IC2: " + target + " sieht anders aus als erwartet - bleibt, wie sie ist. Kabel verlieren dort weiter Energie.");
        } catch (RuntimeException e) {
            LOG.error("IC2: " + target + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /** CableType(...): this.loss = CableLoss.loss(<Wert>) - im Konstruktor der Aufzaehlung. */
    static boolean patchCableType(ClassNode node) {
        int found = 0;
        for (MethodNode m : node.methods) {
            if (!"<init>".equals(m.name)) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.PUTFIELD) {
                    FieldInsnNode put = (FieldInsnNode) n;
                    if (node.name.equals(put.owner) && "loss".equals(put.name) && "D".equals(put.desc)) {
                        if (isLossCall(put.getPrevious())) {
                            return false;   // schon angepasst
                        }
                        m.instructions.insertBefore(put, lossCall());
                        found++;
                    }
                }
            }
        }
        return found > 0;
    }

    /** return x  wird zu  return CableLoss.loss(x)  - an jedem return der Methode. */
    static boolean filterReturns(MethodNode method) {
        if (method == null) {
            return false;
        }
        int found = 0;
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.DRETURN) {
                if (isLossCall(n.getPrevious())) {
                    return false;   // schon angepasst
                }
                method.instructions.insertBefore(n, lossCall());
                found++;
            }
        }
        return found > 0;
    }

    private static MethodInsnNode lossCall() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, CABLE_LOSS, "loss", "(D)D", false);
    }

    private static boolean isLossCall(AbstractInsnNode n) {
        return n instanceof MethodInsnNode && CABLE_LOSS.equals(((MethodInsnNode) n).owner);
    }

    /** genOre: new WorldGenMinable(state, size) wird zu new StoneOnlyMinable(state, size). */
    static boolean patchDecorator(ClassNode node) {
        MethodNode genOre = EnergyUnitTransformer.find(node, "genOre", GEN_ORE);
        if (genOre == null) {
            return false;
        }
        TypeInsnNode create = null;
        MethodInsnNode init = null;
        int creates = 0;
        int inits = 0;
        for (AbstractInsnNode n = genOre.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.NEW && MINABLE.equals(((TypeInsnNode) n).desc)) {
                create = (TypeInsnNode) n;
                creates++;
            } else if (n.getOpcode() == Opcodes.INVOKESPECIAL) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (MINABLE.equals(m.owner) && "<init>".equals(m.name) && MINABLE_INIT.equals(m.desc)) {
                    init = m;
                    inits++;
                }
            }
        }
        if (creates != 1 || inits != 1) {
            return false;
        }
        create.desc = STONE_ONLY;
        init.owner = STONE_ONLY;
        return true;
    }

    /**
     * getOfferedEnergy:          return ReactorEnergy.offered(<wie bisher>, this);
     * drawEnergy(amount):        ReactorEnergy.drawn(this, amount); (bisher leer)
     * getReactorEUEnergyOutput:  return ReactorEnergy.generated(this);
     * enableFluidMode:           this.EmitHeatbuffer = 0; (am Anfang)
     *
     * Zum letzten: Die Hitzeabzuege melden jede abgegebene Hitze an EmitHeatbuffer,
     * auch im Strombetrieb - geleert wird der Puffer aber nur im Druckkessel. Schliesst
     * man den Kessel um einen Reaktor, der seit dem Laden elektrisch lief, kippt IC2
     * die ganze Hitze dieser Zeit auf einmal in die Huelle (der Kuehlmitteltank ist
     * dann noch leer) - schon nach gut 20 Sekunden eines Uran-Vierfachstabs reicht
     * das fuer die Explosion. Mit dem Umschalten faengt der Puffer jetzt bei null an.
     */
    static boolean patchReactor(ClassNode node) {
        MethodNode offered = EnergyUnitTransformer.find(node, "getOfferedEnergy", "()D");
        MethodNode draw = EnergyUnitTransformer.find(node, "drawEnergy", "(D)V");
        MethodNode shown = EnergyUnitTransformer.find(node, "getReactorEUEnergyOutput", "()D");
        MethodNode fluid = EnergyUnitTransformer.find(node, "enableFluidMode", "()V");
        if (offered == null || draw == null || shown == null || fluid == null || !hasIntField(node, EMIT_BUFFER)) {
            return false;
        }
        int returns = 0;
        for (AbstractInsnNode n = offered.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.DRETURN) {
                returns++;
            } else if (n.getOpcode() == Opcodes.INVOKESTATIC && HOOKS.equals(((MethodInsnNode) n).owner)) {
                return false;   // schon angepasst
            }
        }
        MethodInsnNode call = null;
        int calls = 0;
        for (AbstractInsnNode n = shown.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (node.name.equals(m.owner) && "getOfferedEnergy".equals(m.name) && "()D".equals(m.desc)) {
                    call = m;
                    calls++;
                }
            }
        }
        if (returns < 1 || calls != 1) {
            return false;
        }
        for (AbstractInsnNode n = offered.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.DRETURN) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "offered", "(DLjava/lang/Object;)D", false));
                offered.instructions.insertBefore(n, hook);
            }
        }
        offered.maxStack += 1;

        InsnList report = new InsnList();
        report.add(new VarInsnNode(Opcodes.ALOAD, 0));
        report.add(new VarInsnNode(Opcodes.DLOAD, 1));
        report.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "drawn", "(Ljava/lang/Object;D)V", false));
        draw.instructions.insert(report);
        draw.maxStack = Math.max(draw.maxStack, 3);

        shown.instructions.set(call,
                new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "generated", "(Ljava/lang/Object;)D", false));

        InsnList reset = new InsnList();
        reset.add(new VarInsnNode(Opcodes.ALOAD, 0));
        reset.add(new InsnNode(Opcodes.ICONST_0));
        reset.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, EMIT_BUFFER, "I"));
        fluid.instructions.insert(reset);
        fluid.maxStack = Math.max(fluid.maxStack, 2);
        return true;
    }

    /** Der Puffer der abgegebenen Hitze in TileEntityNuclearReactorElectric. */
    static final String EMIT_BUFFER = "EmitHeatbuffer";

    static boolean hasIntField(ClassNode node, String name) {
        for (FieldNode field : node.fields) {
            if (name.equals(field.name) && "I".equals(field.desc)) {
                return true;
            }
        }
        return false;
    }
}
