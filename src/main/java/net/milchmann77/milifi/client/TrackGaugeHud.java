package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.List;

import cam72cam.immersiverailroading.ConfigGraphics;
import cam72cam.immersiverailroading.library.SpeedDisplayType;
import cam72cam.mod.math.Vec3i;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.ir.TrackGeometry;
import net.milchmann77.milifi.compat.ir.TrainGradeClient;
import net.milchmann77.milifi.compat.ir.TrackGeometry.Measurement;
import net.milchmann77.milifi.item.ItemTrackGauge;
import net.milchmann77.milifi.util.CurveRadius;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Anzeige des Gleisbogenmessgeraets (item/ItemTrackGauge), solange man es haelt oder als
 * Bauble traegt: unter dem Fadenkreuz Gleisart, kleinster Radius des Bogens und die empfohlene
 * Hoechstgeschwindigkeit fuer den ganzen Bogen, dann Radius und empfohlene Hoechstgeschwindigkeit
 * an der angesehenen Stelle (seit 17.12.2026) - in der Einheit, die Immersive Railroading fuer
 * seinen Tacho nimmt (ConfigGraphics.speedUnit).
 *
 * Gemessen wird das Gleis bis trackGaugeRange Bloecke weit. Die Messung (compat/ir/TrackGeometry)
 * laeuft, wenn man auf einen anderen Block schaut, und sonst alle RECHECK Ticks; dazwischen bleibt
 * das Ergebnis stehen. Nur mit Immersive Railroading angemeldet (ClientProxy).
 *
 * Ist dort kein gebautes Gleis, misst es einen Entwurf (Gleisvorschau), an dem der Blick vorbeigeht - auch in der
 * Luft, wo kein Block getroffen wird (seit 17.12.2026). Ein Entwurf hat keine Bloecke, die wechseln koennten;
 * deshalb misst es dort auch neu, sobald man sich um TURN Grad dreht. Die erste Zeile heisst dann "Entwurf: ...".
 *
 * Schaut man auf einen Zug oder sitzt in einem, zeigt eine letzte Zeile, welche Steigung er schafft
 * (compat/ir/TrainGradeClient, seit 17.12.2026).
 */
@SideOnly(Side.CLIENT)
public class TrackGaugeHud {

    /** So oft (in Ticks) misst es denselben Block neu - ein Gleis kann sich aendern. */
    static final int RECHECK = 10;
    /** Abstand der ersten Zeile unter der Bildmitte (Fadenkreuz). */
    static final int OFFSET_Y = 14;
    /** Ab so viel Drehung (Grad) misst es an einem Entwurf (oder ins Leere) neu. */
    static final float TURN = 1.0F;

