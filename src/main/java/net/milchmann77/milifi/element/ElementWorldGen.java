package net.milchmann77.milifi.element;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.apache.logging.log4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import net.minecraft.block.state.IBlockState;
import net.minecraft.block.state.pattern.BlockMatcher;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraftforge.fml.common.IWorldGenerator;

/**
 * Die Erze in der Welt - so haeufig, wie ihr Element in der Erdkruste ist.
 *
 * Masstab ist Eisen: 56 300 ppm, und Minecraft legt davon 20 Adern zu 9 je Chunk
 * an, die im Mittel 6,8 Bloecke haben - rund 136 Eisenerz je Chunk. Ein Element
 * mit der Haeufigkeit h bekommt 136 * h / 56 300 Bloecke je Chunk, genau im
 * Verhaeltnis der Erdkruste: Calcium drei Viertel so viel wie Eisen, Thorium
 * einen Block in 43 Chunks, Antimon (0,2 ppm) einen in rund 2 000.
 *
 * Eine Ader legt weniger Bloecke, als ihre Groesse sagt - eine der Groesse 4 im
 * Mittel nur 2, eine der Groesse 3 bei Minecraft fast nie einen. Darum rechnet
 * milifi mit dem, was eine Ader wirklich legt (gemessen, siehe Placer), und
 * nimmt keine Adern unter 4.
 *
 * Die Adern liegen gleichmaessig zwischen y = 1 und 255. Weil dort meist nur das
 * untere Viertel Stein ist, gibt es viermal so viele Versuche - die oberhalb
 * des Gesteins gehen ins Leere.
 *
 * Erzeugt wird ueber CoFH World: milifi schreibt bei jedem Start
 * config/cofh/world/milifi_elements.json mit den Erzen, die gerade fehlen. Wer
 * die Datei selbst pflegen will, setzt darin "milifi-auto" auf false - dann
 * bleibt sie, wie sie ist. Ohne CoFH World legt milifi die Erze selbst an.
 */
public final class ElementWorldGen {

    static final double IRON_PPM = 56300;

    /** Eisen in Minecraft: 20 Adern zu 9 je Chunk, die im Mittel 6,78 Bloecke legen. */
    static final double IRON_BLOCKS_PER_CHUNK = 20 * 6.78;

    static final int MIN_Y = 1;
    static final int MAX_Y = 255;

    /** Von 255 Hoehen ist meist nur ein Viertel Stein. */
    static final double STONE_SHARE = 0.25;

    /** Kleinste und groesste Ader - groesser nur fuer mindere Erze, siehe richer. */
    static final int MIN_SIZE = 4;
    static final int MAX_SIZE = 8;

    /** So genau sollen die Bloecke je Chunk im Mittel stimmen. */
    static final double TOLERANCE = 0.15;

    public static final String FILE_NAME = "milifi_elements.json";
    public static final String AUTO_KEY = "milifi-auto";

    private ElementWorldGen() {
    }

    /**
     * Wer die Adern legt. Die beiden legen bei gleicher Groesse verschieden viele
     * Bloecke - im Mittel so viele (gemessen mit je 400 000 Adern im Stein, fuer
     * die Groessen 4 bis 32).
     */
    public enum Placer {
        /** Minecrafts WorldGenMinable - milifi selbst, ohne CoFH World */
        MINECRAFT(2.00, 3.16, 4.06, 4.96, 5.70, 6.78, 8.41, 10.02, 11.61, 13.42, 15.25, 17.26, 19.57, 22.15,
                25.33, 29.03, 32.87, 36.81, 40.99, 45.67, 50.66, 55.87, 61.30, 67.23, 73.65, 80.52, 87.86, 95.69, 103.78),
        /** der "cluster" von CoFH World */
        COFH_WORLD(2.39, 3.63, 4.40, 5.17, 5.80, 7.16, 9.01, 10.54, 11.99, 13.79, 15.56, 17.66, 20.08, 22.73,
                25.97, 29.59, 33.29, 37.23, 41.54, 46.39, 51.43, 56.56, 61.87, 67.79, 74.31, 81.24, 88.66, 96.46, 104.53);

        private final double[] yield;

        Placer(double... yield) {
            this.yield = yield;
        }

        /** Bloecke, die eine Ader dieser Groesse im Mittel legt. */
        public double yield(int size) {
            return yield[size - MIN_SIZE];
        }

