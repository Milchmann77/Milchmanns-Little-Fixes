package net.milchmann77.milifi.element;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.logging.log4j.Logger;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Gleiche Erze verschiedener Mods gleich oft.
 *
 * Viele Mods bringen dasselbe Erz mit: Kupfer kommt von Thermal, IE, Mekanism,
 * Forestry, Galacticraft, ProjectRed, Railcraft ... Jede legt ihr eigenes an,
 * zusammen viel zu viel, und die mit den meisten Adern gewinnt. Hier bekommt
 * jede Erzart eine Gesamtmenge, und alle ihre Varianten teilen sie sich zu
 * gleichen Teilen, mit derselben Adergroesse.
 *
 * Die Liste steht in config/milifi-erze.csv, je Zeile: Name (nur zur
 * Orientierung), Block (modid:name oder modid:name:meta), das Gestein, in dem
 * das Erz entsteht, und auf Wunsch wie viele Erzbloecke je Chunk diese Variante
 * heute bekommt. Gleiche Erze erkennt milifi am OreDict (oreCopper), nicht am
 * Namen; oreNetherCopper und oreEndCopper sind auch Kupfer. Mindere Erze
 * (orePoorCopper, Railcraft) zaehlen zum selben Element, sind aber nur 1/3 wert
 * (3 Nuggets statt eines Barrens aus 9): Sie bekommen orePoorShare (Config,
 * Vorgabe 0,25) so viele Bloecke wie eine normale Variante, in gewoehnlichen
 * Adern; das Metall, das sie nicht tragen, geht an die normalen Varianten (bis
 * 14.12.2026: gleich viele Adern, jede mit 9-mal so vielen Bloecken - minderes
 * Eisen war viel zu haeufig; bis 15.12.2026 zaehlten sie irrtuemlich 1/9).
 *
 * Wie viel es von einer Erzart gibt:
 *   - Stehen Mengen in der vierten Spalte: deren Mittel, so viel wie bei einer
 *     einzelnen Mod. Das geht auch bei Elementen vor.
 *   - Sonst bei einem Element in Oberwelt, Nether und End: so viel, wie es in
 *     der Erdkruste vorkommt, genau wie bei milifis eigenen Elementen
 *     (ElementWorldGen) - Eisen 136 Erzbloecke je Chunk, Kupfer einer in 7
 *     Chunks, Gold fast nie. Silicium nicht (siehe inCrust).
 *   - Sonst verteilt milifi die Erzart nicht, und sie bleibt, wie sie ist.
 * "Je Chunk" heisst wie bei den Elementen: auf 64 Bloecke Gestein, so viel wie
 * in einem Vanilla-Chunk unter dem Meeresspiegel liegt (im Nether Netherrack,
 * im End Endstein).
 * milifis eigenes Erz eines Elements gehoert in der Oberwelt immer dazu, auch
 * ohne Zeile in der Liste.
 *
 * Erzeugt wird ueber CoFH World: milifi schreibt bei jedem Start
 * config/cofh/world/milifi_erze.json. Die Datei traegt
 * "tsitl-exclusive": true - in Cubic-Chunks-Welten sorgt TSITL dafuer, dass
 * diese Bloecke dort nur noch daraus kommen, nicht mehr aus den anderen
 * CoFH-World-Dateien und den Weltgeneratoren der Mods. Wer die Datei selbst
 * pflegen will, setzt darin "milifi-auto" auf false.
 *
 * Erzuebernahme (OreTakeover, Vorgabe: Oberwelt, Nether, End): Dort entstehen
 * Erze nur noch aus dieser Datei. Welche Dimension eine Zeile meint, sagt ihr
 * Gestein - Stein, Sand ... die Oberwelt, Netherrack den Nether, Endstein das
 * End. Die Vanilla-Erze uebernimmt milifi aus 00_minecraft.json (so, wie sie
 * dort stehen); jedes andere Erz braucht eine Menge in der Liste, Elemente der
 * Oberwelt und des Nethers richten sich nach der Erdkruste. Ohne Menge entsteht
 * es dort nicht. "tsitl-ore-dimensions" in der Datei sagt TSITL, fuer welche
 * Dimensionen das gilt.
 *
 * Vanilla-Erze bleiben in ihrem Gestein aus 00_minecraft.json: Netherquarz nur
 * im Netherrack, also nur im Nether. Steht eines mit anderem Gestein in der
 * Liste, uebergeht milifi die Zeile.
 *
 * Dimensionen wie die Oberwelt (Config, Vorgabe: Twilight Forest, Mining World,
 * Sphaerenwelt, Lost Cities, Deep Dark) bekommen dieselben Eintraege wie die
 * Oberwelt mit denselben Mengen, auch die Vanilla-Erze, und die Erzuebernahme,
 * wenn die Oberwelt sie hat. Eine Dimension mit Faktor (die Mining World mit
 * ihrem oreGenMultiplier) bekommt eigene Eintraege mit so vielfachen Mengen.
 *
 * Mit Mystcraft oder RFTools Dimensions kommt je Erzart der Oberwelt, des Nethers und
 * des Ends eine Kopie mit doppelten Mengen dazu (milifi_erz_dicht_...,
 * milifi_vanilla_dicht_...), die zuerst in keiner Dimension gilt: OreAges traegt dort
 * Zeitalter mit dem Symbol "Dichte Erze" und RFTools-Dimensionen mit dem Merkmal
 * "OresAPlenty" ein.
 */
public final class OreBalance {

    public static final String LIST = "milifi-erze.csv";
    public static final String FILE_NAME = "milifi_erze.json";
    static final String EXCLUSIVE_KEY = "tsitl-exclusive";
    /** Dimensionen, in denen Erze nur aus dieser Datei kommen (TSITL) */
    static final String TAKEOVER_KEY = "tsitl-ore-dimensions";
    /** Die Vanilla-Erze, so wie CoFH World sie mitbringt */
    static final String VANILLA_SOURCE = "00_minecraft.json";
    static final String VANILLA_PREFIX = "milifi_vanilla_";
    /** Kopien mit doppelten Mengen fuer "Dichte Erze" und "OresAPlenty" (OreAges), zuerst in keiner Dimension. */
    static final String DENSE_PREFIX = "milifi_erz_dicht_";
    static final String VANILLA_DENSE_PREFIX = VANILLA_PREFIX + "dicht_";
    /** So viel mehr gibt es in einem Zeitalter mit "Dichte Erze" bzw. einer RFTools-Dimension mit "OresAPlenty". */
    static final int DENSE_FACTOR = 2;
    static final int OVERWORLD = 0;
    static final int NETHER = -1;
    static final int END = 1;

    /** So viel ist ein minderes Erz (orePoorCopper) wert: 3 Nuggets, ein normales 1 Barren = 9 Nuggets. */
    static final double POOR_VALUE = 1.0 / 3.0;

    /** Gestein, das es in der Oberwelt gibt (Railcraft: Abyssal-Stein der Geoden, railcraft:generic:8). */
    static final Set<String> OVERWORLD_HOSTS = new HashSet<String>(Arrays.asList(
            "minecraft:stone", "minecraft:sand", "minecraft:sandstone", "minecraft:red_sandstone",
            "minecraft:gravel", "minecraft:dirt", "minecraft:clay", "minecraft:hardened_clay",
            "minecraft:stained_hardened_clay", "railcraft:generic"));

    /** In welcher Dimension ein Gestein liegt: Oberwelt, Nether oder End. */
    static final Map<String, Integer> HOST_DIMENSION = new HashMap<String, Integer>();

    /** Minerale, die im OreDict unter ihrem eigenen Namen stehen, aber ein Element liefern. */
    static final Map<String, Element> MINERALS = new HashMap<String, Element>();

    static {
        MINERALS.put("Bauxite", Element.ALUMINUM);
        for (String host : OVERWORLD_HOSTS) {
            HOST_DIMENSION.put(host, OVERWORLD);
        }
        HOST_DIMENSION.put("minecraft:netherrack", NETHER);
        HOST_DIMENSION.put("minecraft:soul_sand", NETHER);
        HOST_DIMENSION.put("minecraft:magma", NETHER);
        HOST_DIMENSION.put("minecraft:end_stone", END);
    }

    /** "Oberwelt", "Nether", "End", sonst "Dimension 7". */
    static String dimensionName(int dimension) {
        return dimension == OVERWORLD ? "Oberwelt" : dimension == NETHER ? "Nether" : dimension == END ? "End"
                : "Dimension " + dimension;
    }

