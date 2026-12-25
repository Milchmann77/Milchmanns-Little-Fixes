package net.milchmann77.milifi.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Teleport im pausierten Einzelspieler (zum Beispiel aus dem Wegstein-Menue von Waystones): Danach stand der Server
 * still, TPS 0, waehrend das Bild weiterlief (Log vom 22.12.2026).
 * <p>
 * Minecraft 1.12 misst jede Bewegung des Spielers von seiner letzten guten Position (lastGoodX/Y/Z) aus. Nach einem
 * Teleport setzt es sie erst im naechsten laufenden Tick neu (NetHandlerPlayServer.update), beim Bestaetigen des
 * Teleports nur nach einem Dimensionswechsel. Lief der Teleport, waehrend das Spiel pausiert war, fehlte dieser Tick:
 * Die naechste Positionsmeldung des Clients sah aus wie ein einziger Schritt ueber die ganze Strecke (von Jericho nach
 * Australien rund 8,6 Mio. mal 4,8 Mio. Bloecke). Der Besitzer des Einzelspielers ist von der Pruefung "moved too
 * quickly" ausgenommen, also prueft der Server die Kollisionen auf dem ganzen Weg - mit Cubic Chunks (fragt fuer jeden
 * Block nach) und MalisisCore (geht dann jedes Mal alle Chunks der Flaeche durch) Stunden bis Tage.
 *
 *   NetHandlerPlayServer.processConfirmTeleport
 *     bestaetigt der Client einen Teleport, gilt sein Ziel sofort als letzte gute Position - wie in neueren
 *     Minecraft-Versionen: die drei Zuweisungen aus dem Zweig fuer den Dimensionswechsel noch einmal fuer alle,
 *     direkt vor this.targetPos = null
 *   NetHandlerPlayServer.processPlayer
 *     this.player.move(PLAYER, x, y, z) -> TeleportMoveGuard.move(player, PLAYER, x, y, z, paket): ein Schritt ueber
 *     64 Bloecke ist kein Gehen - der Spieler steht ohne Kollisionspruefung dort, wo der Client ist
 *     (util/TeleportMoveGuard); bis 64 Bloecke alles wie bisher
 *
 * Die beiden Stellen sind unabhaengig voneinander, jede verhindert den Stillstand fuer sich: Fehlt eine (sieht anders
 * aus als erwartet), gilt die andere trotzdem, mit Warnung im Log. Es kommen keine Spruenge dazu, Frames bleiben
 * gueltig. Andere Aenderungen an der Klasse in diesem Modpack (LittleTiles: isEmpty in processPlayer, RandomPatches
 * und Universal Tweaks: Geschwindigkeitsgrenzen, Cubic Chunks: Einschub nach checkThreadAndEnqueue) beruehren diese
 * Stellen nicht.
 */
