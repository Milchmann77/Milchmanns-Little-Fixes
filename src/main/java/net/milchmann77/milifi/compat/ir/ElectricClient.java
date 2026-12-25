package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.List;

import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import cam72cam.immersiverailroading.items.ItemRollingStock;
import cam72cam.immersiverailroading.registry.EntityRollingStockDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveDefinition;
import cam72cam.mod.MinecraftClient;
import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client-Seite der elektrischen Loks (ElectricTrains): eine Zeile oben in der Mitte, solange man
 * in einer E-Lok sitzt - Strom aus dem Fahrdraht oder dem Akku, wie viel sie zieht, oder warum
 * sie keinen hat -, und im Tooltip der Lok-Items, dass milifi sie als elektrisch erkannt hat.
 */
@SideOnly(Side.CLIENT)
public class ElectricClient {

    private static final ResourceLocation ROLLING_STOCK = new ResourceLocation("immersiverailroading", "item_rolling_stock");
    private static final String LIGHTNING = "\u26a1 ";

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || mc.gameSettings.hideGUI || mc.currentScreen != null || !Milchmann77ConfigHandler.irElectric) {
                return;
            }
            Player player = MinecraftClient.getPlayer();
            Entity riding = player == null ? null : player.getRiding();
            LocomotiveDiesel loco = riding == null ? null : riding.as(LocomotiveDiesel.class);
            if (loco == null || !ElectricTrains.electric(loco)) {
                return;
            }
            String line = line(ElectricTrains.CLIENT.get(loco.getId()));
            FontRenderer font = mc.fontRenderer;
            int x = (event.getResolution().getScaledWidth() - font.getStringWidth(line)) / 2;
            font.drawStringWithShadow(line, x, 4, 0xFFFFFF);
        } catch (RuntimeException e) {
            TickGuard.fail("Anzeige elektrische Lok", e);
        }
    }

    /** Die Zeile fuer den Zustand, den der Server gemeldet hat. */
    static String line(ElectricTrains.ClientState s) {
        if (s == null) {
            return TextFormatting.GRAY + LIGHTNING + I18n.format("milifi.electric.hud.waiting");
        }
        StringBuilder sb = new StringBuilder();
        boolean battery = s.has(ElectricTrains.BATTERY);
        String charge = I18n.format("milifi.electric.hud.battery", Integer.valueOf(Math.round(s.batteryPermille / 10f)));
        if (!s.has(ElectricTrains.AVAILABLE)) {
            sb.append(TextFormatting.RED).append(LIGHTNING).append(I18n.format("milifi.electric.hud.none"));
            String reason;
            if (s.has(ElectricTrains.WIRE_SEEN) && s.has(ElectricTrains.HAS_PANTOGRAPH) && !s.has(ElectricTrains.PANTOGRAPH_UP)) {
                reason = "milifi.electric.hud.lowered";
            } else if (s.has(ElectricTrains.WIRE)) {
                reason = "milifi.electric.hud.dead_wire";
            } else if (battery) {
                reason = "milifi.electric.hud.empty_battery";
            } else {
                reason = "milifi.electric.hud.no_wire";
            }
            sb.append(TextFormatting.GRAY).append(" - ").append(I18n.format(reason));
            return sb.toString();
        }
        if (s.regen > 0) {
            String where = s.has(ElectricTrains.REGEN_WIRE) && s.has(ElectricTrains.REGEN_BATTERY) ? "both"
                    : s.has(ElectricTrains.REGEN_WIRE) ? "wire" : "battery";
            sb.append(TextFormatting.AQUA).append(LIGHTNING).append(I18n.format("milifi.electric.hud.regen",
                    thousands(s.regen), I18n.format("milifi.electric.hud.regen." + where)));
            if (battery) {
                sb.append(TextFormatting.GRAY).append(" | ").append(charge);
            }
            return sb.toString();
        }
        if (s.has(ElectricTrains.WIRE) && s.has(ElectricTrains.GRID)) {
            sb.append(TextFormatting.GREEN).append(LIGHTNING).append(I18n.format("milifi.electric.hud.wire"));
        } else {
            sb.append(s.batteryPermille < 200 ? TextFormatting.GOLD : TextFormatting.YELLOW).append(LIGHTNING)
                    .append(I18n.format("milifi.electric.hud.on_battery"));
        }
        sb.append(TextFormatting.WHITE).append(" ").append(I18n.format("milifi.electric.hud.rf", thousands(s.rf)));
        if (battery) {
            sb.append(TextFormatting.GRAY).append(" | ").append(charge);
        }
        if (s.factor < 0.99f && s.has(ElectricTrains.TURNED_ON)) {
            sb.append(TextFormatting.GOLD).append(" | ")
                    .append(I18n.format("milifi.electric.hud.power", Integer.valueOf(Math.round(s.factor * 100))));
        }
        if (!s.has(ElectricTrains.TURNED_ON)) {
            sb.append(TextFormatting.GRAY).append(" | ").append(I18n.format("milifi.electric.hud.off"));
        }
        return sb.toString();
    }

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !ROLLING_STOCK.equals(stack.getItem().getRegistryName()) || !Milchmann77ConfigHandler.irElectric) {
            return;
        }
        try {
            ItemRollingStock.Data data = new ItemRollingStock.Data(new cam72cam.mod.item.ItemStack(stack));
            EntityRollingStockDefinition def = data.def;
            if (def == null || !ElectricTrains.electric(def)) {
                return;
            }
            List<String> lines = new ArrayList<String>();
            lines.add(TextFormatting.AQUA + LIGHTNING + I18n.format("milifi.electric.tooltip.electric"));
            if (def instanceof LocomotiveDefinition && data.gauge != null) {
                int hp = ((LocomotiveDefinition) def).getHorsePower(data.gauge);
                long rf = (long) Math.ceil(ElectricTrains.ratedRf(hp, Milchmann77ConfigHandler.irElectricConsumptionPercent));
                lines.add(TextFormatting.GRAY + I18n.format("milifi.electric.tooltip.power", thousands(rf), Integer.valueOf(hp)));
            }
            event.getToolTip().addAll(Math.min(1, event.getToolTip().size()), lines);
        } catch (RuntimeException e) {
            TickGuard.fail("Tooltip elektrische Lok", e);
        }
    }

    /** 12345 -> "12.345" (de), "12 345" (no), "12,345" (sonst). */
    static String thousands(long value) {
        String separator = ",";
        try {
            String code = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
            if (code != null && code.startsWith("de")) {
                separator = ".";
            } else if (code != null && (code.startsWith("no") || code.startsWith("nb") || code.startsWith("nn"))) {
                separator = " ";
            }
        } catch (RuntimeException e) {
            // Englisch
        }
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                sb.append(separator);
            }
            sb.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + sb;
    }
}