    /** Richten sich Elemente dort nach der Erdkruste? In Oberwelt, Nether und End, nicht in anderen Dimensionen. */
    static boolean crustIn(int dimension) {
        return dimension == OVERWORLD || dimension == NETHER || dimension == END;
    }

    private OreBalance() {
    }

    /** Was die Erzverteilung ergeben hat. */
    public static final class Result {
        static final Result NONE = new Result(EnumSet.noneOf(Element.class), Collections.<Integer>emptySet(),
                Collections.<Integer>emptySet(), "keine Erzverteilung");

        /** Elemente, deren Erze in der Oberwelt jetzt aus milifi_erze.json kommen. */
        public final Set<Element> elements;
        /** Dimensionen, in denen Erze nur noch aus milifi_erze.json kommen; leer: keine Uebernahme */
        public final Set<Integer> takeover;
        /** Dimensionen, die die Eintraege der Oberwelt mitbekommen haben (auch deren Elemente) */
        public final Set<Integer> overworldLike;
        public final String description;

        Result(Set<Element> elements, Set<Integer> takeover, Set<Integer> overworldLike, String description) {
            this.elements = Collections.unmodifiableSet(elements);
            this.takeover = Collections.unmodifiableSet(new LinkedHashSet<Integer>(takeover));
            this.overworldLike = Collections.unmodifiableSet(new LinkedHashSet<Integer>(overworldLike));
            this.description = description;
        }
    }

    /** Eine Zeile der Liste, wie sie dasteht. */
    static final class Line {
        final int number;
        final String name;
        final String id;
        final String host;
        /** Erzbloecke je Chunk, die diese Variante heute bekommt - null, wenn nichts dasteht */
        final Double amount;

        Line(int number, String name, String id, String host, Double amount) {
            this.number = number;
            this.name = name;
            this.id = id;
            this.host = host;
            this.amount = amount;
        }
    }

    /** Ein Erz der Liste, das es gibt und das in eine der Dimensionen gehoert. */
    static final class Variant {
        final Line line;
        /** das Erz; null nur in Tests */
        final IBlockState state;
        /** Block und Gestein fuer CoFH World, als JSON */
        final String oreJson;
        final String hostJson;
        /** ein minderes Erz (orePoorCopper): 1/3 wert (POOR_VALUE) */
        final boolean poor;

        Variant(Line line, IBlockState state, String oreJson, String hostJson) {
            this(line, state, oreJson, hostJson, false);
        }

        Variant(Line line, IBlockState state, String oreJson, String hostJson, boolean poor) {
            this.line = line;
            this.state = state;
            this.oreJson = oreJson;
            this.hostJson = hostJson;
            this.poor = poor;
        }
    }

    /** Eine Erzart: alle Varianten desselben Erzes in einer Dimension. */
    static final class Kind {
        final String key;
        final String label;
        final Element element;
        /** Oberwelt, Nether oder End - nach dem Gestein */
        final int dimension;
        final List<Variant> variants = new ArrayList<Variant>();
        /** Erzbloecke je Chunk fuer alle Varianten zusammen; 0 = nicht verteilt */
        double total;
        String basis = "";

        Kind(String key, String label, Element element, int dimension) {
            this.key = key;
            this.label = label;
            this.element = element;
            this.dimension = dimension;
        }

        double perVariant() {
            return total / variants.size();
        }

        private int poorCount() {
            int poor = 0;
            for (Variant v : variants) {
                if (v.poor) {
                    poor++;
                }
            }
            return poor;
        }

        /**
         * Erzbloecke je Chunk einer normalen Variante: Die minderen bekommen orePoorShare so viele
         * Bloecke wie eine normale (in gewoehnlichen Adern, keine Riesenadern mehr) - das Metall, das
         * sie nicht tragen, geht an die normalen Varianten. Gesamtmenge des Metalls wie bisher.
         */
        double normalAmount() {
            int poor = poorCount();
            int normal = variants.size() - poor;
            if (poor == 0) {
                return perVariant();
            }
            return normal == 0 ? 0 : total / (normal + poor * poorShare() * POOR_VALUE);
        }

        /** Erzbloecke je Chunk einer minderen Variante; 0: keine. Gibt es nur mindere, tragen sie alles. */
        double poorAmount() {
            int poor = poorCount();
            if (poor == 0) {
                return 0;
            }
            return poor == variants.size() ? total / POOR_VALUE / poor : normalAmount() * poorShare();
        }

