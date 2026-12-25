package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cam72cam.mod.math.Vec3d;
import de.johni0702.minecraft.betterportals.common.BetterPortalsAPI;
import de.johni0702.minecraft.betterportals.common.Portal;
import de.johni0702.minecraft.betterportals.common.PortalAgent;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Alles, was PortalTrains von BetterPortals wissen will: welche Portale es in einer Welt gibt und
 * wo sie stehen. BetterPortals stellt seine Portale bei jeder Abfrage neu zusammen, deshalb merkt
 * sich diese Klasse die Liste je Welt fuer einen Servertick.
 */
final class BetterPortalsLink {

    private static final Map<Integer, List<PortalAgent<?>>> AGENTS = new HashMap<Integer, List<PortalAgent<?>>>();
    private static final Map<Integer, Integer> AGENTS_TICK = new HashMap<Integer, Integer>();

    private BetterPortalsLink() {
    }

    static void clear() {
        AGENTS.clear();
        AGENTS_TICK.clear();
    }

    /** Die geladenen Portale der Welt, die ein Ziel haben. */
    static List<PortalAgent<?>> agents(World world, int serverTick) {
        int dim = world.provider.getDimension();
        Integer tick = AGENTS_TICK.get(dim);
        List<PortalAgent<?>> list = AGENTS.get(dim);
        if (list == null || tick == null || tick.intValue() != serverTick) {
            list = new ArrayList<PortalAgent<?>>();
            for (PortalAgent<?> agent : BetterPortalsAPI.getInstance().getPortalManager(world).getLoadedPortals()) {
                if (agent.getPortal().getRemoteDimension() != null) {
                    list.add(agent);
                }
            }
            AGENTS.put(dim, list);
            AGENTS_TICK.put(dim, serverTick);
        }
        return list;
    }

    /**
     * Das Portal, durch das die Mitte eines Wagens eben Richtung toDim gefahren ist - pos ist ihre
     * Lage jetzt, also schon jenseits der Ebene. null, wenn kein solches Portal in der Naehe steht
     * (dann war es kein BetterPortals-Portal).
     */
    static PortalHop crossing(World world, Vec3d pos, Vec3d motion, int toDim, int serverTick) {
        PortalAgent<?> best = null;
        double bestDistance = 8;
        for (PortalAgent<?> agent : agents(world, serverTick)) {
            Portal portal = agent.getPortal();
            if (portal.getRemoteDimension().intValue() != toDim) {
                continue;
            }
            double distance = distance(portal.getLocalBoundingBox(), pos);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = agent;
            }
        }
        if (best == null) {
            return null;
        }
        PortalHop probe = PortalHop.of(best, 1);
        if (probe == null) {
            return null;
        }
        int side = probe.side(pos);
        if (side == 0) {
            double along = probe.coord(motion);
            side = along > 0 ? 1 : along < 0 ? -1 : 0;
        }
        return side == 0 ? null : PortalHop.of(best, side);
    }

    /**
     * Portale, vor oder hinter denen pos liegt: bis depth Bloecke vor und hinter der Ebene, seitlich
     * und in der Hoehe bis margin Bloecke ueber die Oeffnung hinaus. Je Portal ein Schritt, dessen
     * "drueben" die Seite ist, auf der pos liegt.
     */
    static List<PortalHop> near(World world, Vec3d pos, double depth, double margin, int serverTick) {
        List<PortalHop> hops = null;
        for (PortalAgent<?> agent : agents(world, serverTick)) {
            Portal portal = agent.getPortal();
            if (portal.getPlane() != EnumFacing.Plane.VERTICAL) {
                continue;
            }
            EnumFacing.Axis axis = portal.getLocalFacing().getAxis();
            AxisAlignedBB box = portal.getLocalBoundingBox();
            double gx = axis == EnumFacing.Axis.X ? depth : margin;
            double gz = axis == EnumFacing.Axis.Z ? depth : margin;
            if (pos.x < box.minX - gx || pos.x > box.maxX + gx || pos.y < box.minY - margin || pos.y > box.maxY + margin
                    || pos.z < box.minZ - gz || pos.z > box.maxZ + gz) {
                continue;
            }
            PortalHop probe = PortalHop.of(agent, 1);
            if (probe == null) {
                continue;
            }
            int side = probe.side(pos);
            PortalHop hop = side == 1 ? probe : side == -1 ? PortalHop.of(agent, -1) : null;
            if (hop != null) {
                if (hops == null) {
                    hops = new ArrayList<PortalHop>(1);
                }
                hops.add(hop);
            }
        }
        return hops == null ? Collections.<PortalHop>emptyList() : hops;
    }

    /** Liegt pos naeher als reach an der Oeffnung eines Portals? */
    static boolean nearPortal(World world, Vec3d pos, double reach, int serverTick) {
        for (PortalAgent<?> agent : agents(world, serverTick)) {
            if (distance(agent.getPortal().getLocalBoundingBox(), pos) < reach) {
                return true;
            }
        }
        return false;
    }

    private static double distance(AxisAlignedBB box, Vec3d pos) {
        double dx = Math.max(Math.max(box.minX - pos.x, 0), pos.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - pos.y, 0), pos.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - pos.z, 0), pos.z - box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
