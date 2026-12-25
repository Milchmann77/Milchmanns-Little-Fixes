package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

/**
 * Wo es strahlt: radioaktive Gegenstaende am Boden, gesetzte radioaktive
 * Bloecke (RadiationBlocks), TileEntities mit Strahlendem darin - Kisten,
 * Maschinen, Reaktoren, Tanks mit Radon - und Entities, die Strahlendes
 * dabeihaben: der Spieler mit Uran in der Tasche bestrahlt die anderen, der
 * Zombie mit dem Plutoniumbarren in der Hand alle um sich herum.
 *
 * Wie weit etwas reicht, haengt an seiner Stufe (Element.Radiation, bei IC2
 * nach dessen Dauer): schwach 3, mittel 5, stark 8, extrem 12 Bloecke
 * (radiationRanges in der Config). Eine Kiste mit Thorium und Radon reicht fuer
 * das Radon 12 Bloecke weit, fuer das Thorium 3 - darum je Stufe die staerkste
 * Dosis (Emission). Ein Block strahlt so weit wie ein Barren, aber neunmal so
 * stark.
 *
 * Was ankommt (exposure): die staerkste Dosis aller Quellen, die nah genug sind
 * und zwischen denen und dem Ziel nichts abschirmt (RadiationShielding).
 */
public final class RadiationSources {

    /** So weit reichen die Stufen ohne Config: schwach, mittel, stark, extrem. */
    static final int[] DEFAULT_RANGES = {3, 5, 8, 12};

    /** Mehr als so weit strahlt nichts, egal was in der Config steht. */
    public static final int MAX_RANGE = 32;

    /** Mehr Plaetze je Inventar sieht niemand an - es gibt Mods mit Tausenden. */
    public static final int MAX_SLOTS = 4096;

    private RadiationSources() {
    }

    /** Wie weit diese Stufe strahlt, in Bloecken. */
    public static int range(Element.Radiation level) {
        if (level == null || level == Element.Radiation.NONE) {
            return 0;
        }
        int index = level.ordinal() - 1;
        int[] ranges = Milchmann77ConfigHandler.radiationRanges;
        int range = ranges != null && index < ranges.length ? ranges[index] : DEFAULT_RANGES[index];
        return MathHelper.clamp(range, 0, MAX_RANGE);
    }

    /** Die groesste Reichweite aller Stufen. */
    public static int maxRange() {
        int max = 0;
        for (Element.Radiation level : Element.Radiation.values()) {
            max = Math.max(max, range(level));
        }
        return max;
    }

    // ------------------------------------------------------------------
    // Was eine Quelle abgibt
    // ------------------------------------------------------------------

    /** Je Stufe die staerkste Dosis darin. */
    public static final class Emission {
        private final Dose[] byLevel = new Dose[Element.Radiation.values().length];

        public static Emission of(Dose dose) {
            Emission emission = new Emission();
            emission.add(dose);
            return emission;
        }

        public void add(Dose dose) {
            if (dose == null || !dose.any()) {
                return;
            }
            int level = dose.level().ordinal();
            byLevel[level] = byLevel[level] == null ? dose : byLevel[level].max(dose);
        }

        public boolean any() {
            for (Dose dose : byLevel) {
                if (dose != null) {
                    return true;
                }
            }
            return false;
        }

        /** Die hoechste Stufe darin - so weit fliegen die Funken. */
        public Element.Radiation strongest() {
            for (int i = byLevel.length - 1; i > 0; i--) {
                if (byLevel[i] != null) {
                    return Element.Radiation.values()[i];
                }
            }
            return Element.Radiation.NONE;
        }

        /** Die staerkste Dosis von dem, was so weit reicht (Abstand in Bloecken). */
        public Dose reaching(double distance) {
            Dose best = Dose.NONE;
            for (int i = 1; i < byLevel.length; i++) {
                if (byLevel[i] != null && distance <= range(Element.Radiation.values()[i])) {
                    best = best.max(byLevel[i]);
                }
            }
            return best;
        }
    }

    /** Eine Quelle: ihr Mittelpunkt, ihr Block (der zaehlt beim Abschirmen nicht mit) und was sie abgibt. */
    public static final class Source {
        public final double x;
        public final double y;
        public final double z;
        @Nullable
        public final BlockPos cell;
        public final Emission emission;

        public Source(double x, double y, double z, @Nullable BlockPos cell, Emission emission) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.cell = cell;
            this.emission = emission;
        }

