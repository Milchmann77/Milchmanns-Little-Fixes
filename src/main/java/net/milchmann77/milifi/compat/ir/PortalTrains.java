package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cam72cam.immersiverailroading.entity.EntityCoupleableRollingStock;
import cam72cam.immersiverailroading.entity.physics.Consist;
import cam72cam.immersiverailroading.entity.physics.SimulationState;
import cam72cam.immersiverailroading.entity.physics.chrono.ServerChronoState;
import cam72cam.immersiverailroading.net.MRSSyncPacket;
import cam72cam.immersiverailroading.physics.MovementTrack;
import cam72cam.immersiverailroading.physics.TickPos;
import cam72cam.immersiverailroading.thirdparty.trackapi.ITrack;
import cam72cam.mod.entity.CustomEntity;
import cam72cam.mod.entity.ModdedEntity;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Immersive Railroading (1.10.0) und BetterPortals: ganze Zuege fahren durch Portale.
 *
 * BetterPortals bringt jeden Wagen einzeln hinueber, sobald seine Mitte die Portalebene
 * ueberquert, und nimmt die Sitze samt Fahrgaesten mit. Immersive Railroading rechnet aber jede
 * Welt fuer sich: der Zug riss am Portal auseinander, und der Wagen drueben nahm seine alten
 * Koordinaten mit (IR speichert die naechsten Positionen im Wagen).
 *
 * Deshalb rechnet hier die Welt, in der der Zug war (seine Hauptwelt), den ganzen Zug weiter -
 * auch die Wagen, die schon drueben sind. Fuer sie liegt ihr Platz in der Hauptwelt hinter der
 * Portalebene; ihr Gleis wird durchs Portal in der anderen Welt gesucht (portalFindTrack). Ihre
 * neuen Positionen gehen nach jeder Rechnung hinueber (afterSimulation). Die Welt drueben laesst
 * diese Wagen in Ruhe (filterLoaded). Ist kein Wagen des Zuges mehr in der Hauptwelt, uebernimmt
 * die naechste. Ein Drehgestell, das schon hinter der Ebene ist, waehrend die Mitte seines Wagens
 * noch davor liegt, findet das Gleis drueben ueber fallbackFindTrack. In der Naehe eines Portals
 * bricht ein Zug keine Bloecke - sonst risse er den Rahmen ab oder graebe sich hinter dem Portal
 * in die Wand (afterBlockCollisions).
 *
 * Die Haken setzt core/ImmersiveRailroadingTransformer. Alles laeuft auf dem Server; ohne
 * BetterPortals-Portal in der Naehe aendert sich nichts. Nach einem Neustart mitten im Uebergang
 * kennt milifi die Wagen drueben nicht mehr - dann reisst der Zug wie frueher.
 */
public final class PortalTrains {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String[] PATCHED = {"cam72cam.immersiverailroading.physics.MovementTrack",
            "cam72cam.immersiverailroading.entity.physics.Simulation",
            "cam72cam.immersiverailroading.entity.physics.SimulationState"};
    static final String MARKER = "milifi$portals";
    /** So weit vor oder hinter der Portalebene findet ein Drehgestell ohne Gleis das Gleis drueben. */
    static final double DEPTH = 16;
    /** ... und so weit seitlich oder in der Hoehe neben der Oeffnung. */
    static final double MARGIN = 6;

    /** Wagen jenseits eines Portals, die noch ihre Hauptwelt rechnet. */
    private static final Map<UUID, Puppet> PUPPETS = new HashMap<UUID, Puppet>();
    /** Wagen, die BetterPortals eben hinueberbringt (zwischen Abreise und Ankunft). */
    private static final Map<UUID, Pending> PENDING = new HashMap<UUID, Pending>();
    /** Je Welt der Servertick, in dem sie zuletzt fertig getickt hat. */
    private static final Map<Integer, Integer> LAST_END = new HashMap<Integer, Integer>();
    /** Die Welt, die gerade tickt. */
    private static int ticking = Integer.MIN_VALUE;
    private static boolean active;
    /** Suche drueben laeuft - dort nicht noch einmal durch ein Portal suchen. */
    private static boolean searching;
    private static int failures;
    /** Der Zustand, den IR gerade weiterrechnet (SimulationState.next). */
    private static final ThreadLocal<SimulationState> CURRENT = new ThreadLocal<SimulationState>();
    private static final ThreadLocal<ITrack> FOUND = new ThreadLocal<ITrack>();

