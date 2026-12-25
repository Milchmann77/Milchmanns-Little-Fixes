package net.milchmann77.milifi.compat.iv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.SnowGravity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Immersive Vehicles: Fahrzeuge und Teile der Packs entstehen nach milifis Rezepten statt nach denen der Packs -
 * viele verschiedene Teile und Werkstoffe aus vielen Mods, je nach Art, Gewicht oder Groesse. Die Tabelle
 * (assets/milifi/iv/rezepte.txt) erzeugt python/iv_rezepte/generate.py aus den Packs und dem TellMe-Export des
 * Modpacks: die Fahrzeuge und alle Teile, Munition, Instrumente, Items, Deko, Strassen und Pfosten der Packs.
 * Bauteile, die ein Pack schon verlangt, stehen mit darin. Eine Zeile:
 * packID:systemName=Zutat;Zutat;... (packID:systemName/subName, wenn ein Pack einen Systemnamen in mehreren
 * Ordnern hat), Zutaten wie bei IV: domain:name:meta:anzahl oder oredict:name:anzahl.
 *
 * apply: am Anfang von ConfigSystem.initOverrides (core/IvRecipesTransformer), wenn IV alle Packs gelesen hat.
 * Die Liste ersetzt jede Rezept-Alternative der Definition (general.materialLists). Die Zutaten der Varianten
 * (extraMaterialLists, etwa Farbe) bleiben und werden nur auf dieselbe Zahl Alternativen aufgefuellt - IV
 * verlangt gleich viele. Eine eigene config/mtscraftingoverrides.json wendet IV danach an, sie geht also vor.
 *
 * block (ivRecipesOnly): alles andere an IVs Werkbaenken bekommt leere Listen - solche Items zeigt IV dort nicht
 * an (AItemPack.isBenchValid), auch nicht in JEI. Ausgenommen sind Pack-Items, die milifis Rezepte als Bauteil
 * verlangen (auch ueber deren Rezepte): sie behalten ihr Pack-Rezept, bis milifi eigene hat.
 *
 * checkMaterials: im postInit, nach allen anderen Mods und milifis Elementen. Zutaten, die es im Spiel nicht
 * gibt (etwa ein Mod entfernt), fallen weg; bliebe ein Rezept leer, gilt wieder das des Packs (mit
 * ivRecipesOnly: gesperrt). Schreibfehler der Packs in den Varianten-Zutaten berichtigt repairVariants.
 *
 * onRecipes (ivRecipesOnly): Rezepte der Packs an der normalen Werkbank fuer Items mit milifis Rezept passen nie
 * mehr - IV-Vanity stellt etwa Schraubenschluessel und Schraubendreher auch dort her.
 */
public final class IvRecipes {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String TABLE = "/assets/milifi/iv/rezepte.txt";
    /** Definitionen mit milifis Rezept -> {urspruengliche materialLists, Zahl der Alternativen} */
    static final Map<Object, Object[]> REPLACED = new IdentityHashMap<>();

    private IvRecipes() {
    }

