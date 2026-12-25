package net.milchmann77.milifi.compat.ir;

import javax.annotation.Nullable;

import cam72cam.immersiverailroading.ConfigGraphics;
import cam72cam.immersiverailroading.entity.EntityCoupleableRollingStock;
import cam72cam.immersiverailroading.items.ItemRollingStock;
import cam72cam.immersiverailroading.library.SpeedDisplayType;
import cam72cam.immersiverailroading.registry.EntityRollingStockDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveDefinition;
import cam72cam.mod.MinecraftClient;
import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.client.GaugeNumbers;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Welche Steigung eine Lok oder ein Zug schafft (compat/ir/TrainGrade, seit 17.12.2026): im Tooltip der Lok-Items
 * fuer die Lok allein, und als Zeile des Gleisbogenmessgeraets (client/TrackGaugeHud) fuer den Zug, auf den man
 * schaut oder in dem man sitzt.
 */
@SideOnly(Side.CLIENT)
public class TrainGradeClient {

    private static final String PERMILLE = " \u2030";

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        if (!Milchmann77ConfigHandler.irGradeInfo) {
            return;
        }
        try {
            ItemStack stack = event.getItemStack();
            if (stack.isEmpty() || !Odometer.ROLLING_STOCK.equals(stack.getItem().getRegistryName())) {
                return;
            }
            ItemRollingStock.Data data = new ItemRollingStock.Data(new cam72cam.mod.item.ItemStack(stack));
            EntityRollingStockDefinition def = data.def;
            if (!(def instanceof LocomotiveDefinition) || data.gauge == null) {
                return;
            }
            TrainGrade.Result r = TrainGrade.alone((LocomotiveDefinition) def, data.gauge);
            if (r == null || r.drives == 0) {
                return;
            }
            event.getToolTip().add(TextFormatting.GRAY + I18n.format("milifi.grade.tooltip",
                    value(r.start), speed(r.topSpeed), value(r.top)));
            if (r.cog) {
                event.getToolTip().add(TextFormatting.GRAY + I18n.format("milifi.grade.tooltip.cog"));
            }
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Tooltip Steigung", e);
        }
    }

    /**
     * Die Zeile fuer das Gleisbogenmessgeraet: der Zug, auf den man schaut, sonst der, in dem man sitzt; null
     * ohne (oder ausgeschaltet).
     */
    @Nullable
    public static String hudLine() {
        if (!Milchmann77ConfigHandler.irGradeInfo) {
            return null;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            RayTraceResult over = mc.objectMouseOver;
            EntityCoupleableRollingStock stock = null;
            if (over != null && over.entityHit != null && mc.world != null) {
                stock = stock(cam72cam.mod.world.World.get(mc.world).getEntity(over.entityHit));
            }
            if (stock == null) {
                Player player = MinecraftClient.getPlayer();
                stock = player == null ? null : stock(player.getRiding());
            }
            return stock == null ? null : line(TrainGrade.train(stock));
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Gleisbogenmessgeraet (Zug)", e);
            return null;
        }
    }

    @Nullable
    private static EntityCoupleableRollingStock stock(@Nullable Entity entity) {
        return entity == null ? null : entity.as(EntityCoupleableRollingStock.class);
    }

    /**
     * "Zug 850 t: anfahren bis 12 Promille, bei 120 km/h bis 4,5 Promille" - zu schwer: "nur im Gefaelle"; ohne Lok
     * nur die Masse.
     */
    static String line(TrainGrade.Result r) {
        String tons = tons(r.mass);
        if (r.drives == 0) {
            return TextFormatting.LIGHT_PURPLE + I18n.format("item.track_gauge.hud.train_unpowered", tons);
        }
        return TextFormatting.LIGHT_PURPLE + I18n.format("item.track_gauge.hud.train", tons, value(r.start),
                speed(r.topSpeed), value(r.top));
    }

    /** "bis 12 Promille"; schafft er nicht einmal die Ebene: "nur im Gefaelle". */
    static String value(double sine) {
        return sine > 0 ? I18n.format("milifi.grade.upto", permille(sine)) : I18n.format("milifi.grade.downhill");
    }

    /** Steigung in Promille, abgerundet ("bis"): unter 10 mit einer Nachkommastelle, sonst ganz. */
    static String permille(double sine) {
        double p = TrainGrade.permille(sine);
        if (Double.isNaN(p)) {
            return "?";
        }
        if (Double.isInfinite(p)) {
            return "\u221e" + PERMILLE;
        }
        if (p <= 0) {
            return "0" + PERMILLE;
        }
        return (p < 10 ? GaugeNumbers.decimal(Math.floor(p * 10) / 10, 1) : GaugeNumbers.decimal(Math.floor(p), 0))
                + PERMILLE;
    }

    /** Masse in Tonnen: unter 10 t mit einer Nachkommastelle. */
    static String tons(double kg) {
        double t = kg / 1000;
        return t < 10 ? GaugeNumbers.decimal(Math.round(t * 10) / 10.0, 1) : GaugeNumbers.decimal(Math.round(t), 0);
    }

    /** Hoechstgeschwindigkeit in der Tacho-Einheit von Immersive Railroading, gerundet. */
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
                return GaugeNumbers.decimal(Math.round(metersPerSecond * TrainGrade.MPH), 0) + " "
                        + unit.toUnitString();
            case ms:
                return GaugeNumbers.decimal(Math.round(metersPerSecond * 10) / 10.0, 1) + " " + unit.toUnitString();
            case kmh:
            default:
                return GaugeNumbers.decimal(Math.round(metersPerSecond * 3.6), 0) + " " + unit.toUnitString();
        }
    }
}
