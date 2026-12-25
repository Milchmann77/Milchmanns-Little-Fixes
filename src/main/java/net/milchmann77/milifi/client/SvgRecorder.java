package net.milchmann77.milifi.client;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.Transparency;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eine Zeichenflaeche ohne Bild: schreibt auf, welche Formen {@link SvgPainter} womit fuellt (von unten nach oben) - die
 * Grundlage fuer echte Vektoren ({@link SvgVectorData}). Striche und Text kommen schon als Umriss zum Fuellen.
 * <p>
 * Alles, was sich so nicht aufschreiben laesst - Bilder, Masken mit Graustufen, Filter -, wirft
 * {@link UnsupportedOperationException}: Diese SVG bleibt dann ueberall eine Pixeltextur.
 */
@SideOnly(Side.CLIENT)
final class SvgRecorder extends Graphics2D {

    private static final int MAX_COVERED = 1500;

    /** Eine gefuellte Form in Pixeln der Zeichenflaeche. */
    static final class Fill {
        final Area shape;
        final Paint paint;
        /** Von den Einheiten der Farbe (Verlaeufe) in Pixel. */
        final AffineTransform transform;
        final float alpha;

        Fill(Area shape, Paint paint, AffineTransform transform, float alpha) {
            this.shape = shape;
            this.paint = paint;
            this.transform = transform;
            this.alpha = alpha;
        }
    }

    final List<Fill> fills;
    private AffineTransform transform = new AffineTransform();
    /** In Pixeln, null = ueberall. */
    private Area clip;
    private Paint paint = Color.BLACK;
    private float alpha = 1.0F;
    private final RenderingHints hints = new RenderingHints(null);

    SvgRecorder() {
        this(new ArrayList<Fill>());
    }

    private SvgRecorder(List<Fill> fills) {
        this.fills = fills;
    }

    @Override
    public void fill(Shape s) {
        Area area = new Area(transform.createTransformedShape(s));
        if (clip != null) {
            area.intersect(clip);
        }
        if (!area.isEmpty() && alpha > 0.0F && paint != null) {
            fills.add(new Fill(area, paint, new AffineTransform(transform), alpha));
        }
    }

    /**
     * Eine Gruppe, die als Ganzes durchscheint: Von jeder Form bleibt nur, was keine deckende darueber verbirgt - sonst
     * schiene das Verborgene mit durch. Bei sehr vielen Formen einfach jede fuer sich.
     */
    void add(List<Fill> group, float opacity) {
        List<Fill> kept = new ArrayList<Fill>();
        Area covered = new Area();
        for (int i = group.size() - 1; i >= 0; i--) {
            Fill f = group.get(i);
            Area seen = f.shape;
            if (group.size() <= MAX_COVERED && opacity < 1.0F) {
                if (!covered.isEmpty() && covered.intersects(f.shape.getBounds2D())) {
                    seen = new Area(f.shape);
                    seen.subtract(covered);
                }
                if (f.alpha >= 1.0F && f.paint.getTransparency() == Transparency.OPAQUE) {
                    covered.add(f.shape);
                }
            }
            if (!seen.isEmpty()) {
                kept.add(0, new Fill(seen, f.paint, f.transform, f.alpha * opacity));
            }
        }
        fills.addAll(kept);
    }

    @Override
    public void setPaint(Paint p) {
        if (p != null) {
            paint = p;
        }
    }

    @Override
    public Paint getPaint() {
        return paint;
    }

    @Override
    public void setColor(Color c) {
        setPaint(c);
    }

    @Override
    public Color getColor() {
        return paint instanceof Color ? (Color) paint : Color.BLACK;
    }

    @Override
    public void setComposite(Composite comp) {
        if (!(comp instanceof AlphaComposite) || ((AlphaComposite) comp).getRule() != AlphaComposite.SRC_OVER) {
            throw no("Mischen anders als deckend oder durchscheinend");
        }
        alpha = ((AlphaComposite) comp).getAlpha();
    }

