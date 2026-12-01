package net.milchmann77.milifi.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Alle Aexte und Scheren im Spiel, egal aus welcher Mod:
 *
 * - Eine Axt ist, was von ItemAxe erbt oder sich als Werkzeug "axe" ausgibt
 *   (Item.getToolClasses oder getHarvestLevel) - also auch Kettensaege, Paxel,
 *   Tinkers' Beil und Holzfaelleraxt, die Materie-Aexte von ProjectE und von
 *   milifi. Eine Schere entsprechend: ItemShears oder Werkzeug "shears".
 * - Alle kommen ins OreDict, Aexte nach "toolAxe", Scheren nach "toolShears"
 *   (mit jeder Haltbarkeit, OreDictionary.WILDCARD_VALUE).
 * - Mit TreeCapitator faellen alle Aexte ganze Baeume, und alle Scheren
 *   scheren dabei das Laub (shearLeaves). Sie stehen danach auch in dessen
 *   Datei config/treecapitator.cfg: jede im Abschnitt ihrer Mod (axeIDList,
 *   shearsIDList); gibt es den noch nicht, legt milifi ihn an.
 *
 * TreeCapitator spricht milifi ueber Reflexion an - zum Uebersetzen braucht es
 * dessen Jar nicht. Dabei bleibt alles, was in der Datei steht, wie es ist:
 * TreeCapitator schreibt beim Speichern einen Abschnitt komplett neu - aus dem,
 * was es beim Start daraus gelesen hat, plus den neuen Werkzeugen. Hat es einen
 * Abschnitt gar nicht gelesen (etwa "biomesoplenty" mit der alten Kennung
 * "BiomesOPlenty"), fasst milifi ihn nicht an und traegt die Werkzeuge dieser
 * Mod im Abschnitt "milifi" ein. Was in itemIDBlacklist steht, bleibt draussen.
 *
 * Laeuft in postInit: milifi laedt nach allen anderen Mods (after:*), dann
 * gibt es alle Items, und TreeCapitator hat seine Datei schon gelesen.
 */
public final class AxesAndShears {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private AxesAndShears() {
    }

    public static void register() {
        if (!Milchmann77ConfigHandler.axesAndShears) {
            return;
        }
        List<Item> axes = new ArrayList<Item>();
        List<Item> shears = new ArrayList<Item>();
        for (Item item : ForgeRegistries.ITEMS) {
            if (isAxe(item)) {
                axes.add(item);
            }
            if (isShears(item)) {
                shears.add(item);
            }
        }
        int axeOres = addOre("toolAxe", axes);
        int shearOres = addOre("toolShears", shears);
        LOG.info("Aexte und Scheren: {} Aexte und {} Scheren gefunden, {} neu in toolAxe, {} neu in toolShears.",
                axes.size(), shears.size(), axeOres, shearOres);

        if (Loader.isModLoaded("treecapitator")) {
            try {
                new TreeCapitator().register(axes, shears);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("TreeCapitator: Aexte und Scheren liessen sich nicht eintragen ({}).", String.valueOf(e));
            }
        }
    }

    /** Eine Axt: erbt von ItemAxe oder gibt sich als Werkzeug "axe" aus. */
    public static boolean isAxe(Item item) {
        return item instanceof ItemAxe || hasToolClass(item, "axe");
    }

    /** Eine Schere: erbt von ItemShears oder gibt sich als Werkzeug "shears" aus. */
    public static boolean isShears(Item item) {
        return item instanceof ItemShears || hasToolClass(item, "shears");
    }

    /** Diese Werkzeugart gibt es nicht - wer auch dafuer eine Stufe nennt, sagt zu allem ja. */
    private static final String NO_SUCH_TOOL = "milifi_no_such_tool";

