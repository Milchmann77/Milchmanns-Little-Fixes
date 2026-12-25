package net.milchmann77.milifi.core;

import java.nio.charset.StandardCharsets;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Rezepte: Jede Zutat (Ingredient) baut sich beim ersten Gebrauch eine sortierte Liste ihrer
 * Items (getValidItemStacksPacked, SRG func_194139_b) - fuer das Rezeptbuch und fuer Mods wie
 * Placebo (FastShapelessRecipe.matches). Vanilla und Forge (OreIngredient, CompoundIngredient)
 * stellen dazu eine neue IntArrayList ins Feld und fuellen sie erst danach.
 *
 * Im Einzelspieler teilen sich Client und eingebauter Server dieselben Zutaten. Bauen beide
 * Threads die Liste zur selben Zeit - beim ersten Gebrauch nach dem Laden der Welt oder nachdem
 * Forge alle Zutaten vergessen laesst (Ingredient.invalidateAll) -, schreiben sie gleichzeitig in
 * dieselbe Liste. Deren Groesse passt danach nicht mehr zum Array dahinter, und jede Suche darin
 * wirft bis zum Neustart ArrayIndexOutOfBoundsException: beim Craften auf dem Server ("Error
 * executing task", IntArrayList.indexOf) und auf dem Client (Mouse Tweaks).
 *
 * In jeder Klasse, die getValidItemStacksPacked selbst hat, werden diese Methode und
 * invalidate() synchronized - gesperrt wird die Zutat selbst. So baut nur ein Thread zugleich
 * die Liste, wer sie haben will, wartet, bis sie fertig ist, und vergessen wird sie erst danach.
 * Eine fertige Liste aendert niemand mehr: Neu gebaut wird immer eine neue. Gefunden wird die
 * Methode am Namen (SRG und MCP) und am Typ, also auch in Zutaten anderer Mods (CraftTweaker,
 * milifis OtherOreIngredient ...). Schnittstellen bleiben, wie sie sind.
 */
public class IngredientTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String SRG = "func_194139_b";
    static final String MCP = "getValidItemStacksPacked";
    static final String PACKED_DESC = "()Lit/unimi/dsi/fastutil/ints/IntList;";
    static final String INVALIDATE = "invalidate";
    private static final byte[] SRG_BYTES = SRG.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] MCP_BYTES = MCP.getBytes(StandardCharsets.US_ASCII);
    private static final int NO_BODY = Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !mentionsPacked(basicClass)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            if (!patch(node)) {
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            LOG.info("Rezepte: {} baut seine Liste fuer das Rezeptbuch (getValidItemStacksPacked) nur noch in einem Thread zugleich.",
                    transformedName);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Rezepte: {} liess sich nicht anpassen - bleibt, wie sie ist.", transformedName, e);
            return basicClass;
        }
    }

    /** @return ob die Klasse eine eigene getValidItemStacksPacked hat (dann ist sie jetzt synchronized) */
    static boolean patch(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) {
            return false; // in Schnittstellen ist synchronized nicht erlaubt
        }
        boolean packed = false;
        MethodNode invalidate = null;
        for (MethodNode method : node.methods) {
            if ((method.access & NO_BODY) != 0) {
                continue;
            }
            if (PACKED_DESC.equals(method.desc) && (SRG.equals(method.name) || MCP.equals(method.name))) {
                method.access |= Opcodes.ACC_SYNCHRONIZED;
                packed = true;
            } else if ("()V".equals(method.desc) && INVALIDATE.equals(method.name)) {
                invalidate = method;
            }
        }
        if (packed && invalidate != null) {
            invalidate.access |= Opcodes.ACC_SYNCHRONIZED;
        }
        return packed;
    }

    /** Kommt einer der beiden Namen ueberhaupt in der Klasse vor? Ein Durchgang fuer beide. */
    static boolean mentionsPacked(byte[] data) {
        int last = data.length - SRG_BYTES.length;
        for (int i = 0; i <= last; i++) {
            byte b = data[i];
            if (b == 'f' ? matches(data, i, SRG_BYTES) : b == 'g' && matches(data, i, MCP_BYTES)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(byte[] data, int at, byte[] pattern) {
        if (at + pattern.length > data.length) {
            return false;
        }
        for (int j = 1; j < pattern.length; j++) {
            if (data[at + j] != pattern[j]) {
                return false;
            }
        }
        return true;
    }
}