        /** Die groesste gemessene Ader. */
        public int maxSize() {
            return MIN_SIZE + yield.length - 1;
        }
    }

    /** Eine Erzader: so viele Bloecke, so viele Versuche je Chunk - bei Seltenem nur in jedem n-ten Chunk. */
    public static final class Vein {
        public final int size;
        public final int count;

        /** 1 = jeder Chunk, n = im Schnitt jeder n-te */
        public final int chunkChance;

        Vein(int size, int count, int chunkChance) {
            this.size = size;
            this.count = count;
            this.chunkChance = chunkChance;
        }

        /** Erzbloecke je Chunk, die damit im Mittel entstehen. */
        public double blocksPerChunk(Placer placer) {
            return count * placer.yield(size) * STONE_SHARE / chunkChance;
        }
    }

    /** Erzbloecke je Chunk im Gestein, die das Element haben soll - im Verhaeltnis zu Eisen. */
    public static double blocksPerChunk(Element e) {
        return IRON_BLOCKS_PER_CHUNK * Math.max(0, e.ppm) / IRON_PPM;
    }

    /** "100 Erzbloecke je Chunk", "2,5 Erzbloecke je Chunk" oder "ein Erzblock in 2076 Chunks". */
    public static String describe(double blocksPerChunk) {
        if (blocksPerChunk >= 10) {
            return String.format(Locale.ROOT, "%.0f Erzbloecke je Chunk", blocksPerChunk);
        }
        if (blocksPerChunk >= 0.5) {
            return String.format(Locale.GERMANY, "%.1f Erzbloecke je Chunk", blocksPerChunk);
        }
        if (blocksPerChunk <= 0) {
            return "kein Erz";
        }
        return "ein Erzblock in " + Math.round(1 / blocksPerChunk) + " Chunks";
    }

    /**
     * Die Adern fuer ein Element. Die Zahl der Versuche je Chunk ist selten ganz;
     * statt einfach zu runden - 1,5 wuerde zu 2 und machte das Erz ein Drittel
     * haeufiger - nimmt milifi den kleinsten Bruch, der auf 15 % genau ist: 3 Adern
     * in jedem 2. Chunk fuer 1,5, eine in jedem 7. fuer 0,14.
     */
    public static Vein vein(Element e, Placer placer) {
        return vein(blocksPerChunk(e), placer);
    }

    /** Die Adern fuer so viele Erzbloecke je Chunk (siehe oben) - auch fuer die Erzverteilung (OreBalance). */
    public static Vein vein(double blocks, Placer placer) {
        int size = blocks >= 40 ? 8 : blocks >= 10 ? 6 : blocks >= 3 ? 5 : MIN_SIZE;
        double attempts = blocks / STONE_SHARE / placer.yield(size);
        int bestCount = 1;
        int bestChance = 1;
        double bestError = Double.MAX_VALUE;
        if (attempts >= 1) {
            for (int chance = 1; chance <= 4; chance++) {
                int count = (int) Math.max(1, Math.round(attempts * chance));
                double error = Math.abs(count / (double) chance - attempts) / attempts;
                if (error < bestError - 1e-12) {
                    bestCount = count;
                    bestChance = chance;
                    bestError = error;
                }
                if (error <= TOLERANCE) {
                    break;
                }
            }
        } else {
            for (int count = 1; count <= 3; count++) {
                int chance = (int) Math.max(1, Math.round(count / attempts));
                double error = Math.abs(count / (double) chance - attempts) / attempts;
                if (error < bestError - 1e-12) {
                    bestCount = count;
                    bestChance = chance;
                    bestError = error;
                }
                if (error <= TOLERANCE) {
                    break;
                }
            }
        }
        return new Vein(size, bestCount, bestChance);
    }

    /**
     * Gleich viele Adern, nur legt jede factor-mal so viele Bloecke - so nah, wie
     * es mit ganzen Groessen geht. Bis 14.12.2026 fuer mindere Erze (OreBalance.poorVein:
     * Adern mit 1 / POOR_VALUE-mal so vielen Bloecken), heute nur noch zum Vergleich.
     */
    public static Vein richer(Vein vein, double factor, Placer placer) {
        double target = placer.yield(vein.size) * factor;
        int best = vein.size;
        for (int size = MIN_SIZE; size <= placer.maxSize(); size++) {
            if (Math.abs(placer.yield(size) - target) < Math.abs(placer.yield(best) - target)) {
                best = size;
            }
        }
        return new Vein(best, vein.count, vein.chunkChance);
    }

