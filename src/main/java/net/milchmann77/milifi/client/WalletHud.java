package net.milchmann77.milifi.client;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.item.ItemWaterWand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Ueber der XP-Leiste: wie viel Geld man gerade ausgeworfen (rot, "-12,50 EUR")
 * und aufgesammelt hat (gruen, "+3,00 EUR"). Die Betraege schickt der Server
 * (WalletNetwork.Money aus WalletEvents); was kurz nacheinander kommt, wird
 * zusammengezaehlt. Nach SHOW_MS verblasst die Zahl in FADE_MS.
 *
 * Haelt man den Wasserstab, steht dessen Anzeige an dieser Stelle - dann eine
 * Zeile hoeher.
 */
@SideOnly(Side.CLIENT)
public class WalletHud {

    static final int RED = 0xFF5555;
    static final int GREEN = 0x55FF55;

    /** Abstand vom unteren Bildrand - ueber dem Namen des gehaltenen Gegenstands. */
    static final int OFFSET_Y = 71;
    /** So viel hoeher, wenn die Anzeige des Wasserstabs da steht. */
    static final int ABOVE_WAND = 11;
    /** Abstand zwischen rot und gruen, wenn beide zu sehen sind. */
    static final int GAP = 12;

    static final long SHOW_MS = 3000L;
    static final long FADE_MS = 1000L;

    private static long lost;
    private static long lostAt;
    private static long gained;
    private static long gainedAt;

    /** Vom Server: cents ausgeworfen (gained = false) oder aufgesammelt. */
    public static void add(long cents, boolean gain) {
        if (cents <= 0L) {
            return;
        }
        long now = System.currentTimeMillis();
        if (gain) {
            gained = visible(gainedAt, now) ? sum(gained, cents) : cents;
            gainedAt = now;
        } else {
            lost = visible(lostAt, now) ? sum(lost, cents) : cents;
            lostAt = now;
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR || !Milchmann77ConfigHandler.walletMoneyHud) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.gameSettings.hideGUI) {
            return;
        }
        long now = System.currentTimeMillis();
        int redAlpha = alpha(lostAt, now);
        int greenAlpha = alpha(gainedAt, now);
        if (redAlpha == 0 && greenAlpha == 0) {
            return;
        }
        FontRenderer font = mc.fontRenderer;
        String red = redAlpha == 0 ? "" : "-" + WalletText.amount(lost);
        String green = greenAlpha == 0 ? "" : "+" + WalletText.amount(gained);
        int redWidth = red.isEmpty() ? 0 : font.getStringWidth(red);
        int greenWidth = green.isEmpty() ? 0 : font.getStringWidth(green);
        int width = redWidth + greenWidth + (redWidth > 0 && greenWidth > 0 ? GAP : 0);
        int x = event.getResolution().getScaledWidth() / 2 - width / 2;
        int y = event.getResolution().getScaledHeight() - OFFSET_Y - (holdsWand(player) ? ABOVE_WAND : 0);

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        if (redWidth > 0) {
            font.drawStringWithShadow(red, x, y, redAlpha << 24 | RED);
            x += redWidth + GAP;
        }
        if (greenWidth > 0) {
            font.drawStringWithShadow(green, x, y, greenAlpha << 24 | GREEN);
        }
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static boolean visible(long at, long now) {
        return at > 0L && now - at < SHOW_MS + FADE_MS;
    }

    /**
     * Deckkraft 0..255 - 0 heisst "nicht zeichnen". Unter 8 wird nicht mehr
     * gezeichnet: der FontRenderer nimmt eine Farbe ohne Alpha-Bits als deckend.
     */
    static int alpha(long at, long now) {
        if (!visible(at, now)) {
            return 0;
        }
        long age = now - at;
        if (age <= SHOW_MS) {
            return 255;
        }
        int a = (int) (255L * (SHOW_MS + FADE_MS - age) / FADE_MS);
        return a < 8 ? 0 : Math.min(a, 255);
    }

    private static long sum(long a, long b) {
        long s = a + b;
        return s < 0L ? Long.MAX_VALUE : s;
    }

    private static boolean holdsWand(EntityPlayer player) {
        ItemStack main = player.getHeldItemMainhand();
        ItemStack off = player.getHeldItemOffhand();
        return !main.isEmpty() && main.getItem() instanceof ItemWaterWand
                || !off.isEmpty() && off.getItem() instanceof ItemWaterWand;
    }
}
