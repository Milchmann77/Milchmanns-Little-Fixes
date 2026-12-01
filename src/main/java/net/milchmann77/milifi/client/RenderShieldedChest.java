package net.milchmann77.milifi.client;

import org.lwjgl.opengl.GL11;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.chest.BlockShieldedChest;
import net.milchmann77.milifi.chest.ChestType;
import net.milchmann77.milifi.chest.TileEntityShieldedChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Zeichnet die Blei- und Wolframtruhe mit Minecrafts Truhenmodell und eigener
 * Textur (textures/entity/<art>_chest.png) - samt Deckel, der beim Oeffnen
 * aufgeht, und Abbau-Rissen. Wie Minecrafts TileEntityChestRenderer fuer eine
 * einfache Truhe.
 */
@SideOnly(Side.CLIENT)
public class RenderShieldedChest extends TileEntitySpecialRenderer<TileEntityShieldedChest> {

    private final ModelChest model = new ModelChest();
    private final ResourceLocation[] textures = new ResourceLocation[ChestType.values().length];

    public RenderShieldedChest() {
        for (ChestType type : ChestType.values()) {
            textures[type.ordinal()] = new ResourceLocation(Milchmann77Constants.MODID,
                    "textures/entity/" + type.id + ".png");
        }
    }

    @Override
    public void render(TileEntityShieldedChest te, double x, double y, double z, float partialTicks, int destroyStage,
            float alpha) {
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(true);

        EnumFacing facing = EnumFacing.SOUTH;
        if (te.hasWorld()) {
            IBlockState state = te.getWorld().getBlockState(te.getPos());
            if (state.getBlock() instanceof BlockShieldedChest) {
                facing = state.getValue(BlockShieldedChest.FACING);
            }
        }

        if (destroyStage >= 0) {
            bindTexture(DESTROY_STAGES[destroyStage]);
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.scale(4.0F, 4.0F, 1.0F);
            GlStateManager.translate(0.0625F, 0.0625F, 0.0625F);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        } else {
            bindTexture(textures[te.type().ordinal()]);
        }

        GlStateManager.pushMatrix();
        GlStateManager.enableRescaleNormal();
        if (destroyStage < 0) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
        }
        GlStateManager.translate((float) x, (float) y + 1.0F, (float) z + 1.0F);
        GlStateManager.scale(1.0F, -1.0F, -1.0F);
        GlStateManager.translate(0.5F, 0.5F, 0.5F);
        GlStateManager.rotate(angle(facing), 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);

        float lid = te.prevLidAngle + (te.lidAngle - te.prevLidAngle) * partialTicks;
        lid = 1.0F - lid;
        lid = 1.0F - lid * lid * lid;
        model.chestLid.rotateAngleX = -(lid * ((float) Math.PI / 2F));
        model.renderAll();

        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        if (destroyStage >= 0) {
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        }
    }

    /** Wie bei Minecrafts Truhe: Norden 180, Sueden 0, Westen 90, Osten -90 Grad. */
    private static float angle(EnumFacing facing) {
        switch (facing) {
            case NORTH:
                return 180.0F;
            case WEST:
                return 90.0F;
            case EAST:
                return -90.0F;
            default:
                return 0.0F;
        }
    }
}
