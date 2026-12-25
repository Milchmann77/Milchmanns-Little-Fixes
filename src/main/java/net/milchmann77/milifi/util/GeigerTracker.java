package net.milchmann77.milifi.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.milchmann77.milifi.item.ItemGeigerCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Was der Geigerzaehler in Bloecken und bei Entities findet: Der Client sieht
 * nicht, was in Kisten, Maschinen, Reaktoren oder Loren liegt und was andere
 * Spieler bei sich haben - also schaut der Server nach.
 *
 * Haelt ein Spieler einen Geigerzaehler, sieht der Server alle halbe Sekunde
 * in dessen Reichweite (geigerRange) nach - nur in geladenen Chunks, geladen
 * wird nichts:
 *
 * - die TileEntities, in denen strahlende Gegenstaende oder radioaktive
 *   Fluessigkeiten sind (RadiationSources.contents),
 * - die Entities, die Strahlendes dabeihaben (RadiationSources.carried):
 *   andere Spieler, Mobs mit etwas in der Hand oder am Leib, Loren, Esel und
 *   Lamas mit Satteltaschen, Bilderrahmen, fallende Bloecke. Nicht der Spieler
 *   selbst und nicht, was am Boden liegt - das sieht der Client selbst.
 *
 * Er schickt ihm (GeigerNetwork) je die naechsten, hoechstens MAX_SOURCES, mit
 * der hoechsten Stufe darin - so weit fliegen die Funken - und den staerksten
 * radioaktiven Elementen darin, hoechstens RadioactiveElements.MAX_PER_SOURCE:
 * deren Symbol schwebt zum Spieler. Der Client laesst sie dann gruen spruehen
 * und knacken (client/GeigerClient).
 */
public final class GeigerTracker {

    /** Alle so viele Ticks. */
    static final int INTERVAL = 10;

    /** So viele Bloecke und so viele Entities schickt der Server hoechstens, je die naechsten. */
    public static final int MAX_SOURCES = 64;

    /**
     * Was gefunden wurde: wo (Bloecke als ihre Position, Entities als ihre
     * Nummer), je die hoechste Stufe (Element.Radiation) und die Ordnungszahlen
     * der staerksten Elemente darin. Bis 26w51 standen die Bloecke als
     * BlockPos.toLong darin - mit nur 12 Bit fuer y zeigte der Zaehler in einer
     * Cubic-Chunks-Welt ueber Y 2047 (Ende bei 59.000) in die falsche Hoehe.
     */
    static final class Found {
        /** Die Bloecke (leer, wenn es Entities sind). */
        final BlockPos[] blocks;
        /** Die Nummern der Entities (leer, wenn es Bloecke sind). */
        final int[] ids;
        final byte[] levels;
        final byte[][] elements;

        Found(BlockPos[] blocks, int[] ids, byte[] levels, byte[][] elements) {
            this.blocks = blocks;
            this.ids = ids;
            this.levels = levels;
            this.elements = elements;
        }
    }

