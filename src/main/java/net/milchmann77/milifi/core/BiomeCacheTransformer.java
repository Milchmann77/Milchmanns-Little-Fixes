package net.milchmann77.milifi.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Vanilla merkt sich in jedem Biom-Provider die Biome nicht geladener Chunks ({@code BiomeCache}: eine fastutil-Map und
 * eine ArrayList). Beides ist nicht threadsicher. Fragt ein anderer Thread Biome ab ({@code World.getBiome} an einer nicht
 * geladenen Stelle), während der Server-Thread alle 7,5 Sekunden alte Einträge entfernt ({@code cleanupCache} in
 * {@code WorldServer.tick}), geht die Map kaputt. Irgendwann danach stürzt der Server ab:
 * {@code ArrayIndexOutOfBoundsException: -1} in {@code Long2ObjectOpenHashMap.rehash}, "Exception ticking world".
 * <p>
 * Der Patch:
 * <ul>
 *     <li>Im Konstruktor kommen Map und Liste in Hüllen aus {@link BiomeCacheFix}, die jede Operation über den
 *     BiomeCache selbst sperren.</li>
 *     <li>{@code cleanupCache} wird {@code synchronized} (gleiche Sperre). Während des Aufräumens kann niemand Einträge
 *     anhängen; ohne das liefe die Schleife ewig, solange ein anderer Thread schneller anhängt, als sie vorankommt.</li>
 *     <li>{@code getEntry} bleibt ohne Sperre: Neue Biome ({@code BiomeProvider.getBiomes}) werden außerhalb berechnet,
 *     damit niemand auf einen langsamen Biom-Provider (Terra++) eines anderen Threads wartet. Rechnen zwei Threads
 *     denselben Eintrag gleichzeitig, gewinnt einer, der andere fällt beim nächsten Aufräumen weg.</li>
 * </ul>
 * Erkennt Felder und Methode am Typ, nicht am Namen: funktioniert vor und nach der Deobfuskierung.
 */
public class BiomeCacheTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TARGET = "net.minecraft.world.biome.BiomeCache";
    static final String FIX = "net/milchmann77/milifi/core/BiomeCacheFix";
    static final String MAP_DESC = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;";
    static final String LIST_DESC = "Ljava/util/List;";
    static final String WRAP_MAP_DESC = "(" + MAP_DESC + "Ljava/lang/Object;)" + MAP_DESC;
    static final String WRAP_LIST_DESC = "(" + LIST_DESC + "Ljava/lang/Object;)" + LIST_DESC;
    /** {@code cleanupCache} ist die einzige Instanzmethode ohne Parameter und ohne Rückgabewert. */
    static final String CLEANUP_DESC = "()V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        try {
            byte[] patched = patch(basicClass);
            if (patched != null) {
                LOG.info("Vanilla: Der Biom-Zwischenspeicher (BiomeCache) vertraegt jetzt Zugriffe aus mehreren Threads - kein ArrayIndexOutOfBoundsException mehr in cleanupCache.");
                return patched;
            }
            LOG.warn("Vanilla: " + transformedName + " sieht anders aus als erwartet - bleibt, wie sie ist.");
        } catch (RuntimeException e) {
            LOG.error("Vanilla: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.", e);
        }
        return basicClass;
    }

    /** @return die geänderte Klasse, oder {@code null}, wenn sie nicht wie erwartet aussieht */
    static byte[] patch(byte[] basicClass) {
        ClassNode node = new ClassNode();
        new ClassReader(basicClass).accept(node, 0);
        MethodNode cleanup = null;
        int maps = 0;
        int lists = 0;
        for (MethodNode method : node.methods) {
            if ("<init>".equals(method.name)) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() != Opcodes.PUTFIELD || !node.name.equals(((FieldInsnNode) insn).owner)) {
                        continue;
                    }
                    // Oben auf dem Stack liegt der neue Wert: mit "this" als Sperre durch die Hülle, dann wie bisher speichern.
                    String desc = ((FieldInsnNode) insn).desc;
                    if (MAP_DESC.equals(desc)) {
                        wrap(method, insn, "map", WRAP_MAP_DESC);
                        maps++;
                    } else if (LIST_DESC.equals(desc)) {
                        wrap(method, insn, "list", WRAP_LIST_DESC);
                        lists++;
                    }
                }
            } else if (CLEANUP_DESC.equals(method.desc) && !"<clinit>".equals(method.name)
                    && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0) {
                if (cleanup != null) {
                    return null;
                }
                cleanup = method;
            }
        }
        if (maps == 0 || lists == 0 || cleanup == null) {
            return null;
        }
        cleanup.access |= Opcodes.ACC_SYNCHRONIZED;

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void wrap(MethodNode method, AbstractInsnNode putField, String helper, String desc) {
        method.instructions.insertBefore(putField, new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.insertBefore(putField, new MethodInsnNode(Opcodes.INVOKESTATIC, FIX, helper, desc, false));
    }
}
