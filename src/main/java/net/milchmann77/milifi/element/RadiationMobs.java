package net.milchmann77.milifi.element;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.milchmann77.milifi.util.RadiationBlocks;
import net.milchmann77.milifi.util.RadiationShielding;
import net.milchmann77.milifi.util.RadiationSources;
import net.milchmann77.milifi.util.RadioactiveItems;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Strahlung fuer alle Mobs, nicht nur fuer Spieler - nach denselben Regeln:
 *
 * - In der Naehe von Strahlendem (RadiationNearby): je Sekunde in Reichweite
 *   eine Sekunde Strahlenkrankheit mehr, weg davon eine weniger; Blei
 *   dazwischen schirmt ab. Dazu zaehlt auch, was Spieler und andere Mobs in
 *   der Naehe dabeihaben.
 * - Was sie in der Hand halten oder tragen (ElementRadiation): ein Zombie mit
 *   einem Uranbarren bestrahlt sich selbst.
 * - Ein vollstaendiger Hazmat-Anzug schuetzt auch einen Mob.
 *
 * Kein Mob ist immun: Nimmt einer den Effekt nicht an (der Wither nimmt gar
 * keine, ohne IC2 ist es Wither, und den nimmt das Wither-Skelett nicht),
 * bekommt er dieselben Treffer direkt (DIRECT, RadiationEffect.damage) - der
 * Enderdrache auch, obwohl er sonst nur von Spielern und Explosionen Schaden
 * nimmt.
 *
 * Damit das bei vielen Mobs nicht teuer wird: Jeder Mob kommt nur einmal je
 * Sekunde dran, verteilt ueber die 20 Ticks (nach seiner Nummer). Was in einem
 * Chunk-Abschnitt an radioaktiven Bloecken steht, wird einmal gesucht und fuer
 * 5 Sekunden gemerkt, was in den TileEntities eines Chunks liegt fuer 2
 * Sekunden - Mobs stehen meist in Gruppen.
 *
 * Was sich bewegt und strahlt (Gegenstaende am Boden, Spieler und Mobs mit
 * Strahlendem dabei, Loren ...), sammelt die Welt einmal je Sekunde aus ihrer
 * Entity-Liste (Cache.carriers) - frueher suchte jeder Mob dafuer zweimal die
 * Entities um sich herum ab, und das kostete bei vielen Mobs am meisten
 * (Spark-Profil vom 4.12.2026: 4,6 % der Server-Ticks). Wo eine solche Quelle
 * ist, wird erst beim Mob nachgesehen, also immer, wo sie gerade steht.
 */
public final class RadiationMobs {

    /** Einmal je Sekunde und Mob. */
    static final int INTERVAL = 20;

    /** So lange gilt, was in einem Abschnitt an Bloecken gefunden wurde. */
    static final int BLOCK_CACHE_TICKS = 100;
    /** So lange gilt, was in den TileEntities eines Chunks liegt. */
    static final int TILE_CACHE_TICKS = 40;

    /** Restdauer und Verstaerker des direkten Schadens fuer die, die den Effekt nicht annehmen. */
    private static final Map<EntityLivingBase, int[]> DIRECT = new WeakHashMap<EntityLivingBase, int[]>();

    /** Je Welt: was in Abschnitten und Chunks gefunden wurde. */
    private static final Map<World, Cache> CACHES = new WeakHashMap<World, Cache>();

