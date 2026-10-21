package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import javax.annotation.Nullable;

import net.minecraft.util.math.BlockPos;

/**
 * Der Weg des Schneeschmelzers: immer zum naechsten Schnee.
 *
 * Die Spalten um den Schmelzer haben eine feste Reihenfolge: nach Entfernung,
 * bei gleicher Entfernung einmal im Kreis herum. Die Suchfront geht sie von
 * innen nach aussen durch und bleibt an der ersten Spalte mit Schnee stehen,
 * bis sie frei ist. Alles hinter der Front war frei, als sie vorbeikam.
 *
 * Faellt dort neuer Schnee, wird er gemeldet (report) und kommt auf eine
 * Liste. Was auf ihr steht, ist naeher als die Front - also ist die Liste
 * zuerst dran, naechste Spalte zuerst. So nimmt der Schmelzer immer den
 * naechsten Schnee: Schmilzt er schneller, als es schneit, waechst der freie
 * Kreis um ihn herum. Schneit es schneller, bleibt er innen, und der Kreis
 * schrumpft. Wie gross er ist, haengt nur an Schneefall und Energie.
 *
 * Die Front endet am eingestellten Radius und in jedem Fall am ersten Ring,
 * von dem gar nichts geladen ist. Dort parkt sie; die Liste wird weiter
 * abgearbeitet. Wird hinter der Front ein Chunk geladen, geht sie bis dorthin
 * zurueck, denn was in ihm liegt, weiss sie nicht. Und weil nicht jede
 * Blockaenderung gemeldet wird, laesst der Schmelzer sie nach einer Weile im
 * Parken wieder innen anfangen (restart).
 *
 * Geladen wird dabei nie etwas. Die Klasse kennt keine Welt - was an einer
 * Stelle liegt, erfaehrt sie ueber die Probe. So laesst sie sich auch ohne
 * Minecraft pruefen.
 */
public final class SnowSweep {

    /**
     * So viele gemeldete Spalten merkt er sich hoechstens. Kommen mehr dazu,
     * geht die Front bis zur fernsten zurueck und findet sie so wieder.
     */
    static final int MAX_REPORTED = 2048;

    /** Was der Weg ueber eine Spalte wissen muss. */
    public interface Probe {

        /** Liegt die Spalte in einem geladenen Chunk? */
        boolean loaded(int x, int z);

        /** Der oberste Schnee der Spalte, oder null, wenn dort keiner liegt. */
        @Nullable
        BlockPos snowTop(int x, int z);
    }

    /** Bis zu welchem Ring; 0 heisst ohne Grenze. */
    private int radius;
    /** Der Ring, in dem die Front steht. */
    private int ring;
    /** Die Spalten dieses Rings in ihrer Reihenfolge, oder null, solange noch nicht gebraucht. */
    private Cell[] cells;
    /** Die Spalte, an der die Front steht. */
    private int index;
    /** War in diesem Ring mindestens eine Spalte geladen? */
    private boolean ringLoaded;
    /** Die Front ist am Rand angekommen und steht. */
    private boolean parked;
    /** Gemeldeter Schnee hinter der Front, naechster zuerst. */
    private final TreeSet<Cell> reported = new TreeSet<Cell>();

