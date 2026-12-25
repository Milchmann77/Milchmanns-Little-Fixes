package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * JourneyMap zeigt weite Entfernungen in Kilometern (client/JourneyMapDistance):
 *
 *   RenderWaypointBeacon.doRender  String.format(distanceLabel, entfernung)  -> JourneyMapDistance.format
 *   WaypointManagerItem            String.format("%sm", entfernung)          -> JourneyMapDistance.format
 *
 * Erkannt am Muster davor (GETSTATIC distanceLabel bzw. LDC "%sm") und am naechsten Aufruf von
 * String.format danach. The Sky Is The Limit aendert RenderWaypointBeacon.doRender per Mixin
 * (Kopf, Kameraposition, Strahl) - diese Stellen bleiben unberuehrt, die Reihenfolge der beiden
 * ist egal. Ein zweiter Durchlauf findet nichts mehr.
 */
public class JourneyMapDistanceTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String BEACON = "journeymap.client.render.ingame.RenderWaypointBeacon";
    static final String LIST = "journeymap.client.ui.waypoint.WaypointManagerItem";

    private static final String BEACON_INTERNAL = "journeymap/client/render/ingame/RenderWaypointBeacon";
    private static final String HOOK = "net/milchmann77/milifi/client/JourneyMapDistance";
    private static final String FORMAT_DESC = "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;";
    /** So viele Befehle duerfen zwischen Muster und String.format liegen (Feld anlegen, Zahl verpacken). */
    static final int REACH = 16;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null
                || !(BEACON.equals(transformedName) || LIST.equals(transformedName))) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched == null) {
                if (!alreadyPatched(basicClass)) {
                    LOG.warn("JourneyMap: {} nicht wie erwartet - Entfernungen bleiben in Metern.", transformedName);
                }
                return basicClass;
            }
            LOG.info("JourneyMap: {} zeigt weite Entfernungen in Kilometern.", transformedName);
            return patched;
        } catch (RuntimeException e) {
            LOG.error("JourneyMap: {} konnte nicht angepasst werden.", transformedName, e);
            return basicClass;
        }
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        int done = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!isDistancePattern(n)) {
                    continue;
                }
                AbstractInsnNode f = n.getNext();
                for (int i = 0; f != null && i < REACH; i++, f = f.getNext()) {
                    if (isStringFormat(f)) {
                        m.instructions.set(f, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "format", FORMAT_DESC, false));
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

    /** GETSTATIC RenderWaypointBeacon.distanceLabel oder LDC "%sm". */
    static boolean isDistancePattern(AbstractInsnNode n) {
        if (n.getOpcode() == Opcodes.GETSTATIC && n instanceof FieldInsnNode) {
            FieldInsnNode f = (FieldInsnNode) n;
            return BEACON_INTERNAL.equals(f.owner) && "distanceLabel".equals(f.name) && "Ljava/lang/String;".equals(f.desc);
        }
        return n instanceof LdcInsnNode && "%sm".equals(((LdcInsnNode) n).cst);
    }

    static boolean isStringFormat(AbstractInsnNode n) {
        return n.getOpcode() == Opcodes.INVOKESTATIC && n instanceof MethodInsnNode
                && "java/lang/String".equals(((MethodInsnNode) n).owner)
                && "format".equals(((MethodInsnNode) n).name) && FORMAT_DESC.equals(((MethodInsnNode) n).desc);
    }

    static boolean alreadyPatched(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, ClassReader.SKIP_FRAMES);
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) n).owner)) {
                    return true;
                }
            }
        }
        return false;
    }
}