    private RadiationMobs() {
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || !Milchmann77ConfigHandler.radiationMobs
                || !(Milchmann77ConfigHandler.radiationNearby || Milchmann77ConfigHandler.elementRadiation)) {
            return;
        }
        World world = event.world;
        long time = world.getTotalWorldTime();
        int slot = (int) (time % INTERVAL);
        Cache cache = null;
        List<Entity> entities = world.loadedEntityList;
        // Mit Index statt Iterator: stirbt einer, kommen seine Drops dazu - das darf die Schleife.
        for (int i = 0; i < entities.size(); i++) {
            Entity entity = entities.get(i);
            if (!(entity instanceof EntityLiving) || entity.isDead
                    || Math.floorMod(entity.getEntityId(), INTERVAL) != slot) {
                continue;
            }
            if (cache == null) {
                cache = cache(world, time);
            }
            try {
                tick((EntityLiving) entity, cache);
            } catch (RuntimeException | LinkageError e) {
                TickGuard.fail("Strahlung bei Mobs", e);
            }
        }
    }

    /** Eine Sekunde fuer diesen Mob. */
    static void tick(EntityLiving mob, Cache cache) {
        RadiationEffect effect = RadiationEffect.get();
        boolean shielded = effect.isProtected(mob);
        if (Milchmann77ConfigHandler.elementRadiation && !shielded) {
            Dose carried = Dose.NONE;
            for (ItemStack stack : mob.getEquipmentAndArmor()) {
                carried = carried.max(RadioactiveItems.dose(stack));
            }
            if (carried.any()) {
                irradiate(mob, carried.seconds * 20, carried.amplifier);
            }
        }
        if (Milchmann77ConfigHandler.radiationNearby) {
            NBTTagCompound data = mob.getEntityData();
            int seconds = data.getInteger(RadiationNearby.TAG);
            Dose exposure = exposure(mob, cache);
            RadiationNearby.Step step = RadiationNearby.step(seconds, exposure, exposure.any() && shielded);
            if (step.radiationTicks > 0) {
                irradiate(mob, step.radiationTicks, step.amplifier);
            }
            if (step.seconds > 0) {
                data.setInteger(RadiationNearby.TAG, step.seconds);
            } else if (data.hasKey(RadiationNearby.TAG)) {
                data.removeTag(RadiationNearby.TAG);
            }
        }
    }

    /**
     * Bestrahlt - und merkt sich den direkten Schaden, wenn der Effekt nicht
     * angenommen wird. Wie bei Effekten: die hoehere Stufe gewinnt, bei
     * gleicher Stufe die laengere Dauer.
     */
    public static void irradiate(EntityLivingBase entity, int ticks, int amplifier) {
        RadiationEffect effect = RadiationEffect.get();
        effect.apply(entity, ticks, amplifier);
        if (effect.active(entity)) {
            return;
        }
        int[] direct = DIRECT.get(entity);
        if (direct == null || amplifier > direct[1]) {
            DIRECT.put(entity, new int[] {ticks, amplifier});
        } else if (amplifier == direct[1] && ticks > direct[0]) {
            direct[0] = ticks;
        }
    }

    /** Der direkte Schaden, Tick fuer Tick, solange er laeuft. */
    @SubscribeEvent
    public static void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        if (DIRECT.isEmpty()) {
            return;
        }
        EntityLivingBase entity = event.getEntityLiving();
        if (entity.world.isRemote) {
            return;
        }
        int[] direct = DIRECT.get(entity);
        if (direct == null) {
            return;
        }
        if (entity.isDead || direct[0] <= 0) {
            DIRECT.remove(entity);
            return;
        }
        RadiationEffect effect = RadiationEffect.get();
        // Wie ein Effekt: geprueft wird mit der Restdauer, dann zaehlt sie herunter.
        if (effect.ready(direct[0], direct[1])) {
            effect.damage(entity, direct[1]);
        }
        direct[0]--;
    }

    // ------------------------------------------------------------------
    // Was beim Mob ankommt
    // ------------------------------------------------------------------

    /** Was beim Mob ankommt, gemessen an seiner Mitte - wie bei Spielern. */
    static Dose exposure(EntityLiving mob, Cache cache) {
        World world = mob.world;
        double x = mob.posX;
        double y = mob.posY + mob.height * 0.5D;
        double z = mob.posZ;
        int range = RadiationSources.maxRange();
        if (range <= 0) {
            return Dose.NONE;
        }
        List<RadiationSources.Source> sources = new ArrayList<RadiationSources.Source>();
        // Gegenstaende am Boden und Entities mit Strahlendem dabei - wie RadiationSources.items
        // und entities, aber aus der Liste der Welt statt einer Suche um jeden Mob.
        double carried2 = (double) range * range;
        for (Carrier carrier : cache.carriers(world)) {
            Entity entity = carrier.entity;
            if (entity == mob || entity.isDead || entity.world != world
                    || (entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator())) {
                continue;
            }
            RadiationSources.Source source = carrier.source();
            if (source.distance2(x, y, z) <= carried2) {
                sources.add(source);
            }
        }
        double r2 = (range + 0.5D) * (range + 0.5D);
        int bx = MathHelper.floor(x);
        int by = MathHelper.floor(y);
        int bz = MathHelper.floor(z);
        for (int cx = (bx - range) >> 4; cx <= (bx + range) >> 4; cx++) {
            for (int cz = (bz - range) >> 4; cz <= (bz + range) >> 4; cz++) {
                Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (RadiationSources.Source source : cache.tiles(chunk)) {
                    if (source.distance2(x, y, z) <= r2) {
                        sources.add(source);
                    }
                }
                int y0 = MathHelper.clamp(by - range, 0, 255) >> 4;
                int y1 = MathHelper.clamp(by + range, 0, 255) >> 4;
                for (int sy = y0; sy <= y1; sy++) {
                    for (RadiationSources.Source source : cache.blocks(chunk, sy)) {
                        if (source.distance2(x, y, z) <= r2) {
                            sources.add(source);
                        }
                    }
                }
            }
        }
        if (sources.isEmpty()) {
            return Dose.NONE;
        }
        return RadiationSources.exposure(sources, x, y, z, RadiationShielding.in(world));
    }

    static Cache cache(World world, long time) {
        Cache cache = CACHES.get(world);
        if (cache == null) {
            cache = new Cache();
            CACHES.put(world, cache);
        }
        cache.now = time;
        cache.prune();
        return cache;
    }

    /** Etwas, das sich bewegt und strahlt: ein Gegenstand am Boden oder eine Entity mit Strahlendem dabei. */
    static final class Carrier {
        final Entity entity;
        final RadiationSources.Emission emission;
        final boolean item;

        Carrier(Entity entity, RadiationSources.Emission emission, boolean item) {
            this.entity = entity;
            this.emission = emission;
            this.item = item;
        }

        /** Als Quelle, wo es gerade ist: Gegenstaende etwas ueber dem Boden, Entities in ihrer Mitte. */
        RadiationSources.Source source() {
            double y = this.item ? this.entity.posY + 0.25D : this.entity.posY + this.entity.height * 0.5D;
            return new RadiationSources.Source(this.entity.posX, y, this.entity.posZ, null, this.emission);
        }
    }

    /** Was in Abschnitten und Chunks einer Welt gefunden wurde, mit Zeitstempel. */
    static final class Cache {
        long now;
        private long lastPrune = Long.MIN_VALUE;
        private final Map<Long, Found> blocks = new HashMap<Long, Found>();
        private final Map<Long, Found> tiles = new HashMap<Long, Found>();
        private long carriersTime = Long.MIN_VALUE;
        private List<Carrier> carriers = java.util.Collections.emptyList();

        /**
         * Was in der Welt strahlt und sich bewegt - einmal je Sekunde aus der
         * Entity-Liste gesammelt. Was eine Entity dabeihat, merkt sich
         * RadiationSources.carriedNow ohnehin je Sekunde.
         */
        List<Carrier> carriers(World world) {
            if (carriersTime != Long.MIN_VALUE && now >= carriersTime && now - carriersTime < INTERVAL) {
                return carriers;
            }
            carriersTime = now;
            List<Carrier> found = new ArrayList<Carrier>();
            List<Entity> entities = world.loadedEntityList;
            for (int i = 0; i < entities.size(); i++) {
                Entity entity = entities.get(i);
                if (entity.isDead) {
                    continue;
                }
                if (entity instanceof EntityItem) {
                    Dose dose = RadioactiveItems.dose(((EntityItem) entity).getItem());
                    if (dose.any()) {
                        found.add(new Carrier(entity, RadiationSources.Emission.of(dose), true));
                    }
                } else if (!(entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator())) {
                    RadiationSources.Emission emission = RadiationSources.carriedNow(entity);
                    if (emission.any()) {
                        found.add(new Carrier(entity, emission, false));
                    }
                }
            }
            carriers = found;
            return found;
        }

        static final class Found {
            final long time;
            final List<RadiationSources.Source> sources;

            Found(long time, List<RadiationSources.Source> sources) {
                this.time = time;
                this.sources = sources;
            }
        }

        /** Die radioaktiven Bloecke in einem Abschnitt (16 x 16 x 16). */
        List<RadiationSources.Source> blocks(Chunk chunk, int section) {
            long key = (((long) chunk.x) << 36) ^ (((long) chunk.z & 0xFFFFFFFL) << 4) ^ (section & 0xF);
            Found found = blocks.get(key);
            if (found == null || now - found.time > BLOCK_CACHE_TICKS || now < found.time) {
                found = new Found(now, scanSection(chunk, section));
                blocks.put(key, found);
            }
            return found.sources;
        }

        /** Was in den TileEntities eines Chunks strahlt. */
        List<RadiationSources.Source> tiles(Chunk chunk) {
            long key = ChunkKey.of(chunk.x, chunk.z);
            Found found = tiles.get(key);
            if (found == null || now - found.time > TILE_CACHE_TICKS || now < found.time) {
                List<RadiationSources.Source> list = new ArrayList<RadiationSources.Source>();
                for (TileEntity te : new ArrayList<TileEntity>(chunk.getTileEntityMap().values())) {
                    RadiationSources.Source source = RadiationSources.tileEntity(te);
                    if (source != null) {
                        list.add(source);
                    }
                }
                found = new Found(now, list);
                tiles.put(key, found);
            }
            return found.sources;
        }

        /** Alte Eintraege weg, einmal je 10 Sekunden. */
        void prune() {
            if (lastPrune != Long.MIN_VALUE && now - lastPrune < 200 && now >= lastPrune) {
                return;
            }
            lastPrune = now;
            prune(blocks, BLOCK_CACHE_TICKS);
            prune(tiles, TILE_CACHE_TICKS);
        }

        private void prune(Map<Long, Found> map, int ttl) {
            for (Iterator<Found> it = map.values().iterator(); it.hasNext();) {
                Found found = it.next();
                if (now - found.time > ttl || now < found.time) {
                    it.remove();
                }
            }
        }

        private static List<RadiationSources.Source> scanSection(Chunk chunk, int section) {
            ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
            if (section < 0 || section >= storages.length) {
                return java.util.Collections.emptyList();
            }
            ExtendedBlockStorage storage = storages[section];
            if (storage == Chunk.NULL_BLOCK_STORAGE || storage.isEmpty()) {
                return java.util.Collections.emptyList();
            }
            List<RadiationSources.Source> found = null;
            for (int ly = 0; ly < 16; ly++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        IBlockState state = storage.get(lx, ly, lz);
                        Dose dose = RadiationBlocks.dose(state);
                        if (dose.any()) {
                            if (found == null) {
                                found = new ArrayList<RadiationSources.Source>();
                            }
                            int x = (chunk.x << 4) + lx;
                            int y = (section << 4) + ly;
                            int z = (chunk.z << 4) + lz;
                            found.add(new RadiationSources.Source(x + 0.5D, y + 0.5D, z + 0.5D,
                                    new BlockPos(x, y, z), RadiationSources.Emission.of(dose)));
                        }
                    }
                }
            }
            return found == null ? java.util.Collections.<RadiationSources.Source>emptyList() : found;
        }
    }

    /** Ein Chunk als Zahl. */
    static final class ChunkKey {
        private ChunkKey() {
        }

        static long of(int x, int z) {
            return ((long) x << 32) | (z & 0xFFFFFFFFL);
        }
    }
}