    /**
     * Gibt sich das Item als Werkzeug dieser Art aus? Zuerst getToolClasses. Meldet
     * es dort gar nichts, die zweite Frage, die Forge kennt: getHarvestLevel.
     * ProjectE meldet seine Werkzeugarten nur so (PEToolBase.toolClasses) - sonst
     * blieben die Materie-Aexte und -Scheren von ProjectE und von milifi
     * (ItemMatterAxe, ItemMatterShears, das Katar) draussen. Nennt ein Item auch
     * fuer eine Werkzeugart, die es nicht gibt, eine Stufe, zaehlt die Antwort nicht.
     */
    private static boolean hasToolClass(Item item, String toolClass) {
        ItemStack stack;
        try {
            stack = new ItemStack(item);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        try {
            Set<String> classes = item.getToolClasses(stack);
            if (classes != null && !classes.isEmpty()) {
                return classes.contains(toolClass);
            }
        } catch (RuntimeException | LinkageError e) {
            // Manche Werkzeuge wollen schon fuer die Frage NBT haben - dann eben die andere Frage.
        }
        try {
            return item.getHarvestLevel(stack, toolClass, null, null) >= 0
                    && item.getHarvestLevel(stack, NO_SUCH_TOOL, null, null) < 0;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Traegt jedes Item, das noch nicht unter dem Namen steht, ins OreDict ein. */
    private static int addOre(String name, List<Item> items) {
        List<ItemStack> ores = OreDictionary.getOres(name);
        int added = 0;
        for (Item item : items) {
            if (!contains(ores, item)) {
                OreDictionary.registerOre(name, new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE));
                added++;
            }
        }
        return added;
    }

    private static boolean contains(List<ItemStack> ores, Item item) {
        for (ItemStack ore : ores) {
            if (ore.getItem() == item) {
                return true;
            }
        }
        return false;
    }

    /**
     * Der Teil fuer TreeCapitator (bspkrs) - alles ueber Reflexion:
     *
     * - ToolRegistry.registerAxe / registerShears: gilt sofort, fuer diese Sitzung.
     * - Die Abschnitte der Datei liegen als ThirdPartyModConfig in
     *   ModConfigRegistry.userModCfgs (privat). Dort kommt das Werkzeug mit
     *   addAxe / addShears hinein, und ModConfigRegistry.writeToConfigFile
     *   schreibt genau diese Abschnitte zurueck - so wie TreeCapitator es selbst
     *   tut, wenn es eine Axt von allein erkennt.
     */
    private static final class TreeCapitator {

        private static final String CATEGORY = "tree_and_mod_configs.";

        private final Constructor<?> newItemId;
        private final Object tools;
        private final Method isAxe;
        private final Method isShears;
        private final Method registerAxe;
        private final Method registerShears;
        private final List<?> blacklist;
        private final Object registry;
        private final Map<String, Object> userCfgs;
        private final Method writeToConfigFile;
        private final Constructor<?> newCfg;
        private final Method addAxe;
        private final Method addShears;
        private final Field cfgAxes;
        private final Field cfgShears;
        @Nullable
        private final Method readFromConfiguration;
        private final Configuration config;

        @SuppressWarnings("unchecked")
        TreeCapitator() throws ReflectiveOperationException {
            Class<?> itemId = Class.forName("bspkrs.util.ItemID");
            Class<?> toolRegistry = Class.forName("bspkrs.treecapitator.registry.ToolRegistry");
            Class<?> modConfigRegistry = Class.forName("bspkrs.treecapitator.registry.ModConfigRegistry");
            Class<?> modConfig = Class.forName("bspkrs.treecapitator.registry.ThirdPartyModConfig");
            Class<?> configHandler = Class.forName("bspkrs.treecapitator.config.TCConfigHandler");

            newItemId = itemId.getConstructor(Item.class);
            tools = toolRegistry.getMethod("instance").invoke(null);
            isAxe = toolRegistry.getMethod("isAxe", ItemStack.class);
            isShears = toolRegistry.getMethod("isShears", ItemStack.class);
            registerAxe = toolRegistry.getMethod("registerAxe", itemId);
            registerShears = toolRegistry.getMethod("registerShears", itemId);
            blacklist = (List<?>) toolRegistry.getMethod("blacklist").invoke(tools);

            registry = modConfigRegistry.getMethod("instance").invoke(null);
            Field cfgs = modConfigRegistry.getDeclaredField("userModCfgs");
            cfgs.setAccessible(true);
            userCfgs = (Map<String, Object>) cfgs.get(registry);
            writeToConfigFile = modConfigRegistry.getMethod("writeToConfigFile", modConfig);

            newCfg = modConfig.getDeclaredConstructor(String.class);
            newCfg.setAccessible(true);
            addAxe = modConfig.getMethod("addAxe", itemId);
            addShears = modConfig.getMethod("addShears", itemId);
            cfgAxes = modConfig.getDeclaredField("axeList");
            cfgAxes.setAccessible(true);
            cfgShears = modConfig.getDeclaredField("shearsList");
            cfgShears.setAccessible(true);
            Method read;
            try {
                read = modConfig.getMethod("readFromConfiguration", Configuration.class, String.class);
            } catch (NoSuchMethodException e) {
                read = null;
            }
            readFromConfiguration = read;

            Object handler = configHandler.getMethod("instance").invoke(null);
            config = (Configuration) configHandler.getMethod("getConfig").invoke(handler);
            if (userCfgs == null || config == null) {
                throw new IllegalStateException("TreeCapitator hat seine Datei noch nicht gelesen");
            }
        }

        void register(List<Item> axes, List<Item> shears) throws ReflectiveOperationException {
            Set<Object> changed = new LinkedHashSet<Object>();
            List<String> own = new ArrayList<String>();
            int[] axeCount = add(axes, true, changed, own);
            int[] shearCount = add(shears, false, changed, own);
            for (Object cfg : changed) {
                writeToConfigFile.invoke(registry, cfg);
            }
            if (!changed.isEmpty()) {
                config.save();
            }
            refreshSnapshot();
            LOG.info("TreeCapitator: {} Aexte und {} Scheren neu angemeldet, {} Aexte und {} Scheren neu in treecapitator.cfg.",
                    axeCount[0], shearCount[0], axeCount[1], shearCount[1]);
            LOG.info("TreeCapitator: Werkzeuge von milifi (Abschnitt \"milifi\"): {}.",
                    own.isEmpty() ? "keine" : String.join(", ", own));
        }

        /**
         * TreeCapitator merkt sich am Ende von postInit, welche Werkzeuge es
         * kennt (RegistryNBTManager), und schickt genau das jedem, der einer Welt
         * beitritt - auch dem eigenen Client im Einzelspieler, der damit seine
         * Liste ueberschreibt. Lief milifi danach, fehlten dort alle neuen
         * Werkzeuge bis zum naechsten Start. Darum den Stand neu festhalten.
         */
        private void refreshSnapshot() {
            try {
                Class<?> mod = Class.forName("bspkrs.treecapitator.TreecapitatorMod");
                Object instance = mod.getField("instance").get(null);
                if (instance == null) {
                    return;
                }
                Object nbt = mod.getMethod("nbtManager").invoke(instance);
                nbt.getClass().getMethod("saveAllCurrentObjectsToLocalNBT").invoke(nbt);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("TreeCapitator: Stand fuer Spieler, die beitreten, nicht erneuert ({}) - neue Werkzeuge "
                        + "faellen erst nach einem Neustart ganze Baeume.", String.valueOf(e));
            }
        }

        /** @return {neu angemeldet, neu in der Datei} */
        private int[] add(List<Item> items, boolean axe, Set<Object> changed, List<String> own) {
            int registered = 0;
            int written = 0;
            int failed = 0;
            for (Item item : items) {
                // Jedes Werkzeug fuer sich: Wirft eins einen Fehler, kommen die anderen trotzdem hinein.
                try {
                    Object id = newItemId.newInstance(item);
                    if (blacklist.contains(id)) {
                        continue;
                    }
                    boolean known = (Boolean) (axe ? isAxe : isShears).invoke(tools, new ItemStack(item));
                    if (!known && (Boolean) (axe ? registerAxe : registerShears).invoke(tools, id)) {
                        registered++;
                    }
                    String mod = modId(item);
                    if (Milchmann77Constants.MODID.equals(mod)) {
                        own.add(String.valueOf(item.getRegistryName()));
                    }
                    if (listed(id, axe)) {
                        continue;
                    }
                    Object cfg = configFor(mod);
                    if (cfg != null) {
                        (axe ? addAxe : addShears).invoke(cfg, id);
                        changed.add(cfg);
                        written++;
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    if (failed++ < 5) {
                        LOG.warn("TreeCapitator: {} {} liess sich nicht eintragen ({}).", axe ? "Axt" : "Schere",
                                item.getRegistryName(), String.valueOf(e));
                    }
                }
            }
            return new int[] {registered, written};
        }

        /** Steht das Werkzeug schon in irgendeinem Abschnitt der Datei? */
        private boolean listed(Object id, boolean axe) throws IllegalAccessException {
            for (Object cfg : userCfgs.values()) {
                List<?> list = (List<?>) (axe ? cfgAxes : cfgShears).get(cfg);
                if (list != null && list.contains(id)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Der Abschnitt fuer eine Mod: der, den TreeCapitator aus der Datei
         * gelesen hat, sonst ein neuer - ausser es gibt schon einen Abschnitt
         * dieses Namens, den TreeCapitator nicht gelesen hat. Dann der von
         * milifi; null, wenn auch das nicht geht.
         */
        @Nullable
        private Object configFor(String modId) throws ReflectiveOperationException {
            for (Map.Entry<String, Object> entry : userCfgs.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(modId)) {
                    return entry.getValue();
                }
            }
            // TreeCapitator liest nur Abschnitte geladener Mods.
            boolean loaded = "minecraft".equals(modId) || Loader.isModLoaded(modId);
            String category = (CATEGORY + modId).toLowerCase(Locale.ROOT);
            if (loaded && !config.hasCategory(category)) {
                Object cfg = newCfg.newInstance(modId);
                userCfgs.put(modId, cfg);
                return cfg;
            }
            if (Milchmann77Constants.MODID.equals(modId)) {
                // Den Abschnitt "milifi" gibt es, TreeCapitator hat ihn aber nicht
                // (mehr) im Speicher: selbst lesen, damit nichts verloren geht, und
                // die eigenen Werkzeuge dazuschreiben.
                if (config.hasCategory(category) && readFromConfiguration != null) {
                    Object cfg = readFromConfiguration.invoke(null, config, category);
                    if (cfg != null) {
                        userCfgs.put(modId, cfg);
                        return cfg;
                    }
                }
                return null;
            }
            return configFor(Milchmann77Constants.MODID);
        }

        private static String modId(Item item) {
            ResourceLocation name = item.getRegistryName();
            return name == null ? Milchmann77Constants.MODID : name.getResourceDomain();
        }
    }
}
