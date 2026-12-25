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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Kein passiver Energieverlust (Schalter noPassiveEnergyLoss, gilt sofort):
 *
 *   Galacticraft  TileBaseElectricBlock.update: nach shouldUseEnergy() GcStandby.useEnergy(ergebnis, this) - im
 *                 Leerlauf zieht keine Maschine mehr ihre Leistung (Frachtlader, Telepad ...); statt jedes
 *                 slowDischarge() GcStandby.slowDischarge(this) (compat/gc/GcStandby)
 *   Railcraft     RailcraftConfig.chargeLossMultiplier(): vor jedem freturn PassiveLoss.railcraftLoss(wert) - die
 *                 Ladungsnetze verlieren nichts mehr (energy/PassiveLoss)
 *   EnderIO       AbstractPoweredMachineEntity.getPowerLossPerTick(): vor jedem freturn PassiveLoss.enderioLoss(wert)
 *                 - die einfachen Maschinen verlieren nichts mehr
 *
 * Nur gerade Stuecke Code ohne Spruenge, die Frames bleiben, wie sie sind. Je Klasse alles oder nichts.
 */
public class PassiveLossTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String GC_TILE = "micdoodle8.mods.galacticraft.core.energy.tile.TileBaseElectricBlock";
    static final String RAILCRAFT = "mods.railcraft.common.core.RailcraftConfig";
    static final String ENDERIO = "crazypants.enderio.base.machine.baselegacy.AbstractPoweredMachineEntity";

    private static final String GC_TILE_I = "micdoodle8/mods/galacticraft/core/energy/tile/TileBaseElectricBlock";
    private static final String GC_HOOK = "net/milchmann77/milifi/compat/gc/GcStandby";
    private static final String LOSS_HOOK = "net/milchmann77/milifi/energy/PassiveLoss";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        try {
            if (GC_TILE.equals(transformedName)) {
                return patchGalacticraft(basicClass);
            }
            if (RAILCRAFT.equals(transformedName)) {
                return patchFloat(basicClass, "chargeLossMultiplier", "railcraftLoss", "Railcraft",
                        "Ladungsnetze ohne Verluste");
            }
            if (ENDERIO.equals(transformedName)) {
                return patchFloat(basicClass, "getPowerLossPerTick", "enderioLoss", "EnderIO",
                        "Maschinen ohne Verlust je Tick");
            }
        } catch (RuntimeException e) {
            LOG.error("Energieverlust: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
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

    static boolean calls(ClassNode node, String owner) {
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && owner.equals(((MethodInsnNode) n).owner)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * TileBaseElectricBlock.update: shouldUseEnergy() genau einmal, slowDischarge() wenigstens einmal (4.0.6 hat es
     * zweimal: ohne Arbeit und ohne genug Energie).
     */
    static byte[] patchGalacticraft(byte[] basicClass) {
        ClassNode node = read(basicClass);
        if (calls(node, GC_HOOK)) {
            return basicClass;
        }
        MethodNode update = null;
        for (MethodNode m : node.methods) {
            if (("func_73660_a".equals(m.name) || "update".equals(m.name)) && "()V".equals(m.desc)) {
                update = m;
            }
        }
        MethodInsnNode use = null;
        List<MethodInsnNode> discharges = new ArrayList<>();
        boolean twice = false;
        if (update != null) {
            for (AbstractInsnNode n = update.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != Opcodes.INVOKEVIRTUAL || !GC_TILE_I.equals(((MethodInsnNode) n).owner)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) n;
                if ("shouldUseEnergy".equals(call.name) && "()Z".equals(call.desc)) {
                    twice |= use != null;
                    use = call;
                } else if ("slowDischarge".equals(call.name) && "()V".equals(call.desc)) {
                    discharges.add(call);
                }
            }
        }
        if (use == null || discharges.isEmpty() || twice) {
            LOG.warn("Energieverlust: Galacticrafts {} sieht anders aus als erwartet - bleibt, wie sie ist.",
                    node.name);
            return basicClass;
        }
        String tile = "L" + GC_TILE_I + ";";
        InsnList after = new InsnList();
        after.add(new VarInsnNode(Opcodes.ALOAD, 0));
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GC_HOOK, "useEnergy", "(Z" + tile + ")Z", false));
        update.instructions.insert(use, after);
        for (MethodInsnNode discharge : discharges) {
            update.instructions.set(discharge, new MethodInsnNode(Opcodes.INVOKESTATIC, GC_HOOK, "slowDischarge",
                    "(" + tile + ")V", false));
        }
        update.maxStack += 1;
        LOG.info("Energieverlust: Galacticrafts Maschinen ziehen im Leerlauf keine Energie mehr.");
        return write(node);
    }

    /** Eine Methode ()F: vor jedem freturn der Haken (F)F. */
    static byte[] patchFloat(byte[] basicClass, String method, String hook, String mod, String done) {
        ClassNode node = read(basicClass);
        if (calls(node, LOSS_HOOK)) {
            return basicClass;
        }
        MethodNode target = null;
        for (MethodNode m : node.methods) {
            if (method.equals(m.name) && "()F".equals(m.desc)) {
                target = m;
            }
        }
        List<AbstractInsnNode> returns = new ArrayList<>();
        if (target != null) {
            for (AbstractInsnNode n = target.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.FRETURN) {
                    returns.add(n);
                }
            }
        }
        if (returns.isEmpty()) {
            LOG.warn("Energieverlust: {} ({}) sieht anders aus als erwartet - bleibt, wie sie ist.", node.name, mod);
            return basicClass;
        }
        for (AbstractInsnNode ret : returns) {
            target.instructions.insertBefore(ret, new MethodInsnNode(Opcodes.INVOKESTATIC, LOSS_HOOK, hook, "(F)F",
                    false));
        }
        LOG.info("Energieverlust: {} - {}.", mod, done);
        return write(node);
    }
}
