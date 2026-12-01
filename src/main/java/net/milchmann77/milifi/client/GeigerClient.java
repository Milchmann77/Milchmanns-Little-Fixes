package net.milchmann77.milifi.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milchmann77Sounds;
import net.milchmann77.milifi.element.Element;
import net.milchmann77.milifi.element.ElementRadiation.Dose;
import net.milchmann77.milifi.item.ItemGeigerCounter;
import net.milchmann77.milifi.util.RadiationBlocks;
import net.milchmann77.milifi.util.RadiationShielding;
import net.milchmann77.milifi.util.RadioactiveElements;
import net.milchmann77.milifi.util.RadioactiveItems;
import net.milchmann77.milifi.util.RadioactiveOres;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.IItemPropertyGetter;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Was der Geigerzaehler auf dem Client tut: das naechste radioaktive Erz
 * suchen, die Nadel dorthin drehen und knacken lassen.
 *
 * Gesucht wird nur, solange man ihn in der Hand haelt, in einer Kugel mit dem
 * Radius aus der Config um den Spieler - Stueck fuer Stueck, ein paar
 * Chunk-Abschnitte je Tick; leere Abschnitte kosten fast nichts. Ist die Kugel
 * durch, gilt das naechste gefundene Erz, und die Suche beginnt von vorn. Der
 * Client kennt die Bloecke um sich ohnehin - der Server muss dafuer nichts tun.
 *
 * Die Geraeusche sind die Geigerzaehler-Schleifen aus IC2 (siehe Ic2SoundPack):
 * je naeher das Erz, desto lauter - und ab einem Drittel und ab zwei Dritteln
 * des Wegs die naechst schnellere Schleife.
 *
 * Strahlendes zaehlt fuers Knacken wie Erz, das naechste von allem gibt den
 * Ton an: Gegenstaende am Boden (util/RadioactiveItems) und gesetzte
 * radioaktive Bloecke (util/RadiationBlocks, mit derselben Suche wie die Erze)
 * findet der Client selbst. Bloecke mit Strahlendem darin - Kisten, Maschinen,
 * Reaktoren - und Entities mit Strahlendem dabei - andere Spieler, Mobs mit
 * etwas in der Hand oder am Leib, Loren, Esel mit Satteltaschen, Bilderrahmen
 * - meldet der Server (util/GeigerTracker), denn deren Inhalt kennt der Client
 * nicht. Steht ein abschirmender Block wie Blei dazwischen
 * (util/RadiationShielding), knackt es dafuer nicht - auch nicht fuers Erz. Die
 * Nadel bleibt beim Erz.
 *
 * Solange man ihn haelt, schiesst alles Strahlende gruene Funken nach aussen
 * (ParticleRadiation), so weit seine Strahlung reicht: durch Bloecke hindurch,
 * an Blei prallen sie ab.
 *
 * Die radioaktiven Erze in Reichweite schicken ihre Funken dagegen zum Spieler
 * hin. Und von allem Strahlenden - Erz, Gegenstand, Block, Kiste, Entity -
 * schwebt ab und zu sein Elementsymbol ("U", "Th" ...) als kleiner gruener
 * Schriftzug zum Spieler (ParticleElementSymbol), von den naechsten
 * SYMBOL_SOURCES; steckt mehr als ein Element darin, mal das eine, mal das
 * andere (util/RadioactiveElements). Das alles auch, wenn er als Bauble
 * getragen wird; nur die Nadel braucht die Hand.
 */
@SideOnly(Side.CLIENT)
public final class GeigerClient {

    /** So viele nicht leere Chunk-Abschnitte (16 x 16 x 16) sieht die Suche je Tick an. */
    static final int SECTIONS_PER_TICK = 6;
    /** Hoechstens so viele Abschnitte je Tick insgesamt, leere mitgezaehlt. */
    static final int STEPS_PER_TICK = 64;

    /** Ab hier knackt es schneller: mittlere und hohe Schleife. */
    static final float MEDIUM = 0.34F;
    static final float HIGH = 0.70F;

    /** Die Ruhelage der Nadel: nach unten. */
    static final double REST = 0.5D;

    /** Alle so viele Ticks sucht der Client die strahlenden Gegenstaende am Boden neu. */
    static final int ITEM_SCAN_TICKS = 5;
    /** Hoechstens so viele Gegenstaende am Boden funkeln, die naechsten. */
    static final int MAX_ITEMS = 64;
    /** Hoechstens so viele gesetzte radioaktive Bloecke funkeln, die naechsten. */
    static final int MAX_PLACED = 64;
    /** So lange gilt, was der Server ueber die Bloecke gemeldet hat - er meldet sich alle halbe Sekunde. */
    static final long BLOCKS_VALID_NANOS = 2000000000L;