    /** Die Datei fuer CoFH World, im selben Aufbau wie die von Thermal Foundation. */
    public static String cofhWorldJson(Collection<Element> ores) {
        return cofhWorldJson(ores, java.util.Collections.<Element>emptySet());
    }

    /**
     * @param notInOverworld Elemente, deren Erze in der Oberwelt aus der
     *                       Erzverteilung kommen (OreBalance) - hier dann nur in
     *                       den anderen Dimensionen
     */
    public static String cofhWorldJson(Collection<Element> ores, java.util.Set<Element> notInOverworld) {
        return cofhWorldJson(ores, notInOverworld, java.util.Collections.<Integer>emptySet());
    }

    /**
     * @param overworldLike Dimensionen wie die Oberwelt: Die Erze von
     *                      notInOverworld kommen dort auch aus der Erzverteilung
     */
    public static String cofhWorldJson(Collection<Element> ores, java.util.Set<Element> notInOverworld,
                                       Collection<Integer> overworldLike) {
        StringBuilder out = new StringBuilder();
        out.append("// Erze der chemischen Elemente, die das Modpack nicht hat - von milifi bei jedem Start neu geschrieben.\n");
        out.append("// Haeufigkeit nach der Erdkruste (CRC), siehe ElementWorldGen. Wer die Datei selbst pflegen\n");
        out.append("// will: \"").append(AUTO_KEY).append("\" auf false setzen, dann laesst milifi sie in Ruhe.\n");
        out.append("{\n");
        out.append("\t\"").append(AUTO_KEY).append("\": true,\n");
        out.append("\t\"dependencies\": \"milifi\",\n");
        out.append("\t\"populate\": {");
        boolean first = true;
        for (Element e : ores) {
            Vein vein = vein(e, Placer.COFH_WORLD);
            out.append(first ? "\n" : ",\n");
            first = false;
            out.append("\t\t\"milifi_").append(e.key()).append("\": {\n");
            out.append("\t\t\t\"enabled\": \"true\",\n");
            out.append("\t\t\t\"distribution\": \"uniform\",\n");
            out.append("\t\t\t\"generator\": {\n");
            out.append("\t\t\t\t\"block\": {\n");
            out.append("\t\t\t\t\t\"name\": \"milifi:element_ore_").append(e.z >> 4).append("\",\n");
            out.append("\t\t\t\t\t\"properties\": {\n");
            out.append("\t\t\t\t\t\t\"element\": \"").append(e.z & 15).append("\"\n");
            out.append("\t\t\t\t\t}\n");
            out.append("\t\t\t\t},\n");
            out.append("\t\t\t\t\"material\": \"minecraft:stone\",\n");
            out.append("\t\t\t\t\"cluster-size\": ").append(vein.size).append("\n");
            out.append("\t\t\t},\n");
            out.append("\t\t\t\"cluster-count\": ").append(vein.count).append(",\n");
            if (vein.chunkChance > 1) {
                out.append("\t\t\t\"chunk-chance\": ").append(vein.chunkChance).append(",\n");
            }
            out.append("\t\t\t\"min-height\": ").append(MIN_Y).append(",\n");
            out.append("\t\t\t\"max-height\": ").append(MAX_Y).append(",\n");
            out.append("\t\t\t\"retrogen\": \"true\",\n");
            out.append("\t\t\t\"biome\": \"all\",\n");
            out.append("\t\t\t\"dimension\": {\n");
            out.append("\t\t\t\t\"restriction\": \"blacklist\",\n");
            out.append("\t\t\t\t\"value\": [\n");
            out.append("\t\t\t\t\t-1,\n");
            if (notInOverworld.contains(e)) {
                out.append("\t\t\t\t\t0,\n");
                for (Integer dim : overworldLike) {
                    if (dim != null && dim != -1 && dim != 0 && dim != 1) {
                        out.append("\t\t\t\t\t").append(dim).append(",\n");
                    }
                }
            }
            out.append("\t\t\t\t\t1\n");
            out.append("\t\t\t\t]\n");
            out.append("\t\t\t}\n");
            out.append("\t\t}");
        }
        out.append("\n\t}\n");
        out.append("}\n");
        return out.toString();
    }

