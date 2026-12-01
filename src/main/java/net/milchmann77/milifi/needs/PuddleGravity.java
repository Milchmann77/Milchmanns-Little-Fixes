package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.block.BlockPuddle;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Die Pfuetze unterliegt der Schwerkraft - und bleibt dabei immer erhalten.
 *
 * Verliert sie den Halt, faellt sie wie Sand (als fallender Block, mitsamt dem,
 * der sie hinterlassen hat) und bleibt auf dem naechsten festen Boden liegen.
 * Wo sie nicht liegen bleiben kann, laeuft sie als Abwasser aus:
 *
 *   - Ohne Halt, aber auch ohne Platz zum Fallen (auf einem Zaun, einer Truhe,
 *     einer unteren Stufe): sie wird an Ort und Stelle zu Abwasser.
 *   - Landet sie auf so etwas: Abwasser, wo sie gelandet ist.
 *   - Faellt sie ins Wasser: das Wasser dort wird zu Abwasser (wie bei einem
 *     Missgeschick im Wasser); in Lava verdampft sie.
 *
 * Ohne die Fluessigkeit der Notdurft (normalerweise "sewage" von Industrial
 * Foregoing) gibt es kein Abwasser - dann bleibt die Pfuetze lieber, wo sie
 * ist, statt zu verschwinden.
 *
 * Ausserdem: Auf eine Pfuetze kommt nichts drauf. Kein Block an ihre Stelle,
 * keiner auf sie (siehe onPlace) - sonst liesse sie sich ohne Papier aus der
 * Welt schaffen.
 *
 * Die fallenden Pfuetzen merkt sich diese Klasse, bis sie gelandet sind - nur
 * auf dem Server und nur im Speicher. Wird die Welt mitten im Fall
 * gespeichert, landet die Pfuetze nach dem Laden trotzdem, nur ohne den
 * Abwasser-Ersatz, falls sie nicht liegen bleiben kann.
 */
public final class PuddleGravity {

    /** So weit um eine fallende Pfuetze muss alles geladen sein, sonst faellt sie sofort, wie Sand. */
    static final int LOADED_RADIUS = 32;

    private static final List<EntityFallingBlock> FALLING = new ArrayList<EntityFallingBlock>();

    private PuddleGravity() {
    }

    // ------------------------------------------------------------------
    // Fallen
    // ------------------------------------------------------------------

