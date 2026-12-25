package net.milchmann77.milifi.compat.ir;

import cam72cam.immersiverailroading.entity.EntityMoveableRollingStock;
import cam72cam.mod.render.opengl.RenderState;
import net.milchmann77.milifi.util.TickGuard;

/**
 * Zeichnet ein Wrack gekippt (Haken am Anfang von StockModel.renderEntity und postRenderEntity,
 * core/IrDerailTransformer; laeuft nur auf dem Client).
 *
 * UMC dreht das Modell vorher so, dass seine x-Achse laengs zum Wagen liegt und +z zur Seite
 * (cos yaw, 0, sin yaw) der Welt zeigt. Gekippt wird um eine Laengsachse in halber Wagenbreite
 * ueber dem Boden, zur Seite, nach der das Wrack aus dem Bogen geflogen ist - so liegt der
 * umgefallene Wagen auf dem Boden neben dem Gleis.
 */
public final class DerailClient {

    private DerailClient() {
    }

    public static void transform(EntityMoveableRollingStock stock, RenderState state, float partialTicks) {
        try {
            DerailTrains.Wreck wreck = DerailTrains.CLIENT.get(stock.getId());
            if (wreck == null || stock.getWorld() == null) {
                return;
            }
            double time = stock.getWorld().internal.getTotalWorldTime() + partialTicks;
            apply(state, wreck.outX, wreck.outZ, wreck.tilt(wreck.progress(time)), stock.getRotationYaw(),
                    stock.getDefinition().getWidth(stock.gauge) / 2);
        } catch (RuntimeException e) {
            TickGuard.fail("Wrack zeichnen", e);
        }
    }

    /** Kippt um tilt Grad um die Laengsachse in Hoehe pivot, zur Seite (outX, outZ) der Welt hin. */
    static void apply(RenderState state, double outX, double outZ, double tilt, float yaw, double pivot) {
        if (tilt == 0) {
            return;
        }
        double r = Math.toRadians(yaw);
        double side = outX * Math.cos(r) + outZ * Math.sin(r) >= 0 ? 1 : -1;
        state.translate(0, pivot, 0);
        state.rotate(side * tilt, 1, 0, 0);
        state.translate(0, -pivot, 0);
    }
}