    @Override
    public Composite getComposite() {
        return AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha);
    }

    @Override
    public Graphics create() {
        SvgRecorder copy = new SvgRecorder(fills);
        copy.transform = new AffineTransform(transform);
        copy.clip = clip;
        copy.paint = paint;
        copy.alpha = alpha;
        copy.hints.putAll(hints);
        return copy;
    }

    @Override
    public void dispose() {
    }

    // ------------------------------------------------------------------
    // Lage
    // ------------------------------------------------------------------

    @Override
    public void translate(int x, int y) {
        transform.translate(x, y);
    }

    @Override
    public void translate(double tx, double ty) {
        transform.translate(tx, ty);
    }

    @Override
    public void rotate(double theta) {
        transform.rotate(theta);
    }

    @Override
    public void rotate(double theta, double x, double y) {
        transform.rotate(theta, x, y);
    }

    @Override
    public void scale(double sx, double sy) {
        transform.scale(sx, sy);
    }

    @Override
    public void shear(double shx, double shy) {
        transform.shear(shx, shy);
    }

    @Override
    public void transform(AffineTransform tx) {
        transform.concatenate(tx);
    }

    @Override
    public void setTransform(AffineTransform tx) {
        transform = new AffineTransform(tx);
    }

    @Override
    public AffineTransform getTransform() {
        return new AffineTransform(transform);
    }

    // ------------------------------------------------------------------
    // Ausschnitt
    // ------------------------------------------------------------------

    @Override
    public void clip(Shape s) {
        Area area = new Area(transform.createTransformedShape(s));
        if (clip != null) {
            area.intersect(clip);
        }
        clip = area;
    }

    @Override
    public void setClip(Shape s) {
        clip = s == null ? null : new Area(transform.createTransformedShape(s));
    }

    @Override
    public void setClip(int x, int y, int width, int height) {
        setClip(new Rectangle(x, y, width, height));
    }

    @Override
    public void clipRect(int x, int y, int width, int height) {
        clip(new Rectangle(x, y, width, height));
    }

    @Override
    public Shape getClip() {
        if (clip == null) {
            return null;
        }
        try {
            return transform.createInverse().createTransformedShape(clip);
        } catch (NoninvertibleTransformException e) {
            return new Area();
        }
    }

    @Override
    public Rectangle getClipBounds() {
        Shape s = getClip();
        return s == null ? null : s.getBounds();
    }

    // ------------------------------------------------------------------
    // Einstellungen ohne Wirkung auf die Formen
    // ------------------------------------------------------------------

    @Override
    public void setRenderingHint(RenderingHints.Key key, Object value) {
        hints.put(key, value);
    }

    @Override
    public Object getRenderingHint(RenderingHints.Key key) {
        return hints.get(key);
    }

    @Override
    public void setRenderingHints(Map<?, ?> map) {
        hints.clear();
        hints.putAll(map);
    }

    @Override
    public void addRenderingHints(Map<?, ?> map) {
        hints.putAll(map);
    }

    @Override
    public RenderingHints getRenderingHints() {
        return (RenderingHints) hints.clone();
    }

    @Override
    public FontRenderContext getFontRenderContext() {
        return new FontRenderContext(null, true, true);
    }

    @Override
    public GraphicsConfiguration getDeviceConfiguration() {
        return null;
    }

    // ------------------------------------------------------------------
    // Alles andere braucht SvgPainter nicht - oder nur fuer Bilder, Masken und Filter
    // ------------------------------------------------------------------

    private static UnsupportedOperationException no(String what) {
        return new UnsupportedOperationException(what);
    }

    private static UnsupportedOperationException image() {
        return no("Bilder, Masken oder Filter");
    }

    @Override
    public void draw(Shape s) {
        throw no("draw");
    }

    @Override
    public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) {
        throw image();
    }

    @Override
    public void drawImage(BufferedImage img, BufferedImageOp op, int x, int y) {
        throw image();
    }

    @Override
    public void drawRenderedImage(RenderedImage img, AffineTransform xform) {
        throw image();
    }

    @Override
    public void drawRenderableImage(RenderableImage img, AffineTransform xform) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int x, int y, ImageObserver observer) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int x, int y, int width, int height, ImageObserver observer) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int x, int y, Color bgcolor, ImageObserver observer) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int x, int y, int width, int height, Color bgcolor, ImageObserver observer) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
            ImageObserver observer) {
        throw image();
    }

    @Override
    public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
            Color bgcolor, ImageObserver observer) {
        throw image();
    }

    @Override
    public void drawString(String str, int x, int y) {
        throw no("drawString");
    }

    @Override
    public void drawString(String str, float x, float y) {
        throw no("drawString");
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, int x, int y) {
        throw no("drawString");
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, float x, float y) {
        throw no("drawString");
    }

    @Override
    public void drawGlyphVector(GlyphVector g, float x, float y) {
        throw no("drawGlyphVector");
    }

    @Override
    public boolean hit(Rectangle rect, Shape s, boolean onStroke) {
        throw no("hit");
    }

    @Override
    public void setStroke(Stroke s) {
        throw no("setStroke");
    }

    @Override
    public Stroke getStroke() {
        throw no("getStroke");
    }

    @Override
    public void setBackground(Color color) {
        throw no("setBackground");
    }

    @Override
    public Color getBackground() {
        throw no("getBackground");
    }

    @Override
    public void setPaintMode() {
        throw no("setPaintMode");
    }

    @Override
    public void setXORMode(Color c1) {
        throw no("setXORMode");
    }

    @Override
    public Font getFont() {
        throw no("getFont");
    }

    @Override
    public void setFont(Font font) {
        throw no("setFont");
    }

    @Override
    public FontMetrics getFontMetrics(Font f) {
        throw no("getFontMetrics");
    }

    @Override
    public void copyArea(int x, int y, int width, int height, int dx, int dy) {
        throw no("copyArea");
    }

    @Override
    public void drawLine(int x1, int y1, int x2, int y2) {
        throw no("drawLine");
    }

    @Override
    public void fillRect(int x, int y, int width, int height) {
        fill(new Rectangle(x, y, width, height));
    }

    @Override
    public void clearRect(int x, int y, int width, int height) {
        throw no("clearRect");
    }

    @Override
    public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        throw no("drawRoundRect");
    }

    @Override
    public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
        throw no("fillRoundRect");
    }

    @Override
    public void drawOval(int x, int y, int width, int height) {
        throw no("drawOval");
    }

    @Override
    public void fillOval(int x, int y, int width, int height) {
        throw no("fillOval");
    }

    @Override
    public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
        throw no("drawArc");
    }

    @Override
    public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
        throw no("fillArc");
    }

    @Override
    public void drawPolyline(int[] xPoints, int[] yPoints, int nPoints) {
        throw no("drawPolyline");
    }

    @Override
    public void drawPolygon(int[] xPoints, int[] yPoints, int nPoints) {
        throw no("drawPolygon");
    }

    @Override
    public void fillPolygon(int[] xPoints, int[] yPoints, int nPoints) {
        throw no("fillPolygon");
    }
}
