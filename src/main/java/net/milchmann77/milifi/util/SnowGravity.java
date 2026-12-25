package net.milchmann77.milifi.util;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.entity.EntityFallingSnow;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Schnee unterliegt der Schwerkraft.
 *
 * Eine Schneeschicht oder ein Schneeblock ohne Halt faellt wie Sand. Ein
 * Schneeblock hat Halt, solange unter ihm nichts ist, durch das Sand fiele
 * (Luft, Feuer, Wasser, Lava) - wie Sand bleibt er also auch auf einer Fackel
 * oder einem Zaun stehen. Eine Schneeschicht hat Halt, wo Minecraft sie
 * hinsetzen liesse: auf einer festen Oberseite, auf Laub oder auf einer
 * vollen Schicht.
 *
 * Unten angekommen (land):
 *   - Auf einer Schneeschicht addieren sich die Schichten: 5 + 6 sind ein
 *     voller Block und 3 obendrauf.
 *   - Wo Schnee liegen kann, bleibt er liegen.
 *   - Sonst - auf einer Fackel, einem Setzling, einer Blume, einem Zaun,
 *     einer Stufe, im Wasser - zerfaellt er in Schneebaelle, so viele wie
 *     beim Abbauen: eine Schicht mit n Schichten gibt n + 1, ein Schneeblock
 *     snowBlockSnowballs. In Lava verdampft er.
 * Eine Schicht ohne Halt, die auch nicht fallen kann (jemand hat ihr eine
 * Fackel untergeschoben), zerfaellt gleich an Ort und Stelle - Minecraft
 * liesse sie einfach verschwinden.
 *
 * Gemerkt wird das ueber NeighborNotifyEvent. Es kommt, bevor die Nachbarn
 * von einer Aenderung erfahren - also bevor Minecraft eine Schicht ohne Halt
 * selbst entfernt (BlockSnow.neighborChanged, ohne Drops). Was dabei wieder
 * Bloecke aendert (der Schnee darueber verliert ja auch seinen Halt), kommt
 * auf eine Liste und wird nacheinander erledigt statt ineinander: Auch eine
 * hohe Saeule aus Schneebloecken bringt so den Stapel nicht zum Ueberlaufen.
 * Nur eine Schicht darueber muss sofort dran, sonst entfernt Minecraft sie,
 * bevor die Liste bei ihr ist - das geht ineinander, aber nur so tief, wie
 * Schichten direkt aufeinanderliegen. Schnee, der schon ohne Halt herumliegt,
 * faellt erst, wenn sich unter oder an ihm etwas aendert - beim Laden einer
 * Welt stuerzt also nichts ein.
 *
 * Ausserdem hier: Ein Schneeblock gibt beim Abbauen snowBlockSnowballs
 * Schneebaelle statt 4, und dafuer gibt es das Rezept aus 4 Schneebaellen
 * nicht mehr - sonst liessen sich Schneebaelle aus dem Nichts vermehren. Was
 * andere Mods aus Schneebaellen pressen, gleicht compat/SnowBlockValue an.
 */
public final class SnowGravity {

    /** So weit um fallenden Schnee muss alles geladen sein, sonst faellt er sofort, wie Sand. */
    static final int LOADED_RADIUS = 32;

    /** Schnee, der nachzusehen ist - der Reihe nach statt ineinander. */
    private static final ArrayDeque<Pending> QUEUE = new ArrayDeque<Pending>();

    /** Wird die Liste gerade abgearbeitet? Dann nur draufsetzen. */
    private static boolean busy;

    private SnowGravity() {
    }

    // ------------------------------------------------------------------
    // Halt verloren?
    // ------------------------------------------------------------------

