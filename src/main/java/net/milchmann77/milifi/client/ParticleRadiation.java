package net.milchmann77.milifi.client;

import java.util.Random;
import java.util.function.Predicate;

import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.util.RadiationShielding;
import net.milchmann77.milifi.util.RadiationSources;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Ein gruener Funke des Geigerzaehlers: sieht aus wie der von Redstone-Erz,
 * nur gruen (#00FF00, schattiert wie bei Redstone) und leuchtend, und fliegt
 * von der Quelle geradeaus nach aussen - so weit, wie ihre Strahlung reicht
 * (lifetime). Durch Bloecke fliegt er hindurch, an abschirmenden wie Blei
 * prallt er ab (RadiationShielding.step).
 */
@SideOnly(Side.CLIENT)
public class ParticleRadiation extends Particle {

    /** So schnell, in Bloecken je Tick. */
    public static final double SPEED = 0.25D;

    /** Voll beleuchtet, wie ein leuchtender Partikel. */
    static final int FULL_BRIGHT = 0xF000F0;

    private final float baseScale;
    private final Predicate<BlockPos> shields;
    private final double[] position = new double[3];
    private final double[] motion = new double[3];

    public ParticleRadiation(World world, double x, double y, double z, double vx, double vy, double vz, int lifetime,
                             Predicate<BlockPos> shields) {
        super(world, x, y, z);
        this.motionX = vx;
        this.motionY = vy;
        this.motionZ = vz;
        // Schattiert wie ParticleRedstone: Gruen 0,48 bis 1, kein Rot, kein Blau.
        float shade = (float) Math.random() * 0.4F + 0.6F;
        this.particleRed = 0.0F;
        this.particleGreen = ((float) (Math.random() * 0.2D) + 0.8F) * shade;
        this.particleBlue = 0.0F;
        this.particleScale *= 0.75F;
        this.baseScale = this.particleScale;
        this.particleMaxAge = Math.max(1, lifetime);
        this.canCollide = false;
        this.shields = shields;
        setParticleTextureIndex(7);
    }

    /** Wie lange ein Funke dieser Stufe fliegt: so weit, wie ihre Strahlung reicht. */
    public static int lifetime(Element.Radiation level) {
        return Math.max(1, (int) Math.round(RadiationSources.range(level) / SPEED));
    }

    /** Eine zufaellige Richtung, gleich verteilt ueber die Kugel, Laenge SPEED. */
    public static double[] direction(Random random) {
        double z = random.nextDouble() * 2.0D - 1.0D;
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double r = Math.sqrt(Math.max(0.0D, 1.0D - z * z));
        return new double[] {r * Math.cos(angle) * SPEED, z * SPEED, r * Math.sin(angle) * SPEED};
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
        setParticleTextureIndex(7 - this.particleAge * 8 / this.particleMaxAge);
        position[0] = this.posX;
        position[1] = this.posY;
        position[2] = this.posZ;
        motion[0] = this.motionX;
        motion[1] = this.motionY;
        motion[2] = this.motionZ;
        RadiationShielding.step(shields, position, motion);
        this.motionX = motion[0];
        this.motionY = motion[1];
        this.motionZ = motion[2];
        setPosition(position[0], position[1], position[2]);
    }

    @Override
    public void renderParticle(BufferBuilder buffer, Entity entity, float partialTicks, float rotationX, float rotationZ,
                               float rotationYZ, float rotationXY, float rotationXZ) {
        // Waechst am Anfang auf wie der Redstone-Partikel.
        float grow = MathHelper.clamp((this.particleAge + partialTicks) / this.particleMaxAge * 32.0F, 0.0F, 1.0F);
        this.particleScale = this.baseScale * grow;
        super.renderParticle(buffer, entity, partialTicks, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ);
    }

    @Override
    public int getBrightnessForRender(float partialTick) {
        return FULL_BRIGHT;
    }
}