        boolean hasPoor() {
            for (Variant v : variants) {
                if (v.poor) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Liest die Liste, verteilt die Erze und schreibt die Datei fuer CoFH World.
     * Laeuft in postInit, wenn alle Mods ihre Erze im OreDict haben.
     *
     * @param takeover Dimensionen der Erzuebernahme (Config); leer: nur die
     *                 Verteilung in der Oberwelt wie bisher
     */
    public static Result setup(File configDir, Logger log, Set<Integer> takeover) {
        return setup(configDir, log, takeover, Collections.<Integer, Integer>emptyMap());
    }

    /**
     * @param like Dimensionen wie die Oberwelt (Config) mit dem Faktor fuer ihre
     *             Mengen (1: wie die Oberwelt); zur Uebernahme gehoeren sie, wenn
     *             die Oberwelt dazugehoert
     */
    public static Result setup(File configDir, Logger log, Set<Integer> takeover, Map<Integer, Integer> like) {
        File list = new File(configDir, LIST);
        File dir = new File(configDir, "cofh" + File.separator + "world");
        File out = new File(dir, FILE_NAME);
        if (!list.isFile()) {
            if (out.isFile() && ElementWorldGen.autoManaged(out)) {
                write(out, json(Collections.<Kind>emptyList(), Collections.<String[]>emptyList(),
                        Collections.<Integer>emptySet()), log);
            }
            if (!takeover.isEmpty()) {
                log.info("Erze: ohne {} keine Erzuebernahme - alle Erze entstehen wie bisher.", LIST);
            }
            return Result.NONE;
        }
        if (!Loader.isModLoaded("cofhworld")) {
            log.info("Erze: {} liegt da, aber ohne CoFH World verteilt milifi keine Erze anderer Mods.", LIST);
            return Result.NONE;
        }
        like = overworldLike(like);
        for (int dim : takeover) {
            if (dim != OVERWORLD && dim != NETHER && dim != END && !like.containsKey(dim)) {
                log.warn("Erze: fuer Dimension {} kennt milifi kein Gestein - dort entsteht bei der Erzuebernahme gar "
                        + "kein Erz.", dim);
            }
        }
        Set<Integer> all = withLike(takeover, like);
        List<String> problems = new ArrayList<String>();
        List<Line> lines;
        try {
            lines = parse(read(list), problems);
        } catch (IOException e) {
            log.warn("Erze: {} laesst sich nicht lesen - keine Erzverteilung.", list, e);
            return Result.NONE;
        }
        java.util.function.Predicate<String> isOre = new java.util.function.Predicate<String>() {
            @Override
            public boolean test(String name) {
                Block block = block(name);
                return block != null && net.milchmann77.milifi.util.OreGuard.isOre(block.getDefaultState());
            }
        };
        JsonObject vanillaRoot = readVanilla(new File(dir, VANILLA_SOURCE), !takeover.isEmpty(), log);
        Map<String, Set<Integer>> vanillaHosts = vanillaRoot == null ? Collections.<String, Set<Integer>>emptyMap()
                : vanillaHosts(vanillaRoot, isOre);
        Set<IBlockState> mentioned = new HashSet<IBlockState>();
        List<Line> elsewhere = new ArrayList<Line>();
        List<Kind> kinds = group(lines, problems, mentioned, elsewhere, takeover, vanillaHosts);
        List<Kind> balanced = new ArrayList<Kind>();
        List<Kind> unchanged = new ArrayList<Kind>();
        for (Kind kind : kinds) {
            (amount(kind) ? balanced : unchanged).add(kind);
        }
        Map<Kind, List<String>> unlisted = new LinkedHashMap<Kind, List<String>>();
        for (Kind kind : balanced) {
            if (kind.dimension != OVERWORLD) {
                continue;
            }
            List<String> ids = unlisted(kind, mentioned);
            if (!ids.isEmpty()) {
                unlisted.put(kind, ids);
            }
        }
        List<String[]> vanilla = new ArrayList<String[]>();
        List<String> vanillaReport = new ArrayList<String>();
        Map<Integer, Set<String>> fromVanilla = new HashMap<Integer, Set<String>>();
        // Kopien mit doppelten Mengen fuer Mystcraft-Zeitalter mit "Dichte Erze" und RFTools-Dimensionen mit
        // "OresAPlenty" (OreAges)
        boolean dense = takeover.contains(OVERWORLD)
                && (Loader.isModLoaded("mystcraft") && Milchmann77ConfigHandler.oreMystcraftAgesLikeOverworld
                || Loader.isModLoaded("rftoolsdim") && Milchmann77ConfigHandler.oreRftoolsLikeOverworld);
        if (!takeover.isEmpty() && vanillaRoot != null) {
            vanilla = vanilla(vanillaRoot, covered(balanced), takeover, like, isOre, fromVanilla, vanillaReport, dense);
        }
        boolean written;
        Set<Integer> active = all;
        if (out.isFile() && !ElementWorldGen.autoManaged(out)) {
            active = takeoverIn(out);
            log.info("Erze: {} wird selbst gepflegt (\"{}\": false) - milifi laesst die Datei, wie sie ist{}.",
                    out, ElementWorldGen.AUTO_KEY, active.isEmpty() ? "" : "; Erzuebernahme nach der Datei");
            written = false;
        } else {
            written = write(out, json(balanced, vanilla, all, like, dense), log);
        }
        Set<Element> elements = EnumSet.noneOf(Element.class);
        if (written) {
            for (Kind kind : balanced) {
                if (kind.element != null && kind.dimension == OVERWORLD) {
                    elements.add(kind.element);
                }
            }
        }
        report(log, lines.size(), balanced, unchanged, unlisted, elsewhere.size(), problems, vanillaReport, fromVanilla,
                all, written);
        return new Result(elements, written ? all : active,
                written ? like.keySet() : Collections.<Integer>emptySet(), written
                ? balanced.size() + " Erzarten aus " + LIST + " gleich verteilt (" + out + ")"
                : "Erzverteilung aus " + LIST + " nicht geschrieben");
    }

    /** Die Dimensionen wie die Oberwelt ohne Oberwelt, Nether und End und mit Faktor mindestens 1. */
    static Map<Integer, Integer> overworldLike(Map<Integer, Integer> like) {
        Map<Integer, Integer> clean = new LinkedHashMap<Integer, Integer>();
        if (like != null) {
            for (Map.Entry<Integer, Integer> entry : like.entrySet()) {
                int dim = entry.getKey();
                if (dim != OVERWORLD && dim != NETHER && dim != END) {
                    clean.put(dim, entry.getValue() == null ? 1 : Math.max(1, entry.getValue()));
                }
            }
        }
        return clean;
    }

    /** Die Dimensionen der Uebernahme samt denen wie die Oberwelt - die nur, wenn die Oberwelt dazugehoert. */
    static Set<Integer> withLike(Set<Integer> takeover, Map<Integer, Integer> like) {
        Set<Integer> all = new LinkedHashSet<Integer>(takeover);
        if (takeover.contains(OVERWORLD)) {
            all.addAll(like.keySet());
        }
        return all;
    }

    /** Die Dimensionen wie die Oberwelt nach ihrem Faktor: 1 zuerst, dann aufsteigend. */
    static Map<Integer, List<Integer>> byFactor(Map<Integer, Integer> like) {
        Map<Integer, List<Integer>> groups = new java.util.TreeMap<Integer, List<Integer>>();
        for (Map.Entry<Integer, Integer> entry : like.entrySet()) {
            List<Integer> dims = groups.get(entry.getValue());
            if (dims == null) {
                groups.put(entry.getValue(), dims = new ArrayList<Integer>());
            }
            dims.add(entry.getKey());
        }
        return groups;
    }

    /** Die Dimensionen unter "tsitl-ore-dimensions" einer selbst gepflegten Datei - leer, wenn keine. */
    static Set<Integer> takeoverIn(File file) {
        Set<Integer> dims = new LinkedHashSet<Integer>();
        try {
            Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8);
            try {
                JsonReader json = new JsonReader(reader);
                json.setLenient(true);
                JsonElement root = new JsonParser().parse(json);
                JsonElement list = root.isJsonObject() ? root.getAsJsonObject().get(TAKEOVER_KEY) : null;
                if (list != null && list.isJsonArray()) {
                    for (JsonElement dim : list.getAsJsonArray()) {
                        dims.add(dim.getAsInt());
                    }
                }
            } finally {
                reader.close();
            }
        } catch (IOException | RuntimeException e) {
            dims.clear();
        }
        return dims;
    }

    // ------------------------------------------------------------------ Liste lesen

    /** Die Zeilen der Datei - UTF-8, sonst so, wie Excel unter Windows speichert. */
    static List<String> read(File file) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            text = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return Arrays.asList(text.split("\r\n|\r|\n", -1));
    }

    /**
     * Die Zeilen der Liste: Name, Block, Gestein, Menge. Getrennt mit Komma oder
     * Semikolon (Excel); Leerzeilen, Zeilen ohne Block und die Kopfzeile fallen weg.
     */
    static List<Line> parse(List<String> text, List<String> problems) {
        List<Line> lines = new ArrayList<Line>();
        char separator = ',';
        for (String row : text) {
            if (!row.trim().isEmpty()) {
                separator = row.indexOf(';') >= 0 && row.indexOf(',') < 0 ? ';' : ',';
                break;
            }
        }
        for (int i = 0; i < text.size(); i++) {
            String row = text.get(i).trim();
            if (row.isEmpty() || row.startsWith("#")) {
                continue;
            }
            List<String> cells = split(row, separator);
            String id = cells.size() > 1 ? cells.get(1).trim() : "";
            if (id.isEmpty()) {
                continue;
            }
            if (id.indexOf(':') < 0) {
                if (!lines.isEmpty()) {
                    problems.add("Zeile " + (i + 1) + ": \"" + id + "\" ist kein Block (modid:name)");
                }
                continue; // die Kopfzeile
            }
            String host = cells.size() > 2 ? cells.get(2).trim() : "";
            Double amount = null;
            if (cells.size() > 3) {
                String value = cells.get(3).trim();
                // 0,63 mit Komma als Trenner: zwei Zellen aus Ziffern
                if (separator == ',' && cells.size() == 5 && value.matches("\\d+") && cells.get(4).trim().matches("\\d+")) {
                    value = value + "." + cells.get(4).trim();
                }
                if (!value.isEmpty()) {
                    try {
                        amount = Double.valueOf(value.replace(',', '.'));
                        if (amount < 0 || amount.isNaN() || amount.isInfinite()) {
                            problems.add("Zeile " + (i + 1) + ": Menge \"" + value + "\" gilt nicht");
                            amount = null;
                        }
                    } catch (NumberFormatException e) {
                        problems.add("Zeile " + (i + 1) + ": Menge \"" + value + "\" ist keine Zahl");
                    }
                }
            }
            lines.add(new Line(i + 1, cells.get(0).trim(), id, host, amount));
        }
        return lines;
    }

    /** Zellen einer Zeile; in Anfuehrungszeichen darf das Trennzeichen stehen. */
    static List<String> split(String row, char separator) {
        List<String> cells = new ArrayList<String>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < row.length(); i++) {
            char c = row.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < row.length() && row.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == separator && !quoted) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells;
    }

    // ------------------------------------------------------------------ Bloecke und Erzarten

    /** "modid:name" oder "modid:name:meta" - {name, meta}, meta -1 wenn keine dasteht. */
    static Object[] blockId(String id) {
        String[] parts = id.trim().toLowerCase(Locale.ROOT).split(":");
        if (parts.length == 3 && parts[2].matches("\\d{1,2}")) {
            return new Object[] {parts[0] + ":" + parts[1], Integer.valueOf(parts[2])};
        }
        if (parts.length == 2) {
            return new Object[] {parts[0] + ":" + parts[1], Integer.valueOf(-1)};
        }
        return null;
    }

    private static Block block(String name) {
        ResourceLocation key = new ResourceLocation(name);
        return ForgeRegistries.BLOCKS.containsKey(key) ? ForgeRegistries.BLOCKS.getValue(key) : null;
    }