    /** Funken je Quelle und Tick bei "Partikel: Alle"; "Verringert" die Haelfte, "Minimal" ein Viertel. */
    static final double SPARKS_PER_TICK = 0.5D;
    /** Sind es mehr Quellen, spruehen alle zusammen nicht mehr als so viele. */
    static final int SPARK_SOURCES = 64;
    /** Weiter weg sieht man keine Partikel - wie bei Minecraft. */
    static final double SPARK_DISTANCE = 32.0D;

    /** Hoechstens so viele Erze schicken Funken, die naechsten. */
    static final int MAX_ORES = 64;
    /** Nur die naechsten so viele Quellen - Erze und alles andere zusammen - schicken auch ihr Symbol. */
    static final int SYMBOL_SOURCES = 8;
    /** Wie wahrscheinlich eine Quelle in einem Tick ihr Symbol schickt - im Mittel alle zwei Sekunden. */
    static final double SYMBOL_CHANCE = 1.0D / 40.0D;
    /** Etwas Streuung der Funken zum Spieler, in Bloecken je Tick. */
    static final double ORE_SPREAD = 0.03D;

    private static final GeigerClient INSTANCE = new GeigerClient();

    /** Das naechste Erz der letzten vollstaendigen Suche, oder null. */
    @Nullable
    private BlockPos target;

    // Laufende Suche
    private World scanWorld;
    private int centerX, centerY, centerZ, radius;
    private int sx0, sx1, sy0, sy1, sz0, sz1;
    private int sx, sy, sz;
    private boolean scanning;
    @Nullable
    private BlockPos best;
    private long bestDist;

    // Strahlendes: Gegenstaende am Boden und gesetzte Bloecke (Client), Bloecke mit Inhalt (vom Server)
    private final List<Glow> items = new ArrayList<Glow>();
    private int itemScanCountdown;
    private final List<Placed> scanPlaced = new ArrayList<Placed>();
    private List<Placed> placed = Collections.<Placed>emptyList();
    // Radioaktive Erze aus der Suche - fuer Funken und Symbole zum Spieler hin
    private final List<Ore> scanOres = new ArrayList<Ore>();
    private List<Ore> ores = Collections.<Ore>emptyList();
    private int blocksDimension;
    private long[] blocks = new long[0];
    private byte[] blockLevels = new byte[0];
    private Element[][] blockElements = new Element[0][];
    private int[] entities = new int[0];
    private byte[] entityLevels = new byte[0];
    private Element[][] entityElements = new Element[0][];
    private long blocksReceived;
    private final Random random = new Random();

    // Geraeusch
    @Nullable
    private GeigerSound sound;

    private GeigerClient() {
    }

    public static GeigerClient get() {
        return INSTANCE;
    }

    /** Das Erz, auf das die Nadel zeigt - oder null. */
    @Nullable
    public static BlockPos target() {
        return INSTANCE.target;
    }

