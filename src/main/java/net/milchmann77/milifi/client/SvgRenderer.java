package net.milchmann77.milifi.client;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.kitfox.svg.SVGDiagram;
import com.kitfox.svg.SVGElement;
import com.kitfox.svg.SVGException;
import com.kitfox.svg.SVGRoot;
import com.kitfox.svg.SVGUniverse;
import com.kitfox.svg.animation.AnimationElement;
import com.kitfox.svg.xml.StyleAttribute;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zeichnet eine SVG mit svgSalamander (FormDev, BSD-Lizenz; liegt in der milifi-Jar) in ein Bild. Die einzige Klasse,
 * die svgSalamander anfasst; fehlt die Bibliothek, scheitert nur sie, und {@link SvgTextures} faellt auf das PNG
 * zurueck.
 * <p>
 * Die eigene Groesse steht in der SVG: width und height in Pixeln (ohne Einheit oder px; mm, cm, in, pt und pc mit
 * 96 dpi wie im Browser). Fehlt eine davon oder ist sie in Prozent, kommt sie aus der viewBox, im Seitenverhaeltnis der
 * viewBox; ohne beides laesst sich die SVG nicht zeichnen. Gezeichnet wird sie in jeder verlangten Groesse
 * ({@link SvgTextures} rechnet sie aus): Der Inhalt waechst mit, bei anderem Seitenverhaeltnis steht er in der Mitte
 * oder so, wie es die SVG verlangt (preserveAspectRatio, das svgSalamander nicht beachtet; siehe {@link #fit}).
 * <p>
 * Eine SVG aus einem Ressourcenpaket laedt nichts nach - weder Bilder (nur eingebettete, data:) noch andere SVGs aus
 * dem Netz oder von der Platte (use, Verlaeufe, Muster mit fremder Adresse bleiben leer). CSS aus style-Elementen
 * setzt vorher {@link SvgSource} ein. Gezeichnet wird mit Kantenglaettung; Formen genau auf dem Pixelraster (Pixel-Art
 * als Rechtecke) bleiben dabei scharf.
 */
@SideOnly(Side.CLIENT)
final class SvgRenderer {

    private static final AtomicLong NAMES = new AtomicLong();
    /** Zahl mit Einheit, wie sie in width und height stehen darf. */
    private static final Pattern LENGTH = Pattern.compile(
            "([+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?)\\s*(px|pt|pc|mm|cm|in)?");

    private SvgRenderer() {
    }

    /** In der Groesse, die in der SVG steht. */
    static BufferedImage render(byte[] svg) throws IOException, SVGException {
        Drawing drawing = read(svg);
        return drawing.render(size(drawing.width), size(drawing.height));
    }

    /** Liest die SVG, gezeichnet wird noch nichts. */
    static Drawing read(byte[] svg) throws IOException, SVGException {
        SVGUniverse universe = new Local();
        universe.setImageDataInlineOnly(true);
        byte[] source = SvgSource.prepare(svg);
        URI uri = universe.loadSVG(new ByteArrayInputStream(source), "milifi-" + NAMES.incrementAndGet());
        SVGDiagram diagram = uri == null ? null : universe.getDiagram(uri, false);
        SVGRoot root = diagram == null ? null : diagram.getRoot();
        if (root == null) {
            throw new IOException("keine lesbare SVG");
        }
        diagram.setIgnoringClipHeuristic(true);
        float w = length(attribute(root, "width"));
        float h = length(attribute(root, "height"));
        float[] box = viewBox(attribute(root, "viewBox"));
        if (!(w > 0) || !(h > 0)) {
            if (box == null) {
                throw new IOException("ohne Groesse (width und height oder viewBox noetig)");
            }
            if (w > 0) {
                h = w * box[3] / box[2];
            } else if (h > 0) {
                w = h * box[2] / box[3];
            } else {
                w = box[2];
                h = box[3];
            }
        }
        // ohne viewBox waechst der Inhalt nicht mit
        return new Drawing(diagram, root, w, h, box != null ? box : new float[] {0, 0, w, h},
                attribute(root, "preserveAspectRatio"));
    }

    /** Eine gelesene SVG: ihre eigene Groesse in Pixeln, zu zeichnen in jeder anderen. */
    static final class Drawing {
        final float width;
        final float height;
        private final SVGDiagram diagram;
        private final SVGRoot root;
        private final float[] box;
        private final String aspect;

        private Drawing(SVGDiagram diagram, SVGRoot root, float width, float height, float[] box, String aspect) {
            this.diagram = diagram;
            this.root = root;
            this.width = width;
            this.height = height;
            this.box = box;
            this.aspect = aspect;
        }

        BufferedImage render(int w, int h) throws IOException, SVGException {
            if (w <= 0 || h <= 0 || w > SvgTextures.MAX_EDGE || h > SvgTextures.MAX_EDGE
                    || (long) w * h > SvgTextures.MAX_PIXELS) {
                throw new IOException("zu gross: " + w + "x" + h + " (hoechstens " + SvgTextures.MAX_EDGE
                        + " an einer Kante und " + SvgTextures.MAX_PIXELS + " Pixel)");
            }
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                draw(g, w, h);
            } finally {
                g.dispose();
            }
            return image;
        }

        /** Zeichnet in w x h Einheiten - in ein Bild oder in {@link SvgRecorder}, der die Formen aufschreibt. */
        void draw(Graphics2D g, int w, int h) throws SVGException {
            // genau diese Groesse an svgSalamander: Prozent, Einheiten und Bruchteile waeren dort anders
            set(root, "width", Integer.toString(w));
            set(root, "height", Integer.toString(h));
            // Ohne width und height nimmt svgSalamander den Anfang der viewBox als Ort im Bild (alles verschoben).
            set(root, "x", "0");
            set(root, "y", "0");
            float[] fit = fit(box, w, h, aspect);
            set(root, "viewBox", fit[0] + " " + fit[1] + " " + fit[2] + " " + fit[3]);
            root.build();
            diagram.render(g);
        }
    }

    /**
     * Die viewBox im Seitenverhaeltnis des Bildes: so weit vergroessert, dass alles hineinpasst (meet), oder
     * verkleinert, bis das Bild voll ist (slice), nach preserveAspectRatio ausgerichtet; ohne Angabe mittig und ganz.
     */
    static float[] fit(float[] box, int w, int h, String aspect) {
        String how = aspect == null ? "" : aspect;
        if (how.contains("none")) {
            return box;
        }
        double acrossScale = w / (double) box[2];
        double downScale = h / (double) box[3];
        double scale = how.contains("slice") ? Math.max(acrossScale, downScale) : Math.min(acrossScale, downScale);
        double width = w / scale;
        double height = h / scale;
        double across = how.contains("xMin") ? 0 : how.contains("xMax") ? 1 : 0.5;
        double down = how.contains("YMin") ? 0 : how.contains("YMax") ? 1 : 0.5;
        return new float[] {(float) (box[0] + (box[2] - width) * across), (float) (box[1] + (box[3] - height) * down),
                (float) width, (float) height};
    }

    /** Pixel aus einer Laenge der SVG: gerundet, mindestens 1, ungueltig = 0 (Riesiges wird Integer.MAX_VALUE). */
    static int size(float value) {
        if (!(value > 0)) {
            return 0;
        }
        return Math.max(1, Math.round(value));
    }

    /** Laenge in Pixeln bei 96 dpi; NaN, wenn sie fehlt, in Prozent oder sonst unbrauchbar ist. */
    static float length(String text) {
        if (text == null) {
            return Float.NaN;
        }
        Matcher m = LENGTH.matcher(text.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) {
            return Float.NaN;
        }
        float value = Float.parseFloat(m.group(1));
        String unit = m.group(2) == null ? "px" : m.group(2);
        switch (unit) {
            case "in":
                return value * 96F;
            case "cm":
                return value * 96F / 2.54F;
            case "mm":
                return value * 96F / 25.4F;
            case "pt":
                return value * 96F / 72F;
            case "pc":
                return value * 16F;
            default:
                return value;
        }
    }

    /** viewBox als x, y, Breite, Hoehe; {@code null}, wenn sie fehlt oder keine Flaeche hat. */
    static float[] viewBox(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.trim().split("[\\s,]+");
        if (parts.length != 4) {
            return null;
        }
        float[] box = new float[4];
        try {
            for (int i = 0; i < 4; i++) {
                box[i] = Float.parseFloat(parts[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return box[2] > 0 && box[3] > 0 && !Float.isInfinite(box[2]) && !Float.isInfinite(box[3]) ? box : null;
    }

    private static String attribute(SVGElement element, String name) throws SVGException {
        StyleAttribute style = new StyleAttribute(name);
        return element.getPres(style) ? style.getStringValue() : null;
    }

    private static void set(SVGElement element, String name, String value) throws SVGException {
        if (element.hasAttribute(name, AnimationElement.AT_XML)) {
            element.setAttribute(name, AnimationElement.AT_XML, value);
        } else {
            element.addAttribute(name, AnimationElement.AT_XML, value);
        }
    }

    /**
     * svgSalamander, das nur das eine Dokument kennt: Verweise auf andere Dateien oder Adressen (use, Verlaeufe,
     * Muster, Masken) laden nichts nach, sondern bleiben leer.
     */
    private static final class Local extends SVGUniverse {
        private static final long serialVersionUID = 1L;

        @Override
        public SVGElement getElement(URI path, boolean loadIfAbsent) {
            URI base;
            try {
                base = new URI(path.getScheme(), path.getSchemeSpecificPart(), null);
            } catch (URISyntaxException | RuntimeException e) {
                return null;
            }
            // fremde Dokumente gar nicht erst anfragen (svgSalamander schriebe sonst einen Fehler ins Log)
            return super.getDiagram(base, false) == null ? null : super.getElement(path, false);
        }

        @Override
        public SVGDiagram getDiagram(URI xmlBase, boolean loadIfAbsent) {
            return super.getDiagram(xmlBase, false);
        }

        @Override
        public URI loadSVG(URL docRoot, boolean forceLoad) {
            return null;
        }
    }
}
