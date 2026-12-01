package net.milchmann77.milifi.compat.cc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.ILuaTask;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.shared.computer.core.ServerComputer;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * Die globale Lua-Tabelle "frames" - auf jedem Computer, Turtle und
 * Taschencomputer sofort da, ganz ohne Kabel und ohne os.loadAPI.
 *
 * Aufrufe (dim ist ueberall freiwillig und meint die Dimensions-ID):
 *
 *   frames.getPos()                                -> x, y, z, dim
 *   frames.getUrl(x, y, z [, dim])                 -> url oder nil
 *   frames.setUrl(x, y, z, url [, dim])            -> true | false, grund
 *   frames.getNBT(x, y, z [, dim])                 -> tabelle | false, grund
 *   frames.setTag(x, y, z, key, wert [, dim])      -> true | false, grund
 *   frames.list([radius [, dim]])                  -> liste aus {x,y,z,url}
 *
 * Welche Welt gemeint ist, wird in dieser Reihenfolge entschieden:
 *   1. die mitgegebene Dimensions-ID,
 *   2. die Welt, in der der Computer selbst steht,
 *   3. die Oberwelt.
 *
 * Punkt 2 geht ueber die Computer-Registrierung von ComputerCraft, denn
 * IComputerSystem gibt weder Welt noch Position heraus. Das ist bewusst in
 * try/catch gefasst: sollte eine andere CC-Ausgabe diese Stelle anders nennen,
 * faellt die Abfrage still auf Punkt 3 zurueck, statt alles lahmzulegen.
 */
public class FrameAPI implements ILuaAPI {

    private static final String[] METHODS = new String[] {
        "getPos",   // 0
        "getUrl",   // 1
        "setUrl",   // 2
        "getNBT",   // 3
        "setTag",   // 4
        "list"      // 5
    };

    private final IComputerSystem system;

    FrameAPI(IComputerSystem system) {
        this.system = system;
    }

    @Override
    public String[] getNames() {
        return new String[] { "frames" };
    }

    @Nonnull
    @Override
    public String[] getMethodNames() {
        return METHODS;
    }

    // ------------------------------------------------------------------
    // Welt und Standort des Computers - nur auf dem Serverthread aufrufen
    // ------------------------------------------------------------------

    @Nullable
    private ServerComputer self() {
        try {
            return ComputerCraft.serverComputerRegistry.lookup(system.getID());
        } catch (Throwable t) {
            return null;
        }
    }

    /** Die Welt, die dieser Aufruf meint. Nie null - sonst LuaException. */
    private World world(Object[] args, int dimIndex) throws LuaException {
        if (args.length > dimIndex && args[dimIndex] instanceof Number) {
            int dim = (int) Math.round(((Number) args[dimIndex]).doubleValue());
            World world = DimensionManager.getWorld(dim);
            if (world == null) {
                throw new LuaException("dimension " + dim + " is not loaded");
            }
            return world;
        }

        ServerComputer computer = self();
        if (computer != null && computer.getWorld() != null) {
            return computer.getWorld();
        }

        World overworld = DimensionManager.getWorld(0);
        if (overworld == null) {
            throw new LuaException("could not work out which world you mean "
                    + "- pass a dimension id as the last argument");
        }
        return overworld;
    }

    // ------------------------------------------------------------------
    // Lua-Aufrufe
    // ------------------------------------------------------------------

    @Nullable
    @Override
    public Object[] callMethod(@Nonnull ILuaContext context, int method, @Nonnull final Object[] args)
            throws LuaException, InterruptedException {

        switch (method) {
            case 0:
                return getPos(context);

            case 1:
                return at(context, args, 3, FrameOps.Op.GET_URL, null, null);

            case 2:
                return at(context, args, 4, FrameOps.Op.SET_URL,
                        null, FrameOps.requireString(args, 3, "url"));

            case 3:
                return at(context, args, 3, FrameOps.Op.GET_NBT, null, null);

            case 4:
                return at(context, args, 5, FrameOps.Op.SET_TAG,
                        FrameOps.requireString(args, 3, "key"),
                        FrameOps.requireString(args, 4, "value"));

            case 5:
                return list(context, args);

            default:
                return null;
        }
    }

    private Object[] getPos(ILuaContext context) throws LuaException, InterruptedException {
        return context.executeMainThreadTask(new ILuaTask() {
            @Override
            public Object[] execute() throws LuaException {
                ServerComputer computer = self();
                if (computer == null || computer.getWorld() == null
                        || computer.getPosition() == null) {
                    return new Object[] { Boolean.FALSE, "could not find this computer in the world" };
                }
                BlockPos pos = computer.getPosition();
                return new Object[] {
                    Double.valueOf(pos.getX()),
                    Double.valueOf(pos.getY()),
                    Double.valueOf(pos.getZ()),
                    Double.valueOf(computer.getWorld().provider.getDimension())
                };
            }
        });
    }

    /** Eine Operation an den Koordinaten aus args[0..2], dim optional ab dimIndex. */
    private Object[] at(ILuaContext context, final Object[] args, final int dimIndex,
                        final FrameOps.Op op, final String key, final String value)
            throws LuaException, InterruptedException {

        final BlockPos target = FrameOps.requirePos(args, 0);

        return context.executeMainThreadTask(new ILuaTask() {
            @Override
            public Object[] execute() throws LuaException {
                return FrameOps.run(world(args, dimIndex), target, op, key, value, system.getID());
            }
        });
    }

    private Object[] list(ILuaContext context, final Object[] args)
            throws LuaException, InterruptedException {

        final int limit = Milchmann77ConfigHandler.frameSearchRadius;
        final int radius = Math.max(1, Math.min(FrameOps.optionalInt(args, 0, limit), limit));

        return context.executeMainThreadTask(new ILuaTask() {
            @Override
            public Object[] execute() throws LuaException {
                World world = world(args, 1);

                BlockPos center;
                ServerComputer computer = self();
                if (computer != null && computer.getPosition() != null
                        && computer.getWorld() == world) {
                    center = computer.getPosition();
                } else {
                    // Fremde Dimension: ohne Mittelpunkt laesst sich nichts
                    // absuchen, und die Weltmitte waere geraten.
                    return new Object[] { Boolean.FALSE,
                        "can only search around the computer itself - "
                        + "leave out the dimension, or use the coordinates directly" };
                }

                return new Object[] { FrameNBT.listFrames(world, center, radius) };
            }
        });
    }
}
