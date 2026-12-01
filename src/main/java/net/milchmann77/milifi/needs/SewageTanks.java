package net.milchmann77.milifi.needs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.init.MilifiBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

/**
 * Wohin die Notdurft fliesst.
 *
 * Zuerst in die Abwasser-Ziele in der Naehe - in der Vorgabe der Sewage
 * Composter von Industrial Foregoing. Der muss nicht unter der Toilette
 * stehen, er kann irgendwo im Umkreis versteckt sein. Der naechste wird zuerst
 * gefuellt, was nicht mehr hineinpasst, geht zum naechsten. Erst danach kommen
 * die Tanks unter der Toilette dran. Steht ein solches Ziel in der Naehe, ist
 * die Toilette auch ohne Tank darunter nicht verstopft.
 *
 * Die Fluessigkeit ist keine eigene, sondern eine bereits vorhandene - in der
 * Vorgabe "sewage" aus Industrial Foregoing. Damit passt das Ergebnis direkt
 * in deren Kreislauf (Tierklaerer, Kompostierer) und es braucht weder eigene
 * Texturen noch einen eigenen Registrierungseintrag.
 *
 * Fehlt die Fluessigkeit, weil die Mod nicht da ist, wird trotzdem gespuelt -
 * es landet nur nichts im Tank. Die Warnung kommt genau einmal.
 *
 * Ausserdem: Ein Missgeschick im Wasser macht aus diesem Wasser Abwasser
 * (pollute).
 */
public final class SewageTanks {

    private static final Logger LOG = LogManager.getLogger("milifi");

    /**
     * So viele Ticks gilt eine Suche nach Abwasser-Zielen. Waehrend einer
     * Sitzung wird jeden Tick gefuellt - gesucht wird nur jede Sekunde.
     */
    private static final int SEARCH_TICKS = 20;

    /** Erst ohne Seite, dann alle sechs: manche Maschinen geben ihren Tank nur an bestimmten Seiten heraus. */
    private static final EnumFacing[] SIDES = {null, EnumFacing.UP, EnumFacing.DOWN,
            EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};

    private static boolean warnedAboutFluid;

    private static String[] namesFrom;
    private static Set<String> names = Collections.emptySet();

    /** Die letzten Suchen je Welt, Dimension und Toilette. */
    private static final Map<String, Found> FOUND = new HashMap<String, Found>();

    private static final class Found {

        final long time;
        final Set<String> names;
        final List<BlockPos> positions;

        Found(long time, Set<String> names, List<BlockPos> positions) {
            this.time = time;
            this.names = names;
            this.positions = positions;
        }
    }

    private SewageTanks() {
    }

    /** Die eingestellte Fluessigkeit, oder null wenn es sie nicht gibt. */
    @Nullable
    public static Fluid fluid() {
        String name = Milchmann77ConfigHandler.needsFluid;
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        Fluid fluid = FluidRegistry.getFluid(name.trim());
        if (fluid == null && !warnedAboutFluid) {
            warnedAboutFluid = true;
            LOG.warn("Notdurft: die Fluessigkeit \"{}\" ist nicht registriert. Die Toilette "
                    + "spuelt weiter, aber in keinen Tank. Industrial Foregoing liefert "
                    + "\"sewage\"; sonst trag unter \"Needs fluid?\" etwas anderes ein.", name);
        }
        return fluid;
    }

    /** Ob die eingestellte Fluessigkeit vorhanden ist. */
    public static boolean fluidAvailable() {
        return fluid() != null;
    }

    /**
     * Fuellt erst die Abwasser-Ziele in der Naehe, dann die Tanks unter der
     * Toilette.
     *
     * @return wie viele mB tatsaechlich angekommen sind
     */
    public static int push(World world, BlockPos toilet, int milliBuckets) {
        Fluid fluid = fluid();
        if (fluid == null || milliBuckets <= 0) {
            return 0;
        }
        List<IFluidHandler> handlers = new ArrayList<IFluidHandler>(targets(world, toilet, fluid));
        handlers.addAll(tanksBelow(world, toilet));
        return fill(handlers, fluid, milliBuckets);
    }

    /** Ob die Toilette irgendwohin abfliessen kann: ein Ziel in der Naehe oder ein Tank darunter. */
    public static boolean hasTank(World world, BlockPos toilet) {
        Fluid fluid = fluid();
        return (fluid != null && !targets(world, toilet, fluid).isEmpty()) || !tanksBelow(world, toilet).isEmpty();
    }

    /** Fuellt die Behaelter der Reihe nach - was nicht mehr passt, geht zum naechsten. */
    static int fill(List<IFluidHandler> handlers, Fluid fluid, int milliBuckets) {
        int accepted = 0;
        for (IFluidHandler handler : handlers) {
            if (accepted >= milliBuckets) {
                break;
            }
            accepted += Math.max(0, handler.fill(new FluidStack(fluid, milliBuckets - accepted), true));
        }
        return Math.min(accepted, milliBuckets);
    }

