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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Eigene Dimensionen kosten (compat/cubic/CubeBilling, DimensionEntry):
 * <ul>
 * <li>Cubic Chunks, CubeProviderServer(WorldServer, ICubeGenerator): Bevor der
 * Generator im Feld cubeGen landet, geht er durch BilledCubeGenerator.wrap(generator,
 * world) - gleicher Typ davor und danach, keine neuen Spruenge. So rechnen
 * Erzeugen und world.getCubeGenerator() mit derselben Huelle.</li>
 * <li>Mystcraft, ItemAgebook.checkFirstLink(ItemStack, World, Entity): Direkt nach
 * DimensionUtils.createAge() bekommt DimensionOwners.mystcraftAgeCreated die Nummer
 * des neuen Zeitalters und wer das Buch benutzt hat (der Rueckgabewert bleibt fuer
 * Mystcraft auf dem Stapel).</li>
 * <li>Mystcraft, ItemAgebook.activate(ItemStack, World, Entity): Hinter dem ersten
 * "world.isRemote" fragt DimensionEntry.mystcraftBookUse, ob ein neues Buch ein
 * Zeitalter anlegen darf - true heisst, das Buch tut nichts (wie auf dem Client).</li>
 * <li>Mystcraft, LinkListenerManager.isLinkPermitted(World, Entity, ILinkInfo): Vor dem
 * Ergebnis entscheidet DimensionEntry.mystcraftLink mit - jeder Link, ob Buch, Portal
 * oder Riss, noch bevor ein Buch fallen gelassen wird.</li>
 * <li>RFTools, MatterTransmitterTileEntity und ChargedPorterItem: Der Aufruf
 * TeleportationTools.checkValidTeleport(Spieler, von, nach) wird zu
 * DimensionEntry.rftoolsTeleport(Spieler, von, nach, Ziel) - das ruft RFTools' Pruefung
 * selbst auf und prueft danach die Ankunft. Das Ziel (TeleportDestination) ist die
 * Variable, von der direkt davor getDimension() gelesen wurde.</li>
 * </ul>
 * Nur Stapel-Umbauten, keine neuen Spruenge. Findet sich eine Stelle nicht genau
 * einmal oder ist sie schon angepasst, bleibt sie, wie sie ist (Log); die uebrigen
 * Stellen derselben Klasse gelten.
 */
