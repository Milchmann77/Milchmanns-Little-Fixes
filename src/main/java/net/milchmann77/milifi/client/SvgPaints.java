package net.milchmann77.milifi.client;

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Verlaeufe: aus linearGradient und radialGradient die von Java2D. */
@SideOnly(Side.CLIENT)
final class SvgPaints {

    private SvgPaints() {
    }

    /** null = es wird nichts gezeichnet; eine Farbe (vielleicht durchsichtig), wenn der Verlauf nur eine hat. */
    static Paint gradient(SvgPainter painter, Element first, Rectangle2D box, SvgPainter.View view, SvgCss.Style user) {
        List<Element> chain = painter.chain(first);
        List<double[]> stops = new ArrayList<double[]>();
        for (Element e : chain) {
            if (stops.isEmpty()) {
                stops(painter, e, stops);
            }
        }
        if (stops.isEmpty()) {
            return null;
        }
        Color last = color(stops.get(stops.size() - 1));
        if (stops.size() == 1) {
            return last;
        }
        boolean units = !"userSpaceOnUse".equals(SvgPainter.inherited(chain, "gradientUnits"));
        AffineTransform t = new AffineTransform();
        if (units) {
            if (!(box.getWidth() > 0.0) || !(box.getHeight() > 0.0)) {
                return null;
            }
            t.setTransform(box.getWidth(), 0.0, 0.0, box.getHeight(), box.getX(), box.getY());
        }
        AffineTransform turn = SvgValues.transform(SvgPainter.inherited(chain, "gradientTransform"));
        if (turn != null) {
            t.concatenate(turn);
        }
        if (t.getDeterminant() == 0.0) {
            return last;
        }
        double w = units ? 1.0 : view.width;
        double h = units ? 1.0 : view.height;
        double font = user.fontSize();
        String spread = SvgPainter.inherited(chain, "spreadMethod");
        MultipleGradientPaint.CycleMethod cycle = "repeat".equals(spread) ? MultipleGradientPaint.CycleMethod.REPEAT
                : "reflect".equals(spread) ? MultipleGradientPaint.CycleMethod.REFLECT
                : MultipleGradientPaint.CycleMethod.NO_CYCLE;
        if ("linearGradient".equals(SvgCss.name(first))) {
            double x1 = SvgValues.length(SvgPainter.inherited(chain, "x1"), w, font, 0.0);
            double y1 = SvgValues.length(SvgPainter.inherited(chain, "y1"), h, font, 0.0);
            double x2 = SvgValues.length(SvgPainter.inherited(chain, "x2"), w, font, w);
            double y2 = SvgValues.length(SvgPainter.inherited(chain, "y2"), h, font, 0.0);
            // Java rechnet mit float: Anfang und Ende immer 0 und 1, die Lage in der Transformation
            double dx = x2 - x1;
            double dy = y2 - y1;
            if (dx == 0.0 && dy == 0.0) {
                return last;
            }
            t.concatenate(new AffineTransform(dx, dy, -dy, dx, x1, y1));
            return new LinearGradientPaint(new Point2D.Double(0, 0), new Point2D.Double(1, 0), places(stops, 0.0),
                    colors(stops), cycle, MultipleGradientPaint.ColorSpaceType.SRGB, t);
        }
        double diagonal = units ? 1.0 : view.diagonal();
        double cx = SvgValues.length(SvgPainter.inherited(chain, "cx"), w, font, w / 2.0);
        double cy = SvgValues.length(SvgPainter.inherited(chain, "cy"), h, font, h / 2.0);
        double r = SvgValues.length(SvgPainter.inherited(chain, "r"), diagonal, font, diagonal / 2.0);
        double fx = SvgValues.length(SvgPainter.inherited(chain, "fx"), w, font, cx);
        double fy = SvgValues.length(SvgPainter.inherited(chain, "fy"), h, font, cy);
        double inner = SvgValues.length(SvgPainter.inherited(chain, "fr"), diagonal, font, 0.0);
        if (!(r > 0.0)) {
            return last;
        }
        t.concatenate(new AffineTransform(r, 0.0, 0.0, r, cx, cy));
        Point2D focus = new Point2D.Double((fx - cx) / r, (fy - cy) / r);
        return new RadialGradientPaint(new Point2D.Double(0, 0), 1.0F, focus, places(stops, SvgValues.clamp(inner / r)),
                colors(stops), cycle, MultipleGradientPaint.ColorSpaceType.SRGB, t);
    }

    private static void stops(SvgPainter painter, Element gradient, List<double[]> stops) {
        SvgCss.Style parent = painter.parents(gradient);
        SvgCss.Style own = painter.css.style(gradient, parent);
        double least = 0.0;
        for (Node n = gradient.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element) || !"stop".equals(SvgCss.name((Element) n))) {
                continue;
            }
            SvgCss.Style style = painter.css.style((Element) n, own);
            least = Math.max(least, SvgValues.clamp(SvgValues.ratio(((Element) n).getAttribute("offset"), 0.0)));
            Integer color = style.color("stop-color");
            int argb = color == null ? 0xFF000000 : color.intValue();
            double alpha = (argb >>> 24) * style.opacity("stop-opacity");
            stops.add(new double[] {least, (int) (alpha + 0.5) << 24 | argb & 0xFFFFFF});
        }
    }

    private static Color color(double[] stop) {
        return new Color((int) stop[1], true);
    }

    private static Color[] colors(List<double[]> stops) {
        Color[] out = new Color[stops.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = color(stops.get(i));
        }
        return out;
    }

    /** Java verlangt, dass jede Stelle groesser ist als die davor; from: der Verlauf faengt erst dort an (fr). */
    private static float[] places(List<double[]> stops, double from) {
        float[] out = new float[stops.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = (float) (from + stops.get(i)[0] * (1.0 - from));
            if (i > 0 && out[i] <= out[i - 1]) {
                out[i] = Math.nextUp(out[i - 1]);
            }
        }
        for (int i = out.length - 1; i >= 0; i--) {
            float most = i == out.length - 1 ? 1.0F : Math.nextDown(out[i + 1]);
            out[i] = Math.min(out[i], most);
        }
        return out;
    }
}