    /**
     * Schreibt die Datei fuer CoFH World nach dir (config/cofh/world) - ausser der
     * Spieler hat sie mit "milifi-auto": false uebernommen.
     *
     * @return ob geschrieben wurde
     */
    public static boolean writeCofhWorld(File dir, Collection<Element> ores, Logger log) {
        return writeCofhWorld(dir, ores, log, java.util.Collections.<Element>emptySet());
    }

    /** Wie oben; die Erze von notInOverworld nicht in der Oberwelt, siehe cofhWorldJson. */
    public static boolean writeCofhWorld(File dir, Collection<Element> ores, Logger log,
                                         java.util.Set<Element> notInOverworld) {
        return writeCofhWorld(dir, ores, log, notInOverworld, java.util.Collections.<Integer>emptySet());
    }

    /** Wie oben; die Erze von notInOverworld auch nicht in den Dimensionen wie die Oberwelt. */
    public static boolean writeCofhWorld(File dir, Collection<Element> ores, Logger log,
                                         java.util.Set<Element> notInOverworld, Collection<Integer> overworldLike) {
        File file = new File(dir, FILE_NAME);
        if (file.isFile() && !autoManaged(file)) {
            log.info("Elemente: {} wird selbst gepflegt (\"{}\": false) - milifi laesst die Datei, wie sie ist.",
                    file, AUTO_KEY);
            return false;
        }
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) {
                log.warn("Elemente: Ordner {} laesst sich nicht anlegen - keine Erze ueber CoFH World.", dir);
                return false;
            }
            Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8);
            try {
                writer.write(cofhWorldJson(ores, notInOverworld, overworldLike));
            } finally {
                writer.close();
            }
            return true;
        } catch (IOException e) {
            log.warn("Elemente: {} laesst sich nicht schreiben.", file, e);
            return false;
        }
    }

    /** Steht "milifi-auto" nicht ausdruecklich auf false? Eine unlesbare Datei gilt als milifis. */
    static boolean autoManaged(File file) {
        try {
            Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8);
            try {
                JsonReader json = new JsonReader(reader);
                json.setLenient(true);   // Kommentare
                JsonElement root = new JsonParser().parse(json);
                if (!root.isJsonObject()) {
                    return true;
                }
                JsonObject object = root.getAsJsonObject();
                if (!object.has(AUTO_KEY)) {
                    return false;   // ohne Kennung ist es nicht milifis Datei
                }
                JsonElement auto = object.get(AUTO_KEY);
                return !(auto.isJsonPrimitive() && "false".equals(auto.getAsString().toLowerCase(Locale.ROOT)));
            } finally {
                reader.close();
            }
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    /**
     * Ohne CoFH World: dieselben Erze, von milifi selbst angelegt - wie bei CoFH
     * World ueberall ausser im Nether und im End, wo es Stein gibt.
     */
    public static final class Generator implements IWorldGenerator {

        private final List<Element> ores;
        private final List<Vein> veins = new ArrayList<Vein>();
        private final List<WorldGenMinable> features = new ArrayList<WorldGenMinable>();

        public Generator(Collection<Element> ores, java.util.function.Function<Element, IBlockState> state) {
            this.ores = new ArrayList<Element>(ores);
            for (Element e : this.ores) {
                Vein vein = vein(e, Placer.MINECRAFT);
                veins.add(vein);
                features.add(new WorldGenMinable(state.apply(e), vein.size, BlockMatcher.forBlock(Blocks.STONE)));
            }
        }

        @Override
        public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator generator,
                             IChunkProvider provider) {
            int dimension = world.provider.getDimension();
            if (dimension == -1 || dimension == 1) {
                return;
            }
            for (int i = 0; i < ores.size(); i++) {
                Vein vein = veins.get(i);
                if (vein.chunkChance > 1 && random.nextInt(vein.chunkChance) != 0) {
                    continue;
                }
                for (int n = 0; n < vein.count; n++) {
                    // WorldGenMinable rueckt selbst um 8 ein, damit die Ader nicht in ungeladene Nachbarn ragt.
                    BlockPos pos = new BlockPos((chunkX << 4) + random.nextInt(16),
                            MIN_Y + random.nextInt(MAX_Y - MIN_Y + 1), (chunkZ << 4) + random.nextInt(16));
                    features.get(i).generate(world, random, pos);
                }
            }
        }
    }
}
