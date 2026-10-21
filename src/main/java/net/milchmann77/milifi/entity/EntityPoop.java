package net.milchmann77.milifi.entity;

import java.util.UUID;

import javax.annotation.Nullable;

import net.milchmann77.milifi.init.MilifiItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Ein Haeufchen auf dem Boden.
 *
 * Eine Entity und kein Block, damit sie sich nicht an das Raster halten muss,
 * mehrere davon nebeneinander liegen koennen und niemand aus Versehen darauf
 * baut. Sie faellt zu Boden, bleibt dann liegen und verschwindet nicht von
 * selbst.
 *
 * Rechtsklick nimmt sie mit, ein Schlag zerstoert sie - in beiden Faellen gibt
 * es genau ein poop-Item.
 */
public class EntityPoop extends Entity {

    /** Zufaellige Drehung, damit nicht alle gleich ausgerichtet liegen. */
    private static final DataParameter<Float> SPIN =
            EntityDataManager.createKey(EntityPoop.class, DataSerializers.FLOAT);

    private static final DataParameter<String> OWNER_NAME =
            EntityDataManager.createKey(EntityPoop.class, DataSerializers.STRING);

    private UUID ownerId;

    public EntityPoop(World world) {
        super(world);
        setSize(0.4F, 0.3F);
    }

    public EntityPoop(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
        this.dataManager.set(SPIN, Float.valueOf(world.rand.nextFloat() * 360.0F));
    }

    @Override
    protected void entityInit() {
        this.dataManager.register(SPIN, Float.valueOf(0.0F));
        this.dataManager.register(OWNER_NAME, "");
    }

    // ------------------------------------------------------------------
    // Verursacher
    // ------------------------------------------------------------------

    public void setOwner(@Nullable UUID id, String name) {
        this.ownerId = id;
        this.dataManager.set(OWNER_NAME, name == null ? "" : name);
    }

    public String getOwnerName() {
        return this.dataManager.get(OWNER_NAME);
    }

    @Nullable
    public UUID getOwnerId() {
        return this.ownerId;
    }

    public float getSpin() {
        return this.dataManager.get(SPIN).floatValue();
    }

    // ------------------------------------------------------------------
    // Verhalten
    // ------------------------------------------------------------------

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        if (!this.onGround) {
            this.motionY -= 0.04D;
        } else {
            this.motionX = 0.0D;
            this.motionZ = 0.0D;
            this.motionY = 0.0D;
        }

        move(net.minecraft.entity.MoverType.SELF, this.motionX, this.motionY, this.motionZ);

        // Aus der Welt gefallen - dann eben weg.
        if (this.posY < -64.0D) {
            setDead();
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;   // damit Rechtsklick und Schlag treffen
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox() {
        return null;   // niemand soll darauf stehen
    }

    @Override
    public EnumActionResult applyPlayerInteraction(EntityPlayer player, net.minecraft.util.math.Vec3d vec,
                                                   EnumHand hand) {
        if (this.world.isRemote) {
            return EnumActionResult.SUCCESS;
        }
        collect(player);
        return EnumActionResult.SUCCESS;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.world.isRemote || this.isDead) {
            return false;
        }
        dropSelf();
        setDead();
        return true;
    }

    /** Einsammeln: das Item geht direkt in die Hand statt auf den Boden. */
    private void collect(EntityPlayer player) {
        ItemStack stack = new ItemStack(MilifiItems.poop);
        ItemHandlerHelper.giveItemToPlayer(player, stack);
        this.world.playSound(null, this.posX, this.posY, this.posZ,
                net.minecraft.init.SoundEvents.ENTITY_ITEM_PICKUP,
                SoundCategory.PLAYERS, 0.4F, 1.6F);
        setDead();
    }

    /** Zerstoert: das Item faellt zu Boden. */
    private void dropSelf() {
        entityDropItem(new ItemStack(MilifiItems.poop), 0.0F);
    }

    // ------------------------------------------------------------------
    // Speichern
    // ------------------------------------------------------------------

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.dataManager.set(SPIN, Float.valueOf(tag.getFloat("spin")));
        this.dataManager.set(OWNER_NAME, tag.getString("ownerName"));
        this.ownerId = null;
        if (tag.hasKey("ownerId", 8)) {
            try {
                this.ownerId = UUID.fromString(tag.getString("ownerId"));
            } catch (IllegalArgumentException e) {
                this.ownerId = null;
            }
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setFloat("spin", getSpin());
        tag.setString("ownerName", getOwnerName());
        if (this.ownerId != null) {
            tag.setString("ownerId", this.ownerId.toString());
        }
    }
}