    private PortalTrains() {
    }

    /** Aus Milifi.init, nur mit Immersive Railroading und BetterPortals. */
    public static void register() {
        if (!patched()) {
            LOG.warn("Immersive Railroading: die Physik ist nicht angepasst (siehe ImmersiveRailroadingTransformer) - "
                    + "Zuege fahren nicht durch Portale.");
            return;
        }
        MinecraftForge.EVENT_BUS.register(PortalTrains.class);
        active = true;
        LOG.info("Immersive Railroading: Zuege fahren durch BetterPortals-Portale, ohne zu zerreissen.");
    }

    /** Hat der Transformer alle drei Klassen angepasst? */
    static boolean patched() {
        for (String name : PATCHED) {
            try {
                Class.forName(name, false, PortalTrains.class.getClassLoader()).getField(MARKER);
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        }
        return true;
    }

    static boolean on() {
        return active && Milchmann77ConfigHandler.irPortalTrains;
    }

    // ------------------------------------------------------------------ Haken: Gleissuche

    /**
     * Am Anfang von MovementTrack.findTrack: sucht IR gerade fuer einen Wagen jenseits des Portals
     * und liegt die Stelle hinter der Ebene, kommt das Gleis aus der anderen Welt (portalTrack, auch
     * null: dort liegt keines). false: wie bisher suchen.
     */
    public static boolean portalFindTrack(World world, Vec3d pos, float yaw, double gauge) {
        if (world == null || world.isClient || searching || PUPPETS.isEmpty()) {
            return false;
        }
        SimulationState state = CURRENT.get();
        if (state == null || state.config == null) {
            return false;
        }
        Puppet puppet = PUPPETS.get(state.config.id);
        if (puppet == null || puppet.masterDim != world.getId() || !on()) {
            return false;
        }
        try {
            List<PortalHop> used = new ArrayList<PortalHop>(2);
            Vec3d at = pos;
            float facing = yaw;
            for (PortalHop hop : puppet.hops) {
                if (!hop.isFar(at)) {
                    break;
                }
                at = hop.forward(at);
                facing = hop.forwardYaw(facing);
                used.add(hop);
            }
            if (used.isEmpty()) {
                return false;   // diese Stelle liegt noch diesseits - das Gleis der Hauptwelt
            }
            World target = world(used.get(used.size() - 1).toDim);
            ITrack track = target == null ? null : lookup(target, at, facing, gauge);
            FOUND.set(track == null ? null : new PortalTrack(track, used));
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail("der Gleissuche", e);
            return false;
        }
    }

    /** Das Ergebnis von portalFindTrack. */
    public static ITrack portalTrack() {
        ITrack track = FOUND.get();
        FOUND.remove();
        return track;
    }

    /**
     * Statt "return null" am Ende von MovementTrack.findTrack: liegt die Stelle vor oder hinter einem
     * Portal, das Gleis drueben (sonst weiterhin null).
     */
    public static ITrack fallbackFindTrack(World world, Vec3d pos, float yaw, double gauge) {
        if (world == null || world.isClient || searching || !on()) {
            return null;
        }
        try {
            for (PortalHop hop : BetterPortalsLink.near(world.internal, pos, DEPTH, MARGIN, serverTick())) {
                World target = world(hop.toDim);
                if (target == null) {
                    continue;
                }
                ITrack track = lookup(target, hop.forward(pos), hop.forwardYaw(yaw), gauge);
                if (track != null) {
                    return new PortalTrack(track, Collections.singletonList(hop));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            fail("der Gleissuche hinter dem Portal", e);
        }
        return null;
    }

    private static ITrack lookup(World world, Vec3d pos, float yaw, double gauge) {
        boolean was = searching;
        searching = true;
        try {
            return MovementTrack.findTrack(world, pos, yaw, gauge);
        } finally {
            searching = was;
        }
    }

    /** Am Anfang von SimulationState.next(distance, ...): fuer diesen Zustand wird gleich gesucht. */
    public static void enterState(SimulationState state) {
        CURRENT.set(state);
    }

    /** Vor jedem return von SimulationState.next(distance, ...). */
    public static void exitState() {
        CURRENT.remove();
    }

    // ------------------------------------------------------------------ Haken: Physik einer Welt

    /** Simulation.simulateTick: Wagen, die eine andere Welt rechnet, bleiben hier draussen. */
    public static List<EntityCoupleableRollingStock> filterLoaded(List<EntityCoupleableRollingStock> loaded) {
        if (PUPPETS.isEmpty() || loaded == null || !on()) {
            return loaded;
        }
        List<EntityCoupleableRollingStock> kept = new ArrayList<EntityCoupleableRollingStock>(loaded.size());
        for (EntityCoupleableRollingStock stock : loaded) {
            if (!PUPPETS.containsKey(stock.getUUID())) {
                kept.add(stock);
            }
        }
        return kept;
    }

    /**
     * Simulation.simulateTick, nachdem die Wagen dieser Welt eingetragen sind und vor den
     * Kupplungen: die Wagen jenseits des Portals, die diese Welt rechnet, kommen dazu - mit ihren
     * Zustaenden aus der letzten Rechnung, so wie IR es fuer seine eigenen Wagen macht.
     */
    public static void beforeCouplers(World world, int startTickID, int iteration, List<Map<UUID, SimulationState>> stateMaps) {
        CURRENT.remove();
        if (PUPPETS.isEmpty() || world == null || stateMaps == null || !on()) {
            return;
        }
        try {
            int dim = world.getId();
            Map<UUID, SimulationState> now = stateMaps.get(iteration);
            for (Iterator<Puppet> it = PUPPETS.values().iterator(); it.hasNext();) {
                Puppet puppet = it.next();
                if (puppet.masterDim != dim || now.containsKey(puppet.id)) {
                    continue;
                }
                if (!puppet.present()) {
                    it.remove();
                    LOG.warn("Immersive Railroading: Wagen {} ist jenseits des Portals verschwunden - der Zug wird dort "
                            + "getrennt.", puppet.id);
                    continue;
                }
                for (SimulationState state : puppet.states) {
                    int index = state.tickID - startTickID;
                    if (index < iteration || index >= stateMaps.size() || stateMaps.get(index).containsKey(puppet.id)) {
                        continue;
                    }
                    state.update(puppet.stock);
                    state.config.world = world;
                    clearBlocks(state);
                    stateMaps.get(index).put(puppet.id, state);
                }
                if (!now.containsKey(puppet.id)) {
                    SimulationState state = stateFromEntity(puppet, world, startTickID + iteration);
                    if (state != null) {
                        now.put(puppet.id, state);
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            fail("der Zugphysik (vor den Kupplungen)", e);
        }
    }

    /**
     * Ende des Simulation-Konstruktors: die neuen Zustaende der Wagen jenseits des Portals gehen
     * als Positionen hinueber. Ist von einem Zug kein Wagen mehr in dieser Welt, uebernimmt die
     * naechste.
     */
    public static void afterSimulation(World world, int startTickID, List<Map<UUID, SimulationState>> stateMaps,
            List<EntityCoupleableRollingStock> loaded) {
        CURRENT.remove();
        if (PUPPETS.isEmpty() || world == null || stateMaps == null || stateMaps.isEmpty() || !on()) {
            return;
        }
        try {
            int dim = world.getId();
            List<Puppet> mine = new ArrayList<Puppet>();
            for (Puppet puppet : PUPPETS.values()) {
                if (puppet.masterDim == dim) {
                    mine.add(puppet);
                }
            }
            if (mine.isEmpty()) {
                return;
            }
            for (Puppet puppet : mine) {
                List<SimulationState> states = new ArrayList<SimulationState>(stateMaps.size());
                for (Map<UUID, SimulationState> map : stateMaps) {
                    SimulationState state = map.get(puppet.id);
                    if (state != null) {
                        states.add(state);
                    }
                }
                if (states.isEmpty()) {
                    continue;
                }
                for (SimulationState state : states) {
                    state.dirty = false;
                    clearBlocks(state);
                }
                puppet.states = states;
                push(puppet);
            }
            if (loaded != null) {   // ohne Liste der Wagen hier (keine Rechnung gelaufen) wird nichts uebergeben
                handOver(world, stateMaps.get(0), loaded, mine);
            }
        } catch (RuntimeException | LinkageError e) {
            fail("der Zugphysik (danach)", e);
        }
    }

    /**
     * Ende von SimulationState.calculateBlockCollisions: Wagen jenseits des Portals stossen in der
     * Hauptwelt an nichts (dort liegen sie nur gedacht). Nahe einem Portal bricht kein Zug Bloecke.
     */
    public static void afterBlockCollisions(SimulationState state) {
        if (state.config == null || state.config.world == null || state.config.world.isClient || !on()) {
            return;
        }
        try {
            if (PUPPETS.containsKey(state.config.id)) {
                clearBlocks(state);
            } else if (state.interferingBlocks != null && !state.interferingBlocks.isEmpty()
                    && BetterPortalsLink.nearPortal(state.config.world.internal, state.position, state.config.length / 2 + 4,
                            serverTick())) {
                state.interferingBlocks = new ArrayList<Vec3i>();
                state.interferingResistance = 0;
            }
        } catch (RuntimeException | LinkageError e) {
            fail("der Kollisionen am Portal", e);
        }
    }

    // ------------------------------------------------------------------ Ereignisse

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onWorldTickFirst(TickEvent.WorldTickEvent event) {
        if (event.side == Side.SERVER && event.phase == TickEvent.Phase.START) {
            ticking = event.world.provider.getDimension();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onWorldTickLast(TickEvent.WorldTickEvent event) {
        if (event.side != Side.SERVER || event.phase != TickEvent.Phase.END) {
            return;
        }
        final int tick = serverTick();
        LAST_END.put(event.world.provider.getDimension(), tick);
        ticking = Integer.MIN_VALUE;
        if (!PENDING.isEmpty()) {
            for (Iterator<Pending> it = PENDING.values().iterator(); it.hasNext();) {
                if (tick - it.next().tick > 40) {
                    it.remove();
                }
            }
        }
        if (!PUPPETS.isEmpty() && !on()) {
            PUPPETS.clear();
        }
    }

    /**
     * BetterPortals fragt Forge, bevor es einen Wagen hinueberbringt. Merkt sich, durch welches
     * Portal er faehrt und was IR fuer ihn vorausgerechnet hat.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        if (entity.world.isRemote || !(entity instanceof ModdedEntity) || !on()) {
            return;
        }
        CustomEntity self = ((ModdedEntity) entity).getSelf();
        if (!(self instanceof EntityCoupleableRollingStock)) {
            return;
        }
        try {
            int tick = serverTick();
            PortalHop hop = BetterPortalsLink.crossing(entity.world, new Vec3d(entity.posX, entity.posY, entity.posZ),
                    new Vec3d(entity.motionX, entity.motionY, entity.motionZ), event.getDimension(), tick);
            if (hop != null) {
                PENDING.put(entity.getUniqueID(), new Pending((EntityCoupleableRollingStock) self, hop, tick));
            }
        } catch (RuntimeException | LinkageError e) {
            fail("der Abfahrt durchs Portal", e);
        }
    }

    /** Der Wagen ist drueben: als Wagen jenseits des Portals eintragen (oder zurueck in seine Hauptwelt). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinWorldEvent event) {
        if (PENDING.isEmpty() || event.getWorld().isRemote || !(event.getEntity() instanceof ModdedEntity)) {
            return;
        }
        Entity entity = event.getEntity();
        Pending pending = PENDING.get(entity.getUniqueID());
        if (pending == null || pending.hop.toDim != event.getWorld().provider.getDimension()) {
            return;
        }
        CustomEntity self = ((ModdedEntity) entity).getSelf();
        if (!(self instanceof EntityCoupleableRollingStock)) {
            return;
        }
        PENDING.remove(entity.getUniqueID());
        try {
            arrive((EntityCoupleableRollingStock) self, pending);
        } catch (RuntimeException | LinkageError e) {
            fail("der Ankunft hinter dem Portal", e);
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            return;
        }
        int dim = event.getWorld().provider.getDimension();
        BetterPortalsLink.clear();
        LAST_END.remove(dim);
        if (dim == 0) {
            PUPPETS.clear();
            PENDING.clear();
            return;
        }
        for (Iterator<Puppet> it = PUPPETS.values().iterator(); it.hasNext();) {
            if (it.next().masterDim == dim) {
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ Uebergang

    private static void arrive(EntityCoupleableRollingStock stock, Pending pending) {
        UUID id = stock.getUUID();
        PortalHop hop = pending.hop;
        Puppet puppet = PUPPETS.get(id);
        if (puppet == null) {
            List<SimulationState> states = new ArrayList<SimulationState>(pending.old.states);
            if (states.isEmpty()) {
                // IR hat fuer ihn nichts vorausgerechnet - dann rechnet ihn einfach die neue Welt, ab
                // der Stelle, an die BetterPortals ihn gesetzt hat (nicht nach seinen alten Positionen)
                stock.states = new ArrayList<SimulationState>();
                stock.positions = new ArrayList<TickPos>();
                return;
            }
            List<PortalHop> hops = new ArrayList<PortalHop>(2);
            hops.add(hop);
            puppet = new Puppet(id, hop.fromDim, hops, states, stock);
            PUPPETS.put(id, puppet);
            LOG.info("Immersive Railroading: {} faehrt durch {} - Dim {} rechnet den Zug weiter.",
                    stock.getDefinitionID(), hop, hop.fromDim);
        } else {
            PortalHop last = puppet.hops.get(puppet.hops.size() - 1);
            if (hop.reverses(last)) {
                puppet.hops.remove(puppet.hops.size() - 1);
            } else {
                puppet.hops.add(hop);
            }
            puppet.stock = stock;
            if (puppet.hops.isEmpty()) {
                PUPPETS.remove(id);
                stock.states = new ArrayList<SimulationState>(puppet.states);
                stock.positions = positions(puppet.states);
                LOG.info("Immersive Railroading: {} ist zurueck in Dim {}.", stock.getDefinitionID(), puppet.masterDim);
                return;
            }
        }
        stock.states = new ArrayList<SimulationState>();
        push(puppet);
    }

    /** Die Positionen eines Wagens jenseits des Portals aus den Zustaenden seiner Hauptwelt. */
    private static void push(Puppet puppet) {
        World master = world(puppet.masterDim);
        World real = puppet.stock.getWorld();
        if (master == null || real == null) {
            return;
        }
        int offset = tickNow(master) - tickNow(real);
        List<TickPos> positions = new ArrayList<TickPos>(puppet.states.size());
        for (SimulationState state : puppet.states) {
            TickPos pos = new TickPos(state);
            pos.tickID = state.tickID - offset;
            pos.position = PortalHop.forward(puppet.hops, pos.position);
            pos.rotationYaw = PortalHop.forwardYaw(puppet.hops, pos.rotationYaw);
            pos.frontYaw = PortalHop.forwardYaw(puppet.hops, pos.frontYaw);
            pos.rearYaw = PortalHop.forwardYaw(puppet.hops, pos.rearYaw);
            positions.add(pos);
        }
        puppet.stock.positions = positions;
        try {
            new MRSSyncPacket(puppet.stock, positions).sendToObserving(puppet.stock);
        } catch (RuntimeException | LinkageError e) {
            fail("dem Senden der Positionen", e);   // der Server bewegt den Wagen trotzdem
        }
    }

    /**
     * Hat von einem Zug kein Wagen mehr in dieser Welt seinen Platz, ziehen seine Wagen jenseits des
     * Portals um: die naechste Welt rechnet sie, wer dort angekommen ist, wird ein gewoehnlicher
     * Wagen dieser Welt.
     */
    private static void handOver(World world, Map<UUID, SimulationState> now, List<EntityCoupleableRollingStock> loaded,
            List<Puppet> mine) {
        Set<UUID> here = new HashSet<UUID>();
        for (EntityCoupleableRollingStock stock : loaded) {
            here.add(stock.getUUID());
        }
        Set<UUID> checked = new HashSet<UUID>();
        for (Puppet puppet : mine) {
            if (checked.contains(puppet.id) || PUPPETS.get(puppet.id) != puppet) {
                continue;
            }
            Set<UUID> train = train(puppet.id, now);
            checked.addAll(train);
            boolean stays = false;
            for (UUID id : train) {
                stays |= here.contains(id);
            }
            if (stays) {
                continue;
            }
            for (UUID id : train) {
                Puppet member = PUPPETS.get(id);
                if (member != null && member.masterDim == world.getId()) {
                    moveOn(member);
                }
            }
        }
    }

    /** Alle Wagen, die mit id ueber Kupplungen verbunden sind (nach den Zustaenden in now). */
    private static Set<UUID> train(UUID id, Map<UUID, SimulationState> now) {
        Set<UUID> train = new HashSet<UUID>();
        Deque<UUID> open = new ArrayDeque<UUID>();
        open.add(id);
        while (!open.isEmpty()) {
            UUID next = open.poll();
            if (!train.add(next)) {
                continue;
            }
            SimulationState state = now.get(next);
            if (state != null) {
                if (state.interactingFront != null) {
                    open.add(state.interactingFront);
                }
                if (state.interactingRear != null) {
                    open.add(state.interactingRear);
                }
            }
        }
        return train;
    }

    /** Ein Wagen zieht in die Welt hinter seinem ersten Portal um. */
    private static void moveOn(Puppet puppet) {
        PortalHop hop = puppet.hops.get(0);
        World from = world(puppet.masterDim);
        World to = world(hop.toDim);
        if (from == null || to == null) {
            return;
        }
        puppet.hops.remove(0);
        int offset = tickNow(from) - tickNow(to);
        for (SimulationState state : puppet.states) {
            state.position = hop.forward(state.position);
            state.couplerPositionFront = hop.forward(state.couplerPositionFront);
            state.couplerPositionRear = hop.forward(state.couplerPositionRear);
            if (state.recalculatedAt != null) {
                state.recalculatedAt = hop.forward(state.recalculatedAt);
            }
            state.yaw = hop.forwardYaw(state.yaw);
            state.yawFront = hop.forwardYaw(state.yawFront);
            state.yawRear = hop.forwardYaw(state.yawRear);
            state.tickID -= offset;
            state.config.world = to;
            state.bounds = state.config.bounds.apply(state);
            clearBlocks(state);
            if (state.consist != null) {
                state.consist = moved(state.consist, hop);
            }
        }
        puppet.masterDim = hop.toDim;
        if (puppet.hops.isEmpty()) {
            PUPPETS.remove(puppet.id);
            puppet.stock.states = new ArrayList<SimulationState>(puppet.states);
            puppet.stock.positions = positions(puppet.states);
            LOG.info("Immersive Railroading: {} ist ganz in Dim {} angekommen.", puppet.stock.getDefinitionID(), hop.toDim);
        } else {
            push(puppet);
        }
    }

    /** Ein Zustand aus dem Wagen selbst (in seiner Welt), umgerechnet in die Hauptwelt. */
    private static SimulationState stateFromEntity(Puppet puppet, World master, int tickID) {
        SimulationState state = new SimulationState(puppet.stock);
        state.tickID = tickID;
        state.position = PortalHop.back(puppet.hops, state.position);
        state.couplerPositionFront = PortalHop.back(puppet.hops, state.couplerPositionFront);
        state.couplerPositionRear = PortalHop.back(puppet.hops, state.couplerPositionRear);
        state.recalculatedAt = state.position;
        state.yaw = PortalHop.backYaw(puppet.hops, state.yaw);
        state.yawFront = PortalHop.backYaw(puppet.hops, state.yawFront);
        state.yawRear = PortalHop.backYaw(puppet.hops, state.yawRear);
        state.config.world = master;
        state.bounds = state.config.bounds.apply(state);
        clearBlocks(state);
        return state;
    }

    private static Consist moved(Consist consist, PortalHop hop) {
        List<Vec3i> positions = new ArrayList<Vec3i>();
        if (consist.positions != null) {
            for (Vec3i pos : consist.positions) {
                positions.add(new Vec3i(hop.forward(new Vec3d(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5))));
            }
        }
        return new Consist(consist.ids, positions);
    }

    private static List<TickPos> positions(List<SimulationState> states) {
        List<TickPos> positions = new ArrayList<TickPos>(states.size());
        for (SimulationState state : states) {
            positions.add(new TickPos(state));
        }
        return positions;
    }

    private static void clearBlocks(SimulationState state) {
        state.collidingBlocks = new ArrayList<Vec3i>();
        state.trackToUpdate = new ArrayList<Vec3i>();
        state.interferingBlocks = new ArrayList<Vec3i>();
        state.blocksToBreak = new ArrayList<Vec3i>();
        state.interferingResistance = 0;
    }

    // ------------------------------------------------------------------ Welten und Ticks

    static int serverTick() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        return server == null ? 0 : server.getTickCounter();
    }

    /** Die Welt einer Dimension, wenn sie geladen ist. */
    static World world(int dim) {
        WorldServer world = DimensionManager.getWorld(dim);
        return world == null ? null : World.get(world);
    }

    /**
     * IRs Tickzaehler der Welt fuer den laufenden Servertick. Jede Welt zaehlt fuer sich und erhoeht
     * zu Beginn ihres Ticks; eine Welt, die in diesem Servertick noch nicht dran war, steht also
     * noch einen dahinter.
     */
    static int tickNow(World world) {
        int id = ServerChronoState.getState(world).getServerTickID();
        int dim = world.getId();
        if (dim == ticking) {
            return id;
        }
        Integer end = LAST_END.get(dim);
        return end != null && end.intValue() == serverTick() ? id : id + 1;
    }

    private static void fail(String where, Throwable e) {
        if (failures++ < 5) {
            LOG.error("Immersive Railroading: Fehler bei {} - der Zug faehrt dort wie ohne milifi weiter.", where, e);
        }
    }

    // ------------------------------------------------------------------ Daten

    /** Ein Wagen jenseits eines Portals, den noch seine Hauptwelt rechnet. */
    static final class Puppet {

        final UUID id;
        int masterDim;
        /** Die Portale von der Hauptwelt bis zu seiner Welt. */
        final List<PortalHop> hops;
        /** Seine Zustaende - in Koordinaten und Ticks der Hauptwelt. */
        List<SimulationState> states;
        /** Der Wagen drueben. */
        EntityCoupleableRollingStock stock;

        Puppet(UUID id, int masterDim, List<PortalHop> hops, List<SimulationState> states, EntityCoupleableRollingStock stock) {
            this.id = id;
            this.masterDim = masterDim;
            this.hops = hops;
            this.states = states;
            this.stock = stock;
        }

        /** Gibt es den Wagen drueben noch? */
        boolean present() {
            if (stock == null || stock.internal == null || stock.internal.isDead) {
                return false;
            }
            World world = stock.getWorld();
            return world != null && world.getEntity(id, EntityCoupleableRollingStock.class) == stock;
        }
    }

    /** Ein Wagen zwischen Abreise und Ankunft. */
    static final class Pending {

        final EntityCoupleableRollingStock old;
        final PortalHop hop;
        final int tick;

        Pending(EntityCoupleableRollingStock old, PortalHop hop, int tick) {
            this.old = old;
            this.hop = hop;
            this.tick = tick;
        }
    }
}
