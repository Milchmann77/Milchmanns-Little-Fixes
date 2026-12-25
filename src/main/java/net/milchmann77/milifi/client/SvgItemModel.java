package net.milchmann77.milifi.client;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.google.common.collect.ImmutableList;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.pipeline.IVertexConsumer;
import net.minecraftforge.client.model.pipeline.TRSRTransformer;
import net.minecraftforge.client.model.pipeline.UnpackedBakedQuad;
import net.minecraftforge.common.model.TRSRTransformation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Flache Items aus einer SVG: Forge baut ihre Raender (ein Sechzehntel Block dick) aus den Pixeln der Textur, Stufe fuer
 * Stufe. Zeichnet die Grafikkarte die Vorderseite aus den Formen ({@link SvgVectors}), saehe man diese Stufen neben der
 * glatten Kante - darum folgen die Raender hier dem Umriss der SVG ({@link SvgVectorData#outline}).
 * <p>
 * Haken: am Anfang von ItemLayerModel.getQuadsForSprite (core/SvgVectorTransformer); auch FoamFix fragt dort.
 */
@SideOnly(Side.CLIENT)
public final class SvgItemModel {

    /** Vorder- und Rueckseite wie bei Forge. */
    private static final float FRONT = 7.5F / 16.0F;
    private static final float BACK = 8.5F / 16.0F;
    /** So weit innerhalb der Kante (in Texturbreiten) nimmt der Rand seine Farbe. */
    private static final double INSIDE = 1.0 / 128.0;
    /** Mehr Ecken waeren zu viel fuer ein Item; dann baut Forge es aus Pixeln. */
    private static final int MAX_SIDES = 3000;

    private SvgItemModel() {
    }

    /** Die Flaechen des Items oder null: Dieser Sprite ist keine SVG, Forge baut ihn wie immer. */
    @Nullable
    public static ImmutableList<BakedQuad> quads(int tint, TextureAtlasSprite sprite, VertexFormat format,
            Optional<TRSRTransformation> transform) {
        SvgVectorData shapes = SvgVectors.shapes(sprite);
        if (shapes == null) {
            return null;
        }
        int sides = 0;
        double area = 0.0;
        for (double[] loop : shapes.outline) {
            sides += loop.length / 2;
            area += area(loop);
        }
        if (sides == 0 || sides > MAX_SIDES) {
            return null;
        }
        ImmutableList.Builder<BakedQuad> out = ImmutableList.builder();
        for (double[] loop : shapes.outline) {
            int n = loop.length;
            for (int i = 0, j = n - 2; i < n; j = i, i += 2) {
                // so herum, dass das Innere links liegt (y nach oben) - dann zeigt die Flaeche nach aussen
                int from = area < 0.0 ? j : i;
                int to = area < 0.0 ? i : j;
                out.add(side(tint, sprite, format, transform, loop[from], loop[from + 1], loop[to], loop[to + 1]));
            }
        }
        float u0 = sprite.getMinU();
        float u1 = sprite.getMaxU();
        float v0 = sprite.getMinV();
        float v1 = sprite.getMaxV();
        out.add(quad(tint, sprite, format, transform, EnumFacing.NORTH, 0, 0, -1, new float[][] {
                {0, 0, FRONT, u0, v1}, {0, 1, FRONT, u0, v0}, {1, 1, FRONT, u1, v0}, {1, 0, FRONT, u1, v1}}));
        out.add(quad(tint, sprite, format, transform, EnumFacing.SOUTH, 0, 0, 1, new float[][] {
                {0, 0, BACK, u0, v1}, {1, 0, BACK, u1, v1}, {1, 1, BACK, u1, v0}, {0, 1, BACK, u0, v0}}));
        return out.build();
    }

    /** Flaeche mit Vorzeichen, y nach unten. */
    static double area(double[] loop) {
        double sum = 0.0;
        for (int i = 0, j = loop.length - 2; i < loop.length; j = i, i += 2) {
            sum += loop[j] * loop[i + 1] - loop[i] * loop[j + 1];
        }
        return sum / 2.0;
    }

    /** Der Rand von (x1, y1) bis (x2, y2) in der Textur (y nach unten). */
    private static BakedQuad side(int tint, TextureAtlasSprite sprite, VertexFormat format,
            Optional<TRSRTransformation> transform, double x1, double y1, double x2, double y2) {
        double length = Math.max(1.0E-9, Math.hypot(x2 - x1, y2 - y1));
        // nach aussen, y nach oben: rechts von der Laufrichtung
        double nx = -(y2 - y1) / length;
        double ny = -(x2 - x1) / length;
        float u1 = u(sprite, x1 - nx * INSIDE);
        float v1 = v(sprite, y1 + ny * INSIDE);
        float u2 = u(sprite, x2 - nx * INSIDE);
        float v2 = v(sprite, y2 + ny * INSIDE);
        float ax = (float) x1;
        float ay = (float) (1.0 - y1);
        float bx = (float) x2;
        float by = (float) (1.0 - y2);
        return quad(tint, sprite, format, transform, EnumFacing.getFacingFromVector((float) nx, (float) ny, 0.0F),
                (float) nx, (float) ny, 0.0F, new float[][] {{ax, ay, FRONT, u1, v1}, {bx, by, FRONT, u2, v2},
                        {bx, by, BACK, u2, v2}, {ax, ay, BACK, u1, v1}});
    }

    private static float u(TextureAtlasSprite sprite, double x) {
        return sprite.getInterpolatedU(Math.max(0.002, Math.min(0.998, x)) * 16.0);
    }

    private static float v(TextureAtlasSprite sprite, double y) {
        return sprite.getInterpolatedV(Math.max(0.002, Math.min(0.998, y)) * 16.0);
    }

    private static BakedQuad quad(int tint, TextureAtlasSprite sprite, VertexFormat format,
            Optional<TRSRTransformation> transform, EnumFacing side, float nx, float ny, float nz,
            float[][] corners) {
        UnpackedBakedQuad.Builder builder = new UnpackedBakedQuad.Builder(format);
        builder.setQuadTint(tint);
        builder.setQuadOrientation(side);
        builder.setTexture(sprite);
        IVertexConsumer consumer = transform.isPresent() && !transform.get().isIdentity()
                ? new TRSRTransformer(builder, transform.get()) : builder;
        for (float[] c : corners) {
            for (int e = 0; e < format.getElementCount(); e++) {
                VertexFormatElement element = format.getElement(e);
                switch (element.getUsage()) {
                    case POSITION:
                        consumer.put(e, c[0], c[1], c[2], 1.0F);
                        break;
                    case COLOR:
                        consumer.put(e, 1.0F, 1.0F, 1.0F, 1.0F);
                        break;
                    case NORMAL:
                        consumer.put(e, nx, ny, nz, 0.0F);
                        break;
                    case UV:
                        if (element.getIndex() == 0) {
                            consumer.put(e, c[3], c[4], 0.0F, 1.0F);
                        } else {
                            consumer.put(e);
                        }
                        break;
                    default:
                        consumer.put(e);
                        break;
                }
            }
        }
        return builder.build();
    }

    /** Fuer Tests: wie viele Raender dieser Umriss ergibt. */
    static int sides(List<double[]> outline) {
        int n = 0;
        for (double[] loop : outline) {
            n += loop.length / 2;
        }
        return n;
    }
}
