package net.milchmann77.milifi.compat.ir;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import cam72cam.immersiverailroading.library.SwitchState;
import cam72cam.immersiverailroading.library.TrackDirection;
import cam72cam.immersiverailroading.library.TrackItems;
import cam72cam.immersiverailroading.render.rail.RailRender;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.tile.TileRailBase;
import cam72cam.immersiverailroading.track.BuilderBase;
import cam72cam.immersiverailroading.track.IIterableTrack;
import cam72cam.immersiverailroading.track.PosStep;
import cam72cam.immersiverailroading.util.PlacementInfo;
import cam72cam.immersiverailroading.util.RailInfo;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.render.opengl.RenderState;
import de.johni0702.minecraft.betterportals.common.BetterPortalsAPI;
import de.johni0702.minecraft.betterportals.common.Portal;
import de.johni0702.minecraft.betterportals.common.PortalAgent;
import de.johni0702.minecraft.view.client.ClientViewAPI;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Gleis im Portalblock: Echte Schienen koennen nicht im Portal liegen (der Block ist Portal),
 * deshalb fehlte zwischen dem Gleis vor dem Rahmen und dem Gleis hinter dem Gegenportal ein
 * Stueck - diesseits die halbe Portalzelle bis zur Portalebene, drueben die andere Haelfte.
 *
 * Liegt vor einem BetterPortals-Portal ein Gleis von Immersive Railroading (Block neben der
 * untersten Portalzelle) und in der anderen Welt hinter dem Gegenportal ebenfalls (der Block,
 * in dem der Zug drueben herauskommt), zeichnet der Client in die Portalzelle ein gerades
 * Stueck Gleis - mit Gleisart und Spurweite des Gleises davor, gebaut von Immersive Railroading
 * selbst (RailRender, wie ein gerades Gleis der Laenge 1). Es wird an der Portalebene
 * abgeschnitten (eigene OpenGL-Schnittebene GL_CLIP_PLANE3; BetterPortals selbst nimmt 4 und 5):
 * diesseits bleibt die Haelfte zum eigenen Gleis, die andere Haelfte zeichnet die andere Welt
 * in ihrer Ansicht - zusammen ein durchgehendes Gleis.
 *
 * Je Gleis genau ein Stueck, auf seiner Mittellinie: Das Gleisbett ist breiter als ein Block
 * (Normalspur drei Bloecke), ein Gleis liegt also vor mehreren Zellen. Ein Stueck je Zelle gab
 * drei nebeneinander, je um einen Block versetzt - mit zwei kurzen Schienen innen, die wie ein
 * Radlenker aussahen.
 *
 * Nur Grafik: Die Zuege fahren ohnehin durch (PortalTrains). Gesucht wird jede Sekunde in allen
 * Client-Welten, die BetterPortals gerade haelt (Hauptwelt und Ansichten hinter den Portalen);
 * gezeichnet wird in RenderWorldLastEvent, das BetterPortals auch fuer jede Ansicht ausloest.
 * Nur mit Immersive Railroading und BetterPortals angemeldet (ClientProxy).
 */
@SideOnly(Side.CLIENT)
public final class PortalPhantomRails {

    /** So oft (Ticks) sucht es neu. */
    static final int REFRESH = 20;
    /** Schrittweite auf der Mittellinie (mal Spur-Massstab), wie Immersive Railroading beim Fahren. */
    static final double STEP = 0.25;
    /** So weit (Bloecke) darf die Mittellinie vom Block vor dem Portal entfernt sein. */
    static final double REACH = 2.0;
    /** So genau (Kosinus, etwa 25 Grad) muss das Gleis am Rahmen aufs Portal zulaufen. */
    static final double ALIGNED = 0.9;
    private static final int CLIP_PLANE = GL11.GL_CLIP_PLANE3;

    private final Map<World, List<Phantom>> phantoms = new IdentityHashMap<World, List<Phantom>>();
    private final Map<String, RailInfo> infos = new HashMap<String, RailInfo>();
    private final DoubleBuffer plane = ByteBuffer.allocateDirect(4 * 8).order(ByteOrder.nativeOrder()).asDoubleBuffer();
    private int ticks;

    /** Ein Stueck Gleis in einer Portalzelle. */
    static final class Phantom {
        /** Die Portalzelle, in der die Mittellinie liegt (Licht, Hoehe). */
        final BlockPos cell;
        final EnumFacing.Axis axis;
        /** Auf dieser Seite der Ebene (+1/-1 entlang axis) liegt das Gleis dieser Welt. */
        final int side;
        /** Lage der Portalebene auf axis - zugleich die Mitte des Stuecks in Fahrtrichtung. */
        final double plane;
        /** Mittellinie des Gleises quer dazu (Weltkoordinate auf der anderen waagerechten Achse). */
        final double centre;
        final double yOffset;
        final RailInfo info;

