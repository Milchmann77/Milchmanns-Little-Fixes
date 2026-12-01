package net.milchmann77.milifi.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.util.MusicDownloads;
import net.milchmann77.milifi.util.MusicDownloads.Piece;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die heruntergeladenen Musikstuecke im Spiel (util/MusicDownloads): ein
 * kleines Ressourcenpaket, das Minecraft sie unter milifis Namen gibt - als
 * assets/milifi/sounds/music/NAME.ogg aus milifi/music/ im Spielordner, auch
 * wenn die Datei dort NAME.mp3 oder NAME.wav heisst (was sie ist, sieht
 * client/MusicCodec beim Abspielen am Inhalt) - und
 * dazu eine sounds.json, in der jede Musik mit eigenen Stuecken genau diese
 * bekommt ("replace": die Vanilla-Musik, die milifis Jar dort eintraegt, faellt
 * weg). Was noch nicht heruntergeladen ist, steht nicht darin; dort laeuft so
 * lange die Musik aus der Jar.
 *
 * Eingehaengt wird es wie Ic2SoundPack in preInit, vor dem ersten Laden der
 * Ressourcen; danach laedt ein Hintergrund-Thread, was fehlt. Kommt dabei etwas
 * Neues, nachdem Minecraft die Geraeusche schon geladen hat, laedt milifi sie
 * einmal neu - dafuer verstummt alles kurz.
 */
@SideOnly(Side.CLIENT)
public class MusicPack implements IResourcePack {

    static final String DOMAIN = Milchmann77Constants.MODID;
    static final String SOUNDS_JSON = "sounds.json";
    static final String MUSIC_PREFIX = "sounds/music/";

    private static final Logger LOG = LogManager.getLogger("milifi");

    private final File dir;
    private final Map<String, Piece> byName = new HashMap<String, Piece>();
    private final List<Piece> pieces;

    /** Hat Minecraft schon nach unserer sounds.json gefragt? Dann braucht Neues ein Neuladen. */
    private volatile boolean soundsAsked;

    MusicPack(File dir, List<Piece> pieces) {
        this.dir = dir;
        this.pieces = new ArrayList<Piece>(pieces);
        for (Piece piece : pieces) {
            byName.put(piece.name, piece);
        }
    }

    /** Wo die Stuecke liegen: milifi/music im Spielordner. */
    static File folder() {
        return new File(new File(Loader.instance().getConfigDir().getParentFile(), "milifi"), "music");
    }

    /** Liest die Liste, haengt das Paket ein und laedt im Hintergrund, was fehlt. Nur auf dem Client, in preInit. */
    public static void start() {
        List<String> problems = new ArrayList<String>();
        List<Piece> pieces = MusicDownloads.parse(Milchmann77ConfigHandler.biomeMusicDownloads, problems);
        for (String problem : problems) {
            LOG.warn("Biommusik: {}", problem);
        }
        if (pieces.isEmpty()) {
            return;
        }
        final MusicPack pack = new MusicPack(folder(), pieces);
        if (!install(pack)) {
            return;
        }
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                pack.downloadMissing();
            }
        }, "Milifi Biommusik-Downloads");
        thread.setDaemon(true);
        thread.start();
    }

    @SuppressWarnings("unchecked")
    static boolean install(IResourcePack pack) {
        try {
            Field field = ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao");
            List<IResourcePack> packs = (List<IResourcePack>) field.get(Minecraft.getMinecraft());
            packs.add(pack);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Biommusik: Die heruntergeladene Musik laesst sich nicht einbinden.", e);
            return false;
        }
    }

    /** Laedt, was fehlt; kam etwas dazu und kennt Minecraft die Geraeusche schon, einmal neu laden. */
    void downloadMissing() {
        int fresh = MusicDownloads.downloadAll(pieces, dir, LOG);
        if (fresh > 0 && soundsAsked) {
            final Minecraft mc = Minecraft.getMinecraft();
            mc.addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    LOG.info("Biommusik: neue Stuecke heruntergeladen - Geraeusche werden neu geladen.");
                    mc.getSoundHandler().onResourceManagerReload(mc.getResourceManager());
                }
            });
        }
    }

    boolean soundsAsked() {
        return soundsAsked;
    }

    // ------------------------------------------------------------------
    // IResourcePack
    // ------------------------------------------------------------------

    @Nullable
    private File musicFile(ResourceLocation location) {
        String path = location.getResourcePath();
        if (!path.startsWith(MUSIC_PREFIX) || !path.endsWith(".ogg")) {
            return null;
        }
        Piece piece = byName.get(path.substring(MUSIC_PREFIX.length(), path.length() - 4));
        if (piece == null) {
            return null;
        }
        return piece.file(dir);
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        if (DOMAIN.equals(location.getResourceDomain())) {
            if (SOUNDS_JSON.equals(location.getResourcePath())) {
                soundsAsked = true;
                Map<String, List<Piece>> present = MusicDownloads.present(pieces, dir);
                if (!present.isEmpty()) {
                    return new ByteArrayInputStream(MusicDownloads.soundsJson(present).getBytes(StandardCharsets.UTF_8));
                }
            }
            File file = musicFile(location);
            if (file != null) {
                if (!file.getName().endsWith(".ogg")) {
                    MusicCodec.checkStillInstalled();
                }
                return new FileInputStream(file);
            }
        }
        throw new FileNotFoundException(location.toString());
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        if (!DOMAIN.equals(location.getResourceDomain())) {
            return false;
        }
        if (SOUNDS_JSON.equals(location.getResourcePath())) {
            soundsAsked = true;
            return !MusicDownloads.present(pieces, dir).isEmpty();
        }
        return musicFile(location) != null;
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
        return "milifi: Biommusik (heruntergeladen)";
    }
}