    private static final BlockPos[] NO_BLOCKS = new BlockPos[0];
    private static final int[] NO_IDS = new int[0];

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase != TickEvent.Phase.END || player.world.isRemote || !(player instanceof EntityPlayerMP)
                || !Milchmann77ConfigHandler.geigerItems || player.ticksExisted % INTERVAL != 0
                || !ItemGeigerCounter.isActive(player)) {
            return;
        }
        try {
            int range = Math.max(4, Milchmann77ConfigHandler.geigerRange);
            double eye = player.posY + player.getEyeHeight();
            Found blocks = scan(player.world, player.posX, eye, player.posZ, range);
            Found entities = scanEntities(player.world, player, player.posX, eye, player.posZ, range);
            GeigerNetwork.send((EntityPlayerMP) player, player.dimension, blocks.blocks, blocks.levels,
                    blocks.elements, entities.ids, entities.levels, entities.elements);
        } catch (RuntimeException | LinkageError e) {
            TickGuard.fail("Geigerzaehler (Server)", e);
        }
    }

    // ------------------------------------------------------------------
    // Bloecke mit Inhalt
    // ------------------------------------------------------------------

    /** Die Bloecke mit strahlendem Inhalt im Umkreis, die naechsten zuerst. */
    static Found scan(World world, double x, double y, double z, int range) {
        List<TileEntity> candidates = new ArrayList<TileEntity>();
        int cx0 = MathHelper.floor(x - range) >> 4;
        int cx1 = MathHelper.floor(x + range) >> 4;
        int cz0 = MathHelper.floor(z - range) >> 4;
        int cz1 = MathHelper.floor(z + range) >> 4;
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
                if (chunk != null) {
                    candidates.addAll(chunk.getTileEntityMap().values());
                }
            }
        }
        return pick(candidates, x, y, z, range);
    }

    /** Aus diesen TileEntities die in Reichweite mit strahlendem Inhalt, die naechsten zuerst. */
    static Found pick(Collection<TileEntity> candidates, final double x, final double y, final double z, int range) {
        double r2 = (double) range * range;
        final List<TileEntity> found = new ArrayList<TileEntity>();
        final List<Element.Radiation> levels = new ArrayList<Element.Radiation>();
        for (TileEntity te : candidates) {
            if (te == null || te.isInvalid() || distance2(te.getPos(), x, y, z) > r2) {
                continue;
            }
            Element.Radiation level = RadiationSources.contents(te).strongest();
            if (level != Element.Radiation.NONE) {
                found.add(te);
                levels.add(level);
            }
        }
        List<Integer> order = nearest(found.size(), i -> distance2(found.get(i).getPos(), x, y, z));
        int count = Math.min(found.size(), MAX_SOURCES);
        BlockPos[] positions = new BlockPos[count];
        byte[] strongest = new byte[count];
        byte[][] elements = new byte[count][];
        for (int i = 0; i < count; i++) {
            TileEntity te = found.get(order.get(i));
            positions[i] = te.getPos().toImmutable();
            strongest[i] = (byte) levels.get(order.get(i)).ordinal();
            // Nur fuer die, die der Client bekommt, noch einmal hinein - jetzt mit den Elementen.
            Map<Element, Dose> inside = new EnumMap<Element, Dose>(Element.class);
            RadiationSources.contents(te, inside);
            elements[i] = RadioactiveElements.strongest(inside);
        }
        return new Found(positions, NO_IDS, strongest, elements);
    }

    // ------------------------------------------------------------------
    // Entities
    // ------------------------------------------------------------------

    /** Die Entities mit Strahlendem dabei im Umkreis, die naechsten zuerst - ohne holder selbst. */
    static Found scanEntities(World world, @Nullable final Entity holder, double x, double y, double z, int range) {
        AxisAlignedBB box = new AxisAlignedBB(x - range, y - range, z - range, x + range, y + range, z + range);
        List<Entity> candidates = world.getEntitiesInAABBexcluding(holder, box,
                entity -> entity != null && !(entity instanceof EntityItem) && !entity.isDead
                        && !(entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator()));
        return pickEntities(candidates, x, y, z, range);
    }

    /** Aus diesen Entities die in Reichweite, die Strahlendes dabeihaben, die naechsten zuerst. */
    static Found pickEntities(Collection<Entity> candidates, final double x, final double y, final double z,
                              int range) {
        double r2 = (double) range * range;
        final List<Entity> found = new ArrayList<Entity>();
        final List<Element.Radiation> levels = new ArrayList<Element.Radiation>();
        for (Entity entity : candidates) {
            if (entity == null || entity.isDead || distance2(entity, x, y, z) > r2) {
                continue;
            }
            Element.Radiation level = RadiationSources.carried(entity, null).strongest();
            if (level != Element.Radiation.NONE) {
                found.add(entity);
                levels.add(level);
            }
        }
        List<Integer> order = nearest(found.size(), i -> distance2(found.get(i), x, y, z));
        int count = Math.min(found.size(), MAX_SOURCES);
        int[] ids = new int[count];
        byte[] strongest = new byte[count];
        byte[][] elements = new byte[count][];
        for (int i = 0; i < count; i++) {
            Entity entity = found.get(order.get(i));
            ids[i] = entity.getEntityId();
            strongest[i] = (byte) levels.get(order.get(i)).ordinal();
            Map<Element, Dose> carried = new EnumMap<Element, Dose>(Element.class);
            RadiationSources.carried(entity, carried);
            elements[i] = RadioactiveElements.strongest(carried);
        }
        return new Found(NO_BLOCKS, ids, strongest, elements);
    }

    // ------------------------------------------------------------------

    /** Die Nummern 0 .. count-1, nach dem Abstand, den distance angibt, die naechsten zuerst. */
    static List<Integer> nearest(int count, final java.util.function.IntToDoubleFunction distance) {
        List<Integer> order = new ArrayList<Integer>(count);
        for (int i = 0; i < count; i++) {
            order.add(i);
        }
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Double.compare(distance.applyAsDouble(a), distance.applyAsDouble(b));
            }
        });
        return order;
    }

    static double distance2(BlockPos pos, double x, double y, double z) {
        double dx = pos.getX() + 0.5D - x;
        double dy = pos.getY() + 0.5D - y;
        double dz = pos.getZ() + 0.5D - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Zur Mitte der Entity. */
    static double distance2(Entity entity, double x, double y, double z) {
        double dx = entity.posX - x;
        double dy = entity.posY + entity.height * 0.5D - y;
        double dz = entity.posZ - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Liegt in dieser TileEntity etwas Strahlendes - als Gegenstand oder im Tank? */
    static boolean radioactive(TileEntity te) {
        return RadiationSources.contents(te).any();
    }
}
