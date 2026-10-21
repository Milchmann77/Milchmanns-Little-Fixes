package net.milchmann77.milifi.client;

import javax.annotation.Nullable;

import net.milchmann77.milifi.entity.EntitySeat;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.registry.IRenderFactory;

/**
 * Zeichnet den Sitz - also nichts.
 *
 * Eine Entity ohne eingetragenen Renderer bringt den RenderManager zum
 * Stolpern, deshalb gibt es diesen hier.
 */
public class RenderSeat extends Render<EntitySeat> {

    public static final IRenderFactory<EntitySeat> FACTORY = new IRenderFactory<EntitySeat>() {
        @Override
        public Render<? super EntitySeat> createRenderFor(RenderManager manager) {
            return new RenderSeat(manager);
        }
    };

    public RenderSeat(RenderManager manager) {
        super(manager);
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(EntitySeat entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        // absichtlich leer
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntitySeat entity) {
        return null;
    }
}