    // ------------------------------------------------------------------
    // Je Tick
    // ------------------------------------------------------------------

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            tick();
        } catch (RuntimeException | LinkageError e) {
            // Lieber einen Tick ohne Geigerzaehler als ein abgestuerztes Spiel.
            TickGuard.fail("Geigerzaehler", e);
            stopSound();
            scanning = false;
            items.clear();
            scanPlaced.clear();
            scanOres.clear();
            ores = Collections.<Ore>emptyList();
        }
    }

    private void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        WorldClient world = mc.world;
        if (player == null || world == null || !holding(player)) {
            stopSound();
            scanning = false;
            target = null;
            scanWorld = null;
            items.clear();
            placed = Collections.<Placed>emptyList();
            scanPlaced.clear();
            ores = Collections.<Ore>emptyList();
            scanOres.clear();
            itemScanCountdown = 0;
            return;
        }
        if (world != scanWorld) {
            target = null;      // andere Welt: was es dort gab, gilt hier nicht
            scanning = false;
            items.clear();
            placed = Collections.<Placed>emptyList();
            scanPlaced.clear();
            ores = Collections.<Ore>emptyList();
            scanOres.clear();
            itemScanCountdown = 0;
        }
        // Abgebaut? Dann zeigt die Nadel nicht mehr dorthin.
        if (target != null && !RadioactiveOres.is(world.getBlockState(target))) {
            target = null;
        }
        scan(world, player);
        List<Spot> spots;
        // Was ein Symbol schicken kann: alles Strahlende, dazu die Erze.
        List<Spot> symbols = new ArrayList<Spot>();
        if (Milchmann77ConfigHandler.geigerItems) {
            if (--itemScanCountdown <= 0) {
                itemScanCountdown = ITEM_SCAN_TICKS;
                findItems(world, player);
            }
            spots = spots(world, player);
            sparkle(mc, world, player, spots);
            symbols.addAll(spots);
        } else {
            items.clear();
            placed = Collections.<Placed>emptyList();
            spots = Collections.<Spot>emptyList();
        }
        if (Milchmann77ConfigHandler.geigerOreSparks) {
            oreSparks(mc, world, player, symbols);
        }
        symbols(mc, world, player, symbols);
        sound(mc, player, spots);
    }

    /** In der Hand oder als Bauble getragen - die Nadel zeigt nur in der Hand. */
    static boolean holding(Entity entity) {
        return ItemGeigerCounter.isActive(entity);
    }

    // ------------------------------------------------------------------
    // Strahlende Gegenstaende
    // ------------------------------------------------------------------

    /** Ein strahlender Gegenstand am Boden, wie stark er strahlt und welche Elemente es sind. */
    static final class Glow {
        final EntityItem item;
        final Element.Radiation level;
        final Element[] elements;

        Glow(EntityItem item, Element.Radiation level, Element[] elements) {
            this.item = item;
            this.level = level;
            this.elements = elements;
        }
    }

    /** Ein gesetzter radioaktiver Block aus der Suche: Stelle, Stufe, Element (leer: keins), Abstand zum Quadrat. */
    static final class Placed {
        final BlockPos pos;
        final Element.Radiation level;
        final Element[] elements;
        final long d2;

        Placed(BlockPos pos, Element.Radiation level, @Nullable Element element, long d2) {
            this.pos = pos;
            this.level = level;
            this.elements = element == null ? RadioactiveElements.NONE : new Element[] {element};
            this.d2 = d2;
        }
    }

    /** Ein radioaktives Erz aus der Suche: Stelle, Element (null: keins, etwa Yellorit), Abstand zum Quadrat. */
    static final class Ore {
        final BlockPos pos;
        @Nullable
        final Element element;
        final long d2;

        Ore(BlockPos pos, @Nullable Element element, long d2) {
            this.pos = pos;
            this.element = element;
            this.d2 = d2;
        }
    }

    /**
     * Eine Quelle fuer Funken, Knacken und Symbol: ihr Punkt, ihr Block (zaehlt
     * beim Abschirmen nicht), ihre Stufe und ihre Elemente (leer: kein Symbol).
     */
    static final class Spot {
        final double x;
        final double y;
        final double z;
        @Nullable
        final BlockPos cell;
        final Element.Radiation level;
        final Element[] elements;

        Spot(double x, double y, double z, @Nullable BlockPos cell, Element.Radiation level) {
            this(x, y, z, cell, level, RadioactiveElements.NONE);
        }

        Spot(double x, double y, double z, @Nullable BlockPos cell, Element.Radiation level, Element[] elements) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.cell = cell;
            this.level = level;
            this.elements = elements;
        }

        static Spot block(BlockPos pos, Element.Radiation level, Element[] elements) {
            return new Spot(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, pos, level, elements);
        }

        double distance2(double px, double py, double pz) {
            return GeigerClient.distance2(x, y, z, px, py, pz);
        }
    }

    /**
     * Vom Server (GeigerNetwork): in diesen Bloecken liegt Strahlendes, diese
     * Entities haben Strahlendes dabei - so stark strahlt das Staerkste darin,
     * und das sind die staerksten Elemente (Ordnungszahlen).
     */
    public void sources(int dimension, long[] positions, byte[] levels, byte[][] elements, int[] entityIds,
                        byte[] entityLevels, byte[][] entityElements) {
        blocksDimension = dimension;
        blocks = positions;
        blockLevels = levels;
        blockElements = elements(elements, positions.length);
        entities = entityIds;
        this.entityLevels = entityLevels;
        this.entityElements = elements(entityElements, entityIds.length);
        blocksReceived = System.nanoTime();
    }

    /** Die Ordnungszahlen aus dem Paket als Elemente - je Quelle, auch wenn eine fehlt. */
    static Element[][] elements(@Nullable byte[][] z, int count) {
        Element[][] all = new Element[count][];
        for (int i = 0; i < count; i++) {
            all[i] = RadioactiveElements.fromZ(z != null && i < z.length ? z[i] : null);
        }
        return all;
    }

    /** Was der Server zuletzt gemeldet hat - wenn es fuer diese Welt gilt und frisch ist. */
    private boolean blocksValid(World world) {
        return world.provider.getDimension() == blocksDimension
                && System.nanoTime() - blocksReceived <= BLOCKS_VALID_NANOS;
    }

    /** Die strahlenden Gegenstaende am Boden in Reichweite, die naechsten zuerst. */
    private void findItems(World world, final Entity player) {
        items.clear();
        double r = Math.max(4, Milchmann77ConfigHandler.geigerRange);
        final double eye = player.posY + player.getEyeHeight();
        AxisAlignedBB box = new AxisAlignedBB(player.posX - r, eye - r, player.posZ - r,
                player.posX + r, eye + r, player.posZ + r);
        for (EntityItem item : world.getEntitiesWithinAABB(EntityItem.class, box)) {
            if (item.isDead || distance2(item.posX, item.posY, item.posZ, player.posX, eye, player.posZ) > r * r) {
                continue;
            }
            Dose dose = RadioactiveItems.dose(item.getItem());
            if (dose.any()) {
                items.add(new Glow(item, dose.level(), RadioactiveElements.of(item.getItem())));
            }
        }
        Collections.sort(items, new Comparator<Glow>() {
            @Override
            public int compare(Glow a, Glow b) {
                return Double.compare(distance2(a.item.posX, a.item.posY, a.item.posZ, player.posX, eye, player.posZ),
                        distance2(b.item.posX, b.item.posY, b.item.posZ, player.posX, eye, player.posZ));
            }
        });
        while (items.size() > MAX_ITEMS) {
            items.remove(items.size() - 1);
        }
    }

    /** Alles Strahlende, das gerade bekannt ist: am Boden, vom Server gemeldet (Bloecke, Entities), gesetzt. */
    private List<Spot> spots(World world, Entity player) {
        List<Spot> spots = new ArrayList<Spot>();
        for (Glow glow : items) {
            if (!glow.item.isDead) {
                spots.add(new Spot(glow.item.posX, glow.item.posY + 0.25D, glow.item.posZ, null, glow.level,
                        glow.elements));
            }
        }
        if (blocksValid(world)) {
            for (int i = 0; i < blocks.length && i < blockLevels.length; i++) {
                Element.Radiation level = level(blockLevels[i]);
                if (level != Element.Radiation.NONE) {
                    spots.add(Spot.block(BlockPos.fromLong(blocks[i]), level,
                            i < blockElements.length ? blockElements[i] : RadioactiveElements.NONE));
                }
            }
            for (int i = 0; i < entities.length && i < entityLevels.length; i++) {
                Element.Radiation level = level(entityLevels[i]);
                Entity entity = level == Element.Radiation.NONE ? null : world.getEntityByID(entities[i]);
                // Weg, gestorben, oder - vom Server so nie gemeldet - der Spieler selbst? Dann nicht.
                if (entity != null && !entity.isDead && entity != player) {
                    spots.add(new Spot(entity.posX, entity.posY + entity.height * 0.5D, entity.posZ, null, level,
                            i < entityElements.length ? entityElements[i] : RadioactiveElements.NONE));
                }
            }
        }
        for (Placed p : placed) {
            // Abgebaut? Dann spruehen dort keine Funken mehr.
            if (world.isBlockLoaded(p.pos) && RadiationBlocks.dose(world.getBlockState(p.pos)).any()) {
                spots.add(Spot.block(p.pos, p.level, p.elements));
            }
        }
        return spots;
    }

    /** Die Stufe zu ihrer Nummer im Paket - Unsinn wird zu NONE. */
    static Element.Radiation level(int ordinal) {
        Element.Radiation[] all = Element.Radiation.values();
        return ordinal > 0 && ordinal < all.length ? all[ordinal] : Element.Radiation.NONE;
    }

    /** Wie wahrscheinlich eine Quelle in diesem Tick einen Funken schiesst. */
    static double sparkChance(int particleSetting, int sources) {
        double chance = SPARKS_PER_TICK * (particleSetting <= 0 ? 1.0D : particleSetting == 1 ? 0.5D : 0.25D);
        if (sources > SPARK_SOURCES) {
            chance *= (double) SPARK_SOURCES / sources;
        }
        return chance;
    }

    /** Gruene Funken, die von allem Strahlenden nach aussen fliegen. */
    private void sparkle(Minecraft mc, World world, EntityPlayerSP player, List<Spot> spots) {
        double eye = player.posY + player.getEyeHeight();
        double far = SPARK_DISTANCE * SPARK_DISTANCE;
        List<Spot> near = new ArrayList<Spot>();
        for (Spot spot : spots) {
            if (spot.distance2(player.posX, eye, player.posZ) <= far) {
                near.add(spot);
            }
        }
        if (near.isEmpty()) {
            return;
        }
        double chance = sparkChance(mc.gameSettings.particleSetting, near.size());
        Predicate<BlockPos> shields = RadiationShielding.in(world);
        for (Spot spot : near) {
            if (random.nextDouble() < chance) {
                double[] v = ParticleRadiation.direction(random);
                mc.effectRenderer.addEffect(new ParticleRadiation(world, spot.x, spot.y, spot.z, v[0], v[1], v[2],
                        ParticleRadiation.lifetime(spot.level), shields));
            }
        }
    }

    static double distance2(double x, double y, double z, double px, double py, double pz) {
        double dx = x - px;
        double dy = y - py;
        double dz = z - pz;
        return dx * dx + dy * dy + dz * dz;
    }

    // ------------------------------------------------------------------
    // Suche
    // ------------------------------------------------------------------

    private void scan(World world, Entity player) {
        if (!scanning) {
            start(world, player);
        }
        int sections = SECTIONS_PER_TICK;
        for (int steps = 0; scanning && sections > 0 && steps < STEPS_PER_TICK; steps++) {
            if (section(world, sx, sy, sz)) {
                sections--;
            }
            if (++sx > sx1) {
                sx = sx0;
                if (++sz > sz1) {
                    sz = sz0;
                    if (++sy > sy1) {
                        // Durch: das Gefundene gilt, und von vorn.
                        target = best;
                        placed = nearestPlaced(scanPlaced);
                        scanPlaced.clear();
                        ores = nearestOres(scanOres);
                        scanOres.clear();
                        scanning = false;
                    }
                }
            }
        }
    }

    private void start(World world, Entity player) {
        scanWorld = world;
        radius = Math.max(4, Milchmann77ConfigHandler.geigerRange);
        centerX = MathHelper.floor(player.posX);
        centerY = MathHelper.floor(player.posY + player.getEyeHeight());
        centerZ = MathHelper.floor(player.posZ);
        sx0 = (centerX - radius) >> 4;
        sx1 = (centerX + radius) >> 4;
        sz0 = (centerZ - radius) >> 4;
        sz1 = (centerZ + radius) >> 4;
        sy0 = MathHelper.clamp(centerY - radius, 0, 255) >> 4;
        sy1 = MathHelper.clamp(centerY + radius, 0, 255) >> 4;
        sx = sx0;
        sy = sy0;
        sz = sz0;
        best = null;
        bestDist = Long.MAX_VALUE;
        scanPlaced.clear();
        scanOres.clear();
        scanning = true;
    }

    /** Die naechsten gesetzten Bloecke, hoechstens MAX_PLACED. */
    static List<Placed> nearestPlaced(List<Placed> found) {
        List<Placed> sorted = new ArrayList<Placed>(found);
        Collections.sort(sorted, new Comparator<Placed>() {
            @Override
            public int compare(Placed a, Placed b) {
                return Long.compare(a.d2, b.d2);
            }
        });
        return sorted.size() > MAX_PLACED ? new ArrayList<Placed>(sorted.subList(0, MAX_PLACED)) : sorted;
    }

    /** Die naechsten Erze, hoechstens MAX_ORES. */
    static List<Ore> nearestOres(List<Ore> found) {
        List<Ore> sorted = new ArrayList<Ore>(found);
        Collections.sort(sorted, new Comparator<Ore>() {
            @Override
            public int compare(Ore a, Ore b) {
                return Long.compare(a.d2, b.d2);
            }
        });
        return sorted.size() > MAX_ORES ? new ArrayList<Ore>(sorted.subList(0, MAX_ORES)) : sorted;
    }

    /** Ein gefundenes Erz - die Liste bleibt klein, auch in einer Uranader. */
    private void addOre(Ore ore) {
        scanOres.add(ore);
        if (scanOres.size() >= 8 * MAX_ORES) {
            List<Ore> keep = nearestOres(scanOres);
            scanOres.clear();
            scanOres.addAll(keep);
        }
    }

    // ------------------------------------------------------------------
    // Erze: Funken und Symbol zum Spieler hin
    // ------------------------------------------------------------------

    /**
     * Von jedem Erz in Reichweite fliegen Funken zum Spieler - gerade auf ihn
     * zu, ein wenig gestreut, so lange, bis sie bei ihm sind. Durch Bloecke
     * hindurch, an Blei prallen sie ab. Die Erze mit Element kommen zu den
     * Quellen fuer das Symbol (symbols).
     */
    private void oreSparks(Minecraft mc, World world, EntityPlayerSP player, List<Spot> symbols) {
        if (ores.isEmpty()) {
            return;
        }
        double eye = player.posY + player.getEyeHeight();
        double far = SPARK_DISTANCE * SPARK_DISTANCE;
        List<Ore> near = new ArrayList<Ore>();
        for (Ore ore : ores) {
            double d2 = distance2(ore.pos.getX() + 0.5D, ore.pos.getY() + 0.5D, ore.pos.getZ() + 0.5D,
                    player.posX, eye, player.posZ);
            // Abgebaut? Dann kommt von dort nichts mehr.
            if (d2 <= far && world.isBlockLoaded(ore.pos) && RadioactiveOres.is(world.getBlockState(ore.pos))) {
                near.add(ore);
            }
        }
        if (near.isEmpty()) {
            return;
        }
        double chance = sparkChance(mc.gameSettings.particleSetting, near.size());
        Predicate<BlockPos> shields = RadiationShielding.in(world);
        for (Ore ore : near) {
            double x = ore.pos.getX() + 0.5D;
            double y = ore.pos.getY() + 0.5D;
            double z = ore.pos.getZ() + 0.5D;
            double dx = player.posX - x;
            double dy = eye - 0.3D - y;
            double dz = player.posZ - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 0.5D) {
                continue;
            }
            if (random.nextDouble() < chance) {
                // Vom Rand des Erzblocks aus, nicht aus seiner Mitte.
                double sx = x + (random.nextDouble() - 0.5D) * 0.8D;
                double sy = y + (random.nextDouble() - 0.5D) * 0.8D;
                double sz = z + (random.nextDouble() - 0.5D) * 0.8D;
                double speed = ParticleRadiation.SPEED / distance;
                double vx = dx * speed + random.nextGaussian() * ORE_SPREAD;
                double vy = dy * speed + random.nextGaussian() * ORE_SPREAD;
                double vz = dz * speed + random.nextGaussian() * ORE_SPREAD;
                int lifetime = Math.max(1, (int) Math.ceil(distance / ParticleRadiation.SPEED));
                mc.effectRenderer.addEffect(new ParticleRadiation(world, sx, sy, sz, vx, vy, vz, lifetime, shields));
            }
            if (ore.element != null) {
                symbols.add(Spot.block(ore.pos, Element.Radiation.NONE, new Element[] {ore.element}));
            }
        }
    }

    // ------------------------------------------------------------------
    // Elementsymbole zum Spieler hin
    // ------------------------------------------------------------------

    /**
     * Die naechsten SYMBOL_SOURCES Quellen mit Element - Erze, Gegenstaende,
     * Bloecke, Kisten, Entities - schicken ab und zu ihr Symbol zum Spieler,
     * jede im Mittel alle zwei Sekunden; bei mehreren Elementen ein zufaelliges
     * davon. Es fliegt vom Punkt der Quelle auf ihn zu und endet kurz vor ihm.
     */
    private void symbols(Minecraft mc, World world, EntityPlayerSP player, List<Spot> sources) {
        if (sources.isEmpty()) {
            return;
        }
        final double eye = player.posY + player.getEyeHeight();
        final double px = player.posX;
        final double pz = player.posZ;
        double far = SPARK_DISTANCE * SPARK_DISTANCE;
        List<Spot> near = new ArrayList<Spot>();
        for (Spot spot : sources) {
            if (spot.elements.length > 0 && spot.distance2(px, eye, pz) <= far) {
                near.add(spot);
            }
        }
        if (near.isEmpty()) {
            return;
        }
        Collections.sort(near, new Comparator<Spot>() {
            @Override
            public int compare(Spot a, Spot b) {
                return Double.compare(a.distance2(px, eye, pz), b.distance2(px, eye, pz));
            }
        });
        for (int i = 0; i < near.size() && i < SYMBOL_SOURCES; i++) {
            Spot spot = near.get(i);
            if (random.nextDouble() >= SYMBOL_CHANCE) {
                continue;
            }
            double dx = px - spot.x;
            double dy = eye - 0.3D - spot.y;
            double dz = pz - spot.z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 0.5D) {
                continue;
            }
            Element e = spot.elements[random.nextInt(spot.elements.length)];
            double speed = ParticleElementSymbol.SPEED / distance;
            int lifetime = (int) Math.ceil(Math.max(0.0D, distance - 1.0D) / ParticleElementSymbol.SPEED);
            mc.effectRenderer.addEffect(new ParticleElementSymbol(world, spot.x, spot.y + 0.2D, spot.z, dx * speed,
                    dy * speed, dz * speed, lifetime, e.symbol));
        }
    }

    /** Ein gefundener gesetzter Block - die Liste bleibt klein, auch wenn jemand tausend Uranbloecke stapelt. */
    private void addPlaced(Placed p) {
        scanPlaced.add(p);
        if (scanPlaced.size() >= 8 * MAX_PLACED) {
            List<Placed> keep = nearestPlaced(scanPlaced);
            scanPlaced.clear();
            scanPlaced.addAll(keep);
        }
    }

    /**
     * Ein Chunk-Abschnitt; nur der Teil in der Kugel zaehlt.
     *
     * @return ob dort Bloecke waren, die angesehen wurden
     */
    private boolean section(World world, int cx, int cy, int cz) {
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        if (chunk == null || chunk.isEmpty()) {
            return false;   // nicht geladen
        }
        ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
        if (cy < 0 || cy >= storages.length) {
            return false;
        }
        ExtendedBlockStorage storage = storages[cy];
        if (storage == Chunk.NULL_BLOCK_STORAGE || storage.isEmpty()) {
            return false;
        }
        long r2 = (long) radius * radius;
        // Gesetzte radioaktive Bloecke zaehlen ueberall in der Kugel, Erze fuer die Nadel nur, solange sie
        // naeher sind - fuer die Funken zum Spieler alle (geigerOreSparks).
        boolean collect = Milchmann77ConfigHandler.geigerItems || Milchmann77ConfigHandler.geigerOreSparks;
        boolean collectOres = Milchmann77ConfigHandler.geigerOreSparks;
        boolean collectPlaced = Milchmann77ConfigHandler.geigerItems;
        for (int ly = 0; ly < 16; ly++) {
            int y = (cy << 4) + ly;
            long dy = y - centerY;
            if (dy * dy > r2 || (!collect && dy * dy >= bestDist)) {
                continue;
            }
            for (int lz = 0; lz < 16; lz++) {
                long dz = (cz << 4) + lz - centerZ;
                long dyz = dy * dy + dz * dz;
                if (dyz > r2 || (!collect && dyz >= bestDist)) {
                    continue;
                }
                for (int lx = 0; lx < 16; lx++) {
                    long dx = (cx << 4) + lx - centerX;
                    long d2 = dyz + dx * dx;
                    if (d2 > r2) {
                        continue;
                    }
                    IBlockState state = storage.get(lx, ly, lz);
                    boolean ore = (collectOres || d2 < bestDist) && RadioactiveOres.is(state);
                    if (ore && d2 < bestDist) {
                        best = new BlockPos((cx << 4) + lx, y, (cz << 4) + lz);
                        bestDist = d2;
                    }
                    if (ore && collectOres) {
                        addOre(new Ore(new BlockPos((cx << 4) + lx, y, (cz << 4) + lz), RadioactiveOres.element(state),
                                d2));
                    }
                    if (collectPlaced) {
                        Dose dose = RadiationBlocks.dose(state);
                        if (dose.any()) {
                            addPlaced(new Placed(new BlockPos((cx << 4) + lx, y, (cz << 4) + lz), dose.level(),
                                    RadiationBlocks.element(state), d2));
                        }
                    }
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Geraeusch
    // ------------------------------------------------------------------

    /** 1 direkt am Erz, 0 am Rand der Reichweite. */
    static float intensity(double distance, int range) {
        return (float) MathHelper.clamp(1.0D - distance / Math.max(1, range), 0.0D, 1.0D);
    }

    /** Lautstaerke: leise am Rand, voll direkt am Erz. */
    static float loudness(float intensity, float volume) {
        return MathHelper.clamp((0.15F + 0.85F * intensity) * volume, 0.0F, 1.0F);
    }

    /** 0 = langsam, 1 = mittel, 2 = schnell. */
    static int tier(float intensity) {
        return intensity < MEDIUM ? 0 : intensity < HIGH ? 1 : 2;
    }

    /**
     * Der Abstand zum Quadrat zur naechsten Quelle in Reichweite, zu der nichts
     * abschirmt - Double.MAX_VALUE, wenn es keine gibt. Die naechsten zuerst:
     * meist braucht es nur einen Strahl.
     */
    static double nearestUnshielded(List<Spot> spots, final double px, final double py, final double pz, int range,
                                    Predicate<BlockPos> shields) {
        List<Spot> sorted = new ArrayList<Spot>(spots);
        Collections.sort(sorted, new Comparator<Spot>() {
            @Override
            public int compare(Spot a, Spot b) {
                return Double.compare(a.distance2(px, py, pz), b.distance2(px, py, pz));
            }
        });
        double r2 = (double) range * range;
        for (Spot spot : sorted) {
            double d2 = spot.distance2(px, py, pz);
            if (d2 > r2) {
                break;
            }
            if (!RadiationShielding.blocked(shields, spot.x, spot.y, spot.z, px, py, pz, spot.cell)) {
                return d2;
            }
        }
        return Double.MAX_VALUE;
    }

    private void sound(Minecraft mc, EntityPlayerSP player, List<Spot> spots) {
        float volume = (float) Milchmann77ConfigHandler.geigerVolume;
        double eye = player.posY + player.getEyeHeight();
        List<Spot> candidates = new ArrayList<Spot>(spots);
        if (target != null) {
            candidates.add(Spot.block(target, Element.Radiation.WEAK, RadioactiveElements.NONE));
        }
        double nearest = nearestUnshielded(candidates, player.posX, eye, player.posZ, radius,
                RadiationShielding.in(player.world));
        if (nearest == Double.MAX_VALUE || volume <= 0.0F) {
            stopSound();
            return;
        }
        float intensity = intensity(Math.sqrt(nearest), radius);
        int tier = tier(intensity);
        SoundEvent loop = tier == 0 ? Milchmann77Sounds.GEIGER_LOW
                : tier == 1 ? Milchmann77Sounds.GEIGER_MED : Milchmann77Sounds.GEIGER_HIGH;
        float loud = loudness(intensity, volume);
        if (sound == null || sound.isDonePlaying() || sound.event != loop) {
            stopSound();
            sound = new GeigerSound(loop, player, loud);
            mc.getSoundHandler().playSound(sound);
        }
        sound.wanted = loud;
    }

    private void stopSound() {
        if (sound != null) {
            sound.finish();
            sound = null;
        }
    }

    /** Eine Schleife, die dem Spieler folgt; die Lautstaerke stellt GeigerClient ein. */
    static final class GeigerSound extends MovingSound {

        final SoundEvent event;
        private final Entity player;
        float wanted;

        GeigerSound(SoundEvent event, Entity player, float volume) {
            super(event, SoundCategory.PLAYERS);
            this.event = event;
            this.player = player;
            this.wanted = volume;
            this.repeat = true;
            this.repeatDelay = 0;
            this.attenuationType = ISound.AttenuationType.NONE;
            this.pitch = 1.0F;
            update();
        }

        @Override
        public void update() {
            if (player.isDead) {
                donePlaying = true;
                return;
            }
            xPosF = (float) player.posX;
            yPosF = (float) player.posY;
            zPosF = (float) player.posZ;
            volume = Math.max(0.01F, wanted);
        }

        void finish() {
            donePlaying = true;
        }
    }

    // ------------------------------------------------------------------
    // Nadel
    // ------------------------------------------------------------------

    /**
     * Wohin die Nadel zeigt, als Bruchteil einer Umdrehung im Uhrzeigersinn:
     * 0 heisst nach oben, also geradeaus - gerechnet wie beim Kompass von
     * Minecraft, samt dessen Nachschwingen. Ohne Erz in Reichweite haengt sie
     * nach unten und pendelt leicht. Im Rahmen, auf dem Boden und in fremder Hand
     * (deren Erze kennt dieser Client nicht) ruht sie unten.
     */
    public static final IItemPropertyGetter NEEDLE = new IItemPropertyGetter() {
        private double rotation = REST;
        private double rota;
        private long lastUpdateTick;

        @Override
        public float apply(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase entity) {
            if (entity == null || entity != Minecraft.getMinecraft().player) {
                return (float) REST;
            }
            if (world == null) {
                world = entity.world;
            }
            BlockPos aim = target();
            double wanted;
            if (aim != null) {
                wanted = angle(entity.rotationYaw, aim.getX() + 0.5D - entity.posX, aim.getZ() + 0.5D - entity.posZ);
            } else {
                wanted = REST + 0.06D * Math.sin(world.getTotalWorldTime() / 9.0D);
            }
            return MathHelper.positiveModulo((float) wobble(world, wanted), 1.0F);
        }

        private double wobble(World world, double wanted) {
            if (world.getTotalWorldTime() != lastUpdateTick) {
                lastUpdateTick = world.getTotalWorldTime();
                double delta = MathHelper.positiveModulo(wanted - rotation + 0.5D, 1.0D) - 0.5D;
                rota += delta * 0.1D;
                rota *= 0.8D;
                rotation = MathHelper.positiveModulo(rotation + rota, 1.0D);
            }
            return rotation;
        }
    };

    /**
     * Die Richtung zum Ziel fuer jemanden, der nach yaw schaut: 0 = geradeaus,
     * 0.25 = rechts, 0.5 = hinten, 0.75 = links.
     */
    static double angle(float yaw, double dx, double dz) {
        double look = MathHelper.positiveModulo(yaw / 360.0D, 1.0D);
        double toTarget = Math.atan2(dz, dx) / (Math.PI * 2.0D);
        return MathHelper.positiveModulo(0.5D - (look - 0.25D - toTarget), 1.0D);
    }
}
