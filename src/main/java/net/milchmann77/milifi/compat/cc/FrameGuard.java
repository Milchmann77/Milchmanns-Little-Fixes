package net.milchmann77.milifi.compat.cc;

import java.util.UUID;

import javax.annotation.Nullable;

import com.mojang.authlib.GameProfile;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.shared.computer.blocks.TileComputerBase;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.pocket.core.PocketServerComputer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Bilderrahmen und Computer gehoeren Spielern - und ein Computer darf nur die
 * Rahmen seines eigenen Besitzers aendern.
 *
 * Wer einen Rahmen aufstellt, dem gehoert er (FrameOwnership); wer einen
 * Computer oder eine Turtle aufstellt, dem gehoert der (ComputerOwnership,
 * nach der Computer-ID). Einen Taschencomputer besitzt, wer ihn gerade haelt.
 * URL und Daten eines Rahmens mit Besitzer aendern duerfen dann nur
 *
 *   - Computer desselben Spielers,
 *   - Computer von Operatoren,
 *   - Befehlscomputer.
 *
 * Lesen darf weiter jeder. Rahmen von vor dieser Regel haben keinen Besitzer
 * und bleiben offen; wer sie sichern will, baut sie ab und stellt sie neu auf.
 * Computer von vor dieser Regel gehoeren dem ersten, der sie oeffnet.
 *
 * Ausserdem schreiben die Lua-Aufrufe nur noch in echte Bilderrahmen (siehe
 * FrameNBT.isWritableFrame) - frueher liessen sich damit Daten beliebiger
 * Bloecke aendern, bis hin zum Befehl eines Befehlsblocks.
 *
 * Alles hier laeuft auf dem Serverthread.
 */
public final class FrameGuard {

    private FrameGuard() {
    }

    // ------------------------------------------------------------------
    // Darf dieser Computer?
    // ------------------------------------------------------------------

    /**
     * Darf der Computer mit dieser ID den Rahmen aendern?
     *
     * @return null, wenn ja - sonst der Grund fuer Lua
     */
    @Nullable
    static String mayWrite(World world, BlockPos frame, int computerId) {
        if (!FrameNBT.isWritableFrame(world, frame)) {
            return "no picture frame at that position";
        }
        UUID frameOwner = FrameOwnership.get(world).owner(frame);
        if (frameOwner == null) {
            return null;   // ohne Besitzer: offen fuer alle, wie bisher
        }
        ServerComputer computer = lookup(computerId);
        if (computer != null && computer.getFamily() == ComputerFamily.Command) {
            return null;
        }
        UUID computerOwner = computerOwner(world, computerId, computer);
        if (frameOwner.equals(computerOwner)) {
            return null;
        }
        if (computerOwner != null && isOp(computerOwner)) {
            return null;
        }
        return "this picture frame belongs to " + name(frameOwner)
                + (computerOwner == null ? " - and this computer has no owner yet" : "");
    }

    @Nullable
    static ServerComputer lookup(int id) {
        try {
            return ComputerCraft.serverComputerRegistry.lookup(id);
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    static UUID computerOwner(World anyWorld, int id, @Nullable ServerComputer computer) {
        if (computer instanceof PocketServerComputer) {
            Entity holder = ((PocketServerComputer) computer).getEntity();
            if (holder instanceof EntityPlayer) {
                return holder.getUniqueID();
            }
        }
        World world = computer == null ? null : computer.getWorld();
        BlockPos pos = computer == null ? null : computer.getPosition();
        return ComputerOwnership.get(anyWorld).ownerOf(id, world, pos);
    }

    static boolean isOp(UUID player) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return false;
        }
        GameProfile profile = server.getPlayerProfileCache().getProfileByUUID(player);
        return profile != null && server.getPlayerList().canSendCommands(profile);
    }

    static String name(UUID player) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        GameProfile profile = server == null ? null : server.getPlayerProfileCache().getProfileByUUID(player);
        return profile != null && profile.getName() != null ? profile.getName() : player.toString();
    }

    // ------------------------------------------------------------------
    // Aufstellen, Abbauen, Oeffnen
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        World world = event.getWorld();
        if (world.isRemote || event.isCanceled() || !(event.getEntity() instanceof EntityPlayer)) {
            return;
        }
        UUID owner = event.getEntity().getUniqueID();
        BlockPos pos = event.getPos();
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileComputerBase) {
            ComputerOwnership.get(world).placed(world, pos, ((TileComputerBase) te).getComputerID(), owner);
        } else if (te != null && FrameNBT.isWritableFrame(world, pos)) {
            FrameOwnership.get(world).set(pos, owner);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        World world = event.getWorld();
        if (world.isRemote || event.isCanceled()) {
            return;
        }
        BlockPos pos = event.getPos();
        FrameOwnership.get(world).remove(pos);
        if (world.getTileEntity(pos) instanceof TileComputerBase) {
            ComputerOwnership.get(world).forgetPending(world, pos);
        }
    }

    /** Ein Computer von vor dieser Regel gehoert dem ersten, der ihn oeffnet. */
    @SubscribeEvent
    public static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        if (event.getEntityPlayer() instanceof FakePlayer) {
            return;   // Maschinen klicken nicht fuer sich selbst
        }
        TileEntity te = world.getTileEntity(event.getPos());
        if (te instanceof TileComputerBase) {
            int id = ((TileComputerBase) te).getComputerID();
            if (id >= 0 && ComputerOwnership.get(world).ownerOf(id, world, event.getPos()) == null) {
                ComputerOwnership.get(world).claim(id, event.getEntityPlayer().getUniqueID());
            }
        }
    }
}
