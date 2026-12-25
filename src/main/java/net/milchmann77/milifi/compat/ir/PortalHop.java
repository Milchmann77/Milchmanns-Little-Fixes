package net.milchmann77.milifi.compat.ir;

import java.util.List;

import javax.vecmath.Matrix4d;

import cam72cam.mod.math.Vec3d;
import de.johni0702.minecraft.betterportals.common.Portal;
import de.johni0702.minecraft.betterportals.common.PortalAgent;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/**
 * Ein Schritt durch ein BetterPortals-Portal: von der Welt fromDim in die Welt toDim.
 *
 * BetterPortals rechnet einen Punkt mit localToRemoteMatrix hinueber - eine Drehung um ein
 * Vielfaches von 90 Grad um die Mitte des Portalblocks und eine Verschiebung zur Mitte des
 * Gegenportals. Hier steht dieselbe Abbildung noch einmal, aber ohne Sinus und Kosinus: die
 * Drehung aus ganzen Zahlen (-1, 0, 1), die Verschiebung aus Blockkoordinaten plus 0,5. Ein Punkt
 * kommt hin und zurueck bis aufs letzte Bit wieder an, Gierwinkel sogar exakt. Passt die Matrix
 * nicht zu dieser Form, gibt es keinen Schritt (of liefert null).
 *
 * farSign ist die Seite der Portalebene (in fromDim), die schon "drueben" liegt: dorthin ist der
 * Zug unterwegs. Ein Punkt auf dieser Seite gehoert eigentlich in die Welt toDim.
 */
final class PortalHop {

    final int fromDim;
    final int toDim;
    /** BetterPortals' localPosition / remotePosition - kennzeichnen das Portalpaar. */
    final BlockPos localPos;
    final BlockPos remotePos;
    /** Achse senkrecht zur Portalebene und die Lage der Ebene auf ihr (Blockmitte). */
    final EnumFacing.Axis axis;
    final double plane;
    final int farSign;

    /** Drehung: x' = r00 x + r02 z, z' = r20 x + r22 z; y bleibt. */
    private final int r00;
    private final int r02;
    private final int r20;
    private final int r22;
    /** Verschiebung nach der Drehung. */
    private final double tx;
    private final double ty;
    private final double tz;
    /** So viele Grad kommen beim Hinueberrechnen auf jeden Gierwinkel (Minecraft-Richtung). */
    private final float yawDelta;

    private PortalHop(int fromDim, int toDim, BlockPos localPos, BlockPos remotePos, EnumFacing.Axis axis, int farSign,
            int r00, int r02, int r20, int r22) {
        this.fromDim = fromDim;
        this.toDim = toDim;
        this.localPos = localPos;
        this.remotePos = remotePos;
        this.axis = axis;
        this.plane = coord(localPos, axis) + 0.5;
        this.farSign = farSign;
        this.r00 = r00;
        this.r02 = r02;
        this.r20 = r20;
        this.r22 = r22;
        double lx = localPos.getX() + 0.5;
        double lz = localPos.getZ() + 0.5;
        this.tx = remotePos.getX() + 0.5 - (r00 * lx + r02 * lz);
        this.ty = remotePos.getY() - localPos.getY();
        this.tz = remotePos.getZ() + 0.5 - (r20 * lx + r22 * lz);
        // Die Richtung zum Gierwinkel 0 ist (x 0, z 1); die Drehung macht daraus (r02, r22).
        this.yawDelta = (float) Math.toDegrees(Math.atan2(-r02, r22));
    }

