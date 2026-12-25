package net.milchmann77.milifi.client;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.FrameAddress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Bilderrahmen von LittleFrames (seit 25.12.2026), auch die aus LittleTiles: Sie zeigen SVG-Dateien und Bilder, die in
 * der Adresse selbst stecken ({@link FrameAddress}: Base64, data-Adressen, SVG als Text).
 * <p>
 * Eine SVG zeichnet die Grafikkarte wie auf Bloecken und Items aus ihren Formen ({@link SvgVectorData}) - ein Plan ueber
 * zehn Bloecke ist auch mit der Nase davor scharf. In der Ferne und ueberall, wo das nicht geht (Shaderpack, SVGs mit
 * eingebetteten Bildern, weichen Masken, Filtern), gilt eine Pixeltextur: die laengere Seite so breit wie
 * {@link #BLOCKS} Bloecke in der eingestellten Aufloesung (svgResolution), mit Mipmaps statt des groben Filters, den
 * LittleFrames fuer alles nimmt.
 * <p>
 * Haken (core/LittleFramesTransformer) - LittleFrames laedt ein Bild in einem eigenen Thread (TextureSeeker: load,
 * readType, ImageIO.read) und bringt es im Hauptthread auf die Grafikkarte (TextureCache.uploadFrame):
 * <ul>
 * <li>{@link #embedded}, {@link #contentType}, {@link #type}, {@link #read} beim Laden,</li>
 * <li>{@link #upload}, {@link #delete} fuer die Textur,</li>
 * <li>{@link #texture}, {@link #draw} beim Zeichnen beider Arten von Rahmen,</li>
 * <li>{@link #addressLength}, {@link #pasted}, {@link #tooltip} fuer das Adressfeld in ihren Fenstern.</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class FramePictures {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /** Laengere Seite der Pixeltextur in Bloecken der eingestellten Aufloesung, und hoechstens so viele Pixel. */
    private static final int BLOCKS = 16;
    private static final int MAX_EDGE = 2048;
    /** Mit der Aufloesung "wie in der SVG" gilt nur diese Grenze. */
    private static final int MAX_OWN_EDGE = 4096;
    /** So viele Bilder stehen einzeln im Log, danach nur noch jedes hundertste. */
    private static final int REPORTED = 10;
    /** LittleFrames laesst 512 Zeichen zu. */
    private static final int ORIGINAL_LENGTH = 512;
    /** So lange steht der Hinweis auf ein zu grosses Bild am Adressfeld. */
    private static final long HINT_NANOS = 12000000000L;
    private static final int HINT_WIDTH = 230;

    /** LittleFrames laedt bis zu fuenf Bilder zugleich - gezeichnet wird eines nach dem anderen. */
    private static final Object DRAWING = new Object();
    private static final AtomicInteger DRAWN = new AtomicInteger();

    /** Die SVGs, die gerade auf der Grafikkarte liegen, nach der Nummer ihrer Textur. */
    private static final Int2ObjectMap<Shown> SHOWN = new Int2ObjectOpenHashMap<Shown>();
    private static int current;

    @Nullable
    private static ArrayList<String> hint;
    private static long hintSince;

    private FramePictures() {
    }

    /** Eine SVG, fuer LittleFrames ein Bild wie jedes andere; dabei, was die Grafikkarte von ihr braucht. */
    static final class Picture extends BufferedImage {
        /** null = nur als Pixeltextur. */
        @Nullable
        final SvgVectorData shapes;
        /** Alle Mipmap-Stufen hintereinander, jede halb so gross wie die davor. */
        IntBuffer levels;

        Picture(int width, int height, @Nullable SvgVectorData shapes) {
            super(width, height, TYPE_INT_ARGB);
            this.shapes = shapes;
        }
    }

    private static final class Shown {
        @Nullable
        SvgVectorShader vectors;
    }

    // ------------------------------------------------------------------
    // Laden, in LittleFrames' eigenem Thread
    // ------------------------------------------------------------------

    /**
     * Am Anfang von TextureSeeker.load: die Datei, wenn sie in der Adresse steckt; null = LittleFrames laedt wie immer.
     * Ist sie unlesbar, kommt eine leere Datei zurueck - eine Ausnahme hielte LittleFrames fuer ein Video.
     */
    @Nullable
    public static byte[] embedded(String address) {
        if (!FrameAddress.embedded(address)) {
            return null;
        }
        try {
            return FrameAddress.decode(address);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Bilderrahmen: Das Bild in der Adresse {} laesst sich nicht lesen. {}", FrameAddress.brief(address),
                    e.getMessage());
            return new byte[0];
        }
    }

    /**
     * Statt URLConnection.getContentType in TextureSeeker.load: Was kein "image/..." ist, haelt LittleFrames fuer ein
     * Video. SVGs verschicken manche Server aber als Text oder XML, und bei Dateien kennt Java den Typ gar nicht. Ob es
     * wirklich eine ist, entscheidet danach {@link #type}.
     */
    @Nullable
    public static String contentType(@Nullable String type, String address) {
        if (!Milchmann77ConfigHandler.frameSvg || type != null && type.startsWith("image")) {
            return type;
        }
        String lower = type == null ? "" : type.toLowerCase(Locale.ROOT);
        if (lower.contains("svg") || lower.contains("xml") && !lower.contains("html")) {
            return "image/svg+xml";
        }
        String path = address;
        for (char end : new char[] {'#', '?'}) {
            int at = path.indexOf(end);
            path = at < 0 ? path : path.substring(0, at);
        }
        path = path.toLowerCase(Locale.ROOT);
        return path.endsWith(".svg") || path.endsWith(".svgz") ? "image/svg+xml" : type;
    }

    /** Am Anfang von TextureSeeker.readType: "svg", wenn es eine ist; null = LittleFrames sieht selbst nach. */
    @Nullable
    public static String type(byte[] file) {
        return Milchmann77ConfigHandler.frameSvg && SvgSource.isSvg(file) ? "svg" : null;
    }

    /** Statt ImageIO.read in TextureSeeker.run. */
    @Nullable
    public static BufferedImage read(InputStream in) throws IOException {
        byte[] file = SvgTextures.readAll(in);
        if (!Milchmann77ConfigHandler.frameSvg) {
            return ImageIO.read(new ByteArrayInputStream(file));
        }
        if (file.length == 0) {
            throw new IOException("Kein lesbares Bild in der Adresse");
        }
        if (!SvgSource.isSvg(file)) {
            return ImageIO.read(new ByteArrayInputStream(file));
        }
        try {
            synchronized (DRAWING) {
                return picture(file);
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception | Error e) {
            // auch Fehler: Sie beendeten den Thread, und der Rahmen bliebe fuer immer beim Laden stehen
            throw new IOException("Die SVG laesst sich nicht zeichnen: " + e, e);
        }
    }

    private static Picture picture(byte[] svg) throws Exception {
        long start = System.nanoTime();
        SvgRenderer.Drawing drawing = SvgRenderer.read(svg);
        int[] size = size(drawing.width, drawing.height, SvgTextures.resolution());
        SvgVectorData shapes = null;
        String why = "abgeschaltet";
        if (Milchmann77ConfigHandler.svgVectors) {
            try {
                shapes = SvgVectorData.picture(drawing, size[0], size[1]);
            } catch (Exception | Error e) {
                why = e.getMessage() != null ? e.getMessage() : e.toString();
            }
        }
        Picture picture = new Picture(size[0], size[1], shapes);
        drawing.render(picture);
        picture.levels = levels(((DataBufferInt) picture.getRaster().getDataBuffer()).getData(), size[0], size[1]);
        int count = DRAWN.incrementAndGet();
        if (count <= REPORTED || count % 100 == 0) {
            LOG.info("Bilderrahmen: SVG als {}x{} gezeichnet, {} ({} ms){}", size[0], size[1], shapes != null
                    ? "aus der Naehe echte Vektoren (" + shapes.texels() / 64 + " KB)" : "ohne echte Vektoren: " + why,
                    (System.nanoTime() - start) / 1000000L, count < REPORTED ? "" : " - bisher " + count
                    + ", weiter steht hier nur noch jede hundertste");
        }
        return picture;
    }

    /** Groesse der Pixeltextur im Seitenverhaeltnis der SVG; resolution 0 = so gross, wie es in ihr steht. */
    static int[] size(float ownWidth, float ownHeight, int resolution) {
        float longest = Math.max(ownWidth, ownHeight);
        int edge = resolution <= 0 ? Math.min(SvgRenderer.size(longest), MAX_OWN_EDGE)
                : Math.min(resolution * BLOCKS, MAX_EDGE);
        return new int[] {SvgRenderer.size(ownWidth / longest * edge), SvgRenderer.size(ownHeight / longest * edge)};
    }

    // ------------------------------------------------------------------
    // Mipmaps
    // ------------------------------------------------------------------

    /** Das Bild und seine Verkleinerungen bis 1x1, alle in einem Puffer. */
    static IntBuffer levels(int[] pixels, int width, int height) {
        ArrayList<int[]> levels = new ArrayList<int[]>();
        ArrayList<int[]> sizes = new ArrayList<int[]>();
        levels.add(pixels);
        sizes.add(new int[] {width, height});
        int total = pixels.length;
        int w = width;
        int h = height;
        while (w > 1 || h > 1) {
            int[] smaller = smaller(levels.get(levels.size() - 1), w, h);
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            levels.add(smaller);
            sizes.add(new int[] {w, h});
            total += smaller.length;
        }
        for (int i = levels.size() - 2; i >= 0; i--) {
            bleed(levels.get(i), sizes.get(i), levels.get(i + 1), sizes.get(i + 1));
        }
        IntBuffer all = BufferUtils.createIntBuffer(total);
        for (int[] level : levels) {
            all.put(level);
        }
        all.flip();
        return all;
    }

    /** Halb so gross (abgerundet), jeder Pixel das nach Flaeche und Deckkraft gewichtete Mittel derer unter ihm. */
    private static int[] smaller(int[] from, int w, int h) {
        int nw = Math.max(1, w / 2);
        int nh = Math.max(1, h / 2);
        double across = (double) w / nw;
        double down = (double) h / nh;
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) {
            double top = y * down;
            double bottom = top + down;
            int lastRow = Math.min(h, (int) Math.ceil(bottom - 1.0E-6));
            for (int x = 0; x < nw; x++) {
                double left = x * across;
                double right = left + across;
                int lastColumn = Math.min(w, (int) Math.ceil(right - 1.0E-6));
                double a = 0.0;
                double r = 0.0;
                double g = 0.0;
                double b = 0.0;
                for (int v = (int) top; v < lastRow; v++) {
                    double high = Math.min(v + 1, bottom) - Math.max(v, top);
                    for (int u = (int) left; u < lastColumn; u++) {
                        int c = from[v * w + u];
                        double weight = high * (Math.min(u + 1, right) - Math.max(u, left)) * (c >>> 24);
                        a += weight;
                        r += weight * (c >> 16 & 255);
                        g += weight * (c >> 8 & 255);
                        b += weight * (c & 255);
                    }
                }
                if (a > 0.0) {
                    out[y * nw + x] = (int) (a / (across * down) + 0.5) << 24 | (int) (r / a + 0.5) << 16
                            | (int) (g / a + 0.5) << 8 | (int) (b / a + 0.5);
                }
            }
        }
        return out;
    }

    /**
     * Durchsichtige Pixel bekommen die Farbe ihrer Umgebung (aus der naechstkleineren Stufe). Sonst mischte die
     * Grafikkarte beim Glaetten ihr Schwarz in die Raender.
     */
    private static void bleed(int[] level, int[] size, int[] smaller, int[] smallerSize) {
        for (int y = 0; y < size[1]; y++) {
            int row = Math.min(smallerSize[1] - 1, y / 2) * smallerSize[0];
            for (int x = 0; x < size[0]; x++) {
                int i = y * size[0] + x;
                if (level[i] >>> 24 == 0) {
                    level[i] = smaller[row + Math.min(smallerSize[0] - 1, x / 2)] & 0xFFFFFF;
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Grafikkarte, im Hauptthread
    // ------------------------------------------------------------------

    /** Am Anfang von TextureCache.uploadFrame: bringt eine SVG auf die Grafikkarte; 0 = LittleFrames macht es. */
    public static int upload(BufferedImage image) {
        if (!(image instanceof Picture)) {
            return 0;
        }
        Picture picture = (Picture) image;
        int id = GL11.glGenTextures();
        GlStateManager.bindTexture(id);
        int width = picture.getWidth();
        int height = picture.getHeight();
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        int level = 0;
        IntBuffer pixels = picture.levels;
        for (int at = 0; at < pixels.capacity(); level++) {
            pixels.limit(at + width * height);
            pixels.position(at);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, level, GL11.GL_RGBA8, width, height, 0, GL12.GL_BGRA,
                    GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
            at += width * height;
            width = Math.max(1, width / 2);
            height = Math.max(1, height / 2);
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, level - 1);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        filter();
        Shown shown = new Shown();
        if (picture.shapes != null) {
            try {
                SvgVectorShader vectors = new SvgVectorShader();
                shown.vectors = SvgVectorShader.supported() && vectors.upload(picture.shapes) ? vectors : null;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Bilderrahmen: keine echten Vektoren - die SVG bleibt eine Textur.", e);
            }
        }
        SHOWN.put(id, shown);
        return id;
    }

    /** Statt GlStateManager.deleteTexture in TextureCache.remove. */
    public static void delete(int id) {
        GlStateManager.deleteTexture(id);
        Shown shown = SHOWN.remove(id);
        if (shown != null && shown.vectors != null) {
            shown.vectors.delete();
        }
    }

    /** Nach FrameDisplay.texture() in beiden Renderern: Diese Textur bekommt der Rahmen, der jetzt gezeichnet wird. */
    public static int texture(int id) {
        current = id;
        return id;
    }

    /** Statt Tessellator.draw() in beiden Renderern. */
    public static void draw(Tessellator tessellator) {
        Shown shown = SHOWN.get(current);
        if (shown == null) {
            tessellator.draw();
            return;
        }
        // LittleFrames hat gerade GL_NEAREST eingestellt
        filter();
        boolean on = begin(shown);
        try {
            tessellator.draw();
        } finally {
            if (on) {
                shown.vectors.end();
            }
        }
    }

    private static boolean begin(Shown shown) {
        if (shown.vectors == null || !Milchmann77ConfigHandler.svgVectors || SvgVectors.shaderPack()) {
            return false;
        }
        try {
            return shown.vectors.begin(current);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Bilderrahmen: echte Vektoren nach einem Fehler abgeschaltet - die SVG bleibt eine Textur.", e);
            shown.vectors = null;
            return false;
        }
    }

    private static void filter() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    // ------------------------------------------------------------------
    // Das Adressfeld
    // ------------------------------------------------------------------

    /** Statt der 512 Zeichen, die LittleFrames zulaesst. */
    public static int addressLength() {
        return Milchmann77ConfigHandler.frameSvg ? FrameAddress.MAX_LENGTH : ORIGINAL_LENGTH;
    }

    /**
     * Was beim Schreiben und Einfuegen ins Adressfeld kommt: derselbe Text; bei einem Bild die Adresse mit diesem Bild
     * (ein anderes Objekt - sie ersetzt alles, was im Feld steht); null = zu gross, das Feld bleibt, wie es ist.
     */
    @Nullable
    public static String pasted(String text) {
        hint = null;
        if (!FrameAddress.embedded(text)) {
            return text;
        }
        try {
            byte[] file = FrameAddress.decode(text);
            String address = address(text.trim(), file);
            if (address.length() <= FrameAddress.MAX_LENGTH) {
                return address;
            }
            hint = lines(TextFormatting.RED, "milifi.frame.tooBig", Integer.valueOf((file.length + 1023) / 1024),
                    Integer.valueOf(FrameAddress.MAX_LENGTH / 4 * 3 / 1024));
            hintSince = System.nanoTime();
            return null;
        } catch (IOException | RuntimeException e) {
            // unlesbar: genau so stehen lassen, der Rahmen zeigt dann seinen Fehler
            return new String(text);
        }
    }

    /**
     * Die Adresse fuer dieses Bild: die eingefuegte, wenn sie so ins Feld passt (Zeilenumbrueche und Umlaute tun das
     * nicht), sonst neu als Base64 - eine SVG, die auch damit zu lang ist, vorher gepackt.
     */
    private static String address(String text, byte[] file) throws IOException {
        if (text.regionMatches(true, 0, "data:", 0, 5) && text.length() <= FrameAddress.MAX_LENGTH && plain(text)) {
            return new String(text);
        }
        boolean svg = SvgSource.isSvg(file);
        String head = "data:" + (svg ? "image/svg+xml" : file.length > 1 && file[0] == (byte) 0x89 ? "image/png"
                : file.length > 1 && file[0] == 'G' ? "image/gif" : "image/jpeg") + ";base64,";
        String address = head + Base64.getEncoder().encodeToString(file);
        if (address.length() > FrameAddress.MAX_LENGTH && svg && !SvgSource.isPacked(file)) {
            ByteArrayOutputStream packed = new ByteArrayOutputStream();
            try (GZIPOutputStream out = new GZIPOutputStream(packed)) {
                out.write(file);
            }
            address = head + Base64.getEncoder().encodeToString(packed.toByteArray());
        }
        return address;
    }

    private static boolean plain(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < ' ' || c > '~') {
                return false;
            }
        }
        return true;
    }

    /** Am Anfang von GuiUrlTextfield.getTooltip: Hilfe am leeren Feld oder warum nichts eingefuegt wurde; sonst null. */
    @Nullable
    public static ArrayList<String> tooltip(String address) {
        if (!Milchmann77ConfigHandler.frameSvg) {
            return null;
        }
        if (hint != null) {
            if (System.nanoTime() - hintSince < HINT_NANOS) {
                return new ArrayList<String>(hint);
            }
            hint = null;
        }
        return address.isEmpty() ? lines(TextFormatting.GRAY, "milifi.frame.help") : null;
    }

    private static ArrayList<String> lines(TextFormatting color, String key, Object... values) {
        ArrayList<String> out = new ArrayList<String>();
        for (String line : Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(I18n.format(key, values),
                HINT_WIDTH)) {
            out.add(color + line);
        }
        return out;
    }
}