    /**
     * Aus den Zeilen die Erzarten: Bloecke pruefen, Gestein pruefen, nach
     * Dimension und OreDict ordnen. In mentioned landen alle Erze der Liste, auch
     * die uebergangenen, in elsewhere die Zeilen fuer andere Dimensionen (anderes
     * oder kein Gestein). Nether und End nur, wenn sie zur Uebernahme gehoeren.
     *
     * @param vanillaHosts je Vanilla-Erz die Dimensionen seines Gesteins in
     *                     00_minecraft.json - eine Zeile mit anderem Gestein faellt weg
     */
    static List<Kind> group(List<Line> lines, List<String> problems, Set<IBlockState> mentioned, List<Line> elsewhere,
                            Set<Integer> takeover, Map<String, Set<Integer>> vanillaHosts) {
        Map<String, Kind> kinds = new LinkedHashMap<String, Kind>();
        Map<Integer, Set<IBlockState>> seen = new HashMap<Integer, Set<IBlockState>>();
        for (Line line : lines) {
            Object[] id = blockId(line.id);
            if (id == null) {
                problems.add(where(line) + "ist kein Block (modid:name oder modid:name:meta)");
                continue;
            }
            Block block = block((String) id[0]);
            if (block == null) {
                problems.add(where(line) + "gibt es nicht");
                continue;
            }
            int meta = Math.max(0, (Integer) id[1]);
            IBlockState ore = state(block, meta);
            if (ore == null) {
                problems.add(where(line) + "hat kein Meta " + meta);
                continue;
            }
            mentioned.add(ore);
            if (block instanceof BlockElementOre && !Elements.isActive(((BlockElement) block).element(meta))) {
                continue; // das Element bringt eine andere Mod mit, milifis Erz ist nicht in der Welt
            }
            if (line.host.isEmpty()) {
                elsewhere.add(line);
                continue;
            }
            Object[] hostId = blockId(line.host);
            Block host = hostId == null ? null : block((String) hostId[0]);
            if (host == null) {
                problems.add(where(line) + "Gestein " + line.host + " gibt es nicht");
                continue;
            }
            Integer dimension = HOST_DIMENSION.get(hostId[0]);
            Set<Integer> home = dimension == null ? null : vanillaHosts.get(id[0]);
            if (home != null && !home.contains(dimension)) {
                problems.add(where(line) + "Gestein " + line.host + " passt nicht - laut " + VANILLA_SOURCE
                        + " entsteht es nur " + inDimensions(home) + ", nicht " + inDimension(dimension));
                continue;
            }
            if (dimension == null || dimension != OVERWORLD && !takeover.contains(dimension)) {
                elsewhere.add(line);
                continue;
            }
            int hostMeta = (Integer) hostId[1];
            IBlockState hostState = hostMeta < 0 ? null : state(host, hostMeta);
            if (hostMeta >= 0 && hostState == null) {
                problems.add(where(line) + "Gestein " + line.host + " hat kein Meta " + hostMeta);
                continue;
            }
            if (!seen(seen, dimension).add(ore)) {
                problems.add(where(line) + "steht doppelt in der Liste");
                continue;
            }
            Set<String> oreNames = new TreeSet<String>();
            ItemStack stack = new ItemStack(block, 1, meta);
            if (!stack.isEmpty()) {
                for (int oreId : OreDictionary.getOreIDs(stack)) {
                    oreNames.add(OreDictionary.getOreName(oreId));
                }
            }
            String[] material = material(oreNames);
            String key;
            String label;
            Element element = null;
            if (material == null) {
                key = (String) id[0] + ":" + meta;
                label = key;
            } else if (material[1] != null) {
                element = Element.bySymbol(material[1]);
                key = "element " + element.symbol;
                label = element.german + " (" + element.symbol + ")";
            } else {
                key = material[0];
                label = material[0];
            }
            if (dimension != OVERWORLD) {
                key = dimension + " " + key;
                label = label + " (" + dimensionName(dimension) + ")";
            }
            Kind kind = kinds.get(key);
            if (kind == null) {
                kinds.put(key, kind = new Kind(key, label, element, dimension));
            }
            kind.variants.add(new Variant(line, ore, stateJson(ore), hostState == null
                    ? quote((String) hostId[0]) : stateJson(hostState), poor(oreNames)));
        }
        for (Kind kind : kinds.values()) {
            if (kind.dimension == OVERWORLD) {
                addOwnOre(kind, seen(seen, OVERWORLD), mentioned);
            }
        }
        return new ArrayList<Kind>(kinds.values());
    }

    private static Set<IBlockState> seen(Map<Integer, Set<IBlockState>> seen, int dimension) {
        Set<IBlockState> set = seen.get(dimension);
        if (set == null) {
            seen.put(dimension, set = new HashSet<IBlockState>());
        }
        return set;
    }

    /**
     * milifis eigenes Erz gehoert zu seinem Element, auch wenn es nicht in der
     * Liste steht - sonst kaeme es ueber milifi_elements.json zusaetzlich.
     */
    private static void addOwnOre(Kind kind, Set<IBlockState> seen, Set<IBlockState> mentioned) {
        Element e = kind.element;
        if (e == null || !e.hasOre() || !Elements.isActive(e)) {
            return;
        }
        BlockElement block = ElementContent.block(e, ElementForm.ORE);
        if (block == null) {
            return;
        }
        IBlockState own = block.stateOf(e);
        mentioned.add(own);
        if (!seen.add(own)) {
            return;
        }
        String id = block.getRegistryName() + ":" + (e.z & 15);
        kind.variants.add(new Variant(new Line(0, e.german, id, "minecraft:stone", null), own, stateJson(own),
                quote("minecraft:stone")));
    }

    private static String where(Line line) {
        return "Zeile " + line.number + " (" + line.id + "): ";
    }

