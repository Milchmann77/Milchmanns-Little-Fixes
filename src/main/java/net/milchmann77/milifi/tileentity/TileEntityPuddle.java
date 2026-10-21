package net.milchmann77.milifi.tileentity;

import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * Merkt sich, wer die Pfuetze hinterlassen hat.
 *
 * Der Name wird mitgespeichert und nicht nur die UUID: der Verursacher muss
 * nicht online sein, damit man ihn ueber der Hotbar lesen kann. Die UUID
 * steht trotzdem mit drin, falls spaeter jemand darauf aufbauen will.
 *
 * Die Daten gehen beim Laden des Chunks mit zum Client - ohne das wuesste die
 * Anzeige nichts.
 */
public class TileEntityPuddle extends TileEntity {

    private String ownerName = "";
    private UUID ownerId;

    public void setOwner(@Nullable UUID id, String name) {
        this.ownerId = id;
        this.ownerName = name == null ? "" : name;
        markDirty();
    }

    public String getOwnerName() {
        return this.ownerName;
    }

    @Nullable
    public UUID getOwnerId() {
        return this.ownerId;
    }

    // ------------------------------------------------------------------
    // Speichern
    // ------------------------------------------------------------------

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("ownerName", this.ownerName);
        if (this.ownerId != null) {
            tag.setString("ownerId", this.ownerId.toString());
        }
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.ownerName = tag.getString("ownerName");
        this.ownerId = null;
        if (tag.hasKey("ownerId", 8)) {
            try {
                this.ownerId = UUID.fromString(tag.getString("ownerId"));
            } catch (IllegalArgumentException e) {
                // Kaputte UUID ist kein Grund, die Pfuetze zu verlieren.
                this.ownerId = null;
            }
        }
    }

    // ------------------------------------------------------------------
    // Zum Client
    // ------------------------------------------------------------------

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(this.pos, 1, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readFromNBT(packet.getNbtCompound());
    }
}