    /**
     * Der naechste Schnee - oder null, wenn in diesem Aufruf keiner gefunden
     * wurde. Dieselbe Spalte kommt so lange wieder, bis sie frei ist.
     *
     * @param cx     Mittelpunkt
     * @param cz     Mittelpunkt
     * @param budget hoechstens so viele Spalten ansehen
     * @param radius bis zu welchem Ring; 0 heisst ohne Grenze
     */
    @Nullable
    public BlockPos next(int cx, int cz, Probe probe, int budget, int radius) {
        if (radius != this.radius) {
            this.radius = radius;
            restart();   // anderer Radius: noch einmal von vorn
        }
        int checked = 0;
        while (checked < budget) {
            Cell front = front();
            Cell near = this.reported.isEmpty() ? null : this.reported.first();
            if (near != null && (front == null || near.compareTo(front) < 0)) {
                // Gemeldeter Schnee ist naeher als alles, was vor der Front liegt.
                checked++;
                int x = cx + near.dx;
                int z = cz + near.dz;
                BlockPos top = probe.loaded(x, z) ? probe.snowTop(x, z) : null;
                if (top != null) {
                    return top;
                }
                // Schon frei. Oder entladen - dann meldet sich der Chunk beim Laden.
                this.reported.pollFirst();
                continue;
            }
            if (front == null) {
                return null;   // alles abgesucht, nichts gemeldet
            }
            checked++;
            int x = cx + front.dx;
            int z = cz + front.dz;
            if (probe.loaded(x, z)) {
                this.ringLoaded = true;
                BlockPos top = probe.snowTop(x, z);
                if (top != null) {
                    return top;   // hier bleiben, bis die Spalte frei ist
                }
            }
            this.index++;
        }
        return null;
    }

    /**
     * Neuer Schnee in dieser Spalte, relativ zur Mitte. Liegt sie hinter der
     * Front, kommt sie auf die Liste - sonst findet die Front sie ohnehin.
     */
    public void report(int dx, int dz) {
        Cell cell = new Cell(dx, dz);
        if (outside(cell) || !behind(cell)) {
            return;
        }
        this.reported.add(cell);
        if (this.reported.size() > MAX_REPORTED) {
            rewind(this.reported.last().ring);
        }
    }

    /**
     * Ein Chunk ist (wieder) geladen: das Rechteck dx0..dx1, dz0..dz1 relativ
     * zur Mitte. Liegt etwas davon hinter der Front oder in dem ungeladenen
     * Ring, an dem sie parkt, geht sie bis dorthin zurueck.
     */
    public void loaded(int dx0, int dz0, int dx1, int dz1) {
        // Die naechste Spalte des Rechtecks ist die einzige mit dem kleinsten
        // Abstand. Liegt sie nicht hinter der Front, liegt nichts davon dahinter.
        Cell nearest = new Cell(clamp(0, dx0, dx1), clamp(0, dz0, dz1));
        if (outside(nearest)) {
            return;
        }
        if (behind(nearest) || this.parked && nearest.ring == this.ring) {
            rewind(nearest.ring);
        }
    }

    /** Noch einmal von innen nach aussen suchen. */
    public void restart() {
        rewind(0);
    }

    /** Ist die Front am Rand angekommen? */
    public boolean parked() {
        return this.parked;
    }

    /** Der Ring, in dem die Front gerade steht. */
    public int currentRing() {
        return this.ring;
    }

    /** Wie viele gemeldete Spalten noch auf der Liste stehen. */
    public int reportedCount() {
        return this.reported.size();
    }

    /** Die Spalte an der Front, oder null, wenn sie parkt. Geht dabei ueber fertige Ringe weiter. */
    @Nullable
    private Cell front() {
        while (!this.parked) {
            if (this.radius > 0 && this.ring > this.radius) {
                park();
                break;
            }
            if (this.cells == null) {
                this.cells = ring(this.ring);
                this.index = 0;
                this.ringLoaded = false;
            }
            if (this.index < this.cells.length) {
                return this.cells[this.index];
            }
            // Ring fertig. War gar nichts davon geladen, ist hier der Rand.
            if (this.ring > 0 && !this.ringLoaded) {
                park();
                break;
            }
            this.ring++;
            this.cells = null;
        }
        return null;
    }

    private void park() {
        this.parked = true;
        this.cells = null;
        this.index = 0;
    }

    /** Die Front geht an den Anfang von Ring r zurueck - falls sie schon weiter ist. */
    private void rewind(int r) {
        if (r > this.ring || r == this.ring && !this.parked && this.index == 0) {
            return;
        }
        this.ring = r;
        this.cells = null;
        this.index = 0;
        this.ringLoaded = false;
        this.parked = false;
        // Was jetzt vor der Front liegt, findet sie selbst wieder.
        while (!this.reported.isEmpty() && this.reported.last().ring >= r) {
            this.reported.pollLast();
        }
    }

