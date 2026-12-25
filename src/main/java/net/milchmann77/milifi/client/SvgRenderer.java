package net.milchmann77.milifi.client;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eine SVG als Bild in jeder verlangten Groesse. Gelesen wird sie von {@link SvgSource}, gezeichnet von
 * {@link SvgPainter}.
 * <p>
 * Die eigene Groesse steht in der SVG: width und height in Pixeln (ohne Einheit oder px; mm, cm, in, pt und pc mit
 * 96 dpi wie im Browser). Fehlt eine davon oder ist sie in Prozent, kommt sie aus der viewBox, im Seitenverhaeltnis der
 * viewBox; ohne beides ist sie so gross wie ihr Inhalt. Bei anderem Seitenverhaeltnis steht der Inhalt in der Mitte oder
 * so, wie es die SVG verlangt (preserveAspectRatio).
 * <p>
 * Eine SVG laedt nichts nach - weder Bilder (nur eingebettete, data:) noch andere SVGs aus dem Netz oder von der Platte.
 * Gezeichnet wird mit Kantenglaettung; Formen genau auf dem Pixelraster (Pixel-Art) bleiben hart.
 */
@SideOnly(Side.CLIENT)
final class SvgRenderer {

    private SvgRenderer() {
    }

    /** In der Groesse, die in der SVG steht. */
    static BufferedImage render(byte[] svg) throws IOException {
        Drawing drawing = read(svg);
        return drawing.render(size(drawing.width), size(drawing.height));
    }

    /** Liest die SVG, gezeichnet wird noch nichts. */
    static Drawing read(byte[] svg) throws IOException {
        try {
            return open(SvgSource.read(svg));
        } catch (StackOverflowError e) {
            throw deep();
        }
    }

    private static IOException deep() {
        return new IOException("viel zu tief verschachtelt");
    }

    private static Drawing open(Document document) throws IOException {
        Element root = document.getDocumentElement();
        if (root == null || !"svg".equals(SvgCss.name(root))) {
            throw new IOException("keine SVG");
        }
        SvgPainter painter = new SvgPainter(document);
        SvgCss.Style style = painter.css.style(root, null);
        double w = own(root, style, "width");
        double h = own(root, style, "height");
        double[] box = SvgPainter.box(root.getAttribute("viewBox"));
        if (box == null && !(w > 0.0 && h > 0.0)) {
            box = painter.extent();
            if (box == null) {
                throw new IOException("ohne Groesse (width und height oder viewBox) und ohne Inhalt");
            }
        }
        if (!(w > 0.0) || !(h > 0.0)) {
            if (w > 0.0) {
                h = w * box[3] / box[2];
            } else if (h > 0.0) {
                w = h * box[2] / box[3];
            } else {
                w = box[2];
                h = box[3];
            }
        }
        // ohne viewBox sind die Koordinaten die Pixel der eigenen Groesse
        return new Drawing(painter, (float) w, (float) h, box != null ? box : new double[] {0.0, 0.0, w, h},
                root.getAttribute("preserveAspectRatio"));
    }

    /** NaN, wenn die Angabe fehlt oder in Prozent ist. */
    private static double own(Element root, SvgCss.Style style, String name) {
        double value = own(style.own(name));
        return Double.isNaN(value) ? own(root.getAttribute(name)) : value;
    }

    private static double own(String text) {
        double value = text == null || text.indexOf('%') >= 0 ? Double.NaN
                : SvgValues.length(text, 0.0, 16.0, Double.NaN);
        return value > 0.0 && value < 1.0E9 ? value : Double.NaN;
    }

    /** Eine gelesene SVG: ihre eigene Groesse in Pixeln, zu zeichnen in jeder anderen. */
    static final class Drawing {
        final float width;
        final float height;
        private final SvgPainter painter;
        private final double[] box;
        private final String aspect;

        private Drawing(SvgPainter painter, float width, float height, double[] box, String aspect) {
            this.painter = painter;
            this.width = width;
            this.height = height;
            this.box = box;
            this.aspect = aspect;
        }

        BufferedImage render(int w, int h) throws IOException {
            if (w <= 0 || h <= 0 || w > SvgTextures.MAX_EDGE || h > SvgTextures.MAX_EDGE
                    || (long) w * h > SvgTextures.MAX_PIXELS) {
                throw new IOException("zu gross: " + w + "x" + h + " (hoechstens " + SvgTextures.MAX_EDGE
                        + " an einer Kante und " + SvgTextures.MAX_PIXELS + " Pixel)");
            }
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            render(image);
            return image;
        }

        /** Fuellt dieses (noch leere) Bild. */
        void render(BufferedImage image) throws IOException {
            Graphics2D g = image.createGraphics();
            try {
                SvgPainter.hints(g);
                paint(g, image, image.getWidth(), image.getHeight());
            } finally {
                g.dispose();
            }
        }

        /** Schreibt die Formen auf, fuer eine Zeichenflaeche von w x h. */
        void record(SvgRecorder recorder, int w, int h) throws IOException {
            paint(recorder, null, w, h);
        }

        private void paint(Graphics2D g, BufferedImage image, int w, int h) throws IOException {
            try {
                painter.paint(g, image, w, h, SvgPainter.fit(box, w, h, aspect), box[2], box[3], Math.min(w / width,
                        h / height));
            } catch (StackOverflowError e) {
                throw deep();
            } catch (InternalError e) {
                throw new IOException("Java verrechnet sich an einer der Formen", e);
            }
        }

        /** In eine andere SVG: view kennt schon die Lage dieses Bildes in seiner eigenen Groesse, field ist alles davon. */
        void into(SvgPainter.Layer to, SvgPainter.View view, Rectangle2D field, long until) {
            painter.into(to, view, field, SvgPainter.fit(box, width, height, aspect), box[2], box[3], until);
        }
    }

    /** Pixel aus einer Laenge der SVG: gerundet, mindestens 1, ungueltig = 0 (Riesiges wird Integer.MAX_VALUE). */
    static int size(float value) {
        if (!(value > 0)) {
            return 0;
        }
        return Math.max(1, Math.round(value));
    }

    /** Aus dem Umfang des Inhalts: vom Nullpunkt an, mit demselben Rand rechts und unten wie links und oben. */
    static double[] extent(Rectangle2D content) {
        if (content == null || !(content.getWidth() > 0.0) || !(content.getHeight() > 0.0)) {
            return null;
        }
        double x = Math.min(0.0, content.getMinX());
        double y = Math.min(0.0, content.getMinY());
        return new double[] {x, y, content.getMaxX() + Math.max(0.0, content.getMinX()) - x,
                content.getMaxY() + Math.max(0.0, content.getMinY()) - y};
    }
}
