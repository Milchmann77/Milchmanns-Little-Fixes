package net.milchmann77.milifi.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.waystones.WaystoneTargets;
import net.milchmann77.milifi.compat.waystones.WaystoneTargets.Target;
import net.milchmann77.milifi.init.MilifiItems;
import net.milchmann77.milifi.item.ItemTrackGauge;
import net.milchmann77.milifi.item.ItemWaystoneCompass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.IItemPropertyGetter;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Der Waystone-Kompass auf dem Client: die Nadel (NEEDLE, Eigenschaft milifi:angle, 32 Modelle
 * waystone_compass_00 bis _31, 00 = geradeaus, im Uhrzeigersinn), der Tooltip und die Zeile
 * unter dem Fadenkreuz ("Rastatt - 4,2 km"), solange er in einer Hand ist
 * (waystoneCompassHud). Haelt man zugleich das Gleisbogenmessgeraet, steht die Zeile ueber dem
 * Fadenkreuz.
 *
 * Das Ziel kommt vom Server im NBT (WaystoneTargets.read); gezeigt wird nur eins aus der
 * Dimension, in der man ist - sonst dreht sich die Nadel wie ein Kompass im Nether. Im Modus
 * "nicht aktiviert" (WaystoneTargets.mode) steht das hinter der Zeile, der Tooltip nennt den Modus.
 */
@SideOnly(Side.CLIENT)
public final class WaystoneCompassClient {

    /** Abstand der Zeile unter der Bildmitte (wie beim Gleisbogenmessgeraet). */
    static final int OFFSET_Y = 14;

    /**
     * Die Nadel als Bruchteil einer Umdrehung im Uhrzeigersinn, 0 = geradeaus - gerechnet wie
     * beim Kompass von Minecraft, in der Hand des Spielers samt Nachschwingen. Im Rahmen zaehlt
     * die Richtung des Rahmens; auf dem Boden liegt sie still.
     */
    public static final IItemPropertyGetter NEEDLE = new IItemPropertyGetter() {
        private double rotation;
        private double rota;
        private long lastUpdateTick;

        @Override
        public float apply(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase entity) {
            Entity holder = entity != null ? entity : stack.getItemFrame();
            if (holder == null) {
                return 0.0F;
            }
            if (world == null) {
                world = holder.world;
            }
            Target target = WaystoneTargets.read(stack);
            double wanted;
            if (target != null && world != null && target.dim == world.provider.getDimension()) {
                double dx = target.x + 0.5D - holder.posX;
                double dz = target.z + 0.5D - holder.posZ;
                if (dx * dx + dz * dz < 1.0D) {
                    wanted = Math.random();
                } else {
                    double yaw = entity != null ? entity.rotationYaw : frameYaw((EntityItemFrame) holder);
                    wanted = angle(yaw, dx, dz);
                }
            } else {
                wanted = Math.random();
            }
            if (entity != null && world != null && entity == Minecraft.getMinecraft().player) {
                wanted = wobble(world, wanted);
            }
            return MathHelper.positiveModulo((float) wanted, 1.0F);
        }

        private double wobble(World world, double wanted) {
            if (world.getTotalWorldTime() != lastUpdateTick) {
                lastUpdateTick = world.getTotalWorldTime();
                double delta = MathHelper.positiveModulo(wanted - rotation + 0.5D, 1.0D) - 0.5D;
                rota += delta * 0.1D;
                rota *= 0.8D;
                rotation = MathHelper.positiveModulo(rotation + rota, 1.0D);
            }
            return rotation;
        }
    };

    /**
     * Richtung zum Ziel fuer jemanden, der nach yaw (Grad) schaut, als Bruchteil einer Umdrehung:
     * 0 = geradeaus, 0.25 = rechts, 0.5 = hinten, 0.75 = links.
     */
    static double angle(double yaw, double dx, double dz) {
        double look = MathHelper.positiveModulo(yaw / 360.0D, 1.0D);
        double toTarget = Math.atan2(dz, dx) / (Math.PI * 2.0D);
        return MathHelper.positiveModulo(0.5D - (look - 0.25D - toTarget), 1.0D);
    }