        Phantom(BlockPos cell, EnumFacing.Axis axis, int side, double plane, double centre, double yOffset, RailInfo info) {
            this.cell = cell;
            this.axis = axis;
            this.side = side;
            this.plane = plane;
            this.centre = centre;
            this.yOffset = yOffset;
            this.info = info;
        }

        double x() {
            return axis == EnumFacing.Axis.X ? plane : centre;
        }

        double z() {
            return axis == EnumFacing.Axis.X ? centre : plane;
        }
    }

    /** Ein Gleis direkt vor dem Portal und die untersten Zellen, vor denen sein Gleisbett liegt. */
    static final class Front {
        final TileRail rail;
        final List<BlockPos> cells = new ArrayList<BlockPos>();

        Front(TileRail rail) {
            this.rail = rail;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || !Milchmann77ConfigHandler.irPortalPhantomRails) {
            phantoms.clear();
            return;
        }
        if (++ticks % REFRESH != 0) {
            return;
        }
        try {
            refresh(mc);
        } catch (RuntimeException | LinkageError e) {
            phantoms.clear();
            TickGuard.fail("Gleis im Portalblock", e);
        }
    }

    void refresh(Minecraft mc) {
        phantoms.clear();
        List<WorldClient> worlds = ClientViewAPI.getInstance().getWorldsManager(mc).getWorlds();
        Map<Integer, WorldClient> byDim = new HashMap<Integer, WorldClient>();
        for (WorldClient world : worlds) {
            byDim.put(world.provider.getDimension(), world);
        }
        for (WorldClient world : worlds) {
            List<Phantom> found = find(world, byDim);
            if (!found.isEmpty()) {
                phantoms.put(world, found);
            }
        }
    }

    /** Alle Gleise der Welt, die vor einem Portal enden und hinter dem Gegenportal weitergehen. */
    List<Phantom> find(WorldClient world, Map<Integer, WorldClient> byDim) {
        List<Phantom> found = null;
        for (PortalAgent<?> agent : BetterPortalsAPI.getInstance().getPortalManager(world).getLoadedPortals()) {
            Portal portal = agent.getPortal();
            Integer remoteDim = portal.getRemoteDimension();
            if (remoteDim == null || portal.getPlane() != EnumFacing.Plane.VERTICAL) {
                continue;
            }
            WorldClient remote = byDim.get(remoteDim);
            if (remote == null) {
                continue;
            }
            EnumFacing.Axis axis = portal.getLocalFacing().getAxis();
            if (axis == EnumFacing.Axis.Y) {
                continue;
            }
            double planeAt = (axis == EnumFacing.Axis.X ? portal.getLocalPosition().getX() : portal.getLocalPosition().getZ()) + 0.5;
            List<BlockPos> cells = bottomCells(portal);
            if (cells.isEmpty()) {
                continue;
            }
            for (int side = -1; side <= 1; side += 2) {
                for (Front front : fronts(world, cells, axis, side)) {
                    Phantom phantom = phantom(world, remote, agent, front, cells, axis, side, planeAt);
                    if (phantom != null) {
                        if (found == null) {
                            found = new ArrayList<Phantom>();
                        }
                        found.add(phantom);
                    }
                }
            }
        }
        return found == null ? Collections.<Phantom>emptyList() : found;
    }

    /**
     * Die untersten Zellen der Oeffnung eines senkrechten Portals: die Zeile ganz unten in seinem
     * Begrenzungsquader, in der Tiefe die Zelle von localPosition.
     */
    static List<BlockPos> bottomCells(Portal portal) {
        EnumFacing.Axis axis = portal.getLocalFacing().getAxis();
        AxisAlignedBB box = portal.getLocalBoundingBox();
        BlockPos origin = portal.getLocalPosition();
        int normal = axis == EnumFacing.Axis.X ? origin.getX() : origin.getZ();
        int y = (int) Math.floor(box.minY + 1.0E-6);
        int from = (int) Math.floor((axis == EnumFacing.Axis.X ? box.minZ : box.minX) + 1.0E-6);
        int to = (int) Math.ceil((axis == EnumFacing.Axis.X ? box.maxZ : box.maxX) - 1.0E-6);
        List<BlockPos> cells = new ArrayList<BlockPos>();
        for (int w = from; w < to; w++) {
            cells.add(axis == EnumFacing.Axis.X ? new BlockPos(normal, y, w) : new BlockPos(w, y, normal));
        }
        return cells;
    }

