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
 * Der Trade-O-Mat von IndustrialCraft 2 (deutsch "Tausch-O-Mat") - siehe compat/ic2/TradeOMat.
 *
 * In ic2.core.block.personal.TileEntityTradeOMat:
 *   - jedes Lesen von "infinite" ergibt false: Kein Automat hat mehr ein unendliches Lager, auch keiner,
 *     den ein Operator frueher so eingestellt hat; gespeichert wird es auch nicht mehr;
 *   - onNetworkEvent(EntityPlayer, int), der Knopf "unendlich" der Operatoren, tut nichts mehr;
 *   - onActivated: bevor IC2 sein Fenster oeffnet, TradeOMat.open(this, player) - true heisst, milifis
 *     Fenster fuer den Handel mit Geld ist offen ("IC2 Trade-O-Mat: trade for money?");
 *   - trade(): beginnt mit "if (!TradeOMat.ic2Trade(this)) return;" - Ware gegen Ware nur ohne Geldhandel;
 *   - getAuxDrops: TradeOMat.drops(liste, this) haengt das Geld aus der Kasse als Muenzen an.
 * In ic2.core.block.personal.GuiTradeOMatOpen (nur Client): "isAdmin" ist immer false - der Knopf fuer
 * unendliches Lager erscheint nicht mehr.
 * In ic2.core.block.personal.TileEntityPersonalChest (Safe; seine Zugriffspruefung checkAccess gilt auch fuer
 * Tausch-O-Mat und Energie-O-Mat): PersonalAccess.isOperator(playerList, profil) statt
 * playerList.canSendCommands(profil) - ein Besitzer ohne UUID (alte IC2-Daten, von Hand geaendertes NBT) bringt
 * das Spiel nicht mehr zum Absturz, wenn sein Automat am Safe eines anderen Lager sucht
 * (crash-2026-12-21_23.10.47-server.txt).
 *
 * Ganz oder gar nicht je Klasse: Fehlt eine Stelle, bleibt die Klasse, wie sie ist, mit einer Warnung im Log.
 */
