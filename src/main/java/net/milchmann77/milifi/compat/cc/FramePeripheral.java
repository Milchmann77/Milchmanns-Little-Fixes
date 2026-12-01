package net.milchmann77.milifi.compat.cc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.ILuaTask;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Das Peripheriegeraet, das ein Computer an einem Bilderrahmen vorfindet.
 *
 * Fuer die meisten Faelle ist die globale Tabelle "frames" bequemer - die
 * braucht kein Kabel. Wer trotzdem lieber verkabelt, bekommt hier dieselben
 * Befehle, dazu jeweils eine Variante mit Koordinaten, um von einem Rahmen aus
 * alle anderen in derselben Welt zu bedienen.
 *
 * Wichtig fuer das Verstaendnis: callMethod laeuft auf dem COMPUTER-Thread,
 * nicht auf dem Serverthread. Jeder Weltzugriff muss deshalb durch
 * context.executeMainThreadTask, sonst greift man dem Server mitten in den Tick.
 */
public class FramePeripheral implements IPeripheral {

    private static final String[] METHODS = new String[] {
        "getUrl",       // 0
        "setUrl",       // 1
        "getNBT",       // 2
        "setTag",       // 3
        "getPos",       // 4
        "getUrlAt",     // 5
        "setUrlAt",     // 6
        "getNBTAt",     // 7
        "setTagAt",     // 8
        "listFrames"    // 9
    };

    private final World world;
    private final BlockPos pos;

    public FramePeripheral(World world, BlockPos pos) {
        this.world = world;
        this.pos = pos.toImmutable();
    }

    @Nonnull
    @Override
    public String getType() {
        return "picture_frame";
    }

    @Nonnull
    @Override
    public String[] getMethodNames() {
        return METHODS;
    }

    @Override
    public void attach(@Nonnull IComputerAccess computer) {
    }

    @Override
    public void detach(@Nonnull IComputerAccess computer) {
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        if (!(other instanceof FramePeripheral)) {
            return false;
        }
        FramePeripheral that = (FramePeripheral) other;
        return this.world == that.world && this.pos.equals(that.pos);
    }

    @Nullable
    @Override
    public Object[] callMethod(@Nonnull IComputerAccess computer, @Nonnull ILuaContext context,
                              int method, @Nonnull final Object[] args)
            throws LuaException, InterruptedException {

        switch (method) {
            case 0:
                return onMainThread(context, computer, this.pos, FrameOps.Op.GET_URL, null, null);
            case 1:
                return onMainThread(context, computer, this.pos, FrameOps.Op.SET_URL,
                        null, FrameOps.requireString(args, 0, "url"));
            case 2:
                return onMainThread(context, computer, this.pos, FrameOps.Op.GET_NBT, null, null);
            case 3:
                return onMainThread(context, computer, this.pos, FrameOps.Op.SET_TAG,
                        FrameOps.requireString(args, 0, "key"),
                        FrameOps.requireString(args, 1, "value"));
            case 4:
                return new Object[] { Double.valueOf(pos.getX()),
                                      Double.valueOf(pos.getY()),
                                      Double.valueOf(pos.getZ()) };

            case 5:
                return onMainThread(context, computer, FrameOps.requirePos(args, 0),
                        FrameOps.Op.GET_URL, null, null);
            case 6:
                return onMainThread(context, computer, FrameOps.requirePos(args, 0), FrameOps.Op.SET_URL,
                        null, FrameOps.requireString(args, 3, "url"));
            case 7:
                return onMainThread(context, computer, FrameOps.requirePos(args, 0),
                        FrameOps.Op.GET_NBT, null, null);
            case 8:
                return onMainThread(context, computer, FrameOps.requirePos(args, 0), FrameOps.Op.SET_TAG,
                        FrameOps.requireString(args, 3, "key"),
                        FrameOps.requireString(args, 4, "value"));

            case 9:
                return listFrames(context, args);

            default:
                return null;
        }
    }

    // ------------------------------------------------------------------
    // Ausfuehrung auf dem Serverthread
    // ------------------------------------------------------------------

    private Object[] onMainThread(ILuaContext context, IComputerAccess computer, final BlockPos target,
                                  final FrameOps.Op op, final String key, final String value)
            throws LuaException, InterruptedException {

        final int computerId = computer.getID();
        return context.executeMainThreadTask(new ILuaTask() {
            @Override
            public Object[] execute() throws LuaException {
                return FrameOps.run(world, target, op, key, value, computerId);
            }
        });
    }

    private Object[] listFrames(ILuaContext context, Object[] args)
            throws LuaException, InterruptedException {

        final int limit = Milchmann77ConfigHandler.frameSearchRadius;
        final int radius = Math.max(1, Math.min(FrameOps.optionalInt(args, 0, limit), limit));

        return context.executeMainThreadTask(new ILuaTask() {
            @Override
            public Object[] execute() throws LuaException {
                return new Object[] { FrameNBT.listFrames(world, pos, radius) };
            }
        });
    }
}
