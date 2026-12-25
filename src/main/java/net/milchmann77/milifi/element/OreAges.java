package net.milchmann77.milifi.element;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.OreGuard;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Mystcraft-Zeitalter und RFTools-Dimensionen wie die Oberwelt (Config "Mystcraft ages like the
 * overworld for ores?" und "RFTools dimensions like the overworld for ores?"): Ihre Nummern
 * vergeben Mystcraft und RFTools erst beim Schreiben eines Buchs bzw. beim Bauen einer
 * Dimension, in jeder Welt anders - in die feste Liste der Dimensionen wie die Oberwelt passen
 * sie nicht. Deshalb kommt jede beim Laden dazu, solange die Welt laeuft, wenn die Oberwelt zur
 * Erzuebernahme gehoert:
 *   - util/OreGuard zaehlt sie zur Uebernahme (Weltgeneratoren der Mods samt dem von RFTools mit
 *     Dimensionssplittern und den Erzen des Merkmals "Oregen", Chunk-Generator samt Mystcraft,
 *     RFTools' "OresAPlenty" und fremden Biomen, Minecrafts eigene Erze).
 *   - CoFH World: milifis Eintraege der Oberwelt, des Nethers und des Ends (Whitelist mit 0, -1
 *     oder 1) bekommen sie dazu - jeder setzt nur in sein Gestein: Stein, Sand ... die der
 *     Oberwelt, Netherrack die des Nethers (auch Netherending Ores), Endstein die des Ends. Hat
 *     das Zeitalter das Symbol "Dichte Erze" (DenseOres) bzw. die RFTools-Dimension das Merkmal
 *     "OresAPlenty", statt dessen die Kopien mit doppelten Mengen (OreBalance,
 *     milifi_erz_dicht_..., zuerst in keiner Dimension). Fremde Eintraege mit Erzen setzen dort
 *     keine mehr. Alles wird beim Anhalten des Servers zurueckgenommen und nach jedem Neuladen
 *     von CoFH World wieder eingetragen.
 *   - TSITL (Wuerfelwelten) liest die Dimensionen der Uebernahme aus den Dateien in
 *     config/cofh/world: milifi pflegt dafuer milifi_zeitalter.json und laesst TSITL neu lesen.
 * Nicht das Vermessungs-Zeitalter von Mystcraft (WorldProviderMystDummy). Gelaende aus einem
 * Erzblock (Material-Dimlet von RFTools) bleibt - das entsteht nicht beim Bevoelkern. Wuerfel
 * und Chunks, die es schon gibt, bleiben, wie sie sind.
 */
public final class OreAges {

    static final String MYSTCRAFT_PROVIDER = "com.xcompwiz.mystcraft.world.WorldProviderMyst";
    static final String FILE_NAME = "milifi_zeitalter.json";
    static final String TSITL_ORES = "net.milchmann77.tsitl.compat.ores.ExclusiveOres";
    static final String MYSTCRAFT_AGEDATA = "com.xcompwiz.mystcraft.world.agedata.AgeData";
    /** Das Symbol "Dichte Erze" (mystcraft:denseores). */
    static final String DENSE_ORES = "denseores";
    static final String RFTOOLS_PROVIDER = "mcjty.rftoolsdim.dimensions.world.GenericWorldProvider";
    static final String RFTOOLS_FEATURE = "mcjty.rftoolsdim.dimensions.types.FeatureType";
    /** Das Merkmal "OresAPlenty" einer RFTools-Dimension. */
    static final String ORES_A_PLENTY = "FEATURE_ORESAPLENTY";

    private static Logger log = LogManager.getLogger("milifi");

    /** Die Zeitalter und RFTools-Dimensionen, die gerade wie die Oberwelt gelten. */
    private static volatile Set<Integer> ages = Collections.emptySet();
    /** Die davon mit dem Symbol "Dichte Erze" bzw. dem Merkmal "OresAPlenty". */
    private static volatile Set<Integer> dense = Collections.emptySet();
    /** Die davon aus RFTools (fuers Log). */
    private static volatile Set<Integer> rftools = Collections.emptySet();
    /** Was an den Eintraegen von CoFH World geaendert wurde - zum Zuruecknehmen. */
    private static final List<Change> CHANGES = new ArrayList<Change>();
    /** config/cofh/world/milifi_zeitalter.json (fuer Tests ersetzbar) */
    @Nullable
    static File file;
    /** Was zuletzt in der Datei steht (null: noch nicht geschrieben). */
    @Nullable
    private static String written;
    private static boolean toldTsitl;
    /** Stehen die Kopien mit doppelten Mengen in milifi_erze.json (beim letzten Anpassen gesehen)? */
    private static boolean withDense;

    private OreAges() {
    }

    static void setup(Logger logger) {
        log = logger;
        if (file == null) {
            file = new File(Loader.instance().getConfigDir(), "cofh" + File.separator + "world" + File.separator
                    + FILE_NAME);
        }
    }

    /** Eine Aenderung an der Dimensionsliste eines Eintrags. */
    private static final class Change {
        final Object feature;
        final Set<Integer> set;
        final int dim;
        final boolean added;
        /** War der Eintrag ohne Einschraenkung (NONE): beim Zuruecknehmen wieder so, wenn die Liste leer ist. */
        @Nullable
        final Object restriction;

        Change(Object feature, Set<Integer> set, int dim, boolean added, @Nullable Object restriction) {
            this.feature = feature;
            this.set = set;
            this.dim = dim;
            this.added = added;
            this.restriction = restriction;
        }
    }

    // ------------------------------------------------------------------ Ereignisse (OreTakeover meldet an)

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        World world = event.getWorld();
        if (world == null || world.isRemote || world.provider == null) {
            return;
        }
        int dim = world.provider.getDimension();
        if (dim == OreBalance.OVERWORLD) {
            // ein neuer Start: was von einer anderen Welt (oder einem Absturz) uebrig ist, gilt nicht mehr
            clear();
        } else if (!OreGuard.dimensions().contains(OreBalance.OVERWORLD)) {
            return;
        } else if (isAge(world.provider) && Milchmann77ConfigHandler.oreMystcraftAgesLikeOverworld) {
            add(dim, denseOres(dim), false);
        } else if (isRftools(world.provider) && Milchmann77ConfigHandler.oreRftoolsLikeOverworld) {
            add(dim, oresAPlenty(world.provider), true);
        }
    }

    /** Die Oberwelt wird entladen (der Server haelt an): die Zeitalter gelten nicht mehr. */
    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world != null && !world.isRemote && world.provider != null
                && world.provider.getDimension() == OreBalance.OVERWORLD) {
            clear();
        }
    }

    /** Ein Mystcraft-Zeitalter - nicht das zum Vermessen (dessen Klasse erbt nur davon). */
    static boolean isAge(@Nullable WorldProvider provider) {
        return provider != null && MYSTCRAFT_PROVIDER.equals(provider.getClass().getName());
    }

    public static Set<Integer> ages() {
        return ages;
    }

    public static Set<Integer> dense() {
        return dense;
    }

    /** Hat das Zeitalter das Symbol "Dichte Erze"? */
    static boolean denseOres(int dim) {
        try {
            Class<?> ageData = Class.forName(MYSTCRAFT_AGEDATA);
            Object age = ageData.getMethod("getAge", int.class, boolean.class).invoke(null, dim, false);
            Object symbols = age == null ? null : ageData.getMethod("getSymbols", boolean.class).invoke(age, false);
            if (symbols instanceof Collection) {
                for (Object symbol : (Collection<?>) symbols) {
                    if (symbol instanceof ResourceLocation
                            && DENSE_ORES.equalsIgnoreCase(((ResourceLocation) symbol).getResourcePath())) {
                        return true;
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // dann eben ohne
        }
        return false;
    }

    /** Eine RFTools-Dimension (aus dem Dimension Builder). */
    static boolean isRftools(@Nullable WorldProvider provider) {
        return provider != null && RFTOOLS_PROVIDER.equals(provider.getClass().getName());
    }

    /** Hat die RFTools-Dimension das Merkmal "OresAPlenty"? */
    static boolean oresAPlenty(WorldProvider provider) {
        try {
            Object information = provider.getClass().getMethod("getDimensionInformation").invoke(provider);
            if (information == null) {
                return false;
            }
            Class<?> feature = Class.forName(RFTOOLS_FEATURE);
            Object plenty = OreTakeover.enumValue(feature, ORES_A_PLENTY);
            Method has = information.getClass().getMethod("hasFeatureType", feature);
            return plenty != null && Boolean.TRUE.equals(has.invoke(information, plenty));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // dann eben ohne
        }
        return false;
    }

    // ------------------------------------------------------------------ dazu und weg

    /**
     * @param doubled mit "Dichte Erze" bzw. "OresAPlenty": die Kopien mit doppelten Mengen
     * @param fromRftools eine RFTools-Dimension statt eines Mystcraft-Zeitalters
     */
    static synchronized void add(int dim, boolean doubled, boolean fromRftools) {
        if (ages.contains(dim)) {
            return;
        }
        Set<Integer> next = new LinkedHashSet<Integer>(ages);
        next.add(dim);
        ages = Collections.unmodifiableSet(next);
        if (doubled) {
            Set<Integer> more = new LinkedHashSet<Integer>(dense);
            more.add(dim);
            dense = Collections.unmodifiableSet(more);
        }
        if (fromRftools) {
            Set<Integer> rf = new LinkedHashSet<Integer>(rftools);
            rf.add(dim);
            rftools = Collections.unmodifiableSet(rf);
        }
        OreGuard.setAges(ages);
        int changed = applyCofh(Collections.singleton(dim));
        writeTsitl();
        String symbol = fromRftools ? "\"OresAPlenty\"" : "\"Dichte Erze\"";
        String extra = !doubled ? "" : withDense ? ", mit " + symbol + " doppelt so viele"
                : ", " + symbol + " erst nach einem Neustart doppelt";
        log.info("Erze: {} {} gilt wie die Oberwelt - Erze nur aus milifis Erzliste{} ({} Eintraege von CoFH World "
                + "angepasst).", fromRftools ? "RFTools-Dimension" : "Mystcraft-Zeitalter", dim, extra, changed);
    }

    static synchronized void clear() {
        revertCofh();
        if (!ages.isEmpty()) {
            log.info("Erze: {} - nicht mehr wie die Oberwelt (Welt beendet).", names(ages));
        }
        ages = Collections.emptySet();
        dense = Collections.emptySet();
        rftools = Collections.emptySet();
        OreGuard.setAges(ages);
        writeTsitl();
    }

    /** Fuers Log: "Mystcraft-Zeitalter 2, 3", "RFTools-Dimension 4" oder beides. */
    static String names(Collection<Integer> dims) {
        List<Integer> mystcraft = new ArrayList<Integer>();
        List<Integer> rf = new ArrayList<Integer>();
        for (Integer dim : dims) {
            (rftools.contains(dim) ? rf : mystcraft).add(dim);
        }
        StringBuilder out = new StringBuilder();
        if (!mystcraft.isEmpty()) {
            out.append("Mystcraft-Zeitalter ").append(OreTakeover.join(mystcraft));
        }
        if (!rf.isEmpty()) {
            out.append(out.length() > 0 ? ", " : "");
            out.append(rf.size() == 1 ? "RFTools-Dimension " : "RFTools-Dimensionen ").append(OreTakeover.join(rf));
        }
        return out.toString();
    }

    /** Nach jedem (Neu-)Laden von CoFH World (OreTakeover.restrictCofh): die Zeitalter wieder eintragen. */
    static synchronized void reapply() {
        revertCofh();
        if (!ages.isEmpty()) {
            applyCofh(ages);
        }
    }

    // ------------------------------------------------------------------ CoFH World

    /** Die Eintraege fuer diese Zeitalter anpassen; wie viele es betraf. */
    @SuppressWarnings("unchecked")
    private static int applyCofh(Collection<Integer> dims) {
        if (!Loader.isModLoaded("cofhworld")) {
            return 0;
        }
        try {
            Class<?> distribution = Class.forName(OreTakeover.DISTRIBUTION);
            Class<?> restrictionType = Class.forName(OreTakeover.RESTRICTION);
            Field restriction = OreTakeover.field(distribution, "dimensionRestriction");
            Field dimensions = OreTakeover.field(distribution, "dimensions");
            Method featureName = distribution.getMethod("getFeatureName");
            Object none = OreTakeover.enumValue(restrictionType, "NONE");
            Object blacklist = OreTakeover.enumValue(restrictionType, "BLACKLIST");
            Object whitelist = OreTakeover.enumValue(restrictionType, "WHITELIST");
            List<?> features = (List<?>) Class.forName(OreTakeover.COFH_HANDLER).getMethod("getFeatures").invoke(null);
            // stehen die Kopien mit doppelten Mengen in der Datei?
            boolean haveDense = false;
            for (Object feature : features) {
                if (distribution.isInstance(feature) && isDense(String.valueOf(featureName.invoke(feature)))) {
                    haveDense = true;
                    break;
                }
            }
            withDense = haveDense;
            int changed = 0;
            for (Object feature : features) {
                if (!distribution.isInstance(feature)) {
                    continue;
                }
                Set<Integer> set = (Set<Integer>) dimensions.get(feature);
                Object current = restriction.get(feature);
                int before = CHANGES.size();
                String name = String.valueOf(featureName.invoke(feature));
                if (name.startsWith(OreTakeover.OWN_PREFIX)) {
                    // milifis Eintraege der Oberwelt, des Nethers und des Ends - oder ihre doppelten Kopien
                    boolean copy = isDense(name) && current == whitelist;
                    boolean family = !isDense(name) && current == whitelist && (set.contains(OreBalance.OVERWORLD)
                            || set.contains(OreBalance.NETHER) || set.contains(OreBalance.END));
                    for (int dim : dims) {
                        boolean twice = haveDense && dense.contains(dim);
                        if ((copy && twice || family && !twice) && set.add(dim)) {
                            CHANGES.add(new Change(feature, set, dim, true, null));
                        }
                    }
                } else if (OreTakeover.placesOres(feature)) {
                    // fremde Eintraege mit Erzen: dort nicht mehr
                    for (int dim : dims) {
                        if (current == none) {
                            restriction.set(feature, blacklist);
                            set.clear();
                            set.add(dim);
                            CHANGES.add(new Change(feature, set, dim, true, none));
                            current = blacklist;
                        } else if (current == blacklist && set.add(dim)) {
                            CHANGES.add(new Change(feature, set, dim, true, null));
                        } else if (current == whitelist && set.remove(dim)) {
                            CHANGES.add(new Change(feature, set, dim, false, null));
                        }
                    }
                }
                if (CHANGES.size() > before) {
                    changed++;
                }
            }
            return changed;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log.error("Erze: Die Eintraege von CoFH World liessen sich fuer die Mystcraft-Zeitalter und "
                    + "RFTools-Dimensionen nicht anpassen.", e);
            return 0;
        }
    }

    /** Eine Kopie mit doppelten Mengen (OreBalance)? */
    static boolean isDense(String name) {
        return name.startsWith(OreBalance.DENSE_PREFIX) || name.startsWith(OreBalance.VANILLA_DENSE_PREFIX);
    }

    /** Alles zuruecknehmen, was applyCofh geaendert hat (rueckwaerts). */
    private static void revertCofh() {
        if (CHANGES.isEmpty()) {
            return;
        }
        Field restriction = null;
        try {
            restriction = OreTakeover.field(Class.forName(OreTakeover.DISTRIBUTION), "dimensionRestriction");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // dann bleibt eine fruehere Einschraenkung NONE eben eine leere Blacklist - wirkt gleich
        }
        for (int i = CHANGES.size() - 1; i >= 0; i--) {
            Change change = CHANGES.get(i);
            if (change.added) {
                change.set.remove(change.dim);
            } else {
                change.set.add(change.dim);
            }
            if (change.restriction != null && change.set.isEmpty() && restriction != null) {
                try {
                    restriction.set(change.feature, change.restriction);
                } catch (IllegalAccessException | RuntimeException e) {
                    // wie oben
                }
            }
        }
        CHANGES.clear();
    }

    // ------------------------------------------------------------------ TSITL

    /** Der Inhalt von milifi_zeitalter.json fuer diese Zeitalter. */
    static String json(Collection<Integer> dims) {
        StringBuilder out = new StringBuilder();
        out.append("// Mystcraft-Zeitalter und RFTools-Dimensionen wie die Oberwelt - von milifi gepflegt\n");
        out.append("// (element/OreAges), solange eine Welt");
        out.append(" laeuft. TSITL liest daraus, in welchen Dimensionen die Erzuebernahme gerade auch gilt.\n");
        out.append("// Nicht von Hand aendern - milifi schreibt die Datei bei jedem Start und jedem neuen\n");
        out.append("// Zeitalter bzw. jeder neuen RFTools-Dimension.\n");
        out.append("{\n");
        out.append("\t\"").append(ElementWorldGen.AUTO_KEY).append("\": true,\n");
        out.append("\t\"").append(OreBalance.EXCLUSIVE_KEY).append("\": true,\n");
        out.append("\t\"").append(OreBalance.TAKEOVER_KEY).append("\": [");
        boolean first = true;
        for (Integer dim : dims) {
            out.append(first ? "" : ", ").append(dim);
            first = false;
        }
        out.append("],\n");
        out.append("\t\"populate\": {}\n");
        out.append("}\n");
        return out.toString();
    }

    /** milifi_zeitalter.json auf den Stand bringen und TSITL neu lesen lassen - nur, wenn sich etwas aendert. */
    private static void writeTsitl() {
        File target = file;
        if (target == null) {
            return;
        }
        String content = json(ages);
        if (content.equals(written)) {
            return;
        }
        if (ages.isEmpty() && !target.isFile()) {
            written = content;
            return;
        }
        try {
            File dir = target.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                return;
            }
            Files.write(target.toPath(), content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            log.warn("Erze: {} liess sich nicht schreiben - in Wuerfelwelten weiss TSITL nichts von den "
                    + "Mystcraft-Zeitaltern und RFTools-Dimensionen.", target, e);
            return;
        }
        written = content;
        invalidateTsitl();
    }

    private static void invalidateTsitl() {
        if (!Loader.isModLoaded("tsitl")) {
            return;
        }
        try {
            Class.forName(TSITL_ORES).getMethod("invalidate").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!toldTsitl) {
                toldTsitl = true;
                log.warn("Erze: TSITL liess sich nicht neu einlesen - es kennt die Mystcraft-Zeitalter und "
                        + "RFTools-Dimensionen erst, wenn es seine Dateien wieder liest.", e);
            }
        }
    }
}