    /** Der Zustand zu diesem Meta - null, wenn der Block keinen hat (manche Bloecke werfen dann sogar). */
    @SuppressWarnings("deprecation")
    private static IBlockState state(Block block, int meta) {
        try {
            IBlockState state = block.getStateFromMeta(meta);
            return state != null && block.getMetaFromState(state) == meta ? state : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Was vor dem Stoff stehen kann und nur sagt, wie reich oder wo: orePoorCopper, oreNetherCopper, oreEndCopper. */
    private static final String[] PREFIXES = {"Poor", "Nether", "End"};

    /**
     * Welche Erzart die OreDict-Namen eines Blocks meinen: {Name, Elementsymbol}.
     * Nur Namen mit "ore"; "orePoorCopper", "oreNetherCopper" und
     * "oreEndCopper" sind Kupfer - die Dimension kommt vom Gestein. Ein Element
     * geht vor, sonst der erste Name. null, wenn der Block kein Erz im OreDict ist.
     */
    static String[] material(Collection<String> oreNames) {
        String first = null;
        for (String name : new TreeSet<String>(oreNames)) {
            if (!name.startsWith("ore") || name.length() <= 3 || !Character.isUpperCase(name.charAt(3))) {
                continue;
            }
            String base = name.substring(3);
            for (boolean again = true; again; ) {
                again = false;
                for (String prefix : PREFIXES) {
                    if (base.startsWith(prefix) && base.length() > prefix.length()
                            && Character.isUpperCase(base.charAt(prefix.length()))) {
                        base = base.substring(prefix.length());
                        again = true;
                    }
                }
            }
            Element e = Element.byOreName(base);
            if (e == null) {
                e = MINERALS.get(base);
            }
            if (e != null) {
                return new String[] {e.oreName, e.symbol};
            }
            if (first == null) {
                first = base;
            }
        }
        return first == null ? null : new String[] {first, null};
    }

    /** Ein minderes Erz? Steht im OreDict als orePoorCopper (Railcraft), auch oreNetherPoorCopper. */
    static boolean poor(Collection<String> oreNames) {
        for (String name : oreNames) {
            if (name.matches("ore((Nether|End)?Poor|Poor(Nether|End))[A-Z].*")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Erze derselben Art im OreDict, die nicht in der Liste stehen - sie entstehen
     * weiter auf ihre eigene Weise, neben der Verteilung. Fuer den Hinweis im Log.
     */
    static List<String> unlisted(Kind kind, Set<IBlockState> mentioned) {
        Set<String> bases = new TreeSet<String>();
        if (kind.element != null) {
            bases.addAll(kind.element.oreNames());
            for (Map.Entry<String, Element> mineral : MINERALS.entrySet()) {
                if (mineral.getValue() == kind.element) {
                    bases.add(mineral.getKey());
                }
            }
        } else if (!kind.key.contains(":")) {
            bases.add(kind.key);
        }
        Set<String> found = new TreeSet<String>();
        for (String base : bases) {
            for (String name : new String[] {"ore" + base, "orePoor" + base}) {
                if (!OreDictionary.doesOreNameExist(name)) {
                    continue;
                }
                for (ItemStack stack : OreDictionary.getOres(name, false)) {
                    String id = unlistedId(stack, mentioned);
                    if (id != null) {
                        found.add(id);
                    }
                }
            }
        }
        return new ArrayList<String>(found);
    }

    /** "modid:name:meta" eines Erzblocks, der nicht in der Liste steht - sonst null. */
    private static String unlistedId(ItemStack stack, Set<IBlockState> mentioned) {
        try {
            if (stack.isEmpty()) {
                return null;
            }
            Block block = Block.getBlockFromItem(stack.getItem());
            if (block == null || block == Blocks.AIR || block instanceof BlockElementOre) {
                return null; // kein Block - milifis eigene Erze ordnet milifi selbst zu
            }
            int meta = stack.getMetadata();
            if (meta == OreDictionary.WILDCARD_VALUE) {
                for (IBlockState state : block.getBlockState().getValidStates()) {
                    if (mentioned.contains(state)) {
                        return null;
                    }
                }
                return String.valueOf(block.getRegistryName());
            }
            IBlockState state = state(block, meta);
            return state == null || mentioned.contains(state) ? null : block.getRegistryName() + ":" + meta;
        } catch (RuntimeException e) {
            return null; // nur fuer den Hinweis
        }
    }

    /**
     * Die Gesamtmenge einer Erzart - siehe oben, gerechnet in normalen Erzen: Die
     * Menge eines minderen zaehlt 1/3. Zu verteilen gibt es nur etwas, wenn sie
     * ueber 0 liegt.
     */
    static boolean amount(Kind kind) {
        double sum = 0;
        int given = 0;
        for (Variant v : kind.variants) {
            if (v.line.amount != null) {
                sum += v.poor ? v.line.amount * POOR_VALUE : v.line.amount;
                given++;
            }
        }
        if (given > 0) {
            kind.total = sum / given;
            kind.basis = given == 1 ? "Menge aus der Liste" : "Mittel aus " + given + " Mengen der Liste";
        } else if (kind.element != null && crustIn(kind.dimension) && inCrust(kind.element)) {
            kind.total = ElementWorldGen.blocksPerChunk(kind.element);
            kind.basis = "Erdkruste, " + ppm(kind.element.ppm) + " ppm";
        } else {
            kind.total = 0;
            kind.basis = kind.element == null ? "kein Element und keine Menge in der Liste"
                    : !crustIn(kind.dimension) ? "Erdkruste gilt " + inDimension(kind.dimension)
                    + " nicht, keine Menge in der Liste"
                    : "bei milifi kein Erz (" + kind.element.origin + ") und keine Menge in der Liste";
            return false;
        }
        if (!(kind.total > 0)) {
            kind.basis = kind.basis + ", ergibt kein Erz";
            kind.total = 0;
            return false;
        }
        return true;
    }

    /**
     * Gilt fuer das Element die Regel der Erdkruste? Fuer alles, was in echt in
     * Erzen steckt - auch Eisen und Gold (VANILLA) und die Nebenprodukte (Cobalt,
     * Osmium, Iridium). Nicht fuer Silicium, Gase und Quecksilber: Silicium steckt
     * in jedem Gestein, als Erz waere es nach der Kruste fuenfmal so haeufig wie
     * Eisen; milifi gibt ihm keins (UNSOURCED).
     */
    static boolean inCrust(Element e) {
        return e.origin == Element.Origin.ORE || e.origin == Element.Origin.VANILLA
                || e.origin == Element.Origin.BYPRODUCT;
    }

    /** "56.300", "2,3", "0,0015" */
    static String ppm(double ppm) {
        if (ppm >= 10) {
            return String.format(Locale.GERMANY, "%,.0f", ppm);
        }
        return new java.math.BigDecimal(ppm).round(new java.math.MathContext(3)).stripTrailingZeros().toPlainString()
                .replace('.', ',');
    }

    // ------------------------------------------------------------------ Datei fuer CoFH World

    /** Ein Zustand fuer CoFH World: Name und Eigenschaften. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static String stateJson(IBlockState state) {
        StringBuilder out = new StringBuilder();
        out.append("{\"name\": ").append(quote(String.valueOf(state.getBlock().getRegistryName())));
        if (!state.getProperties().isEmpty()) {
            out.append(", \"properties\": {");
            boolean first = true;
            for (Map.Entry<IProperty<?>, Comparable<?>> entry : state.getProperties().entrySet()) {
                IProperty property = entry.getKey();
                out.append(first ? "" : ", ").append(quote(property.getName())).append(": ")
                        .append(quote(property.getName((Comparable) entry.getValue())));
                first = false;
            }
            out.append('}');
        }
        return out.append('}').toString();
    }

    static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /**
     * Die Datei: je Variante ein Eintrag in ihrer Dimension, dazu die
     * Vanilla-Erze aus 00_minecraft.json; exklusiv fuer TSITL.
     *
     * @param vanilla  {Name, Eintrag als JSON} - siehe vanilla()
     * @param takeover Dimensionen der Erzuebernahme, leer: keine
     */
    static String json(List<Kind> kinds, List<String[]> vanilla, Collection<Integer> takeover) {
        return json(kinds, vanilla, takeover, Collections.<Integer, Integer>emptyMap());
    }

    /**
     * @param like Dimensionen wie die Oberwelt mit Faktor: Die mit Faktor 1 stehen
     *             mit in den Eintraegen der Oberwelt, jeder andere Faktor bekommt
     *             eigene Eintraege mit so vielfachen Mengen
     */
    static String json(List<Kind> kinds, List<String[]> vanilla, Collection<Integer> takeover,
                       Map<Integer, Integer> like) {
        return json(kinds, vanilla, takeover, like, false);
    }

    /**
     * @param dense dazu je Erzart der Oberwelt, des Nethers und des Ends eine Kopie mit doppelten Mengen,
     *              die zuerst in keiner Dimension gilt - fuer Mystcraft-Zeitalter mit "Dichte Erze" und
     *              RFTools-Dimensionen mit "OresAPlenty" (OreAges traegt sie zur Laufzeit ein)
     */
    static String json(List<Kind> kinds, List<String[]> vanilla, Collection<Integer> takeover,
                       Map<Integer, Integer> like, boolean dense) {
        Map<Integer, List<Integer>> groups = byFactor(like);
        StringBuilder out = new StringBuilder();
        out.append("// Gleiche Erze verschiedener Mods gleich oft - von milifi bei jedem Start aus\n");
        out.append("// config/").append(LIST).append(" neu geschrieben, siehe OreBalance. In Cubic-Chunks-Welten kommen diese\n");
        out.append("// Bloecke dort nur noch aus dieser Datei (\"").append(EXCLUSIVE_KEY).append("\", TSITL). Wer die Datei selbst\n");
        out.append("// pflegen will: \"").append(ElementWorldGen.AUTO_KEY).append("\" auf false setzen.\n");
        if (!takeover.isEmpty()) {
            out.append("// Erzuebernahme: In den Dimensionen unter \"").append(TAKEOVER_KEY)
                    .append("\" entstehen Erze nur aus dieser Datei.\n");
        }
        out.append("{\n");
        out.append("\t\"").append(ElementWorldGen.AUTO_KEY).append("\": true,\n");
        out.append("\t\"").append(EXCLUSIVE_KEY).append("\": true,\n");
        if (!takeover.isEmpty()) {
            out.append("\t\"").append(TAKEOVER_KEY).append("\": [");
            boolean firstDim = true;
            for (Integer dim : takeover) {
                out.append(firstDim ? "" : ", ").append(dim);
                firstDim = false;
            }
            out.append("],\n");
        }
        out.append("\t\"dependencies\": \"milifi\",\n");
        out.append("\t\"populate\": {");
        boolean first = true;
        Set<String> names = new HashSet<String>();
        for (Kind kind : kinds) {
            String key = kind.dimension == OVERWORLD ? kind.key : kind.key.substring(kind.key.indexOf(' ') + 1);
            key = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            String place = kind.dimension == OVERWORLD ? "" : kind.dimension == NETHER ? "nether_"
                    : kind.dimension == END ? "end_" : "dim" + kind.dimension + "_";
            // die Dimension der Erzart, in der Oberwelt mit denen wie die Oberwelt (Faktor 1) ...
            List<Integer> dims = new ArrayList<Integer>();
            dims.add(kind.dimension);
            if (kind.dimension == OVERWORLD && groups.containsKey(1)) {
                dims.addAll(groups.get(1));
            }
            first = entries(out, first, names, "milifi_erz_" + place + key, kind, 1, dims);
            if (dense && (kind.dimension == OVERWORLD || kind.dimension == NETHER || kind.dimension == END)) {
                first = entries(out, first, names, DENSE_PREFIX + place + key, kind, DENSE_FACTOR,
                        Collections.<Integer>emptyList());
            }
            // ... und je anderem Faktor eigene Eintraege mit so vielfachen Mengen
            if (kind.dimension == OVERWORLD) {
                for (Map.Entry<Integer, List<Integer>> group : groups.entrySet()) {
                    if (group.getKey() > 1) {
                        first = entries(out, first, names, "milifi_erz_x" + group.getKey() + "_" + key, kind,
                                group.getKey(), group.getValue());
                    }
                }
            }
        }
        for (String[] feature : vanilla) {
            if (!names.add(feature[0])) {
                continue;
            }
            out.append(first ? "\n" : ",\n");
            first = false;
            out.append("\t\t\"").append(feature[0]).append("\": ").append(feature[1].replace("\n", "\n\t\t"));
        }
        out.append("\n\t}\n");
        out.append("}\n");
        return out.toString();
    }

    /**
     * Je Variante einer Erzart ein Eintrag: Mengen mal factor, nur in dims.
     *
     * @return ob noch kein Eintrag in der Datei steht (fuer das Komma davor)
     */
    private static boolean entries(StringBuilder out, boolean first, Set<String> names, String base, Kind kind,
                                   int factor, List<Integer> dims) {
        ElementWorldGen.Vein normal = ElementWorldGen.vein(kind.normalAmount() * factor,
                ElementWorldGen.Placer.COFH_WORLD);
        double poorBlocks = kind.poorAmount() * factor;
        ElementWorldGen.Vein poor = poorBlocks > 0 ? ElementWorldGen.vein(poorBlocks, ElementWorldGen.Placer.COFH_WORLD)
                : null;
        int n = 0;
        for (Variant v : kind.variants) {
            ElementWorldGen.Vein vein = v.poor ? poor : normal;
            if (vein == null) {
                continue; // mindere Erze abgeschaltet
            }
            String name;
            do {
                name = base + "_" + (++n);
            } while (!names.add(name));
            out.append(first ? "\n" : ",\n");
            first = false;
            out.append("\t\t\"").append(name).append("\": {\n");
            out.append("\t\t\t\"enabled\": \"true\",\n");
            out.append("\t\t\t\"distribution\": \"uniform\",\n");
            out.append("\t\t\t\"generator\": {\n");
            out.append("\t\t\t\t\"block\": ").append(v.oreJson).append(",\n");
            out.append("\t\t\t\t\"material\": ").append(v.hostJson).append(",\n");
            out.append("\t\t\t\t\"cluster-size\": ").append(vein.size).append("\n");
            out.append("\t\t\t},\n");
            out.append("\t\t\t\"cluster-count\": ").append(vein.count).append(",\n");
            if (vein.chunkChance > 1) {
                out.append("\t\t\t\"chunk-chance\": ").append(vein.chunkChance).append(",\n");
            }
            out.append("\t\t\t\"min-height\": ").append(ElementWorldGen.MIN_Y).append(",\n");
            out.append("\t\t\t\"max-height\": ").append(ElementWorldGen.MAX_Y).append(",\n");
            out.append("\t\t\t\"retrogen\": \"false\",\n");
            out.append("\t\t\t\"biome\": \"all\",\n");
            out.append("\t\t\t\"dimension\": {\n");
            out.append("\t\t\t\t\"restriction\": \"whitelist\",\n");
            out.append("\t\t\t\t\"value\": [\n");
            for (int i = 0; i < dims.size(); i++) {
                out.append("\t\t\t\t\t").append(dims.get(i)).append(i + 1 < dims.size() ? ",\n" : "\n");
            }
            out.append("\t\t\t\t]\n");
            out.append("\t\t\t}\n");
            out.append("\t\t}");
        }
        return first;
    }

    /** Die Adern eines minderen Erzes: gleich viele, jede mit 1 / POOR_VALUE so vielen Bloecken (frueher). */
    static ElementWorldGen.Vein poorVein(ElementWorldGen.Vein normal) {
        return ElementWorldGen.richer(normal, 1 / POOR_VALUE, ElementWorldGen.Placer.COFH_WORLD);
    }

    /** Wie viele Bloecke ein minderes Erz im Vergleich zu einem normalen bekommt (Config, 0 bis 1). */
    static double poorShare() {
        double share = Milchmann77ConfigHandler.orePoorShare;
        return Double.isNaN(share) ? 0.25 : Math.max(0, Math.min(1, share));
    }

    /** Fuer den Bericht: die Adern der minderen Erze einer Erzart. */
    private static String poorText(Kind kind) {
        double amount = kind.poorAmount();
        if (amount <= 0) {
            return ", keine minderen Erze";
        }
        ElementWorldGen.Vein vein = ElementWorldGen.vein(amount, ElementWorldGen.Placer.COFH_WORLD);
        return ", mindere Erze je " + vein.count + (vein.count == 1 ? " Ader" : " Adern") + " zu " + vein.size
                + (vein.chunkChance > 1 ? " in jedem " + vein.chunkChance + ". Chunk" : "");
    }

    private static boolean write(File file, String json, Logger log) {
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                log.warn("Erze: Ordner {} laesst sich nicht anlegen - keine Erzverteilung.", dir);
                return false;
            }
            Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8);
            try {
                writer.write(json);
            } finally {
                writer.close();
            }
            return true;
        } catch (IOException e) {
            log.warn("Erze: {} laesst sich nicht schreiben - keine Erzverteilung.", file, e);
            return false;
        }
    }

    // ------------------------------------------------------------------ Vanilla-Erze aus 00_minecraft.json

    /** Je Dimension die Bloecke (modid:name), die milifi schon mit eigener Menge verteilt. */
    static Map<Integer, Set<String>> covered(List<Kind> balanced) {
        Map<Integer, Set<String>> covered = new HashMap<Integer, Set<String>>();
        for (Kind kind : balanced) {
            Set<String> set = covered.get(kind.dimension);
            if (set == null) {
                covered.put(kind.dimension, set = new HashSet<String>());
            }
            for (Variant v : kind.variants) {
                Object[] id = blockId(v.line.id);
                if (id != null) {
                    set.add((String) id[0]);
                }
            }
        }
        return covered;
    }

    /**
     * 00_minecraft.json - null, wenn sie fehlt oder sich nicht lesen laesst.
     *
     * @param needed fuer die Erzuebernahme gebraucht: dann mit Warnung
     */
    private static JsonObject readVanilla(File source, boolean needed, Logger log) {
        if (!source.isFile()) {
            if (needed) {
                log.warn("Erze: {} fehlt - die Vanilla-Erze entstehen in den Dimensionen der Erzuebernahme nur mit "
                        + "Menge in {}.", source, LIST);
            }
            return null;
        }
        try {
            Reader reader = Files.newBufferedReader(source.toPath(), StandardCharsets.UTF_8);
            try {
                JsonReader json = new JsonReader(reader);
                json.setLenient(true);
                return new JsonParser().parse(json).getAsJsonObject();
            } finally {
                reader.close();
            }
        } catch (IOException | RuntimeException e) {
            if (needed) {
                log.warn("Erze: {} laesst sich nicht lesen - die Vanilla-Erze entstehen in den Dimensionen der "
                        + "Erzuebernahme nur mit Menge in {}.", source, LIST, e);
            }
            return null;
        }
    }

    /** Die Erz-Eintraege von 00_minecraft.json, die eingeschaltet sind: {Name, Eintrag}. */
    private static List<Map.Entry<String, JsonObject>> vanillaOres(JsonObject root,
                                                                  java.util.function.Predicate<String> isOre,
                                                                  Map<String, Set<String>> ores) {
        List<Map.Entry<String, JsonObject>> features = new ArrayList<Map.Entry<String, JsonObject>>();
        JsonElement populate = root.get("populate");
        if (populate == null || !populate.isJsonObject()) {
            return features;
        }
        for (Map.Entry<String, JsonElement> entry : populate.getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject feature = entry.getValue().getAsJsonObject();
            JsonElement enabled = feature.get("enabled");
            if (enabled != null && enabled.isJsonPrimitive() && "false".equalsIgnoreCase(enabled.getAsString().trim())) {
                continue;
            }
            JsonElement generator = feature.get("generator");
            Set<String> blocks = new TreeSet<String>();
            if (generator != null && generator.isJsonObject()) {
                for (String name : blockNames(generator.getAsJsonObject().get("block"))) {
                    if (isOre.test(name)) {
                        blocks.add(name);
                    }
                }
            }
            if (!blocks.isEmpty()) {
                features.add(new java.util.AbstractMap.SimpleEntry<String, JsonObject>(entry.getKey(), feature));
                ores.put(entry.getKey(), blocks);
            }
        }
        return features;
    }

    /**
     * Die Dimensionen des Gesteins ("material") eines Eintrags - null, wenn keins
     * dasteht oder milifi eins davon nicht kennt.
     */
    static Set<Integer> hostDimensions(JsonObject feature) {
        JsonElement generator = feature.get("generator");
        JsonElement material = generator != null && generator.isJsonObject()
                ? generator.getAsJsonObject().get("material") : null;
        List<String> names = blockNames(material);
        if (names.isEmpty()) {
            return null;
        }
        Set<Integer> dims = new TreeSet<Integer>();
        for (String name : names) {
            Integer dim = HOST_DIMENSION.get(name);
            if (dim == null) {
                return null;
            }
            dims.add(dim);
        }
        return dims;
    }

    /**
     * Je Vanilla-Erz die Dimensionen, in denen es nach 00_minecraft.json entsteht:
     * die seines Gesteins - Netherquarz im Netherrack nur im Nether. Steht ein Erz
     * in einem Eintrag mit unbekanntem Gestein, gilt fuer es keine Grenze.
     */
    static Map<String, Set<Integer>> vanillaHosts(JsonObject root, java.util.function.Predicate<String> isOre) {
        Map<String, Set<Integer>> hosts = new HashMap<String, Set<Integer>>();
        Set<String> free = new HashSet<String>();
        Map<String, Set<String>> ores = new HashMap<String, Set<String>>();
        for (Map.Entry<String, JsonObject> feature : vanillaOres(root, isOre, ores)) {
            Set<Integer> dims = hostDimensions(feature.getValue());
            for (String block : ores.get(feature.getKey())) {
                if (dims == null) {
                    free.add(block);
                } else {
                    Set<Integer> set = hosts.get(block);
                    if (set == null) {
                        hosts.put(block, set = new TreeSet<Integer>());
                    }
                    set.addAll(dims);
                }
            }
        }
        hosts.keySet().removeAll(free);
        return hosts;
    }

    /**
     * Die Erz-Eintraege aus 00_minecraft.json fuer milifis Datei: unveraendert,
     * nur auf die Dimensionen der Uebernahme beschraenkt, in denen es ihr Gestein
     * gibt und milifi diese Bloecke nicht schon selbst verteilt, und ohne
     * Nachgenerierung.
     *
     * @param fromVanilla hierhin je Dimension die Bloecke, die so aus 00_minecraft.json kommen
     * @return {Name, Eintrag als JSON}
     */
    static List<String[]> vanilla(JsonObject root, Map<Integer, Set<String>> covered, Set<Integer> takeover,
                                  java.util.function.Predicate<String> isOre, Map<Integer, Set<String>> fromVanilla,
                                  List<String> report) {
        return vanilla(root, covered, takeover, Collections.<Integer, Integer>emptyMap(), isOre, fromVanilla, report);
    }

    /**
     * @param like Dimensionen wie die Oberwelt mit Faktor: Wo ein Eintrag in der
     *             Oberwelt gilt, gilt er auch dort - mit Faktor 1 im selben
     *             Eintrag, sonst in einer Kopie mit so vielfacher cluster-count
     */
    static List<String[]> vanilla(JsonObject root, Map<Integer, Set<String>> covered, Set<Integer> takeover,
                                  Map<Integer, Integer> like, java.util.function.Predicate<String> isOre,
                                  Map<Integer, Set<String>> fromVanilla, List<String> report) {
        return vanilla(root, covered, takeover, like, isOre, fromVanilla, report, false);
    }

    /** @param dense dazu je Eintrag eine Kopie mit doppelter cluster-count in keiner Dimension (OreAges) */
    static List<String[]> vanilla(JsonObject root, Map<Integer, Set<String>> covered, Set<Integer> takeover,
                                  Map<Integer, Integer> like, java.util.function.Predicate<String> isOre,
                                  Map<Integer, Set<String>> fromVanilla, List<String> report, boolean dense) {
        Map<Integer, List<Integer>> groups = byFactor(like);
        List<String[]> features = new ArrayList<String[]>();
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Map<String, Set<String>> oresOf = new HashMap<String, Set<String>>();
        // nur Erze - Erde, Kies, Granit ... bleiben in 00_minecraft.json
        for (Map.Entry<String, JsonObject> entry : vanillaOres(root, isOre, oresOf)) {
            JsonObject feature = entry.getValue();
            Set<String> ores = oresOf.get(entry.getKey());
            Set<Integer> home = hostDimensions(feature);
            List<Integer> dims = new ArrayList<Integer>();
            for (int dim : dimensions(feature.get("dimension"), takeover)) {
                if (home != null && !home.contains(dim)) {
                    continue; // kein solches Gestein dort: Netherquarz nicht in Oberwelt und End
                }
                Set<String> own = covered.get(dim);
                if (own == null || !own.containsAll(ores)) {
                    dims.add(dim);
                }
            }
            if (dims.isEmpty()) {
                continue;
            }
            boolean overworld = dims.contains(OVERWORLD);
            if (overworld && groups.containsKey(1)) {
                dims.addAll(groups.get(1)); // wie die Oberwelt
            }
            String key = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            List<String> where = new ArrayList<String>();
            features.add(new String[] {VANILLA_PREFIX + key, gson.toJson(copy(feature, dims, 1, ores, fromVanilla, where))});
            if (dense && (overworld || dims.contains(NETHER) || dims.contains(END))) {
                List<Integer> none = Collections.<Integer>emptyList();
                List<String> unused = new ArrayList<String>();
                JsonObject twice = copy(feature, none, DENSE_FACTOR, ores, fromVanilla, unused);
                if (twice != null) {
                    features.add(new String[] {VANILLA_DENSE_PREFIX + key, gson.toJson(twice)});
                } else {
                    JsonObject single = copy(feature, none, 1, ores, fromVanilla, unused);
                    for (int i = 1; i <= DENSE_FACTOR; i++) {
                        features.add(new String[] {VANILLA_DENSE_PREFIX + key + "_" + i, gson.toJson(single)});
                    }
                }
            }
            if (overworld) {
                for (Map.Entry<Integer, List<Integer>> group : groups.entrySet()) {
                    int factor = group.getKey();
                    if (factor <= 1) {
                        continue;
                    }
                    List<String> many = new ArrayList<String>();
                    JsonObject scaled = copy(feature, group.getValue(), factor, ores, fromVanilla, many);
                    String name = VANILLA_PREFIX + "x" + factor + "_" + key;
                    if (scaled != null) {
                        features.add(new String[] {name, gson.toJson(scaled)});
                    } else {
                        // cluster-count laesst sich nicht vervielfachen: dann der Eintrag so oft
                        JsonObject single = copy(feature, group.getValue(), 1, ores, fromVanilla, many);
                        for (int i = 1; i <= factor; i++) {
                            features.add(new String[] {name + "_" + i, gson.toJson(single)});
                        }
                    }
                    for (String dim : many) {
                        where.add(dim + " mal " + factor);
                    }
                }
            }
            report.add(entry.getKey() + " (" + String.join(", ", where) + ")");
        }
        return features;
    }

    /**
     * Ein Eintrag aus 00_minecraft.json fuer milifis Datei: nur in dims, ohne
     * Nachgenerierung, cluster-count mal factor - null, wenn die sich nicht
     * vervielfachen laesst (weder Zahl noch {"min", "max"}).
     *
     * @param where hierhin die Namen der Dimensionen
     */
    static JsonObject copy(JsonObject feature, List<Integer> dims, int factor, Set<String> ores,
                           Map<Integer, Set<String>> fromVanilla, List<String> where) {
        JsonObject copy = new JsonParser().parse(feature.toString()).getAsJsonObject();
        if (factor != 1) {
            JsonElement count = scaled(copy.get("cluster-count"), factor);
            if (count == null) {
                return null;
            }
            copy.add("cluster-count", count);
        }
        JsonObject dimension = new JsonObject();
        dimension.addProperty("restriction", "whitelist");
        com.google.gson.JsonArray values = new com.google.gson.JsonArray();
        for (int dim : dims) {
            values.add(new com.google.gson.JsonPrimitive(dim));
            where.add(dimensionName(dim));
            Set<String> set = fromVanilla.get(dim);
            if (set == null) {
                fromVanilla.put(dim, set = new HashSet<String>());
            }
            set.addAll(ores);
        }
        dimension.add("value", values);
        copy.add("dimension", dimension);
        copy.addProperty("retrogen", "false");
        return copy;
    }

    /** cluster-count mal factor: eine Zahl oder {"min", "max"} - sonst null. */
    static JsonElement scaled(JsonElement count, int factor) {
        if (count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber()) {
            return times(count, factor);
        }
        if (count != null && count.isJsonObject()) {
            JsonObject range = count.getAsJsonObject();
            JsonElement min = range.get("min");
            JsonElement max = range.get("max");
            if (range.size() == 2 && min != null && max != null && min.isJsonPrimitive() && max.isJsonPrimitive()
                    && min.getAsJsonPrimitive().isNumber() && max.getAsJsonPrimitive().isNumber()) {
                JsonObject result = new JsonObject();
                result.add("min", times(min, factor));
                result.add("max", times(max, factor));
                return result;
            }
        }
        return null;
    }

    private static JsonElement times(JsonElement number, int factor) {
        double value = number.getAsDouble() * factor;
        if (value == Math.rint(value) && Math.abs(value) < Integer.MAX_VALUE) {
            return new com.google.gson.JsonPrimitive((int) value);
        }
        return new com.google.gson.JsonPrimitive(value);
    }

    /** Die Bloecke unter "block": Name, {"name": ...} oder eine Liste davon; ohne Mod-ID ist es Minecraft. */
    static List<String> blockNames(JsonElement block) {
        List<String> names = new ArrayList<String>();
        if (block == null || block.isJsonNull()) {
            return names;
        }
        if (block.isJsonArray()) {
            for (JsonElement entry : block.getAsJsonArray()) {
                names.addAll(blockNames(entry));
            }
            return names;
        }
        String name = null;
        if (block.isJsonPrimitive()) {
            name = block.getAsString();
        } else if (block.isJsonObject() && block.getAsJsonObject().has("name")) {
            name = block.getAsJsonObject().get("name").getAsString();
        }
        if (name != null && !name.trim().isEmpty()) {
            name = name.trim().toLowerCase(Locale.ROOT);
            names.add(name.indexOf(':') < 0 ? "minecraft:" + name : name);
        }
        return names;
    }

    /** Die Dimensionen aus candidates, in denen ein Eintrag mit dieser "dimension"-Angabe entsteht. */
    static List<Integer> dimensions(JsonElement dimension, Collection<Integer> candidates) {
        List<Integer> result = new ArrayList<Integer>();
        String restriction = "none";
        Set<Integer> values = new HashSet<Integer>();
        if (dimension != null && dimension.isJsonPrimitive()) {
            if (dimension.getAsJsonPrimitive().isNumber()) {
                restriction = "whitelist";
                values.add(dimension.getAsInt());
            }
            // "all" und alles andere: ueberall
        } else if (dimension != null && dimension.isJsonArray()) {
            restriction = "whitelist";
            for (JsonElement value : dimension.getAsJsonArray()) {
                values.add(value.getAsInt());
            }
        } else if (dimension != null && dimension.isJsonObject()) {
            JsonObject object = dimension.getAsJsonObject();
            if (object.has("restriction")) {
                restriction = object.get("restriction").getAsString().trim().toLowerCase(Locale.ROOT);
            }
            JsonElement value = object.get("value");
            if (value != null && value.isJsonArray()) {
                for (JsonElement entry : value.getAsJsonArray()) {
                    values.add(entry.getAsInt());
                }
            } else if (value != null && value.isJsonPrimitive()) {
                values.add(value.getAsInt());
            }
        }
        for (Integer dim : candidates) {
            boolean listed = values.contains(dim);
            if ("whitelist".equals(restriction) ? listed : !"blacklist".equals(restriction) || !listed) {
                result.add(dim);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ Bericht im Log

    private static void report(Logger log, int lines, List<Kind> balanced, List<Kind> unchanged,
                               Map<Kind, List<String>> unlisted, int elsewhere, List<String> problems,
                               List<String> vanilla, Map<Integer, Set<String>> fromVanilla, Set<Integer> takeover,
                               boolean written) {
        int variants = 0;
        for (Kind kind : balanced) {
            variants += kind.variants.size();
        }
        log.info("Erze: {} Zeilen in {}, {} Erzarten mit {} Varianten gleich verteilt{}:", lines, LIST,
                balanced.size(), variants, written ? "" : " (Datei nicht geschrieben)");
        for (Kind kind : balanced) {
            ElementWorldGen.Vein vein = ElementWorldGen.vein(kind.normalAmount(), ElementWorldGen.Placer.COFH_WORLD);
            log.info("Erze:   {}: {} ({}), {} {} je {} {} zu {}{}{} - {}", kind.label,
                    ElementWorldGen.describe(kind.total), kind.basis, kind.variants.size(),
                    kind.variants.size() == 1 ? "Variante" : "Varianten", vein.count, vein.count == 1 ? "Ader" : "Adern",
                    vein.size, vein.chunkChance > 1 ? " in jedem " + vein.chunkChance + ". Chunk" : " je Chunk",
                    kind.hasPoor() ? poorText(kind) : "", String.join(", ", ids(kind)));
        }
        if (!vanilla.isEmpty()) {
            log.info("Erze: Vanilla aus {}: {}", VANILLA_SOURCE, String.join(", ", vanilla));
        }
        Map<Integer, List<String>> missing = new java.util.TreeMap<Integer, List<String>>();
        List<String> kept = new ArrayList<String>();
        for (Kind kind : unchanged) {
            String entry = kind.label + " (" + String.join(", ", ids(kind)) + ")";
            Set<String> vanillaHere = fromVanilla.get(kind.dimension);
            if (vanillaHere != null && vanillaHere.containsAll(blocks(kind))) {
                continue; // kommt so, wie es in 00_minecraft.json steht
            }
            if (takeover.contains(kind.dimension) && written) {
                List<String> list = missing.get(kind.dimension);
                if (list == null) {
                    missing.put(kind.dimension, list = new ArrayList<String>());
                }
                list.add(entry);
            } else {
                kept.add(entry);
            }
        }
        for (Map.Entry<Integer, List<String>> entry : missing.entrySet()) {
            log.info("Erze: ohne Menge in {} - entstehen {} nicht: {}", LIST, inDimension(entry.getKey()),
                    String.join("; ", entry.getValue()));
        }
        if (!kept.isEmpty()) {
            log.info("Erze: bleiben, wie sie sind (keine Menge in der Liste, kein Element nach der Erdkruste): {}",
                    String.join("; ", kept));
        }
        boolean overworldTakeover = takeover.contains(OVERWORLD) && written;
        for (Map.Entry<Kind, List<String>> entry : unlisted.entrySet()) {
            log.info("Erze: {} gibt es auch als {} - nicht in {}, {}", entry.getKey().label,
                    String.join(", ", entry.getValue()), LIST, overworldTakeover
                            ? "entsteht in der Oberwelt nicht" : "entsteht weiter auf eigene Weise neben der Verteilung");
        }
        if (elsewhere > 0) {
            log.info("Erze: {} Zeilen fuer andere Dimensionen (anderes oder kein Gestein) - die bleiben, wie sie sind",
                    elsewhere);
        }
        for (String problem : problems) {
            log.info("Erze: uebergangen - {}", problem);
        }
    }

    /** Die Bloecke (modid:name) der Varianten. */
    private static Set<String> blocks(Kind kind) {
        Set<String> blocks = new HashSet<String>();
        for (Variant v : kind.variants) {
            Object[] id = blockId(v.line.id);
            if (id != null) {
                blocks.add((String) id[0]);
            }
        }
        return blocks;
    }

    /** "in der Oberwelt", "im Nether", "im End", "in Dimension 7". */
    static String inDimension(int dimension) {
        return dimension == OVERWORLD ? "in der Oberwelt" : dimension == NETHER ? "im Nether" : dimension == END
                ? "im End" : "in Dimension " + dimension;
    }

    /** "im Nether", "in der Oberwelt und im End" ... */
    static String inDimensions(Collection<Integer> dimensions) {
        List<String> parts = new ArrayList<String>();
        for (int dim : new TreeSet<Integer>(dimensions)) {
            parts.add(inDimension(dim));
        }
        if (parts.size() <= 1) {
            return parts.isEmpty() ? "nirgends" : parts.get(0);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " und " + parts.get(parts.size() - 1);
    }

    private static List<String> ids(Kind kind) {
        List<String> ids = new ArrayList<String>();
        for (Variant v : kind.variants) {
            ids.add(v.line.id);
        }
        return ids;
    }
}