    /** Die Tanks ab dem Block unter der Toilette abwaerts, bis zur eingestellten Tiefe. */
    static List<IFluidHandler> tanksBelow(World world, BlockPos toilet) {
        List<IFluidHandler> tanks = new ArrayList<IFluidHandler>();
        int depth = Math.max(1, Milchmann77ConfigHandler.bladderTankSearchDepth);
        for (int i = 1; i <= depth; i++) {
            BlockPos pos = toilet.down(i);
            if (!world.isBlockLoaded(pos)) {
                break;
            }
            IFluidHandler handler = handlerAt(world, pos);
            if (handler != null) {
                tanks.add(handler);
            }
        }
        return tanks;
    }

    /** Der Fluessigkeitsanschluss an dieser Stelle, von oben betrachtet. */
    @Nullable
    public static IFluidHandler handlerAt(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return null;
        }
        if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.UP)) {
            return te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.UP);
        }
        // Manche Tanks melden nur die seitenlose Variante an.
        return te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
    }

    // ------------------------------------------------------------------
    // Abwasser-Ziele in der Naehe
    // ------------------------------------------------------------------

    /** Die Abwasser-Ziele im Umkreis, die diese Fluessigkeit nehmen - der naechste zuerst. */
    static List<IFluidHandler> targets(World world, BlockPos toilet, Fluid fluid) {
        Set<String> wanted = targetNames();
        if (wanted.isEmpty()) {
            return Collections.emptyList();
        }
        int radius = Math.max(1, Math.min(64, Milchmann77ConfigHandler.needsSewageTargetRadius));
        FluidStack probe = new FluidStack(fluid, 1);
        List<IFluidHandler> handlers = new ArrayList<IFluidHandler>();
        for (BlockPos pos : found(world, toilet, radius, wanted)) {
            // Die Suche kann eine Sekunde alt sein: steht dort noch dasselbe?
            if (!world.isBlockLoaded(pos) || !wanted.contains(nameAt(world, pos))) {
                continue;
            }
            IFluidHandler handler = handlerFor(world.getTileEntity(pos), probe);
            if (handler != null) {
                handlers.add(handler);
            }
        }
        return handlers;
    }

    /** Die Blocknamen aus der Config, klein geschrieben - neu gelesen, sobald sie sich aendern. */
    static Set<String> targetNames() {
        String[] lines = Milchmann77ConfigHandler.needsSewageTargets;
        if (lines != namesFrom) {
            Set<String> set = new HashSet<String>();
            if (lines != null) {
                for (String line : lines) {
                    if (line != null && !line.trim().isEmpty()) {
                        set.add(line.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
            names = Collections.unmodifiableSet(set);
            namesFrom = lines;
        }
        return names;
    }

    /**
     * Wo im Umkreis solche Bloecke stehen. Gesucht wird nur in geladenen Chunks,
     * und nur unter den Tile Entities - die Maschinen haben alle eine.
     */
    private static List<BlockPos> found(World world, BlockPos toilet, int radius, Set<String> wanted) {
        String key = System.identityHashCode(world) + "/" + world.provider.getDimension() + "/"
                + toilet.toLong() + "/" + radius;
        long now = world.getTotalWorldTime();
        Found cached = FOUND.get(key);
        if (cached != null && cached.names == wanted && now >= cached.time && now - cached.time < SEARCH_TICKS) {
            return cached.positions;
        }
        if (FOUND.size() > 256) {
            FOUND.clear();
        }
        List<BlockPos> candidates = new ArrayList<BlockPos>();
        for (int cx = (toilet.getX() - radius) >> 4; cx <= (toilet.getX() + radius) >> 4; cx++) {
            for (int cz = (toilet.getZ() - radius) >> 4; cz <= (toilet.getZ() + radius) >> 4; cz++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
                if (chunk == null) {
                    continue;   // nichts laden, nur weil jemand auf dem Klo sitzt
                }
                for (BlockPos pos : chunk.getTileEntityMap().keySet()) {
                    if (Math.abs(pos.getY() - toilet.getY()) > radius) {
                        continue;
                    }
                    if (wanted.contains(nameAt(world, pos))) {
                        candidates.add(pos.toImmutable());
                    }
                }
            }
        }
        List<BlockPos> positions = nearest(toilet, candidates, radius);
        FOUND.put(key, new Found(now, wanted, positions));
        return positions;
    }

    /** Der Name des Blocks an dieser Stelle, etwa "industrialforegoing:sewage_composter_solidifier". */
    private static String nameAt(World world, BlockPos pos) {
        ResourceLocation id = world.getBlockState(pos).getBlock().getRegistryName();
        return id == null ? "" : id.toString();
    }

    /** Die Stellen im Umkreis, die naechste zuerst. Gleich weite in fester Reihenfolge. */
    static List<BlockPos> nearest(final BlockPos toilet, Collection<BlockPos> candidates, int radius) {
        double max = (double) radius * radius;
        List<BlockPos> inside = new ArrayList<BlockPos>();
        for (BlockPos pos : candidates) {
            if (pos.distanceSq(toilet) <= max) {
                inside.add(pos);
            }
        }
        Collections.sort(inside, new Comparator<BlockPos>() {
            @Override
            public int compare(BlockPos a, BlockPos b) {
                int byDistance = Double.compare(a.distanceSq(toilet), b.distanceSq(toilet));
                return byDistance != 0 ? byDistance : Long.compare(a.toLong(), b.toLong());
            }
        });
        return inside;
    }

    /**
     * Ein Anschluss dieser Tile Entity, der die Fluessigkeit annimmt - oder null.
     * Probiert erst die seitenlose Abfrage, dann jede Seite: Maschinen mit
     * Seiten-Einstellung (wie die von Industrial Foregoing) geben ihren Tank
     * nur dort heraus, wo er eingestellt ist.
     */
    @Nullable
    static IFluidHandler handlerFor(@Nullable TileEntity te, FluidStack probe) {
        if (te == null || te.isInvalid()) {
            return null;
        }
        for (EnumFacing side : SIDES) {
            IFluidHandler handler;
            try {
                if (!te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side)) {
                    continue;
                }
                handler = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
            } catch (RuntimeException e) {
                continue;   // eine fremde Maschine, die bei einer Seite stolpert
            }
            if (handler != null && takes(handler, probe)) {
                return handler;
            }
        }
        return null;
    }

    /** Nimmt der Anschluss diese Fluessigkeit grundsaetzlich an - auch wenn er gerade voll ist? */
    static boolean takes(IFluidHandler handler, FluidStack probe) {
        try {
            IFluidTankProperties[] tanks = handler.getTankProperties();
            if (tanks != null) {
                for (IFluidTankProperties tank : tanks) {
                    if (tank != null && tank.canFill() && tank.canFillFluidType(probe)) {
                        return true;
                    }
                }
            }
            return handler.fill(probe.copy(), false) > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Missgeschick im Wasser
    // ------------------------------------------------------------------

    /**
     * Setzt einen Abwasserblock (eine Quelle) an pos - fuer eine Pfuetze, die
     * keinen Platz findet oder nirgends liegen bleiben kann. Luft, alles
     * Ersetzbare und eine Pfuetze weichen; Fluessigkeiten nicht.
     *
     * @return pos, oder null, wenn es dort nicht geht oder die Fluessigkeit fehlt
     */
    @Nullable
    public static BlockPos placeSewage(World world, BlockPos pos) {
        Fluid fluid = fluid();
        Block sewage = fluid == null ? null : fluid.getBlock();
        if (sewage == null || pos.getY() < 0 || pos.getY() > 255 || !world.isBlockLoaded(pos)) {
            return null;
        }
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block == sewage) {
            return pos;
        }
        if (state.getMaterial().isLiquid()
                || block != MilifiBlocks.puddle && !block.isReplaceable(world, pos)) {
            return null;
        }
        world.setBlockState(pos, sewage.getDefaultState(), 3);   // eine Quelle, kein Rinnsal
        return pos;
    }

    /**
     * Ein Missgeschick im Wasser: das Wasser, in dem der Spieler steht, wird zu
     * Abwasser - die Fuesse zuerst, sonst die Hoehe des Koerpers. Nur echtes
     * Wasser, keine anderen Fluessigkeiten. Steht er schon im Abwasser, bleibt
     * es dabei - es kommt nur nichts mehr hinzu.
     *
     * @param feet der Block, in dem die Fuesse stehen
     * @return wo jetzt das Abwasser ist, oder null: kein Wasser, abgeschaltet,
     *         oder die eingestellte Fluessigkeit hat keinen Block
     */
    @Nullable
    public static BlockPos pollute(World world, BlockPos feet) {
        if (!Milchmann77ConfigHandler.needsPolluteWater) {
            return null;
        }
        Fluid fluid = fluid();
        Block sewage = fluid == null ? null : fluid.getBlock();
        if (sewage == null) {
            return null;
        }
        Block atFeet = world.getBlockState(feet).getBlock();
        Block atBody = world.getBlockState(feet.up()).getBlock();
        int spot = waterSpot(atFeet, atBody, sewage);
        if (spot < 0) {
            return null;
        }
        BlockPos pos = spot == 0 ? feet : feet.up();
        if ((spot == 0 ? atFeet : atBody) != sewage) {
            world.setBlockState(pos, sewage.getDefaultState(), 3);   // eine Quelle, kein Rinnsal
        }
        return pos;
    }

    /**
     * 0: Wasser (oder schon Abwasser) an den Fuessen, 1: erst auf Hoehe des
     * Koerpers, -1: nichts davon.
     */
    static int waterSpot(Block feet, Block body, Block sewage) {
        if (isWater(feet) || feet == sewage) {
            return 0;
        }
        return isWater(body) || body == sewage ? 1 : -1;
    }

    /** Stehendes oder fliessendes Wasser - nichts anderes. */
    static boolean isWater(Block block) {
        return block == Blocks.WATER || block == Blocks.FLOWING_WATER;
    }
}
