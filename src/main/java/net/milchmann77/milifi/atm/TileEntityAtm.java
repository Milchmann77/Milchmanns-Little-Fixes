package net.milchmann77.milifi.atm;

import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fml.common.FMLCommonHandler;

/**
 * Der Geldautomat haelt nur fest, wer ihn gerade benutzt - solange einer davor
 * steht, kommt kein anderer daran. Das Geld liegt nicht hier, sondern in
 * AtmData, an die UUID des Spielers gebunden: jeder Automat zeigt jedem nur
 * sein eigenes Konto.
 *
 * Wer ihn benutzt, steht nicht im Spielstand. Ist der Benutzer weg - nicht
 * mehr online oder das Fenster zu, auch nach einem Absturz -, gilt der
 * Automat als frei.
 */
public class TileEntityAtm extends TileEntity {

    @Nullable
    private UUID user;
    private String userName = "";

    /** Steht schon ein anderer davor? */
    public boolean busyFor(EntityPlayer player) {
        if (user == null || user.equals(player.getUniqueID())) {
            return false;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        EntityPlayerMP other = server == null ? null : server.getPlayerList().getPlayerByUUID(user);
        if (other == null || !(other.openContainer instanceof ContainerAtm)
                || ((ContainerAtm) other.openContainer).atm != this) {
            user = null;
            userName = "";
            return false;
        }
        return true;
    }

    public void occupy(EntityPlayer player) {
        user = player.getUniqueID();
        userName = player.getName();
    }

    public void release(EntityPlayer player) {
        if (user != null && user.equals(player.getUniqueID())) {
            user = null;
            userName = "";
        }
    }

    public boolean isUser(EntityPlayer player) {
        return user != null && user.equals(player.getUniqueID());
    }

    public String userName() {
        return userName;
    }
}
