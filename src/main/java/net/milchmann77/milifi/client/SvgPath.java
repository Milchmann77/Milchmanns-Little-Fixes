package net.milchmann77.milifi.client;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Liest Pfade (das d in path). Der Standard ist sehr sparsam mit Trennzeichen: Die beiden Schalter eines Bogens duerfen
 * direkt an der naechsten Zahl kleben - "a8 8 0 018 8" heisst "a 8 8 0 0 1 8 8", und so schreiben es die meisten
 * Symbole aus dem Internet. Bei einem Fehler gilt alles davor.
 */
@SideOnly(Side.CLIENT)
final class SvgPath {

    private static final String COMMANDS = "mlhvcsqta";
    private static final int[] NUMBERS = {2, 2, 1, 1, 6, 4, 4, 2, 7};

    final Path2D.Double shape = new Path2D.Double();
    /** Ecken fuer Pfeilspitzen und andere Marker: x, y, Richtung hinein, Richtung hinaus (NaN = keine). */
    final List<double[]> corners = new ArrayList<double[]>();

    /** Letzter Punkt, Anfang des Teilpfads, letzter Kontrollpunkt (fuer s und t). */
    private double x;
    private double y;
    private double startX;
    private double startY;
    private double controlX;
    private double controlY;
    private char last;
    private int firstCorner;

    SvgPath(int rule) {
        shape.setWindingRule(rule);
    }

    static SvgPath parse(String d, int rule) {
        SvgPath path = new SvgPath(rule);
        path.read(d);
        return path;
    }