        public double distance2(double px, double py, double pz) {
            double dx = x - px;
            double dy = y - py;
            double dz = z - pz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    // ------------------------------------------------------------------
    // Was ankommt
    // ------------------------------------------------------------------

    /**
     * Die staerkste Dosis, die bei (x, y, z) ankommt: von jeder Quelle, was so
     * weit reicht - wenn auf dem Weg nichts abschirmt.
     */
    public static Dose exposure(List<Source> sources, double x, double y, double z, Predicate<BlockPos> shields) {
        Dose best = Dose.NONE;
        for (Source source : sources) {
            Dose dose = source.emission.reaching(Math.sqrt(source.distance2(x, y, z)));
            if (!dose.any() || (best.any() && best.max(dose) == best)) {
                continue;   // nichts, oder nicht staerker als was schon ankommt - der Strahl spart sich
            }
            if (!RadiationShielding.blocked(shields, source.x, source.y, source.z, x, y, z, source.cell)) {
                best = best.max(dose);
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // Suche in der Welt
    // ------------------------------------------------------------------

    /**
     * Alle Quellen im Umkreis: Gegenstaende am Boden, Bloecke, TileEntities und
     * Entities mit Strahlendem dabei - ausser self, dessen eigenes Inventar
     * ueber ElementRadiation zaehlt. Nur Geladenes.
     */
    public static List<Source> around(World world, double x, double y, double z, int range, @Nullable Entity self) {
        List<Source> found = new ArrayList<Source>();
        items(world, x, y, z, range, found);
        blocks(world, x, y, z, range, found);
        tileEntities(world, x, y, z, range, found);
        entities(world, x, y, z, range, self, found);
        return found;
    }

    /** So lange gilt, was eine Entity dabeihat - Mobs fragen in Gruppen nach demselben Spieler. */
    static final int CARRIED_CACHE_TICKS = 20;

    /** Je Entity: {Weltzeit, Emission}. */
    private static final Map<Entity, Object[]> CARRIED = new WeakHashMap<Entity, Object[]>();

    /**
     * Entities im Umkreis, die Strahlendes dabeihaben (carried): Spieler, Mobs,
     * Loren, Tiere mit Satteltaschen, Rahmen, fallende Bloecke - ausser self
     * und Zuschauern. Gegenstaende am Boden sind eine Quelle fuer sich (items).
     * Die Strahlung geht von der Mitte der Entity aus.
     */
    public static void entities(World world, double x, double y, double z, int range, @Nullable Entity self, List<Source> into) {
        AxisAlignedBB box = new AxisAlignedBB(x - range, y - range, z - range, x + range, y + range, z + range);
        double r2 = (double) range * range;
        for (Entity entity : world.getEntitiesWithinAABBExcludingEntity(self, box)) {
            if (entity.isDead || entity instanceof EntityItem
                    || (entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator())) {
                continue;
            }
            Emission emission = carriedNow(entity);
            if (emission.any()) {
                Source source = new Source(entity.posX, entity.posY + entity.height * 0.5D, entity.posZ, null, emission);
                if (source.distance2(x, y, z) <= r2) {
                    into.add(source);
                }
            }
        }
    }

    /** carried(entity), fuer CARRIED_CACHE_TICKS gemerkt. */
    public static Emission carriedNow(Entity entity) {
        long now = entity.world.getTotalWorldTime();
        Object[] known = CARRIED.get(entity);
        if (known != null) {
            long time = (Long) known[0];
            if (now >= time && now - time < CARRIED_CACHE_TICKS) {
                return (Emission) known[1];
            }
        }
        Emission emission = carried(entity, null);
        CARRIED.put(entity, new Object[] {now, emission});
        return emission;
    }

    /** Wo ein Gegenstand am Boden strahlt: etwas ueber dem Boden, wo er schwebt. */
    public static Source item(EntityItem item, Dose dose) {
        return new Source(item.posX, item.posY + 0.25D, item.posZ, null, Emission.of(dose));
    }

    public static void items(World world, double x, double y, double z, int range, List<Source> into) {
        AxisAlignedBB box = new AxisAlignedBB(x - range, y - range, z - range, x + range, y + range, z + range);
        double r2 = (double) range * range;
        for (EntityItem item : world.getEntitiesWithinAABB(EntityItem.class, box)) {
            if (item.isDead) {
                continue;
            }
            Dose dose = RadioactiveItems.dose(item.getItem());
            if (dose.any()) {
                Source source = item(item, dose);
                if (source.distance2(x, y, z) <= r2) {
                    into.add(source);
                }
            }
        }
    }

    /** Gesetzte radioaktive Bloecke in der Kugel um (x, y, z), Abschnitt fuer Abschnitt der geladenen Chunks. */
    public static void blocks(World world, double x, double y, double z, int range, List<Source> into) {
        int cx = MathHelper.floor(x);
        int cy = MathHelper.floor(y);
        int cz = MathHelper.floor(z);
        double r2 = (range + 0.5D) * (range + 0.5D);
        for (int chunkX = (cx - range) >> 4; chunkX <= (cx + range) >> 4; chunkX++) {
            for (int chunkZ = (cz - range) >> 4; chunkZ <= (cz + range) >> 4; chunkZ++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
                int y0 = MathHelper.clamp(cy - range, 0, 255) >> 4;
                int y1 = MathHelper.clamp(cy + range, 0, 255) >> 4;
                for (int section = y0; section <= y1 && section < storages.length; section++) {
                    ExtendedBlockStorage storage = storages[section];
                    if (storage == Chunk.NULL_BLOCK_STORAGE || storage.isEmpty()) {
                        continue;
                    }
                    for (int ly = 0; ly < 16; ly++) {
                        int by = (section << 4) + ly;
                        double dy = by + 0.5D - y;
                        if (dy * dy > r2) {
                            continue;
                        }
                        for (int lz = 0; lz < 16; lz++) {
                            int bz = (chunkZ << 4) + lz;
                            double dz = bz + 0.5D - z;
                            if (dy * dy + dz * dz > r2) {
                                continue;
                            }
                            for (int lx = 0; lx < 16; lx++) {
                                int bx = (chunkX << 4) + lx;
                                double dx = bx + 0.5D - x;
                                if (dx * dx + dy * dy + dz * dz > r2) {
                                    continue;
                                }
                                IBlockState state = storage.get(lx, ly, lz);
                                Dose dose = RadiationBlocks.dose(state);
                                if (dose.any()) {
                                    BlockPos pos = new BlockPos(bx, by, bz);
                                    into.add(new Source(bx + 0.5D, by + 0.5D, bz + 0.5D, pos, Emission.of(dose)));
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** TileEntities mit Strahlendem darin, im Umkreis. */
    public static void tileEntities(World world, double x, double y, double z, int range, List<Source> into) {
        double r2 = (range + 0.5D) * (range + 0.5D);
        for (int chunkX = MathHelper.floor(x - range) >> 4; chunkX <= MathHelper.floor(x + range) >> 4; chunkX++) {
            for (int chunkZ = MathHelper.floor(z - range) >> 4; chunkZ <= MathHelper.floor(z + range) >> 4; chunkZ++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (TileEntity te : new ArrayList<TileEntity>(chunk.getTileEntityMap().values())) {
                    Source source = tileEntity(te);
                    if (source != null && source.distance2(x, y, z) <= r2) {
                        into.add(source);
                    }
                }
            }
        }
    }

    /** Die TileEntity als Quelle - null, wenn nichts Strahlendes darin ist. */
    @Nullable
    public static Source tileEntity(@Nullable TileEntity te) {
        if (te == null || te.isInvalid()) {
            return null;
        }
        Emission emission = contents(te);
        if (!emission.any()) {
            return null;
        }
        BlockPos pos = te.getPos();
        return new Source(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, pos, emission);
    }

    // ------------------------------------------------------------------
    // Was in einer TileEntity liegt
    // ------------------------------------------------------------------

    /**
     * Was in dieser TileEntity strahlt - als Gegenstand oder im Tank. Gefragt
     * wird das Inventar, wie Forge es anbietet (IItemHandler ohne Seite), dazu
     * IInventory und die Tanks; jede Frage fuer sich: Verschluckt sich eine
     * (manche Mods vertragen keine Anfrage ohne Seite), kommen die anderen
     * trotzdem dran.
     */
    public static Emission contents(final TileEntity te) {
        return contents(te, null);
    }

    /**
     * Wie contents(te) - und wenn elements nicht null ist, kommt dort je
     * radioaktivem Element darin die staerkste Dosis hinein (fuer das Symbol im
     * Geigerzaehler, GeigerTracker).
     */
    public static Emission contents(final TileEntity te, @Nullable final Map<Element, Dose> elements) {
        final Emission emission = new Emission();
        if (te instanceof IRadiationShielded) {
            return emission;   // Blei- und Wolframtruhe: nichts dringt nach aussen
        }
        ask(() -> {
            if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                items(te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null), emission, elements);
            }
            return true;
        });
        // Auch fragen, wenn es beides hat: manche bieten ohne Seite nur einen Teil an.
        if (te instanceof IInventory) {
            ask(() -> {
                items((IInventory) te, emission, elements);
                return true;
            });
        }
        ask(() -> {
            if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)) {
                fluids(te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null), emission, elements);
            }
            return true;
        });
        return emission;
    }

    // ------------------------------------------------------------------
    // Was eine Entity dabeihat
    // ------------------------------------------------------------------

    /**
     * Was eine Entity an Strahlendem dabeihat - fuer den Geigerzaehler
     * (GeigerTracker): was Spieler bei sich und Mobs in der Hand oder am Leib
     * haben, was in Loren und in den Satteltaschen von Eseln und Lamas liegt,
     * auch bei Entities anderer Mods mit Inventar oder Tank, das Bild im
     * Rahmen, der fallende Block. Gegenstaende am Boden nicht - die sind eine
     * Quelle fuer sich (items). Mit elements wie bei contents(te, elements).
     */
    public static Emission carried(final Entity entity, @Nullable final Map<Element, Dose> elements) {
        final Emission emission = new Emission();
        if (entity instanceof EntityItem) {
            return emission;
        }
        // Ohne Seite: bei Spielern das ganze Inventar, bei Mobs Haende und Ruestung, bei Loren und Tieren der Inhalt.
        boolean handler = ask(() -> {
            if (!entity.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                return false;
            }
            items(entity.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null), emission, elements);
            return true;
        });
        if (!handler && entity instanceof IInventory) {
            ask(() -> {
                items((IInventory) entity, emission, elements);
                return true;
            });
        }
        if (entity instanceof EntityItemFrame) {
            ask(() -> {
                add(((EntityItemFrame) entity).getDisplayedItem(), emission, elements);
                return true;
            });
        }
        if (entity instanceof EntityFallingBlock) {
            ask(() -> {
                IBlockState state = ((EntityFallingBlock) entity).getBlock();
                if (state != null) {
                    Dose dose = RadiationBlocks.dose(state);
                    emission.add(dose);
                    if (elements != null) {
                        RadioactiveElements.add(RadiationBlocks.element(state), dose, elements);
                    }
                }
                return true;
            });
        }
        ask(() -> {
            if (entity.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)) {
                fluids(entity.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null), emission, elements);
            }
            return true;
        });
        return emission;
    }

    /** Eine Frage an eine fremde TileEntity - wer sich dabei verschluckt, hat eben nichts. */
    private static boolean ask(BooleanSupplier question) {
        try {
            return question.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void items(@Nullable IItemHandler items, Emission into) {
        items(items, into, null);
    }

    public static void items(@Nullable IItemHandler items, Emission into, @Nullable Map<Element, Dose> elements) {
        if (items == null) {
            return;
        }
        int slots = Math.min(items.getSlots(), MAX_SLOTS);
        for (int i = 0; i < slots; i++) {
            add(items.getStackInSlot(i), into, elements);
        }
    }

    public static void items(IInventory inventory, Emission into) {
        items(inventory, into, null);
    }

    public static void items(IInventory inventory, Emission into, @Nullable Map<Element, Dose> elements) {
        int slots = Math.min(inventory.getSizeInventory(), MAX_SLOTS);
        for (int i = 0; i < slots; i++) {
            add(inventory.getStackInSlot(i), into, elements);
        }
    }

    public static void fluids(@Nullable IFluidHandler tanks, Emission into) {
        fluids(tanks, into, null);
    }

    public static void fluids(@Nullable IFluidHandler tanks, Emission into, @Nullable Map<Element, Dose> elements) {
        if (tanks == null) {
            return;
        }
        IFluidTankProperties[] properties = tanks.getTankProperties();
        if (properties == null) {
            return;
        }
        for (IFluidTankProperties tank : properties) {
            if (tank != null) {
                Dose dose = RadioactiveItems.dose(tank.getContents());
                into.add(dose);
                if (elements != null && dose.any()) {
                    RadioactiveElements.add(RadioactiveElements.of(tank.getContents()), dose, elements);
                }
            }
        }
    }

    /** Ein Stapel: seine Dosis, und mit elements auch seine Elemente. */
    static void add(ItemStack stack, Emission into, @Nullable Map<Element, Dose> elements) {
        Dose dose = RadioactiveItems.dose(stack);
        into.add(dose);
        if (elements != null && dose.any()) {
            RadioactiveElements.add(stack, dose, elements);
        }
    }
}