    /**
     * Die Gleise direkt vor den untersten Zellen auf side, jedes nur einmal (nach seinem Hauptblock),
     * mit den Zellen, vor denen es liegt.
     */
    static List<Front> fronts(World world, List<BlockPos> cells, EnumFacing.Axis axis, int side) {
        Map<Long, Front> byRail = new LinkedHashMap<Long, Front>();
        for (BlockPos cell : cells) {
            TileRail rail = rail(world, offset(cell, axis, side));
            if (rail == null) {
                continue;
            }
            Vec3i at = rail.getPos();
            Long key = Long.valueOf(new BlockPos(at.x, at.y, at.z).toLong());
            Front front = byRail.get(key);
            if (front == null) {
                front = new Front(rail);
                byRail.put(key, front);
            }
            front.cells.add(cell);
        }
        return new ArrayList<Front>(byRail.values());
    }

    /**
     * Ein Stueck fuer das Gleis vor dem Portal: auf seiner Mittellinie, wenn sie in der Oeffnung
     * liegt, das Gleis am Rahmen aufs Portal zulaeuft und drueben hinter dem Gegenportal ein
     * Gleis weitergeht.
     */
    Phantom phantom(WorldClient world, WorldClient remote, PortalAgent<?> agent, Front front, List<BlockPos> opening,
            EnumFacing.Axis axis, int side, double planeAt) {
        TileRail rail = front.rail;
        double guess = 0;
        for (BlockPos cell : front.cells) {
            guess += across(cell, axis) + 0.5;
        }
        guess /= front.cells.size();
        double centre = centreline(cam72cam.mod.world.World.get(world), rail, axis, planeAt + side, guess);
        BlockPos first = opening.get(0);
        BlockPos last = opening.get(opening.size() - 1);
        if (Double.isNaN(centre) || centre < across(first, axis) || centre >= across(last, axis) + 1) {
            return null;   // quer davor, zu weit weg oder vor dem Rahmen statt vor der Oeffnung
        }
        int normal = axis == EnumFacing.Axis.X ? first.getX() : first.getZ();
        int column = (int) Math.floor(centre);
        BlockPos cell = axis == EnumFacing.Axis.X ? new BlockPos(normal, first.getY(), column) : new BlockPos(column, first.getY(), normal);
        PortalHop hop = PortalHop.of(agent, -side);
        if (hop == null) {
            return null;
        }
        double far = planeAt - side;   // Mitte des Blocks hinter der Portalzelle
        double y = cell.getY() + 0.5;
        Vec3d there = hop.forward(axis == EnumFacing.Axis.X ? new Vec3d(far, y, centre) : new Vec3d(centre, y, far));
        if (rail(remote, new BlockPos(Math.floor(there.x), Math.floor(there.y), Math.floor(there.z))) == null) {
            return null;
        }
        double placed = rail.getPos().y + rail.info.placementInfo.placementPosition.y;
        double yOffset = placed - Math.floor(placed);
        return new Phantom(cell, axis, side, planeAt, centre, yOffset, info(rail, axis));
    }

    /**
     * Die Mittellinie des Gleises quer zur Portalachse, an ihrer Stelle naechst along/guess - aus dem
     * Weg, auf dem Immersive Railroading selbst faehrt (IIterableTrack.getPath, relativ zu Hauptblock
     * plus Platzierung, wie MovementTrack.nextPositionDirect). NaN, wenn sie weiter als REACH weg
     * ist oder das Gleis dort nicht aufs Portal zulaeuft.
     */
    static double centreline(cam72cam.mod.world.World world, TileRail rail, EnumFacing.Axis axis, double along, double guess) {
        Vec3i pos = rail.getPos();
        Vec3d place = rail.info.placementInfo.placementPosition;
        double ox = pos.x + place.x;
        double oz = pos.z + place.z;
        List<PosStep> path = path(world, rail);
        if (path == null || path.isEmpty()) {
            return axis == EnumFacing.Axis.X ? oz : ox;   // nur die Platzierung bekannt
        }
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < path.size(); i++) {
            PosStep p = path.get(i);
            double a = (axis == EnumFacing.Axis.X ? ox + p.x : oz + p.z) - along;
            double c = (axis == EnumFacing.Axis.X ? oz + p.z : ox + p.x) - guess;
            double d = a * a + c * c;
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        if (bestDistance > REACH * REACH) {
            return Double.NaN;
        }
        if (path.size() > 1) {
            PosStep a = path.get(Math.max(0, best - 1));
            PosStep b = path.get(Math.min(path.size() - 1, best + 1));
            double dAlong = axis == EnumFacing.Axis.X ? b.x - a.x : b.z - a.z;
            double dAcross = axis == EnumFacing.Axis.X ? b.z - a.z : b.x - a.x;
            if (Math.abs(dAlong) < ALIGNED * Math.sqrt(dAlong * dAlong + dAcross * dAcross)) {
                return Double.NaN;
            }
        }
        PosStep p = path.get(best);
        return axis == EnumFacing.Axis.X ? oz + p.z : ox + p.x;
    }

