package net.milchmann77.milifi.core;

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
 * Rezeptwahl (crafting/RecipeChoice): In CraftingManager.findMatchingRecipe
 * (SRG func_192413_b, statisch, (InventoryCrafting, World) -> IRecipe) laeuft
 * vor jedem return das gefundene Rezept durch
 * RecipeChoice.adjust(rezept, feld, welt). Sonst bleibt die Methode, wie sie
 * ist - Minecraft sucht weiter das erste passende Rezept, milifi tauscht es nur
 * gegen das gewaehlte, wenn das Feld einem Spieler mit einer Wahl gehoert.
 *
 * Universal Tweaks' Crafting-Cache ersetzt diese Methode per Mixin (@Overwrite)
 * - erst nach diesem Transformer, der Haken oben ist dann weg. Die neue Methode
 * fragt UTCraftingCache.findMatchingRecipe (gleiche Signatur), und dort steht
 * derselbe Haken: RecipeChoice.adjustAny, denn der Cache liefert nicht immer
 * das erste passende Rezept. Die Reste beim Herausnehmen (getRemainingItems)
 * fragen bei Universal Tweaks auch dort.
 *
 * Fehlt die Methode (andere Version), bleibt die Klasse unveraendert.
 */
public class CraftingManagerTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String VANILLA = "net.minecraft.item.crafting.CraftingManager";
    static final String UT_CACHE = "mod.acgaming.universaltweaks.tweaks.performance.craftingcache.UTCraftingCache";
    private static final String DESC =
            "(Lnet/minecraft/inventory/InventoryCrafting;Lnet/minecraft/world/World;)Lnet/minecraft/item/crafting/IRecipe;";
    private static final String HOOK = "net/milchmann77/milifi/crafting/RecipeChoice";
    private static final String HOOK_DESC = "(Lnet/minecraft/item/crafting/IRecipe;Lnet/minecraft/inventory/InventoryCrafting;"
            + "Lnet/minecraft/world/World;)Lnet/minecraft/item/crafting/IRecipe;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        boolean vanilla = VANILLA.equals(transformedName);
        if (!vanilla && !UT_CACHE.equals(transformedName)) {
            return basicClass;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(basicClass).accept(node, 0);
            int hooks = 0;
            for (MethodNode method : node.methods) {
                if (!DESC.equals(method.desc) || (method.access & Opcodes.ACC_STATIC) == 0
                        || !("findMatchingRecipe".equals(method.name) || vanilla && "func_192413_b".equals(method.name))) {
                    continue;
                }
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.ARETURN) {
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, vanilla ? "adjust" : "adjustAny", HOOK_DESC,
                                false));
                        method.instructions.insertBefore(insn, hook);
                        hooks++;
                    }
                }
            }
            if (hooks == 0) {
                LOG.warn("Rezeptwahl: findMatchingRecipe in {} nicht gefunden - bleibt, wie es ist.", transformedName);
                return basicClass;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            LOG.info("Rezeptwahl: {} fragt vor {} return die Wahl des Spielers ab.", transformedName, hooks);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            LOG.error("Rezeptwahl: {} liess sich nicht anpassen.", transformedName, e);
            return basicClass;
        }
    }
}