    /** Wohin ein Rahmen schaut - wie beim Kompass von Minecraft. */
    static double frameYaw(EntityItemFrame frame) {
        if (frame.facingDirection == null) {
            return 0.0D;
        }
        return MathHelper.wrapDegrees(180 + frame.facingDirection.getHorizontalIndex() * 90);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR || !Milchmann77ConfigHandler.waystoneCompassHud) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null || mc.gameSettings.hideGUI) {
            return;
        }
        ItemStack stack = held(player);
        if (stack.isEmpty()) {
            return;
        }
        String line = hudLine(WaystoneTargets.read(stack), WaystoneTargets.mode(stack), player.posX, player.posZ,
                mc.world.provider.getDimension());
        FontRenderer font = mc.fontRenderer;
        int width = font.getStringWidth(line);
        int x = event.getResolution().getScaledWidth() / 2 - width / 2;
        int y = event.getResolution().getScaledHeight() / 2 + OFFSET_Y;
        if (MilifiItems.hasTrackGauge() && ItemTrackGauge.isActive(player)) {
            y = event.getResolution().getScaledHeight() / 2 - OFFSET_Y - font.FONT_HEIGHT;
        }
        Gui.drawRect(x - 3, y - 3, x + width + 3, y + font.FONT_HEIGHT + 1, 0x70000000);
        font.drawStringWithShadow(line, x, y, 0xFFFFFF);
    }

    /** Der Kompass in einer Hand, sonst leer. */
    static ItemStack held(EntityPlayer player) {
        ItemStack main = player.getHeldItemMainhand();
        if (!main.isEmpty() && main.getItem() instanceof ItemWaystoneCompass) {
            return main;
        }
        ItemStack off = player.getHeldItemOffhand();
        if (!off.isEmpty() && off.getItem() instanceof ItemWaystoneCompass) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    /**
     * "Rastatt - 4,2 km", im Modus "nicht aktiviert" "Rastatt - 4,2 km (nicht aktiviert)"; ohne Ziel
     * "Kein Wegstein bekannt" bzw. "Kein nicht aktivierter Wegstein bekannt".
     */
    static String hudLine(@Nullable Target target, byte mode, double px, double pz, int dim) {
        boolean notActivated = mode == WaystoneTargets.NOT_ACTIVATED;
        if (target == null || target.dim != dim) {
            return TextFormatting.GRAY + I18n.format(none(mode));
        }
        return I18n.format(notActivated ? "item.waystone_compass.hud.not_activated" : "item.waystone_compass.hud",
                name(target), distance(Math.sqrt(target.dist2(px, pz)), GaugeNumbers.comma()));
    }

    /** Sprachschluessel, wenn es kein Ziel gibt. */
    static String none(byte mode) {
        return mode == WaystoneTargets.NOT_ACTIVATED ? "item.waystone_compass.tooltip.none_not_activated"
                : "item.waystone_compass.tooltip.none";
    }

    /** Die Zeilen im Tooltip. */
    public static void tooltip(ItemStack stack, List<String> tooltip) {
        tooltip.add(TextFormatting.GRAY + I18n.format("item.waystone_compass.tooltip.use"));
        byte mode = WaystoneTargets.mode(stack);
        tooltip.add(TextFormatting.GRAY + I18n.format("item.waystone_compass.tooltip.mode",
                TextFormatting.WHITE + I18n.format(ItemWaystoneCompass.modeKey(mode)) + TextFormatting.GRAY));
        tooltip.add(TextFormatting.DARK_GRAY + I18n.format("item.waystone_compass.tooltip.switch"));
        Minecraft mc = Minecraft.getMinecraft();
        Target target = WaystoneTargets.read(stack);
        if (mc.player == null || mc.world == null || target == null || target.dim != mc.world.provider.getDimension()) {
            tooltip.add(TextFormatting.GRAY + I18n.format(none(mode)));
            return;
        }
        tooltip.add(TextFormatting.GRAY + I18n.format("item.waystone_compass.tooltip.target", name(target)));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.waystone_compass.tooltip.distance",
                distance(Math.sqrt(target.dist2(mc.player.posX, mc.player.posZ)), GaugeNumbers.comma())));
        if (target.kind == WaystoneTargets.TOWN) {
            tooltip.add(TextFormatting.DARK_GRAY + I18n.format("item.waystone_compass.tooltip.town"));
        } else if (target.kind == WaystoneTargets.VILLAGE) {
            tooltip.add(TextFormatting.DARK_GRAY + I18n.format("item.waystone_compass.tooltip.village"));
        }
    }

    /** Der Name des Ziels: Waystone- oder Ortsname, ein Dorf ohne Namen heisst "Dorf". */
    static String name(Target target) {
        if (!target.name.isEmpty()) {
            return target.name;
        }
        if (target.kind == WaystoneTargets.VILLAGE) {
            return I18n.format("item.waystone_compass.village");
        }
        return I18n.format("tile.waystones:waystone.name");
    }

    /**
     * Eine Entfernung: unter 1 km in Metern ("850 m"), bis 100 km mit einer Nachkommastelle
     * ("4,2 km"), darueber in ganzen Kilometern mit Tausenderpunkt ("12.345 km") - Komma und
     * Punkt nach der Spielsprache.
     */
    static String distance(double meters, boolean comma) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(comma ? Locale.GERMAN : Locale.ENGLISH);
        long rounded = Math.round(meters);
        if (rounded < 1000) {
            return rounded + " m";
        }
        double tenths = Math.round(meters / 100.0D) / 10.0D;
        if (tenths < 100.0D) {
            return new DecimalFormat("0.0", symbols).format(tenths) + " km";
        }
        return new DecimalFormat("#,##0", symbols).format(Math.round(meters / 1000.0D)) + " km";
    }
}
