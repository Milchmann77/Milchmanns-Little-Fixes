package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Was die Maschinenfenster gemeinsam zeichnen: Fluessigkeit in einem Tank
 * (gekachelt aus ihrer stillen Textur, in ihrer Farbe, von unten gefuellt) und
 * Zahlen wie "2,19 Mio." oder "1.930".
 */
@SideOnly(Side.CLIENT)
public final class MachineGuiDraw {

    private MachineGuiDraw() {
    }

    /** Eine Fluessigkeit von unten in das Rechteck, so hoch wie amount / capacity. */
    public static void fluid(int x, int y, int width, int height, @Nullable FluidStack fluid, int capacity) {
        if (fluid == null || fluid.getFluid() == null || fluid.amount <= 0 || capacity <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        TextureAtlasSprite sprite = null;
        if (fluid.getFluid().getStill(fluid) != null) {
            sprite = mc.getTextureMapBlocks().getAtlasSprite(fluid.getFluid().getStill(fluid).toString());
        }
        sprite(x, y, width, height, sprite, fluid.getFluid().getColor(fluid), fluid.amount, capacity);
    }

    /**
     * Ein Inhalt von unten in das Rechteck, so hoch wie amount / capacity,
     * gekachelt aus dieser Textur des Block-Atlas in dieser Farbe (RGB) - auch
     * fuer die Gase von Mekanism (MekanismGasClient).
     */
    public static void sprite(int x, int y, int width, int height, @Nullable TextureAtlasSprite texture, int color,
                              int amount, int capacity) {
        if (amount <= 0 || capacity <= 0) {
            return;
        }
        int filled = Math.max(1, Math.min(height, (int) ((long) amount * height / capacity)));
        Minecraft mc = Minecraft.getMinecraft();
        TextureAtlasSprite sprite = texture != null ? texture : mc.getTextureMapBlocks().getMissingSprite();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableBlend();
        GlStateManager.color(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F,
                1.0F);
        int top = y + height - filled;
        for (int dy = 0; dy < filled; dy += 16) {
            int h = Math.min(16, filled - dy);
            for (int dx = 0; dx < width; dx += 16) {
                int w = Math.min(16, width - dx);
                tile(x + dx, y + height - dy - h, w, h, sprite);
            }
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableBlend();
    }

    /** Ein Stueck der Textur, unten buendig - damit beim Fuellen nichts springt. */
    private static void tile(int x, int y, int w, int h, TextureAtlasSprite sprite) {
        double u0 = sprite.getMinU();
        double u1 = sprite.getInterpolatedU(w);
        double v0 = sprite.getInterpolatedV(16 - h);
        double v1 = sprite.getMaxV();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x, y + h, 0).tex(u0, v1).endVertex();
        buffer.pos(x + w, y + h, 0).tex(u1, v1).endVertex();
        buffer.pos(x + w, y, 0).tex(u1, v0).endVertex();
        buffer.pos(x, y, 0).tex(u0, v0).endVertex();
        tessellator.draw();
    }

    /** "512", "1.930", "2,19 Mio.", "4,1 Mrd." - drei geltende Stellen ab einer Million. */
    public static String number(double value) {
        if (Double.isInfinite(value) || Double.isNaN(value)) {
            return "\u221e";
        }
        double v = Math.abs(value);
        if (v < 1.0e6) {
            return v < 10.0D && v != Math.floor(v) ? String.format("%.2f", value) : String.format("%,.0f", value);
        }
        String[] keys = {"milifi.nuclear.million", "milifi.nuclear.billion", "milifi.nuclear.trillion"};
        double scaled = value / 1.0e6;
        int unit = 0;
        while (Math.abs(scaled) >= 1000.0D && unit < keys.length - 1) {
            scaled /= 1000.0D;
            unit++;
        }
        if (Math.abs(scaled) >= 1000.0D) {
            return String.format("%.2e", value);
        }
        int decimals = Math.abs(scaled) >= 100.0D ? 0 : Math.abs(scaled) >= 10.0D ? 1 : 2;
        return net.minecraft.client.resources.I18n.format(keys[unit], String.format("%." + decimals + "f", scaled));
    }

    /** "56,6 s", "6,8 min", "2,1 h" */
    public static String duration(double ticks) {
        double seconds = ticks / 20.0D;
        if (seconds < 60.0D) {
            return String.format("%.1f s", seconds);
        }
        if (seconds < 3600.0D) {
            return String.format("%.1f min", seconds / 60.0D);
        }
        return String.format("%.1f h", seconds / 3600.0D);
    }
}
