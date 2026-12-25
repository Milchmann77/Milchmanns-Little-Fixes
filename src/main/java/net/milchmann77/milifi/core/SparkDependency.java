package net.milchmann77.milifi.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * LoliASM verlangt spark in genau der Version 1.5.2 (in seiner @Mod-Angabe:
 * after:spark@[1.5.2]). Mit einer anderen spark-Version bricht Forge deshalb
 * den Start ab. Gebraucht wird spark dort aber nur fuer LoliASMs eigene
 * Messungen beim Laden - den Abschnitt spark in config/loliasm.cfg. Die greifen
 * in spark selbst ein und vertragen nur diese Version; sind sie alle aus,
 * ruehrt LoliASM spark gar nicht an.
 *
 * Also: Ist keine dieser Messungen an, erlaubt milifi jede spark-Version (aus
 * after:spark@[1.5.2] wird after:spark). Ist eine an, bleibt es bei 1.5.2, und
 * Forge meldet das wie bisher. Gelesen wird die Einstellung direkt aus der
 * Datei, denn Forge prueft die Abhaengigkeiten, bevor LoliASM geladen ist.
 *
 * Aufgerufen von FMLModContainer.bindMetadata (SparkDependencyTransformer) fuer
 * jede Mod - fuer alle ausser LoliASM bleibt alles, wie es ist.
 */
public final class SparkDependency {

    private static final Logger LOG = LogManager.getLogger("milifi");

    static final String MOD = "loliasm";
    static final String STRICT = "after:spark@[1.5.2]";
    static final String LOOSE = "after:spark";

    /** Eine Messung von LoliASM: B:sparkProfile...=true oder B:sparkSummarize...=true. */
    static final Pattern OPTION = Pattern.compile("\\s*B:(spark(?:Profile|Summarize)\\w*)\\s*=\\s*(\\w+)\\s*");

    private SparkDependency() {
    }

    /** Die Abhaengigkeiten einer Mod, wie sie in ihrer @Mod-Angabe stehen - fuer LoliASM ohne die feste spark-Version. */
    public static String fix(String dependencies, String modId) {
        if (dependencies == null || !MOD.equals(modId) || !dependencies.contains(STRICT)) {
            return dependencies;
        }
        File config = new File(new File(home(), "config"), "loliasm.cfg");
        String used = usedOption(config);
        if (used != null) {
            LOG.info("LoliASM: {} ist an - dafuer muss spark in Version 1.5.2 bleiben.", used);
            return dependencies;
        }
        LOG.info("LoliASM: verlangt spark 1.5.2 nur fuer seine eigenen Messungen beim Laden, und die sind aus - "
                + "jede spark-Version erlaubt.");
        return dependencies.replace(STRICT, LOOSE);
    }

    /**
     * Die erste eingeschaltete spark-Messung in der Datei, oder null, wenn keine
     * an ist. Fehlt die Datei, gelten LoliASMs Standardwerte: alle aus. Laesst
     * sie sich nicht lesen, lieber bei 1.5.2 bleiben.
     */
    static String usedOption(File config) {
        if (!config.isFile()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(config), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                Matcher m = OPTION.matcher(line);
                if (m.matches() && "true".equalsIgnoreCase(m.group(2))) {
                    return m.group(1);
                }
            }
            return null;
        } catch (IOException | RuntimeException e) {
            LOG.warn("LoliASM: {} laesst sich nicht lesen ({}) - spark muss 1.5.2 bleiben.", config, String.valueOf(e));
            return config.getName();
        }
    }

    /** Der Spielordner (.minecraft). */
    private static File home() {
        try {
            File home = net.minecraft.launchwrapper.Launch.minecraftHome;
            if (home != null) {
                return home;
            }
        } catch (LinkageError e) {
            // ohne LaunchWrapper: der Arbeitsordner
        }
        return new File(".");
    }
}
