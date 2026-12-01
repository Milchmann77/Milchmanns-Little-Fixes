package net.milchmann77.milifi.client;

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import net.milchmann77.milifi.init.MilifiItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.CooldownTracker;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Wie lange ein Ender-Werkzeug noch abkuehlt, in Sekunden.
 *
 * Minecraft zeigt die Abklingzeit nur als weissen Schleier ueber dem Bild. Hier
 * steht sie zusaetzlich als Zahl in der Ecke des Platzes in der Hotbar (wie die
 * Stueckzahl eines Stapels) und mit einer Nachkommastelle im Tooltip.
 *
 * Die Restzeit steht nicht offen im CooldownTracker - nur der Anteil, der noch
 * fehlt. Deshalb wird sie per Reflection gelesen (MCP- und SRG-Namen). Klappt
 * das nicht, rechnet die Anzeige mit dem Anteil und der Abklingzeit aus der
 * Config.
 */
@SideOnly(Side.CLIENT)
public class EnderCooldownHud {

    private static Field cooldownsField;
    private static Field ticksField;
    private static Field expireField;
    private static boolean reflectionTried;
    private static boolean reflectionWorks;

    // ------------------------------------------------------------------
    // Hotbar
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || player.isSpectator()) {
            return;
        }
        ScaledResolution res = event.getResolution();
        int center = res.getScaledWidth() / 2;
        int y = res.getScaledHeight() - 19;
        FontRenderer font = mc.fontRenderer;

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.disableBlend();
        for (int slot = 0; slot < 9; slot++) {
            draw(font, player, player.inventory.mainInventory.get(slot), center - 90 + slot * 20 + 2, y,
                    event.getPartialTicks());
        }
        ItemStack offhand = player.getHeldItemOffhand();
        if (!offhand.isEmpty()) {
            int x = player.getPrimaryHand() == EnumHandSide.RIGHT ? center - 91 - 26 : center + 91 + 10;
            draw(font, player, offhand, x, y, event.getPartialTicks());
        }
        GlStateManager.enableDepth();
    }

    private static void draw(FontRenderer font, EntityPlayer player, ItemStack stack, int x, int y, float partial) {
        if (stack.isEmpty() || !isEnderTool(stack.getItem())) {
            return;
        }
        float ticks = remainingTicks(player, stack.getItem(), partial);
        if (ticks <= 0) {
            return;
        }
        String text = String.valueOf((int) Math.ceil(ticks / 20.0F));
        font.drawStringWithShadow(text, x + 17 - font.getStringWidth(text), y + 9, 0x55FFFF);
    }

    // ------------------------------------------------------------------
    // Tooltip
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        EntityPlayer player = event.getEntityPlayer();
        if (stack.isEmpty() || player == null || !isEnderTool(stack.getItem())) {
            return;
        }
        float ticks = remainingTicks(player, stack.getItem(), Minecraft.getMinecraft().getRenderPartialTicks());
        if (ticks <= 0) {
            event.getToolTip().add(1, TextFormatting.GREEN + I18n.format("milifi.ender.cooldown.ready"));
        } else {
            event.getToolTip().add(1, TextFormatting.AQUA + I18n.format("milifi.ender.cooldown.left",
                    String.format(locale(), "%.1f", ticks / 20.0F)));
        }
    }

    // ------------------------------------------------------------------
    // Restzeit
    // ------------------------------------------------------------------

    public static boolean isEnderTool(Item item) {
        return item == MilifiItems.enderSpade || item == MilifiItems.enderPickaxe
                || item == MilifiItems.enderAxe || item == MilifiItems.enderSword
                || item == MilifiItems.enderHoe;
    }

    /** Wie viele Ticks die Abklingzeit noch laeuft; 0, wenn das Werkzeug bereit ist. */
    static float remainingTicks(EntityPlayer player, Item item, float partial) {
        CooldownTracker tracker = player.getCooldownTracker();
        if (!tracker.hasCooldown(item)) {
            return 0.0F;
        }
        Integer exact = exactRemaining(tracker, item);
        if (exact != null) {
            return Math.max(0.0F, exact.intValue() - partial);
        }
        // Notloesung: der Anteil mal der Abklingzeit aus der Config.
        return tracker.getCooldown(item, partial)
                * net.milchmann77.milifi.Milchmann77ConfigHandler.cooldown * 20.0F;
    }

    @Nullable
    private static Integer exactRemaining(CooldownTracker tracker, Item item) {
        if (!reflection()) {
            return null;
        }
        try {
            Object cooldown = ((Map<?, ?>) cooldownsField.get(tracker)).get(item);
            if (cooldown == null) {
                return null;
            }
            return Integer.valueOf(expireField.getInt(cooldown) - ticksField.getInt(tracker));
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionWorks = false;
            return null;
        }
    }

    private static boolean reflection() {
        if (!reflectionTried) {
            reflectionTried = true;
            try {
                cooldownsField = ReflectionHelper.findField(CooldownTracker.class, "cooldowns", "field_185147_a");
                ticksField = ReflectionHelper.findField(CooldownTracker.class, "ticks", "field_185148_b");
                Class<?> type = Class.forName("net.minecraft.util.CooldownTracker$Cooldown");
                expireField = ReflectionHelper.findField(type, "expireTicks", "field_185138_b");
                reflectionWorks = true;
            } catch (ClassNotFoundException | RuntimeException e) {
                reflectionWorks = false;
            }
        }
        return reflectionWorks;
    }

    /** Das Zahlenformat der eingestellten Sprache - Komma im Deutschen. */
    static Locale locale() {
        try {
            return Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getJavaLocale();
        } catch (RuntimeException e) {
            return Locale.ROOT;
        }
    }
}