public class TeleportMoveTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String TARGET = "net.minecraft.network.NetHandlerPlayServer";

    static final String HANDLER = "net/minecraft/network/NetHandlerPlayServer";
    static final String VEC3D = "net/minecraft/util/math/Vec3d";
    static final String VEC3D_DESC = "L" + VEC3D + ";";
    static final String PLAYER = "net/minecraft/entity/player/EntityPlayerMP";
    static final String MOVE_DESC = "(Lnet/minecraft/entity/MoverType;DDD)V";

    static final String HOOK = "net/milchmann77/milifi/util/TeleportMoveGuard";
    static final String HOOK_DESC = "(L" + PLAYER + ";Lnet/minecraft/entity/MoverType;DDD"
            + "Lnet/minecraft/network/play/client/CPacketPlayer;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            Result result = new Result();
            byte[] patched = patch(basicClass, result);
            if (result.confirm) {
                LOG.info("Teleport: Bestaetigt der Client einen Teleport, gilt das Ziel sofort als letzte gute "
                        + "Position - auch wenn das Spiel dabei pausiert war.");
            } else if (!result.confirmAlready) {
                LOG.warn("Teleport: processConfirmTeleport sieht anders aus als erwartet - nach einem Teleport im "
                        + "pausierten Spiel zaehlt die naechste Bewegung weiter von der alten Stelle.");
            }
            if (result.move) {
                LOG.info("Bewegung: Schritte ueber 64 Bloecke in einem Paket uebernimmt der Server wie einen Sprung, "
                        + "ohne Kollisionspruefung auf dem ganzen Weg.");
            } else if (!result.moveAlready) {
                LOG.warn("Bewegung: processPlayer sieht anders aus als erwartet - weite Schritte pruefen die "
                        + "Kollisionen weiter auf dem ganzen Weg.");
            }
            if (patched != null) {
                return patched;
            }
        } catch (RuntimeException e) {
            LOG.error("Teleport: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /**
     * Was patch getan hat: confirm/move = die Stelle ist jetzt angepasst; confirmAlready/moveAlready = sie war es
     * schon (zweiter Durchlauf) - dann bleibt sie, wie sie ist.
     */
    static final class Result {
        boolean confirm;
        boolean confirmAlready;
        boolean move;
        boolean moveAlready;
    }

    /** Die angepasste Klasse, oder null, wenn keine der beiden Stellen anzupassen war. */
    static byte[] patch(byte[] basicClass, Result result) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (("func_184339_a".equals(m.name) || "processConfirmTeleport".equals(m.name))
                    && "(Lnet/minecraft/network/play/client/CPacketConfirmTeleport;)V".equals(m.desc)) {
                result.confirm = patchConfirm(m, result);
            } else if (("func_147347_a".equals(m.name) || "processPlayer".equals(m.name))
                    && "(Lnet/minecraft/network/play/client/CPacketPlayer;)V".equals(m.desc)) {
                result.move = patchMove(m, result);
            }
        }
        if (!result.confirm && !result.move) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * Die drei Zuweisungen this.lastGoodX/Y/Z = this.targetPos.x/y/z stehen in Minecraft nur im Zweig fuer den
     * Dimensionswechsel. Neu: dieselben drei noch einmal direkt vor this.targetPos = null - das laeuft bei jedem
     * bestaetigten Teleport (dahin springt auch der Zweig). Erwartet: genau drei solche Zuweisungen auf drei
     * verschiedene Felder, aus demselben Feld wie das, das danach null wird, und genau ein this.targetPos = null.
     * Mit sechs Zuweisungen ist die Methode schon angepasst.
     */
    static boolean patchConfirm(MethodNode m, Result result) {
        List<FieldInsnNode[]> groups = lastGoodFromTarget(m);
        if (groups.size() == 6) {
            result.confirmAlready = true;
            return false;
        }
        List<AbstractInsnNode> clears = clearTarget(m);
        if (groups.size() != 3 || clears.size() != 1) {
            return false;
        }
        String targetPos = ((FieldInsnNode) clears.get(0).getNext().getNext()).name;
        Set<String> fields = new HashSet<String>();
        Set<String> parts = new HashSet<String>();
        for (FieldInsnNode[] group : groups) {
            if (!targetPos.equals(group[0].name)) {
                return false;
            }
            parts.add(group[1].name);
            fields.add(group[2].name);
        }
        if (fields.size() != 3 || parts.size() != 3) {
            return false;
        }
        InsnList copy = new InsnList();
        for (FieldInsnNode[] group : groups) {
            copy.add(new VarInsnNode(Opcodes.ALOAD, 0));
            copy.add(new VarInsnNode(Opcodes.ALOAD, 0));
            copy.add(new FieldInsnNode(Opcodes.GETFIELD, HANDLER, group[0].name, VEC3D_DESC));
            copy.add(new FieldInsnNode(Opcodes.GETFIELD, VEC3D, group[1].name, "D"));
            copy.add(new FieldInsnNode(Opcodes.PUTFIELD, HANDLER, group[2].name, "D"));
        }
        m.instructions.insertBefore(clears.get(0), copy);
        m.maxStack = Math.max(m.maxStack, 3);
        return true;
    }

    /**
     * Alle Folgen aload 0, aload 0, getfield (Handler, Vec3d), getfield (Vec3d, double), putfield (Handler, double):
     * je [Feld des Ziels, Teil des Vec3d, Feld der letzten guten Position].
     */
    static List<FieldInsnNode[]> lastGoodFromTarget(MethodNode m) {
        List<FieldInsnNode[]> found = new ArrayList<FieldInsnNode[]>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!isField(insn, Opcodes.PUTFIELD, HANDLER, "D")) {
                continue;
            }
            AbstractInsnNode part = insn.getPrevious();
            AbstractInsnNode target = part == null ? null : part.getPrevious();
            AbstractInsnNode self = target == null ? null : target.getPrevious();
            AbstractInsnNode first = self == null ? null : self.getPrevious();
            if (isField(part, Opcodes.GETFIELD, VEC3D, "D") && isField(target, Opcodes.GETFIELD, HANDLER, VEC3D_DESC)
                    && isThis(self) && isThis(first)) {
                found.add(new FieldInsnNode[] {(FieldInsnNode) target, (FieldInsnNode) part, (FieldInsnNode) insn});
            }
        }
        return found;
    }

    /** Alle aload 0 vor aconst_null, putfield (Handler, Vec3d) - this.targetPos = null. */
    static List<AbstractInsnNode> clearTarget(MethodNode m) {
        List<AbstractInsnNode> found = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            AbstractInsnNode nothing = insn.getNext();
            AbstractInsnNode put = nothing == null ? null : nothing.getNext();
            if (isThis(insn) && nothing != null && nothing.getOpcode() == Opcodes.ACONST_NULL
                    && isField(put, Opcodes.PUTFIELD, HANDLER, VEC3D_DESC)) {
                found.add(insn);
            }
        }
        return found;
    }

    /**
     * this.player.move(MoverType.PLAYER, x, y, z) -> aload 1 (das Paket), TeleportMoveGuard.move(...). Erwartet: genau
     * ein Aufruf von EntityPlayerMP.move in processPlayer. Ruft die Methode TeleportMoveGuard schon auf, ist sie schon
     * angepasst.
     */
    static boolean patchMove(MethodNode m, Result result) {
        if (ReachTransformer.calls(m, HOOK)) {
            result.moveAlready = true;
            return false;
        }
        List<MethodInsnNode> moves = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && PLAYER.equals(((MethodInsnNode) insn).owner)
                    && ("func_70091_d".equals(((MethodInsnNode) insn).name)
                            || "move".equals(((MethodInsnNode) insn).name))
                    && MOVE_DESC.equals(((MethodInsnNode) insn).desc)) {
                moves.add((MethodInsnNode) insn);
            }
        }
        if (moves.size() != 1) {
            return false;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "move", HOOK_DESC, false));
        m.instructions.insertBefore(moves.get(0), hook);
        m.instructions.remove(moves.get(0));
        m.maxStack += 1;
        return true;
    }

    static boolean isThis(AbstractInsnNode insn) {
        return insn instanceof VarInsnNode && insn.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) insn).var == 0;
    }

    static boolean isField(AbstractInsnNode insn, int opcode, String owner, String desc) {
        return insn instanceof FieldInsnNode && insn.getOpcode() == opcode && owner.equals(((FieldInsnNode) insn).owner)
                && desc.equals(((FieldInsnNode) insn).desc);
    }
}