    private void read(String d) {
        int n = d.length();
        int i = 0;
        char command = 0;
        double[] v = new double[7];
        while (true) {
            i = skip(d, i);
            if (i >= n) {
                return;
            }
            char c = d.charAt(i);
            if (c == 'z' || c == 'Z') {
                if (corners.isEmpty()) {
                    return;
                }
                close();
                command = 'z';
                i++;
                continue;
            }
            if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z') {
                command = c;
                i++;
            } else if (command == 'z') {
                return;
            }
            int kind = command == 0 ? -1 : COMMANDS.indexOf(Character.toLowerCase(command));
            if (kind < 0 || corners.isEmpty() && kind != 0) {
                return;
            }
            for (int k = 0; k < NUMBERS[kind]; k++) {
                i = skip(d, i);
                boolean flag = kind == 8 && (k == 3 || k == 4);
                int end = flag ? flag(d, i) : number(d, i);
                if (end == i) {
                    return;
                }
                v[k] = SvgValues.number(d.substring(i, end));
                i = end;
            }
            add(command, v);
            // nach dem ersten Punkt von "M" sind weitere Punkte Linien
            command = command == 'M' ? 'L' : command == 'm' ? 'l' : command;
        }
    }

    private void add(char command, double[] v) {
        boolean relative = command >= 'a';
        double ox = relative ? x : 0.0;
        double oy = relative ? y : 0.0;
        char kind = Character.toLowerCase(command);
        switch (kind) {
            case 'm':
                move(ox + v[0], oy + v[1]);
                break;
            case 'l':
                line(ox + v[0], oy + v[1]);
                break;
            case 'h':
                line(ox + v[0], y);
                break;
            case 'v':
                line(x, oy + v[0]);
                break;
            case 'c':
                cubic(ox + v[0], oy + v[1], ox + v[2], oy + v[3], ox + v[4], oy + v[5]);
                break;
            case 's':
                boolean smooth = last == 'c' || last == 's';
                cubic(smooth ? 2.0 * x - controlX : x, smooth ? 2.0 * y - controlY : y, ox + v[0], oy + v[1],
                        ox + v[2], oy + v[3]);
                break;
            case 'q':
                quad(ox + v[0], oy + v[1], ox + v[2], oy + v[3]);
                break;
            case 't':
                boolean goes = last == 'q' || last == 't';
                quad(goes ? 2.0 * x - controlX : x, goes ? 2.0 * y - controlY : y, ox + v[0], oy + v[1]);
                break;
            default:
                arc(v[0], v[1], v[2], v[3] != 0.0, v[4] != 0.0, ox + v[5], oy + v[6]);
                break;
        }
        last = kind;
    }

    void move(double toX, double toY) {
        shape.moveTo(toX, toY);
        x = startX = toX;
        y = startY = toY;
        firstCorner = corners.size();
        corners.add(new double[] {toX, toY, Double.NaN, Double.NaN});
        last = 'm';
    }

    void line(double toX, double toY) {
        begin();
        shape.lineTo(toX, toY);
        double way = Math.atan2(toY - y, toX - x);
        corner(toX, toY, toX == x && toY == y ? Double.NaN : way, way);
    }

    private void cubic(double x1, double y1, double x2, double y2, double toX, double toY) {
        begin();
        shape.curveTo(x1, y1, x2, y2, toX, toY);
        double fromX = x;
        double fromY = y;
        controlX = x2;
        controlY = y2;
        corner(toX, toY, x1 != fromX || y1 != fromY ? Math.atan2(y1 - fromY, x1 - fromX)
                : x2 != fromX || y2 != fromY ? Math.atan2(y2 - fromY, x2 - fromX) : Math.atan2(toY - fromY, toX - fromX),
                toX != x2 || toY != y2 ? Math.atan2(toY - y2, toX - x2)
                : toX != x1 || toY != y1 ? Math.atan2(toY - y1, toX - x1) : Math.atan2(toY - fromY, toX - fromX));
    }

    private void quad(double cx, double cy, double toX, double toY) {
        begin();
        shape.quadTo(cx, cy, toX, toY);
        controlX = cx;
        controlY = cy;
        double way = Math.atan2(toY - y, toX - x);
        corner(toX, toY, cx != x || cy != y ? Math.atan2(cy - y, cx - x) : way,
                cx != toX || cy != toY ? Math.atan2(toY - cy, toX - cx) : way);
    }

    void close() {
        shape.closePath();
        double way = x == startX && y == startY ? Double.NaN : Math.atan2(startY - y, startX - x);
        if (!Double.isNaN(way)) {
            corner(startX, startY, way, way);
        }
        if (firstCorner < corners.size()) {
            // am Schluss geht es dort weiter, wo der Teilpfad anfing
            double[] end = corners.get(corners.size() - 1);
            double[] begin = corners.get(firstCorner);
            end[3] = begin[3];
            begin[2] = end[2];
        }
        x = startX;
        y = startY;
        last = 'z';
    }

    /** Nach z geht es ohne m vom Anfang des Teilpfads weiter. */
    private void begin() {
        if (last == 'z') {
            shape.moveTo(x, y);
            firstCorner = corners.size();
            corners.add(new double[] {x, y, Double.NaN, Double.NaN});
        }
    }

    private void corner(double toX, double toY, double out, double in) {
        corners.get(corners.size() - 1)[3] = out;
        corners.add(new double[] {toX, toY, in, Double.NaN});
        x = toX;
        y = toY;
        last = 'l';
    }

    /** Elliptischer Bogen (SVG 1.1, F.6) als kubische Boegen zu hoechstens 90 Grad. */
    private void arc(double rx, double ry, double turn, boolean large, boolean sweep, double toX, double toY) {
        if (toX == x && toY == y) {
            return;
        }
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        if (rx == 0.0 || ry == 0.0) {
            line(toX, toY);
            return;
        }
        begin();
        double cos = Math.cos(Math.toRadians(turn));
        double sin = Math.sin(Math.toRadians(turn));
        double hx = (x - toX) / 2.0;
        double hy = (y - toY) / 2.0;
        double px = cos * hx + sin * hy;
        double py = -sin * hx + cos * hy;
        double size = px * px / (rx * rx) + py * py / (ry * ry);
        if (size > 1.0) {
            rx *= Math.sqrt(size);
            ry *= Math.sqrt(size);
        }
        double under = rx * rx * py * py + ry * ry * px * px;
        double f = Math.sqrt(Math.max(0.0, (rx * rx * ry * ry - under) / under)) * (large == sweep ? -1.0 : 1.0);
        double qx = f * rx * py / ry;
        double qy = -f * ry * px / rx;
        double cx = cos * qx - sin * qy + (x + toX) / 2.0;
        double cy = sin * qx + cos * qy + (y + toY) / 2.0;
        double from = Math.atan2((py - qy) / ry, (px - qx) / rx);
        double way = Math.atan2((-py - qy) / ry, (-px - qx) / rx) - from;
        if (sweep && way < 0.0) {
            way += 2.0 * Math.PI;
        } else if (!sweep && way > 0.0) {
            way -= 2.0 * Math.PI;
        }
        int parts = Math.max(1, (int) Math.ceil(Math.abs(way) / (Math.PI / 2.0) - 1.0E-9));
        double step = way / parts;
        double k = 4.0 / 3.0 * Math.tan(step / 4.0);
        for (int i = 0; i < parts; i++) {
            double a = from + i * step;
            double b = a + step;
            double x1 = rx * (Math.cos(a) - k * Math.sin(a));
            double y1 = ry * (Math.sin(a) + k * Math.cos(a));
            double x2 = rx * (Math.cos(b) + k * Math.sin(b));
            double y2 = ry * (Math.sin(b) - k * Math.cos(b));
            boolean end = i == parts - 1;
            double ex = rx * Math.cos(b);
            double ey = ry * Math.sin(b);
            shape.curveTo(cx + cos * x1 - sin * y1, cy + sin * x1 + cos * y1, cx + cos * x2 - sin * y2,
                    cy + sin * x2 + cos * y2, end ? toX : cx + cos * ex - sin * ey, end ? toY : cy + sin * ex + cos * ey);
        }
        double sign = sweep ? 1.0 : -1.0;
        corner(toX, toY, tangent(rx, ry, cos, sin, from, sign), tangent(rx, ry, cos, sin, from + way, sign));
    }

    private static double tangent(double rx, double ry, double cos, double sin, double at, double sign) {
        double dx = -rx * Math.sin(at) * sign;
        double dy = ry * Math.cos(at) * sign;
        return Math.atan2(sin * dx + cos * dy, cos * dx - sin * dy);
    }

    // ------------------------------------------------------------------
    // Zahlen
    // ------------------------------------------------------------------

    private static int skip(String s, int i) {
        while (i < s.length() && (s.charAt(i) <= ' ' || s.charAt(i) == ',')) {
            i++;
        }
        return i;
    }

    private static int flag(String s, int i) {
        return i < s.length() && (s.charAt(i) == '0' || s.charAt(i) == '1') ? i + 1 : i;
    }

    /** Ende der Zahl, die bei start anfaengt; start = dort steht keine. */
    private static int number(String s, int start) {
        int i = start;
        if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) {
            i++;
        }
        int whole = digits(s, i);
        int digits = whole - i;
        i = whole;
        if (i < s.length() && s.charAt(i) == '.') {
            int fraction = digits(s, i + 1);
            digits += fraction - i - 1;
            i = fraction;
        }
        if (digits == 0) {
            return start;
        }
        if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int sign = i + 1 < s.length() && (s.charAt(i + 1) == '-' || s.charAt(i + 1) == '+') ? i + 2 : i + 1;
            int exponent = digits(s, sign);
            if (exponent > sign) {
                i = exponent;
            }
        }
        return i;
    }

    private static int digits(String s, int i) {
        while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') {
            i++;
        }
        return i;
    }
}