    /** Der Fahrweg des Stuecks; dieselbe Schrittweite wie IR, also aus IRs Zwischenspeicher. */
    static List<PosStep> path(cam72cam.mod.world.World world, TileRail rail) {
        BuilderBase builder = rail.info.getBuilder(world);
        if (!(builder instanceof IIterableTrack)) {
            return null;
        }
        return ((IIterableTrack) builder).getPath(STEP * rail.info.settings.gauge.scale());
    }

    /** Lage eines Blocks quer zur Portalachse. */
    static int across(BlockPos pos, EnumFacing.Axis axis) {
        return axis == EnumFacing.Axis.X ? pos.getZ() : pos.getX();
    }

    /** Das Gleis (sein Hauptblock) im Block pos, oder null. */
    static TileRail rail(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) {
            return null;
        }
        TileRailBase base = cam72cam.mod.world.World.get(world).getBlockEntity(new Vec3i(pos), TileRailBase.class);
        TileRail rail = base == null ? null : TrackGeometry.own(base);
        return rail != null && rail.info != null ? rail : null;
    }

    static BlockPos offset(BlockPos pos, EnumFacing.Axis axis, int by) {
        return axis == EnumFacing.Axis.X ? pos.add(by, 0, 0) : pos.add(0, 0, by);
    }

    /**
     * Ein gerades Gleis der Laenge 1 mit Gleisart und Spurweite des Gleises davor - je Gleisart,
     * Spurweite und Richtung nur einmal, damit Immersive Railroading sein Modell wiederverwendet.
     */
    RailInfo info(TileRail rail, EnumFacing.Axis axis) {
        float yaw = axis == EnumFacing.Axis.X ? 90 : 0;
        String key = rail.info.settings.track + "|" + rail.info.settings.gauge.value() + "|" + yaw;
        RailInfo info = infos.get(key);
        if (info == null) {
            info = new RailInfo(rail.info.settings.with(b -> {
                b.type = TrackItems.STRAIGHT;
                b.length = 1;
                b.direction = TrackDirection.NONE;
            }), new PlacementInfo(new Vec3d(0.5, 0, 0.5), TrackDirection.NONE, yaw, null), null, SwitchState.NONE, SwitchState.NONE, 0);
            infos.put(key, info);
        }
        return info;
    }

    @SubscribeEvent
    public void onRenderLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        List<Phantom> list = mc.world == null ? null : phantoms.get(mc.world);
        if (list == null || list.isEmpty()) {
            return;
        }
        double cx = TileEntityRendererDispatcher.staticPlayerX;
        double cy = TileEntityRendererDispatcher.staticPlayerY;
        double cz = TileEntityRendererDispatcher.staticPlayerZ;
        boolean clipWasOn = GL11.glIsEnabled(CLIP_PLANE);
        mc.entityRenderer.enableLightmap();
        RenderHelper.enableStandardItemLighting();
        GlStateManager.color(1, 1, 1, 1);
        try {
            for (Phantom p : list) {
                // nur die Haelfte auf der Seite des eigenen Gleises
                plane.clear();
                if (p.axis == EnumFacing.Axis.X) {
                    plane.put(p.side).put(0).put(0).put(-p.side * (p.plane - cx));
                } else {
                    plane.put(0).put(0).put(p.side).put(-p.side * (p.plane - cz));
                }
                plane.flip();
                GL11.glClipPlane(CLIP_PLANE, plane);
                GL11.glEnable(CLIP_PLANE);
                int light = mc.world.getCombinedLight(p.cell, 0);
                RenderState state = new RenderState()
                        .translate(p.x() - cx, p.cell.getY() + p.yOffset - cy, p.z() - cz)
                        .lightmap(((light >> 4) & 15) / 15F, ((light >> 20) & 15) / 15F);
                RailRender.get(p.info).renderRailModel(state);
            }
        } catch (RuntimeException | LinkageError e) {
            phantoms.clear();
            TickGuard.fail("Gleis im Portalblock (Zeichnen)", e);
        } finally {
            if (!clipWasOn) {
                GL11.glDisable(CLIP_PLANE);
            }
            RenderHelper.disableStandardItemLighting();
            mc.entityRenderer.disableLightmap();
        }
    }
}
