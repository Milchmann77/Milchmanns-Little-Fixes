package net.milchmann77.milifi.compat.ir;

import java.util.List;

import cam72cam.immersiverailroading.thirdparty.trackapi.ITrack;
import cam72cam.mod.math.Vec3d;

/**
 * Ein Gleis in einer anderen Welt, so gesehen, als laege es diesseits des Portals: Position und
 * Fahrtrichtung gehen durch die Portale hinueber, das Gleis rechnet dort weiter, das Ergebnis
 * kommt zurueck. Immersive Railroading faehrt damit ueber die Portalebene, als waere das Gleis
 * dahinter das der anderen Welt.
 */
final class PortalTrack implements ITrack {

    private final ITrack track;
    /** Die Portale von der Welt des Aufrufers bis zur Welt des Gleises. */
    private final List<PortalHop> hops;

    PortalTrack(ITrack track, List<PortalHop> hops) {
        this.track = track;
        this.hops = hops;
    }

    @Override
    public double getTrackGauge() {
        return track.getTrackGauge();
    }

    @Override
    public Vec3d getNextPosition(Vec3d pos, Vec3d vel) {
        Vec3d p = pos;
        Vec3d v = vel;
        for (PortalHop hop : hops) {
            p = hop.forward(p);
            v = hop.forwardDir(v);
        }
        Vec3d next = track.getNextPosition(p, v);
        return next == null ? null : PortalHop.back(hops, next);
    }
}
