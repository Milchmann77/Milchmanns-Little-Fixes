package net.milchmann77.milifi.entity;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Ein unsichtbarer Sitz, damit man sich auf die Toilette setzen kann.
 *
 * Minecraft kennt kein "Sitzen" ausser als Reiten. Also wird ein winziges,
 * unsichtbares Etwas auf die Schuessel gesetzt und der Spieler daraufgesetzt.
 *
 * Der Sitz wird NICHT mitgespeichert: sonst stuenden nach einem Serverneustart
 * unsichtbare Sitze in der Welt herum. Ohne Gast loest er sich sofort auf.
 *
 * Manche Deko-Mods setzen einen selbst hin - DecoCraft fuehrt die Toilette
 * intern als TileChair. Der NeedsHandler legt deshalb nur dann einen eigenen
 * Sitz an, wenn der Spieler nicht ohnehin schon sitzt.
 */
public class EntitySeat extends Entity {

    public EntitySeat(World world) {
        super(world);
        setSize(0.01F, 0.01F);
        this.noClip = true;
        this.preventEntitySpawning = false;
    }

    public EntitySeat(World world, BlockPos pos, double height) {
        this(world);
        setPosition(pos.getX() + 0.5D, pos.getY() + height, pos.getZ() + 0.5D);
    }

    @Override
    protected void entityInit() {
    }

    @Override
    public void onUpdate() {
        if (!this.world.isRemote && getPassengers().isEmpty()) {
            setDead();
        }
    }

    @Override
    public double getMountedYOffset() {
        return 0.0D;
    }

    @Override
    public boolean shouldDismountInWater(Entity rider) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    /** false heisst: nicht in die Weltdatei schreiben. */
    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
    }
}