    /** Hat die Pfuetze an pos noch Halt? Sonst faellt sie oder laeuft aus. */
    public static void check(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() != MilifiBlocks.puddle || BlockPuddle.hasSupport(world, pos)) {
            return;
        }
        BlockPos below = pos.down();
        IBlockState under = world.getBlockState(below);
        if (pos.getY() <= 0 || !BlockFalling.canFallThrough(under)) {
            spill(world, pos);   // kein Halt, aber auch kein Platz zum Fallen
            return;
        }
        if (under.getMaterial().isLiquid()) {
            world.setBlockToAir(pos);
            intoLiquid(world, below);
            return;
        }
        NBTTagCompound data = data(world, pos);
        if (!world.isAreaLoaded(pos.add(-LOADED_RADIUS, -LOADED_RADIUS, -LOADED_RADIUS),
                pos.add(LOADED_RADIUS, LOADED_RADIUS, LOADED_RADIUS))) {
            fallAtOnce(world, pos, state, data);
            return;
        }
        EntityFallingBlock entity = new EntityFallingBlock(world, pos.getX() + 0.5D, pos.getY(),
                pos.getZ() + 0.5D, state);
        entity.shouldDropItem = false;   // eine Pfuetze gibt es nicht als Gegenstand
        entity.tileEntityData = data;
        world.spawnEntity(entity);
        synchronized (FALLING) {
            FALLING.add(entity);
        }
    }

    /** Ohne Halt und ohne Platz zum Fallen: die Pfuetze wird zu Abwasser. */
    static void spill(World world, BlockPos pos) {
        SewageTanks.placeSewage(world, pos);   // ohne Fluessigkeit bleibt sie, wo sie ist
    }

    /** In Wasser wird das Wasser zu Abwasser, in Lava verdampft sie. */
    static void intoLiquid(World world, BlockPos pos) {
        if (world.getBlockState(pos).getMaterial() == Material.WATER) {
            SewageTanks.pollute(world, pos);
        }
    }

    /** Die Daten der TileEntity (wer sie hinterlassen hat), ohne die Koordinaten. */
    @Nullable
    static NBTTagCompound data(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return null;
        }
        NBTTagCompound tag = te.writeToNBT(new NBTTagCompound());
        tag.removeTag("x");
        tag.removeTag("y");
        tag.removeTag("z");
        return tag;
    }

    /**
     * Am Rand des Geladenen faellt sie wie Sand sofort, ohne fallenden Block:
     * dorthin, wo es nicht mehr weiter hinuntergeht.
     */
    static void fallAtOnce(World world, BlockPos from, IBlockState state, @Nullable NBTTagCompound data) {
        world.setBlockToAir(from);
        BlockPos pos = from.down();
        while (pos.getY() > 0 && BlockFalling.canFallThrough(world.getBlockState(pos.down()))
                && !world.getBlockState(pos).getMaterial().isLiquid()) {
            pos = pos.down();
        }
        if (world.getBlockState(pos).getMaterial().isLiquid()) {
            intoLiquid(world, pos);
            return;
        }
        settle(world, pos, state, data);
    }

    /** Hier ist sie gelandet: als Pfuetze, wenn sie liegen bleiben kann, sonst als Abwasser. */
    static void settle(World world, BlockPos pos, IBlockState state, @Nullable NBTTagCompound data) {
        if (pos.getY() < 0 || pos.getY() > 255) {
            return;   // ins Leere gefallen
        }
        IBlockState here = world.getBlockState(pos);
        if (here.getBlock().isAir(here, world, pos) && BlockPuddle.hasSupport(world, pos)) {
            world.setBlockState(pos, state, 3);
            TileEntity te = world.getTileEntity(pos);
            if (te != null && data != null) {
                NBTTagCompound tag = te.writeToNBT(new NBTTagCompound());
                for (String key : data.getKeySet()) {
                    tag.setTag(key, data.getTag(key).copy());
                }
                te.readFromNBT(tag);
                te.markDirty();
            }
            return;
        }
        if (SewageTanks.placeSewage(world, pos) == null) {
            SewageTanks.placeSewage(world, pos.up());
        }
    }

    /** Kein Boden unter den Fuessen (im Sprung, im Flug)? Dann kann die Pfuetze von hier fallen. */
    public static boolean canDropFrom(World world, BlockPos feet) {
        if (feet.getY() <= 0 || !world.isBlockLoaded(feet)) {
            return false;
        }
        IBlockState state = world.getBlockState(feet);
        return state.getBlock() != MilifiBlocks.puddle
                && !state.getMaterial().isLiquid()
                && state.getBlock().isReplaceable(world, feet)
                && BlockFalling.canFallThrough(world.getBlockState(feet.down()))
                && !world.getBlockState(feet.down()).getMaterial().isLiquid();
    }

    // ------------------------------------------------------------------
    // Gelandet?
    // ------------------------------------------------------------------

    /**
     * Nach jedem Welt-Tick: Ist eine fallende Pfuetze im Wasser, wird das
     * Wasser zu Abwasser. Ist sie gelandet, ohne liegen zu bleiben (Minecraft
     * haette sie als Gegenstand fallen lassen - den es nicht gibt), kommt dort
     * Abwasser hin.
     */
    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        synchronized (FALLING) {
            if (FALLING.isEmpty()) {
                return;
            }
            for (Iterator<EntityFallingBlock> it = FALLING.iterator(); it.hasNext();) {
                EntityFallingBlock entity = it.next();
                if (entity.world != event.world) {
                    if (entity.world == null) {
                        it.remove();
                    }
                    continue;
                }
                BlockPos at = new BlockPos(entity);
                if (!entity.isDead && !entity.isAddedToWorld() && entity.fallTime > 0) {
                    it.remove();   // mit dem Chunk entladen - landet nach dem Laden ohne uns
                    continue;
                }
                if (!entity.isDead) {
                    if (entity.fallTime > 1 && entity.world.getBlockState(at).getMaterial().isLiquid()) {
                        entity.setDead();
                        it.remove();
                        intoLiquid(entity.world, at);
                    }
                    continue;
                }
                it.remove();
                IBlockState state = entity.getBlock();
                if (state != null && entity.world.getBlockState(at).getBlock() != MilifiBlocks.puddle) {
                    settle(entity.world, at, state, entity.tileEntityData);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Nichts auf die Pfuetze
    // ------------------------------------------------------------------

    /** Kein Block an die Stelle einer Pfuetze und keiner auf sie drauf. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        BlockPos pos = event.getPos();
        boolean into = event.getBlockSnapshot().getReplacedBlock().getBlock() == MilifiBlocks.puddle;
        boolean onto = world.getBlockState(pos.down()).getBlock() == MilifiBlocks.puddle;
        if (!into && !onto) {
            return;
        }
        event.setCanceled(true);
        Entity entity = event.getEntity();
        if (entity instanceof EntityPlayer) {
            ((EntityPlayer) entity).sendStatusMessage(new TextComponentTranslation("milifi.needs.puddle.blocked"), true);
        }
    }
}
