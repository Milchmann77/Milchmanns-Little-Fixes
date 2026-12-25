package net.milchmann77.milifi.entity;

import java.lang.reflect.Field;

import javax.annotation.Nullable;

import io.netty.buffer.ByteBuf;
import net.milchmann77.milifi.util.SnowGravity;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * Fallender Schnee: eine Schneeschicht oder ein Schneeblock auf dem Weg nach
 * unten. Faellt und sieht aus wie Minecrafts fallender Block, landet aber
 * anders (SnowGravity.land): Schichten addieren sich, und wo Schnee nicht
 * liegen kann, gibt es Schneebaelle statt des Blocks als Gegenstand. Taucht
 * er in Wasser ein, zerfaellt er dort, in Lava verdampft er.
 *
 * Den Block hat SnowGravity schon entfernt, bevor der Schnee losfaellt -
 * Minecraft macht das erst im ersten Tick des fallenden Blocks.
 *
 * Minecraft schickt dem Client den fallenden Block im Spawn-Paket mit. Fuer
 * eine Entity einer Mod baut Forge das Paket, also kommt der Schnee hier ueber
 * IEntityAdditionalSpawnData mit. Minecrafts eigenes Feld dafuer (fallTile,
 * privat) bliebe beim Client leer - und Minecraft liest es beim Aufkommen
 * (fall) und beim Speichern. Deshalb wird es hier mitgesetzt, und beides ist
 * ueberschrieben, damit nichts mehr davon abhaengt.
 */
public class EntityFallingSnow extends EntityFallingBlock implements IEntityAdditionalSpawnData {

    /** Minecrafts Feld fuer den fallenden Block, einmal gesucht. */
    @Nullable
    private static Field fallTile;
    private static boolean fallTileSearched;

    /** Was hier faellt. */
    private IBlockState snow;

    /** Beim Laden aus dem Spielstand und auf dem Client. */
    public EntityFallingSnow(World world) {
        super(world);
        this.preventEntitySpawning = true;
        this.setSize(0.98F, 0.98F);
        this.shouldDropItem = false;
        setFallTile(Blocks.SNOW_LAYER.getDefaultState());   // bis die Spawn-Daten da sind
    }

    public EntityFallingSnow(World world, double x, double y, double z, IBlockState snow) {
        super(world, x, y, z, snow);
        this.snow = snow;
        this.shouldDropItem = false;
    }

    @Override
    public IBlockState getBlock() {
        return this.snow;
    }

    /**
     * Wie Minecrafts fallender Block, nur ohne das Entfernen im ersten Tick und
     * mit eigener Landung.
     */
    @Override
    public void onUpdate() {
        IBlockState state = this.snow;
        if (state == null) {
            this.setDead();
            return;
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.fallTime++;
        if (!this.hasNoGravity()) {
            this.motionY -= 0.03999999910593033D;
        }
        this.move(MoverType.SELF, this.motionX, this.motionY, this.motionZ);

        if (!this.world.isRemote) {
            BlockPos at = new BlockPos(this);
            if (this.fallTime > 1 && this.world.getBlockState(at).getMaterial().isLiquid()) {
                this.setDead();
                SnowGravity.land(this.world, at, state);   // Wasser: Schneebaelle, Lava: verdampft
                return;
            }
            boolean landed = this.onGround && (!this.world.isAirBlock(
                    new BlockPos(this.posX, this.posY - 0.009999999776482582D, this.posZ)) || this.standsOnBlock());
            if (!landed) {
                // Aus der Welt gefallen oder zu lange unterwegs - wie bei Minecraft. Auch,
                // wenn er auf etwas liegt, das kein Block ist (einem Boot): Minecrafts
                // fallender Block bliebe dort fuer immer haengen. Die Grenzen der Welt
                // fragt isOutsideBuildHeight - bei Cubic Chunks liegen sie woanders.
                if (this.fallTime > 100 && this.world.isOutsideBuildHeight(at) || this.fallTime > 600) {
                    this.setDead();
                    SnowGravity.breakUp(this.world, at, state);
                    return;
                }
                if (this.onGround) {
                    this.onGround = false;   // weiter fallen
                    return;
                }
            } else {
                this.motionX *= 0.699999988079071D;
                this.motionZ *= 0.699999988079071D;
                this.motionY *= -0.5D;
                if (this.world.getBlockState(at).getBlock() != Blocks.PISTON_EXTENSION) {
                    this.setDead();
                    SnowGravity.land(this.world, at, state);
                }
            }
        }

        this.motionX *= 0.9800000190734863D;
        this.motionY *= 0.9800000190734863D;
        this.motionZ *= 0.9800000190734863D;
    }

    /**
     * Beim Aufkommen ruft Minecraft fall auf - der fallende Block verletzt dort
     * Wesen (Amboss) und liest dafuer fallTile. Schnee verletzt niemanden.
     */
    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    /**
     * Steht er auf einem Block? Auch auf einem, der hoeher ist als ein Block -
     * auf einem Zaun liegt er einen halben Block ueber dessen Oberkante, und
     * darunter ist Luft. Minecrafts fallender Block bleibt dort als Entity
     * haengen; dieser hier landet.
     */
    private boolean standsOnBlock() {
        return !this.world.getCollisionBoxes(null, this.getEntityBoundingBox().offset(0.0D, -0.01D, 0.0D)).isEmpty();
    }

    /** Wie bei Minecraft gespeichert, aber aus dem eigenen Feld - so liest es readEntityFromNBT wieder. */
    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        IBlockState state = this.snow != null ? this.snow : Blocks.SNOW_LAYER.getDefaultState();
        ResourceLocation name = state.getBlock().getRegistryName();
        compound.setString("Block", name == null ? "" : name.toString());
        compound.setByte("Data", (byte) state.getBlock().getMetaFromState(state));
        compound.setInteger("Time", this.fallTime);
        compound.setBoolean("DropItem", false);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        IBlockState state = super.getBlock();
        this.snow = SnowGravity.isSnow(state) ? state : null;   // anderes faellt hier nicht
        this.shouldDropItem = false;
    }

    @Override
    public void writeSpawnData(ByteBuf buffer) {
        buffer.writeInt(this.snow == null ? 0 : Block.getStateId(this.snow));
    }

    @Override
    public void readSpawnData(ByteBuf buffer) {
        IBlockState state = Block.getStateById(buffer.readInt());
        this.snow = SnowGravity.isSnow(state) ? state : Blocks.SNOW_LAYER.getDefaultState();
        setFallTile(this.snow);
    }

    /** Setzt Minecrafts Feld fallTile - fuer alles, was es von aussen liest. Geht das nicht, bleibt es beim Rest. */
    private void setFallTile(IBlockState state) {
        if (!fallTileSearched) {
            fallTileSearched = true;
            try {
                fallTile = ReflectionHelper.findField(EntityFallingBlock.class, "fallTile", "field_175132_d");
            } catch (RuntimeException e) {
                fallTile = null;
            }
        }
        if (fallTile != null) {
            try {
                fallTile.set(this, state);
            } catch (IllegalAccessException | RuntimeException e) {
                // dann eben nicht - fall und das Speichern brauchen es nicht mehr
            }
        }
    }
}