    /** Ist die Front an dieser Spalte schon vorbei? */
    private boolean behind(Cell cell) {
        if (cell.ring != this.ring) {
            return cell.ring < this.ring;
        }
        if (this.parked || this.cells == null) {
            return false;
        }
        return this.index >= this.cells.length || cell.compareTo(this.cells[this.index]) < 0;
    }

    private boolean outside(Cell cell) {
        return this.radius > 0 && cell.ring > this.radius;
    }

    private static int clamp(int value, int lo, int hi) {
        return value < lo ? lo : value > hi ? hi : value;
    }

    /**
     * Eine Spalte, relativ zur Mitte. Sortiert wird wie auf dem Weg: nach
     * Entfernung, bei gleicher Entfernung einmal im Kreis herum.
     */
    static final class Cell implements Comparable<Cell> {

        final int dx;
        final int dz;
        /** Abstand zur Mitte, zum Quadrat. */
        final long d2;
        final double angle;
        /** Der Abstand, auf ganze Bloecke gerundet. */
        final int ring;

        Cell(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
            this.d2 = (long) dx * dx + (long) dz * dz;
            this.angle = Math.atan2(dz, dx);
            this.ring = ringOf(this.d2);
        }

        @Override
        public int compareTo(Cell other) {
            if (this.d2 != other.d2) {
                return this.d2 < other.d2 ? -1 : 1;
            }
            int byAngle = Double.compare(this.angle, other.angle);
            if (byAngle != 0) {
                return byAngle;
            }
            return this.dx != other.dx ? Integer.compare(this.dx, other.dx) : Integer.compare(this.dz, other.dz);
        }
    }

    /**
     * Der Ring zu einem Abstand d mit d2 = d^2: d auf ganze Bloecke gerundet,
     * halbe aufgerundet. Ring 0 ist die Spalte des Schmelzers selbst, Ring 1
     * sind die acht drumherum.
     */
    static int ringOf(long d2) {
        return (int) ((floorSqrt(4L * d2) + 1) / 2);
    }

    /**
     * Die Spalten von Ring r in der Reihenfolge des Weges.
     *
     * Ring r: (r - 1/2)^2 <= dx^2 + dz^2 < (r + 1/2)^2. Mal vier gerechnet
     * bleibt das ganzzahlig. Je Ring nur O(r) Spalten - auch ein Radius von
     * einigen hundert Bloecken ist so kein Problem.
     */
    static Cell[] ring(int r) {
        long lo = r == 0 ? 0L : (long) (2 * r - 1) * (2 * r - 1);   // 4 d^2 >= lo
        long hi = (long) (2 * r + 1) * (2 * r + 1);                  // 4 d^2 <  hi
        List<Cell> found = new ArrayList<Cell>();
        for (int dx = -r; dx <= r; dx++) {
            long dx4 = 4L * dx * dx;
            long most = hi - 1 - dx4;              // 4 dz^2 <= most
            if (most < 0) {
                continue;
            }
            int dzMax = (int) floorSqrt(most / 4);
            long least = lo - dx4;                 // 4 dz^2 >= least
            int dzMin = least <= 0 ? 0 : (int) ceilSqrt((least + 3) / 4);
            for (int dz = dzMin; dz <= dzMax; dz++) {
                found.add(new Cell(dx, dz));
                if (dz != 0) {
                    found.add(new Cell(dx, -dz));
                }
            }
        }
        Cell[] out = found.toArray(new Cell[found.size()]);
        Arrays.sort(out);
        return out;
    }

    /** Die groesste ganze Zahl n mit n * n <= v. */
    static long floorSqrt(long v) {
        long n = (long) Math.sqrt((double) v);
        while (n * n > v) {
            n--;
        }
        while ((n + 1) * (n + 1) <= v) {
            n++;
        }
        return n;
    }

    /** Die kleinste ganze Zahl n mit n * n >= v. */
    static long ceilSqrt(long v) {
        long n = floorSqrt(v);
        return n * n == v ? n : n + 1;
    }
}