    /** Aufruf aus ConfigSystem.initOverrides (IvRecipesTransformer). Wirft nie. */
    public static void apply() {
        if (!Milchmann77ConfigHandler.ivRecipes) {
            LOG.info("Immersive Vehicles: es gelten die Rezepte der Packs (ivRecipes aus).");
            return;
        }
        try (InputStream in = IvRecipes.class.getResourceAsStream(TABLE)) {
            if (in == null) {
                LOG.error("Immersive Vehicles: {} fehlt in milifi - es gelten die Rezepte der Packs.", TABLE);
                return;
            }
            Map<String, List<String>> table = load(in);
            Class<?> parser = Class.forName("minecrafttransportsimulator.packloading.PackParser");
            List<?> items = (List<?>) parser.getMethod("getAllPackItems").invoke(null);
            Result r = apply(items, table);
            LOG.info("Immersive Vehicles: milifis Rezepte fuer {} Definitionen ({} Items).", r.definitions,
                    r.variants);
            if (!r.unused.isEmpty()) {
                LOG.info("Immersive Vehicles: {} Rezepte ohne Item im Spiel (Pack fehlt oder geaendert), z. B. {}.",
                        r.unused.size(), r.unused.subList(0, Math.min(5, r.unused.size())));
            }
            if (Milchmann77ConfigHandler.ivRecipesOnly) {
                int[] b = block(items);
                LOG.info("Immersive Vehicles: {} Definitionen ({} Items) ohne Rezept von milifi an den Werkbaenken "
                        + "gesperrt; {} Bauteile fuer milifis Rezepte behalten vorerst ihr Pack-Rezept.", b[0], b[1],
                        b[2]);
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Immersive Vehicles: milifis Rezepte liessen sich nicht einsetzen - es gelten die der Packs.", e);
        }
    }

    /** Ergebnis von apply: ersetzte Definitionen, ihre Varianten, Tabellenzeilen ohne Fahrzeug. */
    static final class Result {
        int definitions;
        int variants;
        final List<String> unused = new ArrayList<>();
    }

    /** Liest die Tabelle: Schluessel (klein geschrieben) -> Zutaten. Leerzeilen und # gelten nicht. */
    static Map<String, List<String>> load(InputStream in) throws IOException {
        Map<String, List<String>> table = new LinkedHashMap<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String line; (line = reader.readLine()) != null;) {
            line = line.trim();
            int eq = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || eq <= 0) {
                continue;
            }
            List<String> materials = new ArrayList<>();
            for (String m : line.substring(eq + 1).split(";")) {
                if (!m.trim().isEmpty()) {
                    materials.add(m.trim());
                }
            }
            if (!materials.isEmpty()) {
                table.put(line.substring(0, eq).trim().toLowerCase(Locale.ROOT), materials);
            }
        }
        return table;
    }

    /**
     * Setzt die Rezepte der Tabelle in die Definitionen der Items ein. Erst wird alles berechnet, dann gesetzt -
     * geht unterwegs etwas schief, bleibt alles, wie es war.
     */
    static Result apply(List<?> items, Map<String, List<String>> table) throws ReflectiveOperationException {
        Map<Object, String> chosen = new IdentityHashMap<>();
        for (Object item : items) {
            Object def = optional(item, "definition");
            if (def == null || chosen.containsKey(def)) {
                continue;
            }
            Object pack = get(def, "packID");
            Object system = get(def, "systemName");
            if (pack == null || system == null) {
                continue;
            }
            String base = (pack + ":" + system).toLowerCase(Locale.ROOT);
            String key = null;
            Object sub = optional(item, "subDefinition");
            if (sub != null) {
                Object subName = get(sub, "subName");
                String variant = base + "/" + (subName == null ? "" : subName.toString().toLowerCase(Locale.ROOT));
                if (table.containsKey(variant)) {
                    key = variant;
                }
            }
            if (key == null && table.containsKey(base)) {
                key = base;
            }
            if (key != null) {
                chosen.put(def, key);
            }
        }
        List<Object[]> plans = new ArrayList<>();
        for (Map.Entry<Object, String> e : chosen.entrySet()) {
            Object def = e.getKey();
            Object general = get(def, "general");
            List<?> lists = (List<?>) get(general, "materialLists");
            List<?> subs = (List<?>) optional(def, "definitions");
            int n = lists == null ? 0 : lists.size();
            if (subs != null) {
                for (Object sub : subs) {
                    List<?> extra = (List<?>) get(sub, "extraMaterialLists");
                    n = Math.max(n, extra == null ? 0 : extra.size());
                }
            }
            n = Math.max(n, 1);
            List<List<String>> fresh = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                fresh.add(new ArrayList<>(table.get(e.getValue())));
            }
            plans.add(new Object[] {def, general, lists, fresh, subs, n});
        }
        Result result = new Result();
        for (Object[] plan : plans) {
            Object def = plan[0];
            int n = (Integer) plan[5];
            if (!REPLACED.containsKey(def)) {
                REPLACED.put(def, new Object[] {plan[2], n});
            }
            set(plan[1], "materialLists", plan[3]);
            if (plan[4] != null) {
                for (Object sub : (List<?>) plan[4]) {
                    List<?> extra = (List<?>) get(sub, "extraMaterialLists");
                    if (extra == null || extra.size() < n) {
                        List<Object> padded = extra == null ? new ArrayList<>() : new ArrayList<Object>(extra);
                        while (padded.size() < n) {
                            padded.add(new ArrayList<String>());
                        }
                        set(sub, "extraMaterialLists", padded);
                    }
                    result.variants++;
                }
            }
            result.definitions++;
        }
        Set<String> used = new HashSet<>(chosen.values());
        for (String key : table.keySet()) {
            if (!used.contains(key)) {
                result.unused.add(key);
            }
        }
        return result;
    }

    /** Leere Listen fuer alle Alternativen: n, aber mindestens eine. */
    private static List<Object> empty(int n) {
        List<Object> lists = new ArrayList<>();
        for (int i = 0; i < Math.max(1, n); i++) {
            lists.add(new ArrayList<String>());
        }
        return lists;
    }

    /** Registry-Pfad wie bei IV: packID.systemName + subName, klein geschrieben. */
    private static String name(Object item, Object def) throws ReflectiveOperationException {
        Object sub = optional(item, "subDefinition");
        Object subName = sub == null ? null : get(sub, "subName");
        return (get(def, "packID") + "." + get(def, "systemName") + (subName == null ? "" : subName))
                .toLowerCase(Locale.ROOT);
    }

    /** Merkt sich IV-Items aus einer Zutatenliste ("mts:pack.name:meta:anzahl"). */
    private static void collect(Object lists, Set<String> needed, List<String> todo) {
        if (!(lists instanceof List)) {
            return;
        }
        for (Object list : (List<?>) lists) {
            if (!(list instanceof List)) {
                continue;
            }
            for (Object m : (List<?>) list) {
                String s = String.valueOf(m);
                int end = s.indexOf(':', 4);
                if (s.startsWith("mts:") && end > 4 && needed.add(s.substring(4, end).toLowerCase(Locale.ROOT))) {
                    todo.add(s.substring(4, end).toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    /**
     * Sperrt an IVs Werkbaenken jede Definition ohne milifi-Rezept, die kein milifi-Rezept als Bauteil braucht.
     * Ergebnis: {gesperrte Definitionen, ihre Items, behaltene Bauteil-Definitionen}.
     */
    static int[] block(List<?> items) throws ReflectiveOperationException {
        Map<String, Object> byName = new HashMap<>();
        for (Object item : items) {
            Object def = optional(item, "definition");
            if (def != null) {
                byName.put(name(item, def), item);
            }
        }
        Set<String> needed = new HashSet<>();
        List<String> todo = new ArrayList<>();
        for (Object item : items) {
            Object def = optional(item, "definition");
            if (def != null && REPLACED.containsKey(def)) {
                collect(get(get(def, "general"), "materialLists"), needed, todo);
                Object sub = optional(item, "subDefinition");
                if (sub != null) {
                    collect(get(sub, "extraMaterialLists"), needed, todo);
                }
            }
        }
        Map<Object, Boolean> keep = new IdentityHashMap<>();
        while (!todo.isEmpty()) {
            Object item = byName.get(todo.remove(todo.size() - 1));
            Object def = item == null ? null : optional(item, "definition");
            if (def == null || REPLACED.containsKey(def)) {
                continue;
            }
            keep.put(def, Boolean.TRUE);
            collect(get(get(def, "general"), "materialLists"), needed, todo);
            Object sub = optional(item, "subDefinition");
            if (sub != null) {
                collect(get(sub, "extraMaterialLists"), needed, todo);
            }
        }
        Map<Object, Boolean> done = new IdentityHashMap<>();
        int definitions = 0, blockedItems = 0;
        for (Object item : items) {
            Object def = optional(item, "definition");
            if (def == null || REPLACED.containsKey(def) || keep.containsKey(def)) {
                continue;
            }
            blockedItems++;
            if (done.put(def, Boolean.TRUE) != null) {
                continue;
            }
            Object general = get(def, "general");
            List<?> lists = (List<?>) get(general, "materialLists");
            List<?> subs = (List<?>) optional(def, "definitions");
            int n = lists == null ? 0 : lists.size();
            if (subs != null) {
                for (Object sub : subs) {
                    List<?> extra = (List<?>) get(sub, "extraMaterialLists");
                    n = Math.max(n, extra == null ? 0 : extra.size());
                }
            }
            set(general, "materialLists", empty(n));
            if (subs != null) {
                for (Object sub : subs) {
                    set(sub, "extraMaterialLists", empty(n));
                }
            }
            definitions++;
        }
        return new int[] {definitions, blockedItems, keep.size()};
    }

    /** Aufruf im postInit: Zutaten, die es nicht gibt, fallen weg. Wirft nie. */
    public static void checkMaterials() {
        if (REPLACED.isEmpty()) {
            return;
        }
        try {
            Map<String, Integer> missing = new TreeMap<>();
            int restored = checkMaterials(IvRecipes::exists, missing, Milchmann77ConfigHandler.ivRecipesOnly);
            for (Map.Entry<String, Integer> e : missing.entrySet()) {
                LOG.warn("Immersive Vehicles: {} gibt es im Spiel nicht - aus {} Rezepten weggelassen.", e.getKey(),
                        e.getValue());
            }
            if (restored > 0) {
                LOG.warn("Immersive Vehicles: {} Rezepte waeren leer - dort gilt wieder das Rezept des Packs "
                        + "(mit ivRecipesOnly: gesperrt).", restored);
            }
            Set<String> dropped = new TreeSet<>();
            int repaired = repairVariants(IvRecipes::exists, IvRecipes::withoutSubtypes, dropped);
            if (repaired > 0) {
                LOG.info("Immersive Vehicles: Zutaten von {} Varianten berichtigt (Schreibfehler der Packs); "
                        + "weggelassen, weil es sie nicht gibt: {}", repaired, dropped);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Immersive Vehicles: die Zutaten von milifis Rezepten liessen sich nicht pruefen.", e);
        }
    }

    /** Entfernt fehlende Zutaten (missing: Zutat -> Zahl der Rezepte); Ergebnis: so oft gilt wieder das Packrezept. */
    static int checkMaterials(Predicate<String> exists, Map<String, Integer> missing, boolean onlyMilifi)
            throws ReflectiveOperationException {
        Map<String, Boolean> known = new HashMap<>();
        int restored = 0;
        for (Map.Entry<Object, Object[]> e : REPLACED.entrySet()) {
            Object general = get(e.getKey(), "general");
            List<?> lists = (List<?>) get(general, "materialLists");
            boolean empty = false;
            for (int i = 0; i < lists.size(); i++) {
                @SuppressWarnings("unchecked")
                List<String> list = (List<String>) lists.get(i);
                for (Iterator<String> it = list.iterator(); it.hasNext();) {
                    String id = withoutCount(it.next());
                    Boolean ok = known.get(id);
                    if (ok == null) {
                        ok = exists.test(id);
                        known.put(id, ok);
                    }
                    if (!ok) {
                        it.remove();
                        if (i == 0) {
                            missing.merge(id, 1, Integer::sum);
                        }
                    }
                }
                empty |= list.isEmpty();
            }
            if (empty) {
                set(general, "materialLists", onlyMilifi ? empty((Integer) e.getValue()[1]) : original(e.getValue()));
                restored++;
            }
        }
        return restored;
    }

    /** Namen ab Minecraft 1.13 und Kurzformen, die Packs in 1.12.2 benutzen -> Item und Meta (Domain minecraft) */
    private static final Map<String, String> RENAMED = new HashMap<>();

    static {
        String[] dyes = {"black", "red", "green", "brown", "blue", "purple", "cyan", "light_gray", "gray", "pink",
                "lime", "yellow", "light_blue", "magenta", "orange", "white"};
        for (int i = 0; i < dyes.length; i++) {
            RENAMED.put(dyes[i] + "_dye", "dye:" + i);
        }
        RENAMED.put("ink_sac", "dye:0");
        RENAMED.put("cocoa_beans", "dye:3");
        RENAMED.put("lapis_lazuli", "dye:4");
        RENAMED.put("bone_meal", "dye:15");
        RENAMED.put("iron", "iron_ingot:0");
        RENAMED.put("gold", "gold_ingot:0");
    }

    /**
     * Die Zutaten der Varianten (Farbe, Lackierung) kommen unveraendert aus den Packs. IV verwirft das ganze Rezept,
     * wenn es eine Zutat nicht kennt, und ein Item ohne Unterarten mit Schadenswert ("minecraft:iron_ingot:1:1")
     * findet es in keinem Inventar - solche Varianten liessen sich nie herstellen. repair berichtigt eindeutige
     * Schreibfehler, was es dann noch nicht gibt, faellt weg (dropped). Ergebnis: Zahl der berichtigten Varianten.
     */
    static int repairVariants(Predicate<String> exists, Predicate<String> withoutSubtypes, Set<String> dropped)
            throws ReflectiveOperationException {
        int repaired = 0;
        for (Object def : REPLACED.keySet()) {
            List<?> subs = (List<?>) optional(def, "definitions");
            if (subs == null) {
                continue;
            }
            for (Object sub : subs) {
                List<?> lists = (List<?>) get(sub, "extraMaterialLists");
                if (lists == null) {
                    continue;
                }
                List<Object> fresh = new ArrayList<>();
                for (Object list : lists) {
                    List<String> materials = new ArrayList<>();
                    if (list instanceof List) {
                        for (Object m : (List<?>) list) {
                            List<String> fixed = repair(m == null ? "" : m.toString(), exists, withoutSubtypes);
                            if (fixed.isEmpty() && m != null && !m.toString().trim().isEmpty()) {
                                dropped.add(m.toString());
                            }
                            materials.addAll(fixed);
                        }
                    }
                    fresh.add(materials);
                }
                if (!fresh.equals(lists)) {
                    set(sub, "extraMaterialLists", fresh);
                    repaired++;
                }
            }
        }
        return repaired;
    }

    /** Eine Zutat berichtigt; aus "a, b" werden zwei. Leer: gibt es nicht. */
    static List<String> repair(String material, Predicate<String> exists, Predicate<String> withoutSubtypes) {
        List<String> out = new ArrayList<>();
        for (String m : material.split(",")) {
            String[] p = m.trim().split(":");
            if (p.length < 3 || !p[p.length - 1].matches("0*[1-9]\\d{0,3}")) {
                continue;
            }
            String count = p[p.length - 1];
            if ("oredict".equals(p[0]) || p.length == 3 && exists.test("oredict:" + p[1])
                    && !exists.test(p[0] + ":" + p[1])) { // auch "minecraft:dyeWhite:2"
                if (p.length == 3 && exists.test("oredict:" + p[1])) {
                    out.add("oredict:" + p[1] + ":" + count);
                }
                continue;
            }
            String domain = p[0], name = p[1], meta = p.length == 4 ? p[2] : "0";
            if (p.length == 3 && name.matches("-?\\d+")) { // "dye:0:1", "dyes:0:1"
                domain = "minecraft";
                name = "dyes".equals(p[0]) ? "dye" : p[0];
                meta = p[1];
            }
            if (!exists.test(domain + ":" + name)) {
                String renamed = "minecraft".equals(domain) ? RENAMED.get(name) : null;
                if (renamed != null) {
                    name = renamed.substring(0, renamed.indexOf(':'));
                    meta = renamed.substring(renamed.indexOf(':') + 1);
                } else { // "turbosparts:wrap_gulf:-1:1"
                    name = domain + "." + name;
                    domain = "mts";
                    meta = "0";
                }
                if (!exists.test(domain + ":" + name)) {
                    continue;
                }
            }
            if (!meta.matches("\\d{1,5}") || withoutSubtypes.test(domain + ":" + name)) {
                meta = "0";
            }
            out.add(domain + ":" + name + ":" + meta + ":" + count);
        }
        return out;
    }

    /** "minecraft:iron_ingot" - hat das Item keine Unterarten (Meta immer 0)? */
    static boolean withoutSubtypes(String id) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return item != null && !item.getHasSubtypes();
    }

    /** Das Rezept des Packs, mit so vielen Alternativen, wie die Varianten jetzt haben. */
    private static List<Object> original(Object[] saved) {
        List<?> lists = (List<?>) saved[0];
        int n = (Integer) saved[1];
        List<Object> copy = lists == null ? new ArrayList<>() : new ArrayList<Object>(lists);
        while (copy.size() < n) {
            List<?> last = copy.isEmpty() ? new ArrayList<String>() : (List<?>) copy.get(copy.size() - 1);
            copy.add(new ArrayList<Object>(last));
        }
        return copy;
    }

    /**
     * Rezepte der Packs an der normalen Werkbank fuer Items mit milifis Rezept (ivRecipesOnly) werden durch eines
     * ersetzt, das nie passt (util/SnowGravity.NoRecipe), wie das Schneeblock-Rezept. Die Rezepte von Immersive
     * Vehicles selbst (Werkbaenke, Werkzeuge, Schluessel) haben keine Pack-Definition und bleiben, ebenso z. B. der
     * 3D-Drucker von IV-Vanity (eine Werkbank ohne milifi-Rezept). REPLACED steht da schon: IV liest seine Packs im
     * preInit, die Rezepte kommen erst danach. Wirft nie.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRecipes(RegistryEvent.Register<IRecipe> event) {
        if (!Milchmann77ConfigHandler.ivRecipes || !Milchmann77ConfigHandler.ivRecipesOnly || REPLACED.isEmpty()) {
            return;
        }
        try {
            List<ResourceLocation> off = new ArrayList<>();
            for (Map.Entry<ResourceLocation, IRecipe> e : event.getRegistry().getEntries()) {
                try {
                    ItemStack out = e.getValue().getRecipeOutput();
                    ResourceLocation id = out.isEmpty() ? null : out.getItem().getRegistryName();
                    if (id != null && "mts".equals(id.getResourceDomain()) && replaced(out.getItem())) {
                        off.add(e.getKey());
                    }
                } catch (RuntimeException ignored) {
                    // ein Rezept, das sein Ergebnis nicht nennen kann, bleibt
                }
            }
            for (ResourceLocation name : off) {
                event.getRegistry().register(new SnowGravity.NoRecipe(name));
            }
            if (!off.isEmpty()) {
                LOG.info("Immersive Vehicles: {} Werkbank-Rezepte der Packs fuer Items mit milifis Rezept "
                        + "abgeschaltet: {}", off.size(), off);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Immersive Vehicles: die Werkbank-Rezepte der Packs liessen sich nicht pruefen.", e);
        }
    }

    /** Ist das ein Item aus einem Pack von Immersive Vehicles, dessen Definition milifis Rezept hat? */
    static boolean replaced(Object item) {
        try {
            Object def = item == null ? null : optional(item, "definition");
            return def != null && REPLACED.containsKey(def);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** "oredict:plateSteel" oder "mts:iav.iav_z_brake_disk:0" - gibt es das im Spiel? */
    static boolean exists(String id) {
        String[] p = id.split(":");
        if (p.length == 2 && "oredict".equals(p[0])) {
            return OreDictionary.doesOreNameExist(p[1]) && !OreDictionary.getOres(p[1], false).isEmpty();
        }
        return p.length >= 2 && ForgeRegistries.ITEMS.containsKey(new ResourceLocation(p[0], p[1]));
    }

    /** "domain:name:meta:anzahl" -> "domain:name:meta", "oredict:name:anzahl" -> "oredict:name" */
    static String withoutCount(String material) {
        int colon = material.lastIndexOf(':');
        return colon > 0 ? material.substring(0, colon) : material;
    }

    private static Object get(Object o, String field) throws ReflectiveOperationException {
        return o.getClass().getField(field).get(o);
    }

    private static Object optional(Object o, String field) throws IllegalAccessException {
        Field f;
        try {
            f = o.getClass().getField(field);
        } catch (NoSuchFieldException e) {
            return null;
        }
        return f.get(o);
    }

    private static void set(Object o, String field, Object value) throws ReflectiveOperationException {
        o.getClass().getField(field).set(o, value);
    }
}
