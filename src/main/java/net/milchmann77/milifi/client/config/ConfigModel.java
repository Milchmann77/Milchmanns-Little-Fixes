package net.milchmann77.milifi.client.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.config.ConfigLayout;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * Alle Einstellungen des Menues, nach ConfigLayout in Kategorien und Abschnitte sortiert.
 * Felder, die dort fehlen, kommen in die Kategorie "Weitere".
 *
 * Gespeichert wird wie im Forge-Menue: Werte in die Felder, ConfigManager.sync schreibt sie
 * in die Datei (ein Feld, das sich vom Eintrag in der Datei unterscheidet, gewinnt, solange
 * der Eintrag nicht selbst geaendert wurde), dann OnConfigChangedEvent - darauf baut
 * Milchmann77ConfigEvents die Listen neu auf.
 */
final class ConfigModel {

    private static final Logger LOG = LogManager.getLogger(Milchmann77Constants.MODID);

    static final class CategoryView {
        final String id;
        final String icon;
        final List<SectionView> sections;

        CategoryView(String id, String icon, List<SectionView> sections) {
            this.id = id;
            this.icon = icon;
            this.sections = Collections.unmodifiableList(sections);
        }

        int size() {
            int n = 0;
            for (SectionView s : sections) {
                n += s.entries.size();
            }
            return n;
        }

        int changed() {
            int n = 0;
            for (SectionView s : sections) {
                for (ConfigEntry e : s.entries) {
                    if (e.isChanged()) {
                        n++;
                    }
                }
            }
            return n;
        }
    }

    static final class SectionView {
        final String id;
        final String icon;
        final List<ConfigEntry> entries;

        SectionView(String id, String icon, List<ConfigEntry> entries) {
            this.id = id;
            this.icon = icon;
            this.entries = Collections.unmodifiableList(entries);
        }
    }

    final List<CategoryView> categories = new ArrayList<CategoryView>();
    final List<ConfigEntry> entries = new ArrayList<ConfigEntry>();

    ConfigModel() {
        this(Milchmann77ConfigHandler.class);
    }

    ConfigModel(Class<?> config) {
        Map<String, Field> fields = new LinkedHashMap<String, Field>();
        for (Field field : config.getDeclaredFields()) {
            int mod = field.getModifiers();
            if (Modifier.isPublic(mod) && Modifier.isStatic(mod) && !Modifier.isFinal(mod)
                    && !field.isAnnotationPresent(Config.Ignore.class)) {
                fields.put(field.getName(), field);
            }
        }

        Set<String> placed = new HashSet<String>();
        for (ConfigLayout.Category category : ConfigLayout.CATEGORIES) {
            List<SectionView> sections = new ArrayList<SectionView>();
            for (ConfigLayout.Section section : category.sections) {
                List<ConfigEntry> list = new ArrayList<ConfigEntry>();
                for (ConfigLayout.Entry layout : section.entries) {
                    Field field = fields.get(layout.field);
                    if (field == null || !placed.add(layout.field)) {
                        continue;
                    }
                    ConfigEntry entry = ConfigEntry.create(field, layout, category.id, section.id);
                    if (entry != null) {
                        list.add(entry);
                    }
                }
                if (!list.isEmpty()) {
                    sections.add(new SectionView(section.id, section.icon, list));
                    entries.addAll(list);
                }
            }
            if (!sections.isEmpty()) {
                categories.add(new CategoryView(category.id, category.icon, sections));
            }
        }

        List<ConfigEntry> rest = new ArrayList<ConfigEntry>();
        for (Field field : fields.values()) {
            if (!placed.contains(field.getName())) {
                ConfigEntry entry = ConfigEntry.create(field, null, ConfigLayout.OTHER, "");
                if (entry != null) {
                    rest.add(entry);
                }
            }
        }
        if (!rest.isEmpty()) {
            List<SectionView> one = new ArrayList<SectionView>();
            one.add(new SectionView("", ConfigLayout.OTHER_ICON, rest));
            categories.add(new CategoryView(ConfigLayout.OTHER, ConfigLayout.OTHER_ICON, one));
            entries.addAll(rest);
        }
    }

    int changedCount() {
        int n = 0;
        for (ConfigEntry e : entries) {
            if (e.isChanged()) {
                n++;
            }
        }
        return n;
    }

    /** Vergisst ungueltige Eingaben: Die Felder zeigen wieder den letzten gueltigen Wert. */
    void dropInvalidTexts() {
        for (ConfigEntry e : entries) {
            e.text = null;
            e.invalid = false;
        }
    }

    /**
     * Schreibt die geaenderten Werte in die Felder und gibt sie zurueck (ohne Datei und
     * Ereignis). Danach gelten sie als gespeichert.
     */
    List<ConfigEntry> apply() {
        dropInvalidTexts();
        List<ConfigEntry> changed = new ArrayList<ConfigEntry>();
        for (ConfigEntry e : entries) {
            if (e.isChanged()) {
                e.write(e.pending);
                e.saved = e.read();
                e.pending = e.read();
                changed.add(e);
            }
        }
        return changed;
    }

    /**
     * Speichert: Felder, Datei, Ereignis. Gibt die geaenderten Einstellungen zurueck, die
     * erst nach einem Neustart wirken (leer, wenn keine).
     */
    List<ConfigEntry> save() {
        List<ConfigEntry> changed = apply();
        if (changed.isEmpty()) {
            return Collections.emptyList();
        }
        boolean restart = false;
        List<ConfigEntry> needRestart = new ArrayList<ConfigEntry>();
        for (ConfigEntry e : changed) {
            if (e.restart) {
                restart = true;
                needRestart.add(e);
            }
        }
        try {
            ConfigManager.sync(Milchmann77Constants.MODID, Config.Type.INSTANCE);
        } catch (RuntimeException ex) {
            LOG.error("Einstellungsmenue: die Config-Datei liess sich nicht schreiben.", ex);
        }
        try {
            boolean world = Minecraft.getMinecraft().world != null;
            ConfigChangedEvent event = new ConfigChangedEvent.OnConfigChangedEvent(
                    Milchmann77Constants.MODID, null, world, restart);
            MinecraftForge.EVENT_BUS.post(event);
            if (event.getResult() != Event.Result.DENY) {
                MinecraftForge.EVENT_BUS.post(new ConfigChangedEvent.PostConfigChangedEvent(
                        Milchmann77Constants.MODID, null, world, restart));
            }
        } catch (RuntimeException ex) {
            LOG.error("Einstellungsmenue: Fehler beim Uebernehmen der neuen Werte.", ex);
        }
        for (ConfigEntry e : changed) {
            e.saved = e.read();
            e.pending = e.read();
        }
        LOG.info("Einstellungsmenue: {} Einstellung(en) gespeichert.", Integer.valueOf(changed.size()));
        return needRestart;
    }
}
