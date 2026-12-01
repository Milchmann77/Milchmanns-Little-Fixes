package net.milchmann77.milifi.compat.cc;

import dan200.computercraft.api.lua.LuaException;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Die eigentliche Arbeit hinter den Lua-Aufrufen.
 *
 * Peripheriegeraet und globale API bieten dieselben Befehle an, nur mit
 * unterschiedlicher Herkunft der Welt. Damit es die Logik nur einmal gibt,
 * steht sie hier.
 *
 * Schreiben duerfen nur Computer desselben Besitzers wie der Rahmen (siehe
 * FrameGuard) - und nur in echte Bilderrahmen.
 *
 * ACHTUNG: alles in dieser Klasse gehoert auf den SERVERTHREAD. Der Aufrufer
 * verpackt es in context.executeMainThreadTask.
 */
final class FrameOps {

    private FrameOps() {
    }

    enum Op { GET_URL, SET_URL, GET_NBT, SET_TAG }

    /**
     * Fuehrt eine Operation an einem Rahmen aus.
     *
     * Rueckgabe folgt der CC-Gewohnheit: bei Erfolg der Wert bzw. true, bei
     * Misserfolg false und ein Grund als zweiter Wert.
     */
    static Object[] run(World world, BlockPos target, Op op, String key, String value, int computerId) {
        if (!world.isBlockLoaded(target)) {
            return new Object[] { Boolean.FALSE, "chunk is not loaded" };
        }
        if (op == Op.SET_URL || op == Op.SET_TAG) {
            String denied = FrameGuard.mayWrite(world, target, computerId);
            if (denied != null) {
                return new Object[] { Boolean.FALSE, denied };
            }
        }

        switch (op) {
            case GET_URL: {
                String url = FrameNBT.getUrl(world, target);
                return new Object[] { url };
            }
            case GET_NBT: {
                TileEntity te = world.getTileEntity(target);
                if (te == null) {
                    return new Object[] { Boolean.FALSE, "no tile entity at that position" };
                }
                return new Object[] { FrameNBT.toLua(FrameNBT.snapshot(te)) };
            }
            case SET_URL: {
                String error = FrameNBT.setUrl(world, target, value);
                return error == null
                        ? new Object[] { Boolean.TRUE }
                        : new Object[] { Boolean.FALSE, error };
            }
            case SET_TAG: {
                String error = FrameNBT.setString(world, target, key, value);
                return error == null
                        ? new Object[] { Boolean.TRUE }
                        : new Object[] { Boolean.FALSE, error };
            }
            default:
                return null;
        }
    }

    // ------------------------------------------------------------------
    // Argumente aus Lua
    // ------------------------------------------------------------------

    static String requireString(Object[] args, int index, String name) throws LuaException {
        if (args.length <= index || !(args[index] instanceof String)) {
            throw new LuaException("expected a string for " + name
                    + " (argument " + (index + 1) + ")");
        }
        return (String) args[index];
    }

    static int requireInt(Object[] args, int index, String name) throws LuaException {
        if (args.length <= index || !(args[index] instanceof Number)) {
            throw new LuaException("expected a number for " + name
                    + " (argument " + (index + 1) + ")");
        }
        return (int) Math.round(((Number) args[index]).doubleValue());
    }

    static BlockPos requirePos(Object[] args, int index) throws LuaException {
        if (args.length < index + 3) {
            throw new LuaException("expected x, y and z");
        }
        return new BlockPos(requireInt(args, index, "x"),
                            requireInt(args, index + 1, "y"),
                            requireInt(args, index + 2, "z"));
    }

    /** Optionale Zahl an dieser Stelle, sonst der Vorgabewert. */
    static int optionalInt(Object[] args, int index, int fallback) {
        if (args.length > index && args[index] instanceof Number) {
            return (int) Math.round(((Number) args[index]).doubleValue());
        }
        return fallback;
    }
}
