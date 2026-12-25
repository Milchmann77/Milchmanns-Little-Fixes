package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import cam72cam.immersiverailroading.library.TrackItems;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.track.BuilderBase;
import cam72cam.immersiverailroading.track.BuilderCubicCurve;
import cam72cam.immersiverailroading.track.CubicCurve;
import cam72cam.immersiverailroading.util.RailInfo;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.util.Chainage;
import net.milchmann77.milifi.util.TickGuard;

/**
 * Die Gleise von Immersive Railroading (1.10.0) als Linien fuer die Kilometrierung des Gleisbogenmessgeraets
 * (util/Chainage, gezeichnet in client/TrackChainageOverlay): je Hauptblock seine Kurve in Weltkoordinaten, wie
 * TrackSpeedMap - eine Weiche als ihr (gekuerzter) gerader Teil, ihr Abzweig hat eigene Hauptbloecke; eine Kreuzung
 * als zwei Geraden; eine Drehscheibe gar nicht. Die Linie liegt auf der Hoehe der Kurve; lift ist die Schienenhoehe
 * darueber.
 *
 * snap setzt einen angeklickten Punkt auf die naechste Gleismitte - dort beginnt eine Kilometrierung (Server und
 * Client rechnen gleich, der Client findet den Punkt auf seiner Linie wieder).
 */
public final class TrackChainage {

    /** Abstand der Punkte einer Linie im Bogen (Bloecke): die Bogenlaenge ist so auf unter 1 mm je 100 m genau. */
    static final double STEP = 0.25;
    /** Beim Anklicken: so weit (waagerecht, senkrecht) darf die Gleismitte vom getroffenen Punkt liegen. */
    static final double SNAP_XZ = 3;
    static final double SNAP_Y = 3;
    /** Hauptbloecke so weit ausserhalb zaehlen beim Anklicken noch (ein Stueck ist hoechstens ~160 lang). */
    static final double SNAP_REACH = 200;
    /** Hoechstens so viele Hauptbloecke auf einmal. */
    static final int MAX_RAILS = 16384;

    private TrackChainage() {
    }

    /** Die Linien eines Hauptblocks (keine, eine, bei einer Kreuzung zwei). */
    static List<Chainage.Line> lines(World world, TileRail rail) {
        RailInfo info = rail.info;
        List<Chainage.Line> out = new ArrayList<Chainage.Line>(2);
        double lift = TrackSpeedMap.trackHeight(info);
        double gauge = info.settings.gauge.value();
        switch (info.settings.type) {
            case TURN:
            case CUSTOM:
            case STRAIGHT:
            case SLOPE: {
                BuilderBase b = info.getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    out.add(line(rail.getPos(), info, ((BuilderCubicCurve) b).getCurve(), lift, gauge));
                }
                break;
            }
            case SWITCH: {
                // nur der gerade Teil (gekuerzt, wie gebaut); der Abzweig hat eigene Hauptbloecke
                BuilderBase b = info.withSettings(m -> m.type = TrackItems.STRAIGHT).getBuilder(world);
                if (b instanceof BuilderCubicCurve) {
                    out.add(line(rail.getPos(), info, ((BuilderCubicCurve) b).getCurve(), lift, gauge));
                }
                break;
            }
            case CROSSING: {
                Vec3i pos = rail.getPos();
                Vec3d place = info.placementInfo.placementPosition;
                double ox = pos.x + place.x, oy = pos.y + place.y, oz = pos.z + place.z;
                double r = 1.5 * info.settings.gauge.scale();
                out.add(new Chainage.Line(new double[] {ox - r, ox + r}, new double[] {oy, oy}, new double[] {oz, oz},
                        lift, gauge));
                out.add(new Chainage.Line(new double[] {ox, ox}, new double[] {oy, oy}, new double[] {oz - r, oz + r},
                        lift, gauge));
                break;
            }
            default:
                break;
        }
        return out;
    }

    /**
     * Die Kurve c aus info, gebaut ab pos, als Linie in Weltkoordinaten (wie TrackGeometry.toWorld; ein Gleis von
     * 1 Block Laenge als winziges Stueck in Gleisrichtung, TrackSpeedMap.controls).
     */
    static Chainage.Line line(Vec3i pos, RailInfo info, CubicCurve c, double lift, double gauge) {
        double[][] k = TrackSpeedMap.controls(pos, info, c);
        return Chainage.Line.bezier(k[0], k[1], k[2], STEP, lift, gauge);
    }

    /**
     * Die Linien aller geladenen Gleise, deren Hauptblock hoechstens reach (waagerecht) von (px, pz) liegt; je
     * Hauptblock und RailInfo einmal gerechnet (cache: Hauptblock -> {RailInfo, Linien}).
     */
    public static List<Chainage.Line> lines(World world, Map<TileRail, Object[]> cache, double px, double pz,
            double reach) {
        List<Chainage.Line> out = new ArrayList<Chainage.Line>();
        int count = 0;
        for (TileRail rail : world.getBlockEntities(TileRail.class)) {
            if (rail.info == null) {
                continue;
            }
            Vec3i p = rail.getPos();
            double dx = p.x + 0.5 - px, dz = p.z + 0.5 - pz;
            if (dx * dx + dz * dz > reach * reach || ++count > MAX_RAILS) {
                continue;
            }
            Object[] known = cache.get(rail);
            if (known == null || known[0] != rail.info) {
                List<Chainage.Line> made;
                try {
                    made = lines(world, rail);
                } catch (RuntimeException e) {
                    made = new ArrayList<Chainage.Line>();
                    TickGuard.fail("Kilometrierung (ein Gleisstueck)", e);
                }
                known = new Object[] {rail.info, made};
                cache.put(rail, known);
            }
            @SuppressWarnings("unchecked")
            List<Chainage.Line> made = (List<Chainage.Line>) known[1];
            out.addAll(made);
        }
        return out;
    }

    /**
     * Der Punkt der Gleismitte am naechsten zum angeklickten (x, y, z) - hoechstens SNAP_XZ waagerecht und SNAP_Y
     * senkrecht entfernt: {x, y, z}, sonst null.
     */
    public static double[] snap(World world, double x, double y, double z) {
        double best = SNAP_XZ;
        double[] found = null;
        for (TileRail rail : world.getBlockEntities(TileRail.class)) {
            if (rail.info == null) {
                continue;
            }
            Vec3i p = rail.getPos();
            double dx = p.x + 0.5 - x, dz = p.z + 0.5 - z;
            if (dx * dx + dz * dz > SNAP_REACH * SNAP_REACH || Math.abs(p.y - y) > SNAP_REACH) {
                continue;
            }
            for (Chainage.Line l : lines(world, rail)) {
                if (l.distance(x, z) > best) {
                    continue;
                }
                double[] q = l.nearest(x, z);
                if (q[1] <= best && Math.abs(q[2] + l.lift - y) <= SNAP_Y) {
                    double[] at = l.at(q[0]);
                    best = q[1];
                    found = new double[] {at[0], at[1], at[2]};
                }
            }
        }
        return found;
    }
}
