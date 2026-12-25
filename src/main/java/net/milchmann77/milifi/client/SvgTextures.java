package net.milchmann77.milifi.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.google.common.collect.MapMaker;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.client.resources.DefaultResourcePack;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.SimpleResource;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Texturen als SVG statt PNG: Fragt Minecraft oder eine Mod nach einer .png (Bloecke, Items, GUI, Wesen, Schrift,
 * Farbkarten - alles, was ueber den Ressourcen-Manager kommt) und liegt daneben eine .svg mit demselben Namen, zeichnet
 * milifi die SVG und gibt sie als PNG weiter.
 * <p>
 * Welche gilt, entscheidet die Reihenfolge der Ressourcenpakete wie sonst auch: Die SVG eines hoeheren Pakets ersetzt
 * das PNG eines tieferen (etwa das von Minecraft). Liegen beide im selben Paket, gilt die SVG - das PNG bleibt als
 * Rueckfall fuer Spieler ohne milifi. Animationen und andere Angaben kommen weiter aus name.png.mcmeta.
 * <p>
 * Wie gross, steht in der Einstellung svgResolution (seit 25.12.2026), siehe {@link #size}: Block- und Item-Texturen
 * (alles, was Minecraft waehrend des Aufbaus eines Textur-Atlas anfragt) werden genau so breit; alle anderen wachsen im
 * selben Verhaeltnis gegenueber dem PNG, das die SVG ersetzt. Aus der Naehe zeichnet auf Bloecken und Items die
 * Grafikkarte die Formen selbst ({@link SvgVectors}). Das Zeichnen hier macht {@link SvgRenderer} mit svgSalamander.
 * Laesst sich eine SVG nicht zeichnen, gilt, was ohne sie gaelte (das PNG darunter oder die fehlende Textur), mit einer
 * Warnung im Log.
 * <p>
 * Haken: am Anfang von FallbackResourceManager.getResource (core/SvgTextureTransformer). Fertige PNGs merkt sich
 * milifi nach dem Inhalt der SVG (bis 32 MB) - Minecraft fragt jede Block- und Item-Textur beim Laden dreimal an.
 * Minecrafts eigenes Paket (die Spieldateien) wird nicht nach SVGs durchsucht: Es sucht ueber den ganzen Klassenpfad
 * mit allen Mods, und SVGs aus Mods kommen ohnehin ueber deren eigenes Paket.
 * <p>
 * Manche Pakete behaupten, jede Datei zu haben: Die von Immersive Vehicles (je Fahrzeugpaket eines) schneiden die
 * Endung ab und geben fuer name.svg das PNG her. Daran erkennt milifi sie und fragt sie nicht mehr
 * ({@link #NO_SVG}) - vorher stand jede ihrer Texturen als Warnung im Log.
 */
@SideOnly(Side.CLIENT)
public final class SvgTextures {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Groesste Kante in Pixeln (lange Streifen fuer Animationen duerfen sein). */
    static final int MAX_EDGE = 16384;
    /** Hoechstens so viele Pixel (4096x4096, im Speicher 64 MB) - darueber wird nicht gezeichnet. */
    static final long MAX_PIXELS = 4096L * 4096L;
    /** So viele Bytes fertiger PNGs merkt sich milifi, die zuletzt gebrauchten zuerst. */
    private static final long CACHE_BYTES = 32L << 20;
    /** So viele SVGs stehen einzeln im Log, danach nur noch jede hundertste als Zaehler. */
    private static final int REPORTED = 10;

    /** Einzeln gemeldete Fehler, danach nur noch als Zaehler. */
    private static final int WARNED = 20;
    /** Breite von Minecrafts eigenen Block- und Item-Texturen: das Mass fuer alles andere. */
    private static final int VANILLA = 16;
    /** Texturen ausserhalb des Atlas (Fenster, Wesen ...) wachsen hoechstens bis zu dieser Kante. */
    private static final int MAX_OTHER = 2048;
    /** Ein Sprite darf hoechstens diesen Teil von dem nehmen, was im Atlas noch frei ist - so passen immer alle. */
    private static final int ATLAS_SHARE = 32;
    private static final int DEFAULT_RESOLUTION = 64;

    private static final Map<String, byte[]> RENDERED = new LinkedHashMap<>(64, 0.75F, true);
    private static long cached;
    /** Eigene Groesse der SVGs (Breite, Hoehe) nach ihrem Inhalt; {0, 0} = laesst sich nicht lesen. */
    private static final Map<String, float[]> OWN = Collections.synchronizedMap(new HashMap<String, float[]>());
    private static final Set<String> FAILED = Collections.synchronizedSet(new HashSet<String>());
    private static final AtomicInteger DRAWN = new AtomicInteger();
    /** Pakete, die fuer .svg etwas anderes liefern (nach Objekt, nicht nach equals; vergessene Pakete fallen heraus). */
    private static final Map<IResourcePack, Boolean> NO_SVG = new MapMaker().weakKeys().makeMap();

    /** Eine SVG im Atlas, der gerade gebaut wird. */
    static final class Sprite {
        final byte[] svg;
        final String digest;
        final int width;
        final int height;

        Sprite(byte[] svg, String digest, int width, int height) {
            this.svg = svg;
            this.digest = digest;
            this.width = width;
            this.height = height;
        }
    }

    /** Zwischen TextureStitchEvent.Pre und .Post; dann sind alle angefragten Texturen Sprites. */
    private static volatile boolean stitching;
    private static final Map<ResourceLocation, Sprite> SPRITES = new HashMap<>();
    private static long atlasFree;
    private static boolean atlasTight;
    private static volatile int maxEdge = 8192;

    private SvgTextures() {
    }

    /** Ein Atlas wird gebaut, auf einer Grafikkarte, die Texturen bis edge x edge kann ({@link SvgVectors}). */
    static void atlasBegins(int edge) {
        synchronized (SPRITES) {
            maxEdge = Math.min(MAX_EDGE, edge);
            SPRITES.clear();
            // Ein Viertel des groesstmoeglichen Atlas fuer SVGs, der Rest fuer die anderen Texturen.
            atlasFree = (long) maxEdge * maxEdge / 4L;
            atlasTight = false;
            stitching = true;
        }
    }

    /** Der Atlas ist fertig: die SVGs darin, nach dem Namen ihrer Texturdatei. */
    static Map<ResourceLocation, Sprite> atlasEnds() {
        synchronized (SPRITES) {
            stitching = false;
            Map<ResourceLocation, Sprite> out = new HashMap<>(SPRITES);
            SPRITES.clear();
            return out;
        }
    }

    /**
     * Aus FallbackResourceManager.getResource, bevor Minecraft sucht: die SVG als PNG, wenn sie im selben oder einem
     * hoeheren Paket liegt als das PNG; sonst {@code null}, und Minecraft sucht wie immer.
     */
    @Nullable
    public static IResource resource(List<IResourcePack> packs, MetadataSerializer serializer,
            ResourceLocation location) throws IOException {
        if (!Milchmann77ConfigHandler.svgTextures) {
            return null;
        }
        String path = location.getResourcePath();
        if (!path.endsWith(".png") || path.contains("..")) {
            return null;
        }
        ResourceLocation svg = new ResourceLocation(location.getResourceDomain(),
                path.substring(0, path.length() - 4) + ".svg");
        ResourceLocation mcmeta = new ResourceLocation(location.getResourceDomain(), path + ".mcmeta");
        IResourcePack metaPack = null;
        for (int i = packs.size() - 1; i >= 0; i--) {
            IResourcePack pack = packs.get(i);
            if (pack instanceof DefaultResourcePack) {
                return null;
            }
            // wie bei Minecraft: Angaben aus dem hoechsten Paket bis hinunter zu dem mit der Textur
            if (metaPack == null && pack.resourceExists(mcmeta)) {
                metaPack = pack;
            }
            byte[] source = NO_SVG.containsKey(pack) || !pack.resourceExists(svg) ? null : source(pack, svg);
            if (source != null) {
                byte[] png = png(pack, svg, source, packs, i, location, metaPack != null);
                if (png == null) {
                    return null;
                }
                InputStream meta = metaPack == null ? null : metaPack.getInputStream(mcmeta);
                return new SimpleResource(pack.getPackName(), location, new ByteArrayInputStream(png), meta,
                        serializer);
            }
            if (pack.resourceExists(location)) {
                return null;
            }
        }
        return null;
    }

    /** Der Inhalt der SVG; {@code null}, wenn das Paket etwas anderes hergibt (dann fragt milifi es nicht mehr). */
    @Nullable
    private static byte[] source(IResourcePack pack, ResourceLocation svg) throws IOException {
        byte[] source;
        try (InputStream in = pack.getInputStream(svg)) {
            source = readAll(in);
        }
        if (!isImage(source)) {
            return source;
        }
        if (NO_SVG.put(pack, Boolean.TRUE) == null) {
            LOG.debug("SVG-Texturen: \"{}\" gibt fuer {} ein Bild her - milifi fragt dieses Paket nicht mehr nach SVGs.",
                    pack.getPackName(), svg);
        }
        return null;
    }

    /** PNG, JPEG oder GIF statt einer SVG. */
    static boolean isImage(byte[] data) {
        return data.length >= 4 && (data[0] == (byte) 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G'
                || data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 || data[0] == 'G' && data[1] == 'I'
                && data[2] == 'F' && data[3] == '8');
    }

    /** Die SVG als PNG-Datei, gemerkt oder neu gezeichnet; {@code null}, wenn sie sich nicht zeichnen laesst. */
    @Nullable
    private static byte[] png(IResourcePack pack, ResourceLocation svg, byte[] source, List<IResourcePack> packs,
            int from, ResourceLocation location, boolean animated) throws IOException {
        String digest = digest(source);
        float[] own = OWN.get(digest);
        if (own != null && !(own[0] > 0)) {
            return null;
        }
        try {
            SvgRenderer.Drawing drawing = null;
            if (own == null) {
                drawing = SvgRenderer.read(source);
                own = new float[] {drawing.width, drawing.height};
                OWN.put(digest, own);
            }
            int[] size = stitching ? sprite(location, source, digest, own, animated)
                    : size(own[0], own[1], original(packs, from, location), isColorMap(location) ? VANILLA
                    : resolution(), maxEdge);
            String key = digest + size[0] + "x" + size[1];
            synchronized (RENDERED) {
                byte[] done = RENDERED.get(key);
                if (done != null) {
                    return done;
                }
            }
            if (drawing == null) {
                drawing = SvgRenderer.read(source);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(drawing.render(size[0], size[1]), "png", out)) {
                throw new IOException("kein PNG-Schreiber");
            }
            byte[] png = out.toByteArray();
            remember(key, png);
            report(pack, svg, size[0], size[1]);
            return png;
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Exception | Error e) {
            // auch AWTError: svgSalamander fragt fuer Masseinheiten AWT nach der Bildschirmaufloesung
            OWN.put(digest, new float[2]);
            if (FAILED.add(pack.getPackName() + "|" + svg)) {
                int count = FAILED.size();
                if (count <= WARNED) {
                    LOG.warn("SVG-Textur {} aus \"{}\" laesst sich nicht zeichnen ({}) - es gilt, was ohne sie gaelte.{}",
                            svg, pack.getPackName(), String.valueOf(e), count == WARNED
                            ? " Weitere werden nur noch gezaehlt." : "");
                } else if (count % 100 == 0) {
                    LOG.warn("SVG-Texturen: {} lassen sich nicht zeichnen.", count);
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Groesse
    // ------------------------------------------------------------------

    /** Die Einstellung svgResolution: 16 bis 1024, oder 0 = so gross, wie es in der SVG steht. */
    static int resolution() {
        String choice = Milchmann77ConfigHandler.svgResolution;
        if ("svg".equalsIgnoreCase(choice)) {
            return 0;
        }
        try {
            int n = Integer.parseInt(choice.trim());
            // Zweierpotenzen: Alles andere kostet den ganzen Atlas Mipmap-Stufen.
            return n < VANILLA ? VANILLA : Integer.highestOneBit(Math.min(n, 1024));
        } catch (RuntimeException e) {
            return DEFAULT_RESOLUTION;
        }
    }

    /** Groesse eines Sprites - dreimal angefragt, aber nur einmal ausgerechnet, sonst passte der Platz im Atlas nicht. */
    private static int[] sprite(ResourceLocation location, byte[] source, String digest, float[] own,
            boolean animated) {
        synchronized (SPRITES) {
            Sprite known = SPRITES.get(location);
            if (known == null || !known.digest.equals(digest)) {
                int[] size = spriteSize(own[0], own[1], animated, resolution(), maxEdge, atlasFree);
                if (!atlasTight && size[0] < spriteSize(own[0], own[1], animated, resolution(), maxEdge,
                        Long.MAX_VALUE)[0]) {
                    atlasTight = true;
                    LOG.warn("SVG-Texturen: So viele so grosse passen nicht in den Textur-Atlas - ab hier ({}) zeichnet "
                            + "milifi sie kleiner. Eine kleinere Aufloesung in den Einstellungen macht alle gleich.",
                            location);
                }
                atlasFree -= (long) size[0] * size[1];
                known = new Sprite(source, digest, size[0], size[1]);
                SPRITES.put(location, known);
            }
            return new int[] {known.width, known.height};
        }
    }

    /**
     * Breite und Hoehe eines Sprites: resolution x resolution (0 = wie in der SVG). Eine hohe SVG mit Animation
     * (name.png.mcmeta) ist ein Streifen aus Bildern untereinander; jede andere steht, wenn sie nicht quadratisch ist,
     * mittig im Quadrat - Minecraft nimmt sonst nur quadratische Block- und Item-Texturen.
     */
    static int[] spriteSize(float ownWidth, float ownHeight, boolean animated, int resolution, int maxEdge,
            long free) {
        if (resolution <= 0) {
            return new int[] {SvgRenderer.size(ownWidth), SvgRenderer.size(ownHeight)};
        }
        int frames = animated ? Math.max(1, Math.round(ownHeight / ownWidth)) : 1;
        int edge = resolution;
        while (edge > VANILLA && ((long) edge * frames > maxEdge || (long) edge * edge * frames > MAX_PIXELS
                || (long) edge * edge * frames > free / ATLAS_SHARE)) {
            edge /= 2;
        }
        return new int[] {edge, edge * frames};
    }

    /**
     * Breite und Hoehe jeder anderen Textur: so viel mal groesser als das Original (das PNG, das die SVG ersetzt; ohne
     * eines die Groesse in der SVG), wie die Aufloesung ueber Minecrafts 16 liegt - aus 256x256 wird bei 64 also
     * 1024x1024.
     */
    static int[] size(float ownWidth, float ownHeight, @Nullable int[] original, int resolution, int maxEdge) {
        if (resolution <= 0) {
            return new int[] {SvgRenderer.size(ownWidth), SvgRenderer.size(ownHeight)};
        }
        float width = original != null ? original[0] : ownWidth;
        float height = original != null ? original[1] : ownHeight;
        int times = resolution / VANILLA;
        while (times > 1 && Math.max(width, height) * times > Math.min(MAX_OTHER, maxEdge)) {
            times /= 2;
        }
        return new int[] {SvgRenderer.size(width * times), SvgRenderer.size(height * times)};
    }

    /** Farbkarten (Gras, Laub, die von OptiFine) liest das Spiel Pixel fuer Pixel - die muessen bleiben, wie sie sind. */
    static boolean isColorMap(ResourceLocation location) {
        return location.getResourcePath().contains("colormap/");
    }

    /** Groesse des PNGs, das ohne die SVG gelten wuerde: aus demselben Paket oder dem naechsten darunter. */
    @Nullable
    private static int[] original(List<IResourcePack> packs, int from, ResourceLocation location) {
        for (int i = from; i >= 0; i--) {
            try {
                IResourcePack pack = packs.get(i);
                if (pack.resourceExists(location)) {
                    try (InputStream in = pack.getInputStream(location)) {
                        return pngSize(in);
                    }
                }
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** Breite und Hoehe aus dem Kopf eines PNGs; {@code null}, wenn es keines ist. */
    @Nullable
    static int[] pngSize(InputStream in) throws IOException {
        byte[] head = new byte[24];
        int have = 0;
        int read;
        while (have < head.length && (read = in.read(head, have, head.length - have)) > 0) {
            have += read;
        }
        if (have < head.length || !isImage(head) || head[0] != (byte) 0x89) {
            return null;
        }
        int width = number(head, 16);
        int height = number(head, 20);
        return width > 0 && height > 0 ? new int[] {width, height} : null;
    }

    private static int number(byte[] data, int at) {
        return (data[at] & 255) << 24 | (data[at + 1] & 255) << 16 | (data[at + 2] & 255) << 8 | data[at + 3] & 255;
    }

    private static void remember(String key, byte[] png) {
        synchronized (RENDERED) {
            byte[] old = RENDERED.put(key, png);
            cached += png.length - (old == null ? 0 : old.length);
            Iterator<byte[]> eldest = RENDERED.values().iterator();
            while (cached > CACHE_BYTES && RENDERED.size() > 1) {
                cached -= eldest.next().length;
                eldest.remove();
            }
        }
    }

    private static void report(IResourcePack pack, ResourceLocation svg, int width, int height) {
        int count = DRAWN.incrementAndGet();
        if (count <= REPORTED) {
            LOG.info("SVG-Textur: {} aus \"{}\" als {}x{} gezeichnet{}", svg, pack.getPackName(), width, height,
                    count == REPORTED ? " (weitere nur noch gezaehlt)" : "");
        } else if (count % 100 == 0) {
            LOG.info("SVG-Texturen: {} gezeichnet", count);
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static String digest(byte[] data) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(data);
            StringBuilder text = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                text.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            }
            return text.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Wie viele SVGs bisher gezeichnet wurden (nicht aus dem Speicher). */
    static int drawn() {
        return DRAWN.get();
    }

    /** Nur fuer Tests: Speicher und Meldungen leeren. */
    static void reset() {
        synchronized (RENDERED) {
            RENDERED.clear();
            cached = 0;
        }
        FAILED.clear();
        OWN.clear();
        NO_SVG.clear();
        DRAWN.set(0);
        stitching = false;
    }
}
