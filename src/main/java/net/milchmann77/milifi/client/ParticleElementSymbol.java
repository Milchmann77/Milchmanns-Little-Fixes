package net.milchmann77.milifi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Das Elementsymbol von etwas Radioaktivem ("U", "Th" ...) - einem Erz, einem
 * Gegenstand am Boden, einem Block, einer Kiste, einer Entity -, das als
 * kleiner gruener Schriftzug von dort zum Spieler schwebt, zusammen mit den
 * Funken des Geigerzaehlers (GeigerClient).
 *
 * Fliegt durch Bloecke hindurch, ist aber nur zu sehen, wo Luft ist - wie die
 * Funken. Blendet am Anfang ein und vor dem Ende aus, leuchtet im Dunkeln und
 * schaut immer zur Kamera.
 *
 * Schicht 3: Minecraft ruft renderParticle dann einzeln und ohne vorbereiteten
 * Puffer auf (renderLitParticles) - so kann der Schriftzug mit dem FontRenderer
 * gezeichnet werden.
 */
@SideOnly(Side.CLIENT)
public class ParticleElementSymbol extends Particle {

    /** So schnell, in Bloecken je Tick - langsamer als die Funken. */
    public static final double SPEED = 0.12D;

    /** Hoechstens so lange, in Ticks. */
    public static final int MAX_AGE = 200;

    /** Groesse: ein Pixel der Schrift in Bloecken. */
    static final float SCALE = 0.022F;

    private final String text;

    public ParticleElementSymbol(World world, double x, double y, double z, double vx, double vy, double vz,
                                 int lifetime, String text) {
        super(world, x, y, z);
        this.motionX = vx;
        this.motionY = vy;
        this.motionZ = vz;
        this.particleMaxAge = MathHelper.clamp(lifetime, 1, MAX_AGE);
        this.canCollide = false;
        this.text = text;
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.particleAge++ >= this.particleMaxAge) {
            setExpired();
            return;
        }
        // Ohne Kollision: einfach weiter, durch alles hindurch.
        setPosition(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
    }

    @Override
    public int getFXLayer() {
        return 3;
    }

    /** Deckkraft: kurz ein-, am Ende ausblenden. */
    static float alpha(float age, int maxAge) {
        float in = MathHelper.clamp(age / 8.0F, 0.0F, 1.0F);
        float out = MathHelper.clamp((maxAge - age) / 12.0F, 0.0F, 1.0F);
        return Math.min(in, out);
    }

    @Override
    public void renderParticle(BufferBuilder buffer, Entity viewer, float partialTicks, float rotationX,
                               float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;
        RenderManager view = mc.getRenderManager();
        Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : viewer;
        float a = alpha(this.particleAge + partialTicks, this.particleMaxAge);
        if (font == null || camera == null || a <= 0.05F) {
            return;
        }
        double cx = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partialTicks;
        double cy = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partialTicks;
        double cz = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partialTicks;
        double x = this.prevPosX + (this.posX - this.prevPosX) * partialTicks - cx;
        double y = this.prevPosY + (this.posY - this.prevPosY) * partialTicks - cy;
        double z = this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - cz;

        float lastX = OpenGlHelper.lastBrightnessX;
        float lastY = OpenGlHelper.lastBrightnessY;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-view.playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((mc.gameSettings.thirdPersonView == 2 ? -1.0F : 1.0F) * view.playerViewX,
                1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-SCALE, -SCALE, SCALE);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        int alpha = MathHelper.clamp((int) (a * 255.0F), 8, 255);
        font.drawString(this.text, -font.getStringWidth(this.text) / 2, -font.FONT_HEIGHT / 2,
                (alpha << 24) | 0x00FF00);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }
}
