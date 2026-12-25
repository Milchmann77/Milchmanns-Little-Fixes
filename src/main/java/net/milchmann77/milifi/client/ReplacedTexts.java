package net.milchmann77.milifi.client;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.LanguageMap;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Tauscht Texte aus, die andere Mods in ihrer eigenen deutschen (oder norwegischen) Sprachdatei auf Englisch stehen
 * haben (seit 25.12.2026) - vor allem Handbuecher: Immersive Engineering, Thaumcraft, Actually Additions, Psi. Dazu
 * einige, die zwar uebersetzt, aber kaputt sind (falsche Platzhalter, halb englisch). Eine Sprachdatei von milifi
 * kaeme dagegen nicht an, denn was ein Mod selbst mitbringt, gewinnt.
 * <p>
 * Die neuen Texte stehen in assets/milifi/ersatztexte/(sprache).lang, erzeugt von python/uebersetzungen.py. Vor jedem
 * Schluessel steht der Hashwert des Textes, den er ersetzt. Bringt der Mod oder ein Ressourcenpaket inzwischen etwas
 * anderes mit, bleibt es dabei.
 * <p>
 * Texte laedt Minecrafts LanguageManager, sooft Ressourcen oder Sprache neu geladen werden. Er haengt sich beim Start
 * des Spiels in dieselbe Liste ein, lange vor den Mods - so ist er immer schon fertig, wenn diese Klasse drankommt.
 */
@SideOnly(Side.CLIENT)
public final class ReplacedTexts implements IResourceManagerReloadListener {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private ReplacedTexts() {
    }

    /** Vor dem Laden der Ressourcen, das auf preinit folgt. */
    public static void install() {
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        if (manager instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) manager).registerReloadListener(new ReplacedTexts());
        }
    }

    @Override
    public void onResourceManagerReload(IResourceManager manager) {
        String language = Minecraft.getMinecraft().gameSettings.language;
        try {
            Properties texts = read(manager, language);
            if (texts != null) {
                Map<String, String> loaded = loaded();
                int count = replace(loaded, texts);
                if (count > 0) {
                    LanguageMap.replaceWith(loaded);
                    LOG.info("Texte: {} von {} englischen in den eigenen Dateien ({}) anderer Mods ersetzt", count,
                            texts.size(), language);
                }
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            LOG.warn("Texte: Die englischen in den eigenen Dateien ({}) anderer Mods bleiben.", language, e);
        }
    }

    /** null = fuer diese Sprache gibt es keine. */
    private static Properties read(IResourceManager manager, String language) throws IOException {
        try (IResource file = manager.getResource(new ResourceLocation("milifi", "ersatztexte/" + language + ".lang"))) {
            Properties texts = new Properties();
            texts.load(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8));
            return texts;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    /** Alle Texte, wie Minecraft sie gerade geladen hat (Locale.properties). */
    private static Map<String, String> loaded() {
        net.minecraft.client.resources.Locale locale = ReflectionHelper.getPrivateValue(LanguageManager.class, null,
                "CURRENT_LOCALE", "field_135049_a");
        return ReflectionHelper.getPrivateValue(net.minecraft.client.resources.Locale.class, locale, "properties",
                "field_135032_a");
    }

    /** texts: "hashwert/schluessel" - neuer Text. Liefert, wie viele gepasst haben. */
    static int replace(Map<String, String> loaded, Properties texts) {
        int count = 0;
        for (String name : texts.stringPropertyNames()) {
            int slash = name.indexOf('/');
            String key = name.substring(slash + 1);
            String now = loaded.get(key);
            if (slash > 0 && now != null && String.format("%08x", now.hashCode()).equals(name.substring(0, slash))) {
                loaded.put(key, texts.getProperty(name));
                count++;
            }
        }
        return count;
    }
}