public class CubeBillingTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String CUBE_PROVIDER = "io.github.opencubicchunks.cubicchunks.core.server.CubeProviderServer";
    static final String CUBE_PROVIDER_INTERNAL = "io/github/opencubicchunks/cubicchunks/core/server/CubeProviderServer";
    static final String GENERATOR_DESC = "Lio/github/opencubicchunks/cubicchunks/api/worldgen/ICubeGenerator;";
    static final String PROVIDER_INIT_DESC = "(Lnet/minecraft/world/WorldServer;" + GENERATOR_DESC + ")V";
    static final String WRAP_OWNER = "net/milchmann77/milifi/compat/cubic/BilledCubeGenerator";
    static final String WRAP_DESC = "(" + GENERATOR_DESC + "Lnet/minecraft/world/WorldServer;)" + GENERATOR_DESC;

    static final String AGEBOOK = "com.xcompwiz.mystcraft.item.ItemAgebook";
    static final String FIRST_LINK_DESC = "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;"
            + "Lnet/minecraft/entity/Entity;)V";
    static final String DIMENSION_UTILS = "com/xcompwiz/mystcraft/linking/DimensionUtils";
    static final String OWNERS = "net/milchmann77/milifi/compat/cubic/DimensionOwners";
    static final String OWNERS_DESC = "(Ljava/lang/Integer;Lnet/minecraft/entity/Entity;)V";

    static final String LINK_MANAGER = "com.xcompwiz.mystcraft.linking.LinkListenerManager";
    static final String PERMITTED_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;"
            + "Lcom/xcompwiz/mystcraft/api/linking/ILinkInfo;)Z";

    static final String TRANSMITTER = "mcjty.rftools.blocks.teleporter.MatterTransmitterTileEntity";
    static final String PORTER = "mcjty.rftools.items.teleportprobe.ChargedPorterItem";
    static final String TELEPORT_TOOLS = "mcjty/rftools/blocks/teleporter/TeleportationTools";
    static final String CHECK_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;II)Z";
    static final String DESTINATION = "mcjty/rftools/blocks/teleporter/TeleportDestination";

    static final String ENTRY = "net/milchmann77/milifi/compat/cubic/DimensionEntry";
    static final String BOOK_USE_DESC = "(ZLnet/minecraft/item/ItemStack;Lnet/minecraft/entity/Entity;)Z";
    static final String LINK_DESC = "(ZLnet/minecraft/entity/Entity;Ljava/lang/Object;)Z";
    static final String TELEPORT_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;IILjava/lang/Object;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        try {
            if (CUBE_PROVIDER.equals(transformedName)) {
                return done(transformedName, basicClass, patchCubeProvider(basicClass),
                        "Cubic Chunks: neue Wuerfel in eigenen Dimensionen (Mystcraft, RFTools Dimensions) koennen"
                                + " etwas kosten - siehe Config, Abschnitt Eigene Dimensionen.");
            }
            if (AGEBOOK.equals(transformedName)) {
                return done(transformedName, basicClass, patchAgebook(basicClass),
                        "Mystcraft: wer ein neues Zeitalter anlegt, wird sein Besitzer; ohne Guthaben fuer die erste"
                                + " Ankunft legt ein neues Buch keins an.");
            }
            if (LINK_MANAGER.equals(transformedName)) {
                return done(transformedName, basicClass, patchLinkManager(basicClass),
                        "Mystcraft: vor jedem Link in eine eigene Dimension wird geprueft, ob die Ankunft bezahlt"
                                + " werden kann.");
            }
            if (TRANSMITTER.equals(transformedName) || PORTER.equals(transformedName)) {
                return done(transformedName, basicClass, patchTeleporter(basicClass),
                        "RFTools: " + (PORTER.equals(transformedName) ? "der Charged Porter" : "der Materietransmitter")
                                + " prueft vor dem Teleport in eine eigene Dimension, ob die Ankunft bezahlt werden"
                                + " kann.");
            }
        } catch (RuntimeException e) {
            LOG.error("Eigene Dimensionen: {} liess sich nicht anpassen - bleibt, wie es ist.", transformedName, e);
        }
        return basicClass;
    }

    private static byte[] done(String transformedName, byte[] basicClass, byte[] patched, String what) {
        if (patched != null) {
            LOG.info(what);
            return patched;
        }
        LOG.warn("Eigene Dimensionen: {} sieht anders aus als erwartet - bleibt, wie es ist.", transformedName);
        return basicClass;
    }

    private static ClassNode read(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        return node;
    }

    // ------------------------------------------------------------------
    // Cubic Chunks
    // ------------------------------------------------------------------

    /** Vor PUTFIELD cubeGen im Konstruktor: ALOAD 1 (die Welt), INVOKESTATIC wrap. */
    static byte[] patchCubeProvider(byte[] basicClass) {
        ClassNode node = read(basicClass);
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (MethodNode method : node.methods) {
            if (!"<init>".equals(method.name) || !PROVIDER_INIT_DESC.equals(method.desc)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.PUTFIELD && CUBE_PROVIDER_INTERNAL.equals(((FieldInsnNode) insn).owner)
                        && "cubeGen".equals(((FieldInsnNode) insn).name)
                        && GENERATOR_DESC.equals(((FieldInsnNode) insn).desc)) {
                    found.add(insn);
                }
            }
        }
        if (found.size() != 1) {
            return null;
        }
        for (MethodNode method : node.methods) {
            if (method.instructions.contains(found.get(0))) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, WRAP_OWNER, "wrap", WRAP_DESC, false));
                method.instructions.insertBefore(found.get(0), hook);
            }
        }
        return write(node);
    }

    // ------------------------------------------------------------------
    // Mystcraft
    // ------------------------------------------------------------------

    /**
     * Zwei Stellen: hinter createAge() in checkFirstLink (Besitzer merken) und hinter dem ersten
     * "world.isRemote" in activate (neues Buch ohne Guthaben tut nichts). Fehlt eine, gilt die andere.
     */
    static byte[] patchAgebook(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodNode firstLink = method(node, "checkFirstLink", FIRST_LINK_DESC);
        MethodNode activate = method(node, "activate", FIRST_LINK_DESC);
        AbstractInsnNode createAge = null;
        if (firstLink != null) {
            List<AbstractInsnNode> calls = new ArrayList<AbstractInsnNode>();
            for (AbstractInsnNode insn : firstLink.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && DIMENSION_UTILS.equals(((MethodInsnNode) insn).owner)
                        && "createAge".equals(((MethodInsnNode) insn).name)
                        && "()Ljava/lang/Integer;".equals(((MethodInsnNode) insn).desc)) {
                    calls.add(insn);
                }
            }
            createAge = calls.size() == 1 ? calls.get(0) : null;
        }
        AbstractInsnNode remote = activate == null || calls(activate, ENTRY) ? null : firstRemoteCheck(activate);
        if (firstLink != null && calls(firstLink, OWNERS)) {
            createAge = null;
        }
        if (createAge != null) {
            InsnList hook = new InsnList();
            hook.add(new InsnNode(Opcodes.DUP));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 3));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNERS, "mystcraftAgeCreated", OWNERS_DESC, false));
            firstLink.instructions.insert(createAge, hook);
        } else {
            LOG.warn("Mystcraft: ItemAgebook.checkFirstLink ruft createAge() nicht genau einmal - der Besitzer neuer"
                    + " Zeitalter wird nicht gemerkt.");
        }
        if (remote != null) {
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 3));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ENTRY, "mystcraftBookUse", BOOK_USE_DESC, false));
            activate.instructions.insert(remote, hook);
        } else {
            LOG.warn("Mystcraft: ItemAgebook.activate beginnt nicht mit \"world.isRemote\" - neue Zeitalter entstehen"
                    + " auch ohne Guthaben.");
        }
        return createAge == null && remote == null ? null : write(node);
    }

    /** activate beginnt mit ALOAD 2, GETFIELD World.isRemote - das GETFIELD, sonst null. */
    private static AbstractInsnNode firstRemoteCheck(MethodNode method) {
        AbstractInsnNode first = next(method.instructions.getFirst());
        AbstractInsnNode second = first == null ? null : next(first.getNext());
        if (first == null || second == null || first.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) first).var != 2
                || second.getOpcode() != Opcodes.GETFIELD) {
            return null;
        }
        FieldInsnNode field = (FieldInsnNode) second;
        return "net/minecraft/world/World".equals(field.owner) && "Z".equals(field.desc)
                && ("field_72995_K".equals(field.name) || "isRemote".equals(field.name)) ? second : null;
    }

    /** Vor dem IRETURN von isLinkPermitted: ALOAD 1 (Wesen), ALOAD 2 (Link), INVOKESTATIC mystcraftLink. */
    static byte[] patchLinkManager(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodNode method = method(node, "isLinkPermitted", PERMITTED_DESC);
        if (method == null || (method.access & Opcodes.ACC_STATIC) == 0 || calls(method, ENTRY)) {
            return null;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                returns.add(insn);
            }
        }
        if (returns.size() != 1) {
            return null;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
        hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ENTRY, "mystcraftLink", LINK_DESC, false));
        method.instructions.insertBefore(returns.get(0), hook);
        return write(node);
    }

    // ------------------------------------------------------------------
    // RFTools
    // ------------------------------------------------------------------

    /**
     * Der eine Aufruf von checkValidTeleport in der Klasse: davor ALOAD Ziel, statt seiner
     * DimensionEntry.rftoolsTeleport.
     */
    static byte[] patchTeleporter(byte[] basicClass) {
        ClassNode node = read(basicClass);
        MethodInsnNode call = null;
        int calls = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && TELEPORT_TOOLS.equals(((MethodInsnNode) insn).owner)
                        && "checkValidTeleport".equals(((MethodInsnNode) insn).name)
                        && CHECK_DESC.equals(((MethodInsnNode) insn).desc)) {
                    call = (MethodInsnNode) insn;
                    calls++;
                }
            }
        }
        if (calls != 1) {
            return null;
        }
        int destination = destinationVar(call);
        if (destination < 0) {
            return null;
        }
        for (MethodNode method : node.methods) {
            if (method.instructions.contains(call)) {
                method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, destination));
                method.instructions.set(call,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, ENTRY, "rftoolsTeleport", TELEPORT_DESC, false));
            }
        }
        return write(node);
    }

    /** Die Variable, von der zuletzt vor call TeleportDestination.getDimension() gelesen wurde; -1 sonst. */
    private static int destinationVar(AbstractInsnNode call) {
        for (AbstractInsnNode insn = call.getPrevious(); insn != null; insn = insn.getPrevious()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && DESTINATION.equals(((MethodInsnNode) insn).owner)
                    && "getDimension".equals(((MethodInsnNode) insn).name)
                    && "()I".equals(((MethodInsnNode) insn).desc)) {
                AbstractInsnNode load = previous(insn.getPrevious());
                return load != null && load.getOpcode() == Opcodes.ALOAD ? ((VarInsnNode) load).var : -1;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    /** Ruft die Methode schon etwas aus owner auf (zweimal angepasst)? */
    private static boolean calls(MethodNode method, String owner) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && owner.equals(((MethodInsnNode) insn).owner)) {
                return true;
            }
        }
        return false;
    }

    /** Die naechste echte Anweisung ab insn (ohne Labels, Zeilen, Frames). */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getNext();
        }
        return insn;
    }

    /** Die vorige echte Anweisung ab insn (ohne Labels, Zeilen, Frames). */
    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getPrevious();
        }
        return insn;
    }

    /** Nur die Stapelhoehe aendert sich - neue Spruenge oder Frames gibt es nicht. */
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