    private BlockPos target;
    private boolean aiming;
    private Measurement result;
    /** Kilometrierung an der angesehenen Stelle (Meter), NaN ohne. */
    private double chainage = Double.NaN;
    /** Welche Steigung der angesehene Zug (oder der eigene) schafft - fertige Zeile, null ohne. */
    private String train;
    private int age;
    private float lastYaw;
    private float lastPitch;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null || !ItemTrackGauge.isActive(player)) {
            target = null;
            aiming = false;
            result = null;
            chainage = Double.NaN;
            train = null;
            return;
        }
        try {
            double range = Milchmann77ConfigHandler.trackGaugeRange;
            RayTraceResult hit = player.rayTrace(range, 1.0F);
            boolean block = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && hit.getBlockPos() != null
                    && hit.hitVec != null;
            BlockPos pos = block ? hit.getBlockPos() : null;
            float yaw = player.rotationYaw;
            float pitch = player.rotationPitch;
            boolean turned = Math.abs(MathHelper.wrapDegrees(yaw - lastYaw)) > TURN
                    || Math.abs(pitch - lastPitch) > TURN;
            boolean same = pos == null ? target == null : pos.equals(target);
            boolean draft = result == null ? !block : result.preview;
            if (same && !(turned && draft) && ++age < RECHECK) {
                return;
            }
            target = pos;
            age = 0;
            lastYaw = yaw;
            lastPitch = pitch;
            cam72cam.mod.world.World world = cam72cam.mod.world.World.get(mc.world);
            Measurement m = block ? TrackGeometry.measure(world, new Vec3i(pos), hit.hitVec.x, hit.hitVec.z) : null;
            if (m == null) {
                Vec3d eye = player.getPositionEyes(1.0F);
                Vec3d look = player.getLook(1.0F);
                double reach = block ? eye.distanceTo(hit.hitVec) + 1 : range;
                m = TrackGeometry.measurePreview(world, eye.x, eye.y, eye.z, look.x, look.y, look.z, reach);
            }
            result = m;
            aiming = block || m != null;
            chainage = block && m != null && !m.preview
                    ? TrackChainageOverlay.at(hit.hitVec.x, hit.hitVec.y, hit.hitVec.z) : Double.NaN;
            train = TrainGradeClient.hudLine();
        } catch (RuntimeException | LinkageError e) {
            target = null;
            aiming = false;
            result = null;
            chainage = Double.NaN;
            train = null;
            TickGuard.fail("Gleisbogenmessgeraet", e);
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.gameSettings.hideGUI || !ItemTrackGauge.isActive(mc.player)) {
            return;
        }
        List<String> lines = lines(aiming, result, Milchmann77ConfigHandler.trackGaugeLateralAcceleration);
        if (!Double.isNaN(chainage)) {
            lines.add(TextFormatting.AQUA + TrackChainageOverlay.hudLine(chainage));
        }
        if (train != null) {
            lines.add(train);
        }
        FontRenderer font = mc.fontRenderer;
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        int lineHeight = font.FONT_HEIGHT + 1;
        int x = event.getResolution().getScaledWidth() / 2 - width / 2;
        int y = event.getResolution().getScaledHeight() / 2 + OFFSET_Y;
        Gui.drawRect(x - 3, y - 3, x + width + 3, y + lines.size() * lineHeight + 1, 0x70000000);
        for (int i = 0; i < lines.size(); i++) {
            font.drawStringWithShadow(lines.get(i), x, y + i * lineHeight, 0xFFFFFF);
        }
    }

    /** Die Zeilen der Anzeige. aiming: schaut man ueberhaupt auf einen Block? */
    static List<String> lines(boolean aiming, Measurement m, double lateral) {
        List<String> out = new ArrayList<String>();
        if (!aiming) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.aim"));
            return out;
        }
        if (m == null) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.none"));
            return out;
        }
        String type = m.preview ? I18n.format("item.track_gauge.hud.preview", m.typeName) : m.typeName;
        out.add(TextFormatting.GOLD + type);
        switch (m.kind) {
            case STRAIGHT:
                out.add(I18n.format("item.track_gauge.hud.straight"));
                gradient(out, m);
                return out;
            case TURNTABLE:
                out.add(I18n.format("item.track_gauge.hud.turntable"));
                return out;
            default:
                break;
        }
        if (Double.isNaN(m.minRadius)) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.unknown"));
            return out;
        }
        if (m.kind == TrackGeometry.Kind.SWITCH) {
            out.add(I18n.format("item.track_gauge.hud.switch_straight"));
        }
        if (Double.isInfinite(m.minRadius)) {
            out.add(I18n.format("item.track_gauge.hud.straight"));
            gradient(out, m);
            return out;
        }
        String key = m.kind == TrackGeometry.Kind.SWITCH ? "item.track_gauge.hud.min_switch" : "item.track_gauge.hud.min";
        out.add(I18n.format(key, TextFormatting.WHITE + radius(m.minRadius) + TextFormatting.RESET));
        if (m.minRadius <= 0) {
            out.add(TextFormatting.RED + I18n.format("item.track_gauge.hud.kink"));
        } else {
            out.add(I18n.format("item.track_gauge.hud.speed", TextFormatting.GREEN + speed(CurveRadius.speed(m.minRadius, lateral))
                    + TextFormatting.RESET));
        }
        // die angesehene Stelle: Radius und, solange sie im Bogen liegt, ihre eigene Hoechstgeschwindigkeit
        if (!Double.isNaN(m.hereRadius)) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.here", radius(m.hereRadius)));
            if (!Double.isInfinite(m.hereRadius)) {
                out.add(I18n.format("item.track_gauge.hud.speed_here",
                        TextFormatting.GREEN + speed(CurveRadius.speed(m.hereRadius, lateral)) + TextFormatting.RESET));
            }
        }
        gradient(out, m);
        if (m.pieces > 1) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.pieces", m.pieces));
        }
        if (m.incomplete) {
            out.add(TextFormatting.YELLOW + I18n.format("item.track_gauge.hud.incomplete"));
        }
        return out;
    }

    /** Unter so viel Steigung (0,05 Promille) gilt ein Gleis als eben. */
    static final double FLAT = 0.00005;

    /**
     * Die Zeile zur Steigung, in Promille (seit 17.12.2026): eben, oder hier und hoechstens - die groesste des
     * gemessenen Gleises (eine Steigung von Immersive Railroading ist in der Mitte steiler als an den Enden).
     */
    static void gradient(List<String> out, Measurement m) {
        if (Double.isNaN(m.maxGradient)) {
            return;
        }
        if (m.maxGradient < FLAT) {
            out.add(TextFormatting.GRAY + I18n.format("item.track_gauge.hud.gradient_flat"));
        } else if (Double.isNaN(m.hereGradient)) {
            out.add(I18n.format("item.track_gauge.hud.gradient_max", permille(m.maxGradient)));
        } else {
            out.add(I18n.format("item.track_gauge.hud.gradient", permille(m.hereGradient), permille(m.maxGradient)));
        }
    }

    /** Steigung in Promille mit einer Nachkommastelle (senkrecht: unendlich). */
    static String permille(double gradient) {
        return Double.isInfinite(gradient) ? "\u221e" : GaugeNumbers.decimal(gradient * 1000, 1);
    }

    /** Radius in Bloecken: unter 10 mit zwei, sonst mit einer Nachkommastelle. */
    static String radius(double r) {
        if (Double.isInfinite(r)) {
            return "\u221e";
        }
        return GaugeNumbers.decimal(r, r < 10 ? 2 : 1);
    }

    /** m/s in der Tacho-Einheit von Immersive Railroading, abgerundet ("hoechstens"). */
    static String speed(double metersPerSecond) {
        SpeedDisplayType unit = SpeedDisplayType.kmh;
        try {
            if (ConfigGraphics.speedUnit != null) {
                unit = ConfigGraphics.speedUnit;
            }
        } catch (LinkageError e) {
            // aeltere Fassung ohne Einstellung: km/h
        }
        switch (unit) {
            case mph:
                return GaugeNumbers.decimal(Math.floor(metersPerSecond * 2.2369362920544), 0) + " " + unit.toUnitString();
            case ms:
                return GaugeNumbers.decimal(Math.floor(metersPerSecond * 10) / 10, 1) + " " + unit.toUnitString();
            case kmh:
            default:
                return GaugeNumbers.decimal(Math.floor(metersPerSecond * 3.6), 0) + " " + unit.toUnitString();
        }
    }
}
