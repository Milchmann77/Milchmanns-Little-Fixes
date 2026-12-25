package net.milchmann77.milifi.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.ListIterator;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;

/**
 * Ein Schneeblock gibt beim Abbauen snowBlockSnowballs Schneebaelle
 * (util/SnowGravity) - dann darf ihn auch keine Maschine aus weniger machen.
 * Sonst vermehren sich Schneebaelle aus dem Nichts: 4 hinein, ein Block
 * heraus, 16 beim Abbauen.
 *
 * Wo eine Mod Schneebaelle zu einem Schneeblock presst und dafuer weniger
 * verlangt, wird es angehoben:
 *   - IC2: der Kompressor (4 Schneebaelle, aus seiner compressor.ini) - siehe
 *     compat/ic2/SnowCompressor;
 *   - Storage Drawers: das Kompaktierfach (eingebaute Regel Schneeblock =
 *     4 Schneebaelle);
 *   - Cyclic: der Packager (4 Schneebaelle);
 *   - Blood Magic: das Siegel der Kompression (4 Schneebaelle).
 * ProjectE gibt einem Schneeblock 1 EMC, einem Schneeball auch 1 - dort muss
 * der Block mindestens so viel kosten wie seine Schneebaelle (SnowEmc).
 *
 * Jede Mod nur, wenn sie da ist, und jede fuer sich: Geht bei einer etwas
 * schief, steht es im Log, und die anderen werden trotzdem angepasst. Storage
 * Drawers, Cyclic und Blood Magic werden ohne ihre Jars gebaut, also ueber
 * Reflection. Ein Kompaktierfach, das schon Schneebaelle enthaelt, behaelt
 * seine alte Umrechnung, bis es leer ist.
 */
public final class SnowBlockValue {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private SnowBlockValue() {
    }

    public static void apply() {
        int balls = Milchmann77ConfigHandler.snowBlockSnowballs;
        if (Loader.isModLoaded("ic2")) {
            try {
                net.milchmann77.milifi.compat.ic2.SnowCompressor.apply(balls, LOG);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Schnee: IC2-Kompressor nicht angepasst ({}).", String.valueOf(e));
            }
        }
        if (Loader.isModLoaded("storagedrawers")) {
            storageDrawers(balls);
        }
        if (Loader.isModLoaded("cyclicmagic")) {
            cyclic(balls);
        }
        if (Loader.isModLoaded("bloodmagic")) {
            bloodMagic(balls);
        }
        if (Loader.isModLoaded("projecte")) {
            try {
                MinecraftForge.EVENT_BUS.register(new SnowEmc());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Schnee: ProjectE nicht angepasst ({}).", String.valueOf(e));
            }
        }
    }

    /** Ist das genau ein Schneeblock? */
    public static boolean isOneSnowBlock(ItemStack stack) {
        return stack.getItem() == Item.getItemFromBlock(Blocks.SNOW) && stack.getCount() == 1;
    }

    /** Storage Drawers: die Regel Schneeblock = 4 Schneebaelle neu eintragen - register ersetzt die alte. */
    private static void storageDrawers(int balls) {
        try {
            Object registry = Class.forName("com.jaquadro.minecraft.storagedrawers.StorageDrawers")
                    .getField("compRegistry").get(null);
            if (registry == null) {
                return;
            }
            Object record = registry.getClass().getMethod("findHigherTier", ItemStack.class)
                    .invoke(registry, new ItemStack(Items.SNOWBALL));
            if (record == null) {
                return;   // keine Regel - und das Rezept, aus dem es sonst eine liest, gibt es nicht mehr
            }
            ItemStack upper = (ItemStack) record.getClass().getField("upper").get(record);
            int rate = record.getClass().getField("convRate").getInt(record);
            if (upper.getItem() != Item.getItemFromBlock(Blocks.SNOW) || rate >= balls) {
                return;
            }
            registry.getClass().getMethod("register", ItemStack.class, ItemStack.class, int.class)
                    .invoke(registry, new ItemStack(Blocks.SNOW), new ItemStack(Items.SNOWBALL), balls);
            LOG.info("Schnee: Storage Drawers - im Kompaktierfach ist ein Schneeblock jetzt {} statt {} Schneebaelle.",
                    balls, rate);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Schnee: Storage Drawers nicht angepasst ({}).", String.valueOf(e));
        }
    }

    /** Cyclic: Im Rezept des Packagers die Zahl der Schneebaelle anheben - er liest sie bei jedem Pressen. */
    private static void cyclic(int balls) {
        try {
            Class<?> type = Class.forName("com.lothrazar.cyclicmagic.block.packager.RecipePackager");
            List<?> recipes = (List<?>) type.getField("recipes").get(null);
            Method getInput = type.getMethod("getInput");
            int changed = 0;
            for (Object recipe : recipes) {
                if (!(recipe instanceof IRecipe) || !isOneSnowBlock(((IRecipe) recipe).getRecipeOutput())) {
                    continue;
                }
                List<?> input = (List<?>) getInput.invoke(recipe);
                if (input.size() != 1 || !(input.get(0) instanceof ItemStack)) {
                    continue;
                }
                ItemStack in = (ItemStack) input.get(0);
                if (in.getItem() == Items.SNOWBALL && in.getCount() < balls) {
                    in.setCount(balls);
                    changed++;
                }
            }
            if (changed > 0) {
                LOG.info("Schnee: Cyclic - der Packager macht einen Schneeblock jetzt aus {} Schneebaellen.", balls);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Schnee: Cyclic nicht angepasst ({}).", String.valueOf(e));
        }
    }

    /** Blood Magic: die Kompression 4 Schneebaelle zu einem Schneeblock durch eine mit mehr ersetzen. */
    private static void bloodMagic(int balls) {
        try {
            Field field = Class.forName("WayofTime.bloodmagic.compress.CompressionRegistry")
                    .getDeclaredField("compressionRegistry");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<Object> handlers = (List<Object>) field.get(null);
            Class<?> base = Class.forName("WayofTime.bloodmagic.compress.BaseCompressionHandler");
            Method required = base.getMethod("getRequiredStack");
            Method result = base.getMethod("getResultStack");
            Method leftover = base.getMethod("getLeftover");
            Constructor<?> make = base.getConstructor(ItemStack.class, ItemStack.class, int.class);
            int changed = 0;
            for (ListIterator<Object> it = handlers.listIterator(); it.hasNext();) {
                Object handler = it.next();
                if (!base.isInstance(handler)) {
                    continue;
                }
                ItemStack in = (ItemStack) required.invoke(handler);
                ItemStack out = (ItemStack) result.invoke(handler);
                if (in.getItem() == Items.SNOWBALL && in.getCount() < balls && isOneSnowBlock(out)) {
                    it.set(make.newInstance(new ItemStack(Items.SNOWBALL, balls), out.copy(), leftover.invoke(handler)));
                    changed++;
                }
            }
            if (changed > 0) {
                LOG.info("Schnee: Blood Magic - das Siegel der Kompression macht einen Schneeblock jetzt aus {} "
                        + "Schneebaellen.", balls);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Schnee: Blood Magic nicht angepasst ({}).", String.valueOf(e));
        }
    }
}
