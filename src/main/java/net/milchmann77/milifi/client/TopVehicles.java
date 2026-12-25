package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.ir.SeatParent;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * TheOneProbe zeigt nicht das Fahrzeug, in dem man sitzt (Alessandros Wunsch vom 17.12.2026: in Zuegen
 * von Immersive Railroading stand oben immer das Fenster "immersiverailroading:locomotivesteam").
 *
 * Sitzt man in einem Fahrzeug von Immersive Railroading, liegt das Auge in dessen Huelle; Minecraft zielt
 * dann immer darauf (objectMouseOver), und TheOneProbe zeigt es. core/TopVehicleTransformer ruft filter
 * am Anfang von OverlayRenderer.renderHUDEntity auf: Ist das Ziel das eigene Fahrzeug, bekommt TheOneProbe
 * ein Ergebnis ohne Entity und zeichnet nichts (fragt auch den Server nicht). Schaut man aus dem Fahrzeug
 * auf ein anderes, zeigt TheOneProbe das weiter.
 *
 * "Eigenes Fahrzeug": worauf man reitet (auch ueber mehrere Ebenen) oder - bei Immersive Railroading und
 * anderen Mods mit Universal Mod Core - das Fahrzeug zum Sitz, auf dem man sitzt (SeatParent). Lebewesen
 * (Pferd, Schwein) zaehlen nicht, deren Fenster bleibt. Abschaltbar: topHideVehicle.
 */
@SideOnly(Side.CLIENT)
public final class TopVehicles {

    /** Sitz von Universal Mod Core (Immersive Railroading): der Spieler reitet ihn, nicht das Fahrzeug. */
    static final String SEAT = "cam72cam.mod.entity.SeatEntity";
    /** Was TheOneProbe statt des eigenen Fahrzeugs bekommt: kein Ziel. */
    private static final RayTraceResult NOTHING = new RayTraceResult(RayTraceResult.Type.MISS, Vec3d.ZERO,
            EnumFacing.UP, BlockPos.ORIGIN);

    private TopVehicles() {
    }

    /** Aus TheOneProbe (OverlayRenderer.renderHUDEntity): ohne das eigene Fahrzeug. */
    public static RayTraceResult filter(RayTraceResult hit) {
        if (hit == null || hit.entityHit == null || !Milchmann77ConfigHandler.topHideVehicle) {
            return hit;
        }
        try {
            return ownVehicle(Minecraft.getMinecraft().player, hit.entityHit) ? NOTHING : hit;
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("TheOneProbe im Fahrzeug", e);
            return hit;
        }
    }

    /** Sitzt player in entity? Direkt oder auf einem Sitz von Universal Mod Core; Lebewesen nicht. */
    static boolean ownVehicle(@Nullable EntityPlayer player, Entity entity) {
        if (player == null || entity == null || entity instanceof EntityLivingBase) {
            return false;
        }
        for (Entity riding = player.getRidingEntity(); riding != null; riding = riding.getRidingEntity()) {
            if (riding == entity) {
                return true;
            }
            if (SEAT.equals(riding.getClass().getName()) && SeatParent.of(riding) == entity) {
                return true;
            }
        }
        return false;
    }
}
