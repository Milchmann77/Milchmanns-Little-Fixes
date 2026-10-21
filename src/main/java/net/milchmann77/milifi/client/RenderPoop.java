package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.entity.EntityPoop;
import net.milchmann77.milifi.init.MilifiItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.registry.IRenderFactory;

/**
 * Zeichnet das Haeufchen flach auf den Boden.
 *
 * Kein eigenes Modell: es wird schlicht das Item liegend gerendert, leicht
 * verkleinert und zufaellig gedreht. Das sieht ordentlich aus und spart eine
 * weitere Modelldatei.
 */
public class RenderPoop extends Render<EntityPoop> {

    public static final IRenderFactory<EntityPoop> FACTORY = new IRenderFactory<EntityPoop>() {
        @Override
        public Render<? super EntityPoop> createRenderFor(RenderManager manager) {
            return new RenderPoop(manager);
        }
    };

    public RenderPoop(RenderManager manager) {
        super(manager);
        this.shadowSize = 0.15F;
    }

    @Override
    public void doRender(EntityPoop entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + 0.04D, z);
        GlStateManager.rotate(entity.getSpin(), 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);   // hinlegen
        GlStateManager.scale(0.55F, 0.55F, 0.55F);
        GlStateManager.enableRescaleNormal();

        Minecraft.getMinecraft().getRenderItem().renderItem(
                new ItemStack(MilifiItems.poop),
                ItemCameraTransforms.TransformType.GROUND);

        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();

        super.doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityPoop entity) {
        return TextureMap.LOCATION_BLOCKS_TEXTURE;
    }
}
