package net.milchmann77.milifi.core;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Ladebalken, waehrend eine Welt erzeugt oder geladen wird (client/WorldLoadBar, util/WorldLoadProgress), seit
 * 25.12.2026. Zwei Haken:
 *
 *   LoadingScreenRenderer.setLoadingProgress(int) - Minecrafts und OptiFines Fassung
 *     unmittelbar vor this.framebuffer.unbindFramebuffer(): WorldLoadBar.draw() - also ueber dem fertigen
 *     Erd-Bildschirm. Die Mod Tips tauscht den Framebuffer gegen einen eigenen, der seinen Tipp in
 *     unbindFramebuffer zeichnet: Der Tipp liegt danach ueber den Balken.
 *
 *   SpawnCubes von Cubic Chunks - die Methode mit dem Log-Text "Preparing spawn area: {}%"
 *     zaehler.incrementAndGet(); (Ergebnis verworfen) -> WorldLoadProgress.spawnCubes(zaehler.incrementAndGet(), gesamt)
 *     Die Gesamtzahl steht in der lokalen Variable, durch die dieselbe Methode fuer die Prozent teilt.
 *
 * Ohne Spruenge und neue Locals. Sieht eine Klasse anders aus als erwartet, bleibt sie, wie sie ist: ohne den ersten
 * Haken erscheinen keine Balken, ohne den zweiten steht der Balken des Startgebiets still.
 */
public class WorldLoadTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String SCREEN = "net.minecraft.client.LoadingScreenRenderer";
    static final String SPAWN = "io.github.opencubicchunks.cubicchunks.core.server.SpawnCubes";
    static final String SPAWN_TEXT = "Preparing spawn area: {}%";
    static final String FRAMEBUFFER = "net/minecraft/client/shader/Framebuffer";
    static final String COUNTER = "java/util/concurrent/atomic/AtomicInteger";
    static final String BAR = "net/milchmann77/milifi/client/WorldLoadBar";
    static final String PROGRESS = "net/milchmann77/milifi/util/WorldLoadProgress";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !(SCREEN.equals(transformedName) || SPAWN.equals(transformedName))) {
            return basicClass;
        }
        boolean screen = SCREEN.equals(transformedName);
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (calls(node, screen ? BAR : PROGRESS)) {
                return basicClass;
            }
            if (!(screen ? patchScreen(node) : patchSpawn(node))) {
                LOG.warn("Ladebalken fuer Welten: {} sieht anders aus als erwartet - {}.", transformedName, screen
                        ? "beim Laden einer Welt erscheinen keine Balken" : "der Balken des Startgebiets zaehlt nicht mit");
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info(screen ? "Ladebalken fuer Welten: Der Erd-Bildschirm zeigt, wie weit das Erzeugen oder Laden ist."
                    : "Ladebalken fuer Welten: Cubic Chunks meldet jeden Wuerfel des Startgebiets.");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Ladebalken fuer Welten: " + transformedName + " liess sich nicht anpassen - bleibt, wie sie ist.",
                    e);
            return basicClass;
        }
    }

    private static boolean patchScreen(ClassNode node) {
        MethodInsnNode found = null;
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (!"(I)V".equals(m.desc) || !("func_73718_a".equals(m.name) || "setLoadingProgress".equals(m.name))) {
                continue;
            }
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == Opcodes.INVOKEVIRTUAL && FRAMEBUFFER.equals(((MethodInsnNode) n).owner)
                        && "()V".equals(((MethodInsnNode) n).desc)
                        && ("func_147609_e".equals(((MethodInsnNode) n).name)
                        || "unbindFramebuffer".equals(((MethodInsnNode) n).name))) {
                    if (found != null) {
                        return false;
                    }
                    found = (MethodInsnNode) n;
                    method = m;
                }
            }
        }
        if (found == null) {
            return false;
        }
        // Auf dem Stapel liegt schon der Framebuffer - draw() nimmt und gibt nichts.
        method.instructions.insertBefore(found, new MethodInsnNode(Opcodes.INVOKESTATIC, BAR, "draw", "()V", false));
        return true;
    }

    private static boolean patchSpawn(ClassNode node) {
        for (MethodNode m : node.methods) {
            boolean text = false;
            AbstractInsnNode count = null;
            AbstractInsnNode divide = null;
            int counts = 0;
            int divides = 0;
            for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof LdcInsnNode && SPAWN_TEXT.equals(((LdcInsnNode) n).cst)) {
                    text = true;
                } else if (n.getOpcode() == Opcodes.INVOKEVIRTUAL && COUNTER.equals(((MethodInsnNode) n).owner)
                        && "incrementAndGet".equals(((MethodInsnNode) n).name)) {
                    count = n;
                    counts++;
                } else if (n.getOpcode() == Opcodes.IDIV) {
                    divide = n;
                    divides++;
                }
            }
            if (!text) {
                continue;
            }
            AbstractInsnNode pop = count == null ? null : real(count.getNext(), true);
            AbstractInsnNode total = divide == null ? null : real(divide.getPrevious(), false);
            if (counts != 1 || divides != 1 || pop == null || pop.getOpcode() != Opcodes.POP || total == null
                    || total.getOpcode() != Opcodes.ILOAD) {
                return false;
            }
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ILOAD, ((VarInsnNode) total).var));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PROGRESS, "spawnCubes", "(II)V", false));
            m.instructions.insertBefore(pop, hook);
            m.instructions.remove(pop);
            m.maxStack = Math.max(m.maxStack, 2);
            return true;
        }
        return false;
    }

    /** Die naechste echte Anweisung ab n (Zeilennummern, Marken und Frames uebersprungen). */
    private static AbstractInsnNode real(AbstractInsnNode n, boolean forward) {
        while (n != null && n.getOpcode() < 0) {
            n = forward ? n.getNext() : n.getPrevious();
        }
        return n;
    }

    /** Die Klasse ruft owner schon auf - dann ist sie schon angepasst. */
    private static boolean calls(ClassNode node, String owner) {
        for (MethodNode m : node.methods) {
            if (ReachTransformer.calls(m, owner)) {
                return true;
            }
        }
        return false;
    }
}