public class TradeOMatTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TILE = "ic2.core.block.personal.TileEntityTradeOMat";
    static final String GUI = "ic2.core.block.personal.GuiTradeOMatOpen";
    static final String TILE_INTERNAL = "ic2/core/block/personal/TileEntityTradeOMat";
    static final String GUI_INTERNAL = "ic2/core/block/personal/GuiTradeOMatOpen";
    static final String SUPER = "ic2/core/block/TileEntityInventory";
    static final String HOOK = "net/milchmann77/milifi/compat/ic2/TradeOMat";

    static final String SAFE = "ic2.core.block.personal.TileEntityPersonalChest";
    static final String CHECK_ACCESS = "(Lnet/minecraft/tileentity/TileEntity;Lcom/mojang/authlib/GameProfile;)Z";
    static final String PLAYER_LIST = "net/minecraft/server/management/PlayerList";
    static final String ACCESS = "net/milchmann77/milifi/compat/ic2/PersonalAccess";
    static final String IS_OPERATOR = "(Lnet/minecraft/server/management/PlayerList;Lcom/mojang/authlib/GameProfile;)Z";

    static final String ACTIVATED = "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;"
            + "Lnet/minecraft/util/EnumFacing;FFF)Z";
    static final String EVENT = "(Lnet/minecraft/entity/player/EntityPlayer;I)V";
    static final String OPEN = "(Lnet/minecraft/tileentity/TileEntity;Lnet/minecraft/entity/player/EntityPlayer;)Z";
    static final String IC2_TRADE = "(Lnet/minecraft/tileentity/TileEntity;)Z";
    static final String DROPS = "(Ljava/util/List;Lnet/minecraft/tileentity/TileEntity;)Ljava/util/List;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass != null && SAFE.equals(transformedName)) {
            return transformSafe(basicClass);
        }
        if (basicClass == null || !(TILE.equals(transformedName) || GUI.equals(transformedName))) {
            return basicClass;
        }
        boolean tile = TILE.equals(transformedName);
        try {
            byte[] patched = tile ? patchTile(basicClass) : patchGui(basicClass);
            if (patched == basicClass) {
                return basicClass;
            }
            if (patched != null) {
                LOG.info(tile
                        ? "IC2: Tausch-O-Mat ohne unendliches Lager; Handel mit Geld"
                                + " (IC2 Trade-O-Mat: trade for money?)."
                        : "IC2: Tausch-O-Mat ohne den Knopf fuer unendliches Lager.");
                return patched;
            }
            LOG.warn("IC2: {} sieht anders aus als erwartet - bleibt, wie sie ist.{}", transformedName,
                    tile ? " Der Tausch-O-Mat handelt dann Ware gegen Ware, und Operatoren koennen ihn"
                                    + " unendlich stellen."
                            : " Operatoren sehen dann weiter den Knopf fuer unendliches Lager (er wirkt aber nicht).");
        } catch (RuntimeException e) {
            LOG.error("IC2: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
        }
        return basicClass;
    }

    static byte[] transformSafe(byte[] basicClass) {
        try {
            byte[] patched = patchSafe(basicClass);
            if (patched == basicClass) {
                return basicClass;
            }
            if (patched != null) {
                LOG.info("IC2: Safe, Tausch-O-Mat und Energie-O-Mat - ein Besitzer ohne UUID bringt die"
                        + " Operator-Pruefung nicht mehr zum Absturz.");
                return patched;
            }
            LOG.warn("IC2: {} sieht anders aus als erwartet - bleibt, wie sie ist. Ein Automat, dessen Besitzer keine"
                    + " UUID hat, kann dann neben einem fremden Safe weiter abstuerzen.", SAFE);
        } catch (RuntimeException e) {
            LOG.error("IC2: {} liess sich nicht anpassen - bleibt, wie sie ist.", SAFE, e);
        }
        return basicClass;
    }

    /**
     * TileEntityPersonalChest.checkAccess: PersonalAccess.isOperator statt PlayerList.canSendCommands (genau ein
     * Aufruf). Die angepasste Klasse; dieselben Bytes, wenn sie schon angepasst ist; null, wenn etwas nicht passt.
     */
    static byte[] patchSafe(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode check = find(node, "checkAccess", CHECK_ACCESS);
        if (check == null || (check.access & Opcodes.ACC_STATIC) == 0) {
            return null;
        }
        MethodInsnNode call = null;
        for (AbstractInsnNode n = check.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (ACCESS.equals(m.owner)) {
                return basicClass;   // schon angepasst
            }
            if (m.getOpcode() == Opcodes.INVOKEVIRTUAL && PLAYER_LIST.equals(m.owner)
                    && ("func_152596_g".equals(m.name) || "canSendCommands".equals(m.name))
                    && "(Lcom/mojang/authlib/GameProfile;)Z".equals(m.desc)) {
                if (call != null) {
                    return null;   // zweimal - unbekannt
                }
                call = m;
            }
        }
        if (call == null) {
            return null;
        }
        check.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, ACCESS, "isOperator", IS_OPERATOR,
                false));
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Die angepasste Klasse; dieselben Bytes, wenn sie schon angepasst ist; null, wenn eine Stelle fehlt. */
    static byte[] patchTile(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode activated = find(node, "onActivated", ACTIVATED);
        MethodNode event = find(node, "onNetworkEvent", EVENT);
        MethodNode trade = find(node, "trade", "()V");
        MethodNode drops = find(node, "getAuxDrops", "(I)Ljava/util/List;");
        if (activated == null || event == null || trade == null || drops == null) {
            return null;
        }
        if (callsHook(activated)) {
            return basicClass;   // schon angepasst
        }
        MethodInsnNode superCall = null;
        for (AbstractInsnNode n = activated.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.INVOKESPECIAL) {
                MethodInsnNode m = (MethodInsnNode) n;
                if ("onActivated".equals(m.name) && ACTIVATED.equals(m.desc)) {
                    if (superCall != null) {
                        return null;   // zweimal - unbekannt
                    }
                    superCall = m;
                }
            }
        }
        AbstractInsnNode first = superCall == null ? null : argumentsStart(superCall);
        if (first == null) {
            return null;
        }
        int infinite = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; ) {
                AbstractInsnNode next = n.getNext();
                if (n.getOpcode() == Opcodes.GETFIELD && isField((FieldInsnNode) n, TILE_INTERNAL, "infinite")) {
                    m.instructions.insertBefore(n, new InsnNode(Opcodes.POP));
                    m.instructions.set(n, new InsnNode(Opcodes.ICONST_0));
                    infinite++;
                }
                n = next;
            }
        }
        if (infinite == 0) {
            return null;
        }

        // onActivated: if (TradeOMat.open(this, player)) return true;  vor IC2s eigenem Fenster (super.onActivated)
        LabelNode ic2 = new LabelNode();
        InsnList open = new InsnList();
        open.add(new VarInsnNode(Opcodes.ALOAD, 0));
        open.add(new VarInsnNode(Opcodes.ALOAD, 1));
        open.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "open", OPEN, false));
        open.add(new JumpInsnNode(Opcodes.IFEQ, ic2));
        open.add(new InsnNode(Opcodes.ICONST_1));
        open.add(new InsnNode(Opcodes.IRETURN));
        open.add(ic2);
        open.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        activated.instructions.insertBefore(first, open);

        // trade(): if (!TradeOMat.ic2Trade(this)) return;
        LabelNode go = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "ic2Trade", IC2_TRADE, false));
        guard.add(new JumpInsnNode(Opcodes.IFNE, go));
        guard.add(new InsnNode(Opcodes.RETURN));
        guard.add(go);
        guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        trade.instructions.insert(guard);

        // onNetworkEvent(EntityPlayer, int): sofort zurueck - der Rest bleibt als toter Code mit eigenem Frame
        InsnList nothing = new InsnList();
        nothing.add(new InsnNode(Opcodes.RETURN));
        nothing.add(new LabelNode());
        nothing.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        event.instructions.insert(nothing);

        // getAuxDrops: return TradeOMat.drops(liste, this);
        int returns = 0;
        for (AbstractInsnNode n = drops.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.ARETURN) {
                InsnList add = new InsnList();
                add.add(new VarInsnNode(Opcodes.ALOAD, 0));
                add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "drops", DROPS, false));
                drops.instructions.insertBefore(n, add);
                returns++;
            }
        }
        if (returns == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** GuiTradeOMatOpen: isAdmin lesen ergibt false. */
    static byte[] patchGui(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int found = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; ) {
                AbstractInsnNode next = n.getNext();
                if (n.getOpcode() == Opcodes.GETFIELD && isField((FieldInsnNode) n, GUI_INTERNAL, "isAdmin")) {
                    m.instructions.insertBefore(n, new InsnNode(Opcodes.POP));
                    m.instructions.set(n, new InsnNode(Opcodes.ICONST_0));
                    found++;
                }
                n = next;
            }
        }
        if (found == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * Wo das Laden der Argumente fuer super.onActivated(player, hand, side, x, y, z) beginnt: genau
     * aload 0, aload 1, aload 2, aload 3, fload 4, fload 5, fload 6 davor - sonst null.
     */
    static AbstractInsnNode argumentsStart(MethodInsnNode call) {
        int[] ops = {Opcodes.FLOAD, Opcodes.FLOAD, Opcodes.FLOAD, Opcodes.ALOAD, Opcodes.ALOAD, Opcodes.ALOAD,
            Opcodes.ALOAD};
        int[] vars = {6, 5, 4, 3, 2, 1, 0};
        AbstractInsnNode n = call;
        for (int i = 0; i < ops.length; i++) {
            n = n.getPrevious();
            while (n != null && n.getOpcode() < 0) {
                n = n.getPrevious();
            }
            if (n == null || n.getOpcode() != ops[i] || ((VarInsnNode) n).var != vars[i]) {
                return null;
            }
        }
        return n;
    }

    static boolean isField(FieldInsnNode f, String owner, String name) {
        return owner.equals(f.owner) && name.equals(f.name) && "Z".equals(f.desc);
    }

    static boolean callsHook(MethodNode m) {
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                return true;
            }
        }
        return false;
    }

    static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) {
                return m;
            }
        }
        return null;
    }
}