    /**
     * Der Schritt durch das Portal des Agenten, oder null - ohne Ziel, waagrecht liegend (Zuege
     * fahren nicht durch Boeden) oder mit einer Matrix, die keine reine 90-Grad-Drehung ist.
     */
    static PortalHop of(PortalAgent<?> agent, int farSign) {
        Portal portal = agent.getPortal();
        Integer remote = portal.getRemoteDimension();
        if (remote == null || portal.getPlane() != EnumFacing.Plane.VERTICAL || farSign == 0) {
            return null;
        }
        EnumFacing.Axis axis = portal.getLocalFacing().getAxis();
        if (axis == EnumFacing.Axis.Y) {
            return null;
        }
        Matrix4d m = portal.getLocalToRemoteMatrix();
        int r00 = (int) Math.round(m.m00);
        int r02 = (int) Math.round(m.m02);
        int r20 = (int) Math.round(m.m20);
        int r22 = (int) Math.round(m.m22);
        if (!near(m.m00, r00) || !near(m.m02, r02) || !near(m.m20, r20) || !near(m.m22, r22) || !near(m.m11, 1)
                || !near(m.m01, 0) || !near(m.m10, 0) || !near(m.m12, 0) || !near(m.m21, 0)
                || r00 * r22 - r02 * r20 != 1 || Math.abs(r00) + Math.abs(r02) != 1) {
            return null;
        }
        PortalHop hop = new PortalHop(portal.getLocalDimension(), remote.intValue(), portal.getLocalPosition(),
                portal.getRemotePosition(), axis, farSign, r00, r02, r20, r22);
        // dieselbe Verschiebung wie in der Matrix?
        if (!near(m.m03, hop.tx) || !near(m.m13, hop.ty) || !near(m.m23, hop.tz)) {
            return null;
        }
        return hop;
    }

    private static boolean near(double value, double expected) {
        return Math.abs(value - expected) < 1.0E-6;
    }

    private static double coord(BlockPos pos, EnumFacing.Axis axis) {
        return axis == EnumFacing.Axis.X ? pos.getX() : axis == EnumFacing.Axis.Z ? pos.getZ() : pos.getY();
    }

    double coord(Vec3d p) {
        return axis == EnumFacing.Axis.X ? p.x : axis == EnumFacing.Axis.Z ? p.z : p.y;
    }

    /** Seite der Portalebene: 1, -1 oder 0 (genau auf der Ebene). */
    int side(Vec3d p) {
        double c = coord(p) - plane;
        return c > 1.0E-9 ? 1 : c < -1.0E-9 ? -1 : 0;
    }

    /** Liegt p schon jenseits der Ebene, also eigentlich in der Welt toDim? */
    boolean isFar(Vec3d p) {
        return side(p) == farSign;
    }

    Vec3d forward(Vec3d p) {
        return new Vec3d(r00 * p.x + r02 * p.z + tx, p.y + ty, r20 * p.x + r22 * p.z + tz);
    }

    Vec3d back(Vec3d p) {
        double x = p.x - tx;
        double z = p.z - tz;
        return new Vec3d(r00 * x + r20 * z, p.y - ty, r02 * x + r22 * z);
    }

    Vec3d forwardDir(Vec3d v) {
        return new Vec3d(r00 * v.x + r02 * v.z, v.y, r20 * v.x + r22 * v.z);
    }

    float forwardYaw(float yaw) {
        return yaw + yawDelta;
    }

    float backYaw(float yaw) {
        return yaw - yawDelta;
    }

    /** Fuehrt dieser Schritt durch dasselbe Portalpaar zurueck, das other hinueberging? */
    boolean reverses(PortalHop other) {
        return other.fromDim == toDim && other.toDim == fromDim && other.localPos.equals(remotePos)
                && other.remotePos.equals(localPos);
    }

    static Vec3d forward(List<PortalHop> hops, Vec3d p) {
        for (PortalHop hop : hops) {
            p = hop.forward(p);
        }
        return p;
    }

    static Vec3d back(List<PortalHop> hops, Vec3d p) {
        for (int i = hops.size() - 1; i >= 0; i--) {
            p = hops.get(i).back(p);
        }
        return p;
    }

    static float forwardYaw(List<PortalHop> hops, float yaw) {
        for (PortalHop hop : hops) {
            yaw = hop.forwardYaw(yaw);
        }
        return yaw;
    }

    static float backYaw(List<PortalHop> hops, float yaw) {
        for (int i = hops.size() - 1; i >= 0; i--) {
            yaw = hops.get(i).backYaw(yaw);
        }
        return yaw;
    }

    @Override
    public String toString() {
        return "Portal " + localPos.getX() + "/" + localPos.getY() + "/" + localPos.getZ() + " (Dim " + fromDim + ") -> "
                + remotePos.getX() + "/" + remotePos.getY() + "/" + remotePos.getZ() + " (Dim " + toDim + ")";
    }
}
