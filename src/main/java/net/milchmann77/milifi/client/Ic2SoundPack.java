package net.milchmann77.milifi.client;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Geigerzaehler-Geraeusche von IndustrialCraft 2 fuer milifis Geigerzaehler.
 *
 * IC2 spielt seine Geraeusche selbst ab und legt sie deshalb nicht wie ueblich
 * unter assets/, sondern unter ic2/sounds/ in seine Jar - fuer Minecraft sind
 * sie unsichtbar. Dieses kleine Paket reicht sie unter milifis Namen durch
 * (milifi:sounds/geiger/low.ogg und so weiter), gelesen zur Laufzeit aus der
 * IC2-Jar - milifi selbst bringt die Dateien von IC2 nicht mit.
 *
 * Ohne IC2 kommen stattdessen milifis eigene Knackser (assets/milifi/sounds/
 * geiger/fallback_*.ogg). Ein Ressourcenpaket kann beides ueberschreiben.
 *
 * Wie FML die Mods selbst wird das Paket in Minecrafts Liste der
 * Standardpakete eingehaengt - in preInit, vor dem ersten Laden der Ressourcen.
 */
@SideOnly(Side.CLIENT)
public class Ic2SoundPack implements IResourcePack {

    static final String DOMAIN = "milifi";

    /** Pfad unter milifi -> zuerst die Datei in IC2, dann milifis Ersatz. */
    static final Map<String, String[]> FILES = new HashMap<String, String[]>();

    static {
        add("low", "GeigerLowEU");
        add("med", "GeigerMedEU");
        add("high", "GeigerHighEU");
    }

    private static void add(String id, String ic2Name) {
        FILES.put("sounds/geiger/" + id + ".ogg", new String[] {
            "/ic2/sounds/Generators/NuclearReactor/" + ic2Name + ".ogg",
            "/assets/milifi/sounds/geiger/fallback_" + id + ".ogg"
        });
    }

    /** Haengt das Paket ein. Nur auf dem Client, in preInit. */
    @SuppressWarnings("unchecked")
    public static void install() {
        try {
            Field field = ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao");
            List<IResourcePack> packs = (List<IResourcePack>) field.get(Minecraft.getMinecraft());
            packs.add(new Ic2SoundPack());
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogManager.getLogger("milifi").warn("Geigerzaehler: Die Geraeusche von IC2 lassen sich nicht einbinden.", e);
        }
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        InputStream in = open(location);
        if (in == null) {
            throw new FileNotFoundException(location.toString());
        }
        return in;
    }

    @Nullable
    private static InputStream open(ResourceLocation location) {
        if (!DOMAIN.equals(location.getResourceDomain())) {
            return null;
        }
        String[] sources = FILES.get(location.getResourcePath());
        if (sources == null) {
            return null;
        }
        for (String source : sources) {
            InputStream in = Ic2SoundPack.class.getResourceAsStream(source);
            if (in != null) {
                return in;
            }
        }
        return null;
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        InputStream in = open(location);
        if (in == null) {
            return false;
        }
        try {
            in.close();
        } catch (IOException e) {
            // nur nachgesehen
        }
        return true;
    }

    @Override
    public Set<String> getResourceDomains() {
        return Collections.singleton(DOMAIN);
    }

    @Nullable
    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        throw new FileNotFoundException("pack.png");
    }

    @Override
    public String getPackName() {
        return "milifi: Geigerzaehler von IC2";
    }
}