    /**
     * Ein Block hat sich geaendert: Ist er selbst Schnee (gerade gesetzt, etwa
     * ein Schneeblock in die Luft), oder liegt Schnee auf ihm, wird
     * nachgesehen, ob der noch Halt hat.
     */
    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        World world = event.getWorld();
        // Das Event kommt bei jeder Blockaenderung - zuerst das Billigste pruefen.
        // fallInstantly: Die Welt wird gerade erzeugt, da faellt nichts.
        if (world.isRemote || !Milchmann77ConfigHandler.snowGravity || BlockFalling.fallInstantly) {
            return;
        }
        BlockPos pos = event.getPos();
        if (isSnow(event.getState())) {
            QUEUE.add(new Pending(world, pos.toImmutable()));
        }
        if (event.getNotifiedSides().contains(EnumFacing.UP)) {
            BlockPos up = pos.up();
            IBlockState above = inside(world, up) ? world.getBlockState(up) : null;
            if (busy && above != null && above.getBlock() == Blocks.SNOW_LAYER) {
                // Gleich nach diesem Event entfernt Minecraft eine Schicht ohne Halt -
                // also jetzt, nicht erst, wenn die Liste bei ihr ist.
                check(world, up);
            } else if (isSnow(above)) {
                QUEUE.add(new Pending(world, up));
            }
        }
        if (busy || QUEUE.isEmpty()) {
            return;
        }
        busy = true;
        try {
            Pending next;
            while ((next = QUEUE.poll()) != null) {
                check(next.world, next.pos);
            }
        } finally {
            busy = false;
            QUEUE.clear();   // nach einem Fehler nichts Altes in den naechsten Aufruf mitnehmen
        }
    }

    /** Hat der Schnee an pos noch Halt? Sonst faellt er - oder zerfaellt, wo er nicht fallen kann. */
    static void check(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) {
            return;
        }
        IBlockState state = world.getBlockState(pos);
        boolean block = state.getBlock() == Blocks.SNOW;
        if (!block && state.getBlock() != Blocks.SNOW_LAYER) {
            return;   // inzwischen etwas anderes
        }
        BlockPos down = pos.down();
        if (!world.isOutsideBuildHeight(down) && !world.isBlockLoaded(down)) {
            return;   // darunter nicht geladen (Cubic Chunks) - nicht raten, nichts anfassen
        }
        if (!block && Blocks.SNOW_LAYER.canPlaceBlockAt(world, pos)) {
            return;   // die Schicht hat Halt
        }
        if (inside(world, down) && BlockFalling.canFallThrough(world.getBlockState(down))) {
            fall(world, pos, state);
        } else if (!block) {
            // Kein Halt, aber auch kein Platz zum Fallen. Liegt darunter eine
            // Schicht, kommt sie auf die drauf, sonst zerfaellt sie hier.
            world.setBlockToAir(pos);
            land(world, pos, state);
        }
    }

    /**
     * Der Schnee an pos faellt: als fallender Block - am Rand des Geladenen
     * sofort, wie Sand. Ist dort der Boden nicht zu sehen (nicht geladen), faellt
     * er doch als Block; der wartet, bis die Gegend geladen ist.
     */
    static void fall(World world, BlockPos pos, IBlockState state) {
        world.setBlockToAir(pos);   // meldet auch den Schnee darueber
        int r = LOADED_RADIUS;
        BlockPos target = world.isAreaLoaded(pos.add(-r, -r, -r), pos.add(r, r, r)) ? null : bottom(world, pos);
        if (target != null) {
            land(world, target, state);
        } else {
            world.spawnEntity(new EntityFallingSnow(world, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, state));
        }
    }

    /**
     * Wo Schnee von from aus sofort landet: auf dem Ersten, durch das Sand
     * nicht fiele - oder in einer Fluessigkeit. Null, wenn es dazwischen nicht
     * geladen ist.
     */
    @Nullable
    static BlockPos bottom(World world, BlockPos from) {
        BlockPos pos = from;
        while (true) {
            BlockPos below = pos.down();
            if (world.isOutsideBuildHeight(below)) {
                return pos;   // unten aus der Welt: hier zerfaellt er
            }
            if (!world.isBlockLoaded(below)) {
                return null;
            }
            IBlockState state = world.getBlockState(below);
            if (state.getMaterial().isLiquid()) {
                return below;
            }
            if (!BlockFalling.canFallThrough(state)) {
                return pos;
            }
            pos = below;
        }
    }

    // ------------------------------------------------------------------
    // Gelandet
    // ------------------------------------------------------------------

    /**
     * Fallender Schnee kommt an pos an. Liegt dort - oder direkt darunter -
     * eine Schneeschicht, addieren sich die Schichten. Sonst bleibt er liegen,
     * wo Schnee liegen kann, und zerfaellt anderswo in Schneebaelle.
     */
    public static void land(World world, BlockPos pos, IBlockState snow) {
        if (!inside(world, pos)) {
            return;   // aus der Welt gefallen
        }
        BlockPos at = pos;
        IBlockState here = world.getBlockState(at);
        // Faellt eine Saeule auf einmal, kann der Schnee darunter im selben Tick
        // angekommen sein und nun dort stehen, wo dieser hier gelandet ist - dann
        // kommt dieser obendrauf.
        while (here.getBlock() == Blocks.SNOW && inside(world, at.up())) {
            at = at.up();
            here = world.getBlockState(at);
        }
        if (here.getMaterial().isLiquid()) {
            if (here.getMaterial() == Material.LAVA) {
                world.playEvent(1501, at, 0);   // zischt und verdampft
            } else {
                breakUp(world, at, snow);
            }
            return;
        }
        if (here.getBlock().isAir(here, world, at) && inside(world, at.down())) {
            // Oberhalb einer Schicht angekommen (sofort gefallen oder ohne Halt):
            // dann auf die Schicht.
            IBlockState below = world.getBlockState(at.down());
            if (below.getBlock() == Blocks.SNOW_LAYER) {
                at = at.down();
                here = below;
            }
        }
        if (here.getBlock() == Blocks.SNOW_LAYER) {
            addLayers(world, at, here.getValue(BlockSnow.LAYERS).intValue() + layers(snow));
            return;
        }
        if (canLie(world, at, snow)) {
            boolean fire = here.getBlock() == Blocks.FIRE;
            world.setBlockState(at, snow.getBlock() == Blocks.SNOW_LAYER && layers(snow) == SnowColumn.LAYERS_PER_BLOCK
                    ? full() : snow, 3);
            if (fire) {
                world.playEvent(1009, at, 0);   // Feuer geloescht
            }
            return;
        }
        breakUp(world, at, snow);
    }

    /**
     * So viele Schichten an at, wo schon eine Schicht liegt: Was einen Block
     * voll macht, wird einer, der Rest kommt obendrauf - auf eine Schicht, die
     * dort liegt, oder als neue Schicht. Ist oben kein Platz, zerfaellt der
     * Rest in Schneebaelle.
     */
    static void addLayers(World world, BlockPos at, int layers) {
        BlockPos pos = at;
        int left = layers;
        while (left > SnowColumn.LAYERS_PER_BLOCK) {
            world.setBlockState(pos, full(), 3);
            left -= SnowColumn.LAYERS_PER_BLOCK;
            pos = pos.up();
            if (!inside(world, pos)) {
                breakUp(world, pos.down(), SnowColumn.layers(left));   // oben aus der Welt
                return;
            }
            IBlockState up = world.getBlockState(pos);
            if (up.getBlock() == Blocks.SNOW_LAYER) {
                left += up.getValue(BlockSnow.LAYERS).intValue();
                continue;
            }
            IBlockState rest = SnowColumn.layers(left);
            if (!canLie(world, pos, rest)) {
                breakUp(world, pos, rest);
                return;
            }
            break;
        }
        world.setBlockState(pos, left == SnowColumn.LAYERS_PER_BLOCK ? full() : SnowColumn.layers(left), 3);
    }

    /**
     * Kann dieser Schnee an pos liegen bleiben? Ein Schneeblock wie Sand, eine
     * Schicht nur, wo Minecraft sie hinsetzen liesse.
     */
    static boolean canLie(World world, BlockPos pos, IBlockState snow) {
        return inside(world, pos.down())
                && world.mayPlace(snow.getBlock(), pos, true, EnumFacing.UP, null)
                && !BlockFalling.canFallThrough(world.getBlockState(pos.down()));
    }

    /** Schnee, der nicht liegen bleiben kann, zerfaellt in Schneebaelle - so viele wie beim Abbauen. */
    public static void breakUp(World world, BlockPos pos, IBlockState snow) {
        world.playEvent(2001, pos, Block.getStateId(snow));
        for (int left = snowballs(snow); left > 0; left -= 16) {
            Block.spawnAsEntity(world, pos, new ItemStack(Items.SNOWBALL, Math.min(left, 16)));
        }
    }

    /** So viele Schneebaelle gibt dieser Schnee beim Abbauen. */
    static int snowballs(IBlockState snow) {
        return snow.getBlock() == Blocks.SNOW ? Milchmann77ConfigHandler.snowBlockSnowballs : layers(snow) + 1;
    }

    /** Wie viele Schichten das sind - ein Schneeblock zaehlt 8. */
    static int layers(IBlockState snow) {
        return snow.getBlock() == Blocks.SNOW ? SnowColumn.LAYERS_PER_BLOCK
                : snow.getValue(BlockSnow.LAYERS).intValue();
    }

    /** Ein voller Block Schnee: ein Schneeblock - oder 8 Schichten, wenn daraus keiner werden soll. */
    static IBlockState full() {
        return Milchmann77ConfigHandler.snowCompactLayers ? Blocks.SNOW.getDefaultState()
                : SnowColumn.layers(SnowColumn.LAYERS_PER_BLOCK);
    }

    /**
     * Liegt pos in der Welt und ist geladen? Die Grenzen fragt
     * isOutsideBuildHeight - Cubic Chunks verschiebt sie (Welten mit Hoehen unter
     * 0 und ueber 255), und dort ist auch nicht jeder Wuerfel einer Spalte
     * geladen. Was nicht geladen ist, wird nicht angefasst, sonst laedt es sich.
     */
    static boolean inside(World world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.isBlockLoaded(pos);
    }

    /** Minecrafts Schneeschicht oder Schneeblock. */
    public static boolean isSnow(@Nullable IBlockState state) {
        return state != null && (state.getBlock() == Blocks.SNOW_LAYER || state.getBlock() == Blocks.SNOW);
    }

    // ------------------------------------------------------------------
    // 16 Schneebaelle je Schneeblock - und kein Rezept aus 4
    // ------------------------------------------------------------------

    /**
     * Ein Schneeblock gibt beim Abbauen snowBlockSnowballs Schneebaelle statt
     * 4 - auch wenn er im Licht schmilzt oder gesprengt wird. Mit Behutsamkeit
     * bleibt er ein Schneeblock.
     */
    @SubscribeEvent
    public static void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
        if (event.getState().getBlock() != Blocks.SNOW || event.isSilkTouching() || event.getWorld().isRemote) {
            return;
        }
        List<ItemStack> drops = event.getDrops();
        boolean found = false;
        for (Iterator<ItemStack> it = drops.iterator(); it.hasNext();) {
            if (it.next().getItem() == Items.SNOWBALL) {
                it.remove();
                found = true;
            }
        }
        if (!found) {
            return;
        }
        int count = Milchmann77ConfigHandler.snowBlockSnowballs;
        if (event.getDropChance() >= 1.0F) {
            for (int left = count; left > 0; left -= 16) {
                drops.add(new ItemStack(Items.SNOWBALL, Math.min(left, 16)));
            }
        } else {
            // Bei einer Explosion wird jeder Stapel einzeln ausgewuerfelt - also einzeln.
            for (int i = 0; i < count; i++) {
                drops.add(new ItemStack(Items.SNOWBALL));
            }
        }
    }

    /**
     * Das Rezept 4 Schneebaelle zu einem Schneeblock wird durch eines ersetzt,
     * das nie passt (NoRecipe). Ganz entfernen geht nicht: Minecrafts
     * Rezeptbuch-Fortschritt fuer den Schneeblock verweist darauf und liesse
     * sich sonst nicht laden.
     */
    @SubscribeEvent
    public static void onRecipes(RegistryEvent.Register<IRecipe> event) {
        if (!Milchmann77ConfigHandler.snowBlockRecipe) {
            event.getRegistry().register(new NoRecipe(new ResourceLocation("minecraft", "snow")));
        }
    }

    /**
     * Ein Rezept, das nie passt und nichts ergibt. isDynamic haelt es aus dem
     * Rezeptbuch heraus, JEI kennt die Klasse nicht und zeigt es nicht. Der Name
     * wird direkt gesetzt - ueber IForgeRegistryEntry.Impl gaebe es eine Warnung,
     * weil er mit minecraft: statt milifi: anfaengt. Auch fuer die Werkbank-Rezepte
     * der Immersive-Vehicles-Packs (compat/iv/IvRecipes).
     */
    public static final class NoRecipe implements IRecipe {

        private ResourceLocation name;

        public NoRecipe(ResourceLocation name) {
            this.name = name;
        }

        @Override
        public IRecipe setRegistryName(ResourceLocation name) {
            this.name = name;
            return this;
        }

        @Override
        public ResourceLocation getRegistryName() {
            return this.name;
        }

        @Override
        public Class<IRecipe> getRegistryType() {
            return IRecipe.class;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return false;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canFit(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isDynamic() {
            return true;
        }
    }

    /** Eine Stelle, die nachzusehen ist. */
    private static final class Pending {

        final World world;
        final BlockPos pos;

        Pending(World world, BlockPos pos) {
            this.world = world;
            this.pos = pos;
        }
    }
}
