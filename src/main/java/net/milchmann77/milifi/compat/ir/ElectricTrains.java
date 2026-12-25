package net.milchmann77.milifi.compat.ir;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import cam72cam.immersiverailroading.Config;
import cam72cam.immersiverailroading.entity.FreightTank;
import cam72cam.immersiverailroading.entity.LocomotiveDiesel;
import cam72cam.immersiverailroading.inventory.SlotFilter;
import cam72cam.immersiverailroading.model.StockModel;
import cam72cam.immersiverailroading.model.part.Control;
import cam72cam.immersiverailroading.registry.DefinitionManager;
import cam72cam.immersiverailroading.registry.EntityRollingStockDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveDieselDefinition;
import cam72cam.immersiverailroading.registry.TrackDefinition;
import cam72cam.immersiverailroading.tile.TileRail;
import cam72cam.immersiverailroading.tile.TileRailBase;
import cam72cam.immersiverailroading.util.Speed;
import cam72cam.immersiverailroading.util.VecUtil;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.compat.MekanismItemEnergy;
import net.milchmann77.milifi.tileentity.TileEntitySubstation;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Elektrische Loks fuer Immersive Railroading. IR 1.10 kennt nur Dampf und Diesel; Packs legen
 * E-Loks und Strassenbahnen deshalb als Diesel an, die Treibstoff brauchen. milifi erkennt sie
 * am Stromabnehmer und laesst sie mit Strom fahren:
 *
 * - Erkennung (info): jede Diesel-Definition, deren Animationen, Steuerungen oder Modellgruppen
 *   einen Stromabnehmer nennen (PANT, PANTO, PANTOGRAPH..., STROMABNEHMER), dazu die Liste
 *   irElectricAlways, ohne irElectricNever.
 * - Fahrdraht: Gleisarten, deren Name eines der Woerter aus irCatenaryWords enthaelt (TramPack:
 *   "Tram rails (wire)", "Catenary pole", "Wire" ...) oder die in irCatenaryTracks stehen - unter
 *   einem Drehgestell oder als eigenes Draht-"Gleis" bis irCatenaryHeight Bloecke darueber.
 * - Strom: aus dem Fahrdraht nur mit gehobenem Stromabnehmer (sofern er eine Steuerung hat) und
 *   nur von einem Unterwerk, das an diesem Fahrdraht-Netz haengt (unter einem Mast oder Gleis
 *   mit Draht, siehe CatenaryGrid und TileEntitySubstation); sonst aus Akkus (Forge Energy)
 *   in den beiden Plaetzen der Lok, die unter dem Fahrdraht wieder geladen werden.
 * - Verbrauch: volle Leistung = PS x 735,5 W, 1 RF = 1 J. Es zaehlt der Fahrschalter mal
 *   Wendeschalter, dazu irElectricIdlePercent, solange die Lok eingeschaltet ist.
 * - Rueckgewinnung beim Bremsen: Ist die Lok eingeschaltet, zieht nicht und bremst (Zugbremse oder
 *   Zusatzbremse), wird der Anteil irRegenerativeBraking der Energie, die sie dabei verliert
 *   (Bewegung 1/2 m v^2 und Hoehe m g h), wieder Strom - hoechstens ihre volle Leistung je Tick, mal
 *   irElectricConsumptionPercent wie der Verbrauch. Er geht zuerst in den Fahrdraht (die Unterwerke
 *   des Netzes), was dort nicht hineinpasst, in die Akkus; der Rest wird Waerme.
 *
 * Die Haken setzt core/IrElectricTransformer in LocomotiveDiesel (isRunning,
 * getEngineTemperature, getAppliedTractiveEffort, getFluidFilter, onTick) und
 * FreightTank.initContainerFilter. Der Server rechnet; Clients bekommen den Zustand ueber
 * ElectricNetwork (Anzeige, Motor laeuft ja/nein).
 */
public final class ElectricTrains {

    /** Watt je PS. */
    static final double WATT_PER_PS = 735.49875;
    /** So oft geht der Zustand an die Clients, die die Lok sehen. */
    static final int SYNC_TICKS = 10;
    /** So oft wird nach dem Fahrdraht gesucht. */
    static final int WIRE_TICKS = 4;
    /** Temperatur, die eine E-Lok fuer IR hat - ueber den 75 Grad, ab denen ein Diesel zieht. */
    static final float TEMPERATURE = 80f;
    /** Erdbeschleunigung (m/s^2) fuer die Lageenergie beim Bremsen bergab. */
    static final double G = 9.81;
    /** Der Verbrauch je Meter fuer die Reichweite mittelt ueber etwa so viele Meter. */
    static final double RANGE_WINDOW = 2000;
    /** Erst nach so vielen Metern gilt der gemessene Verbrauch, vorher die Schaetzung. */
    static final double MIN_HISTORY = 50;

    /** Ergebnis der Erkennung je Fahrzeugdefinition. */
    static final class Info {
        static final Info NONE = new Info(false, new String[0]);
        final boolean electric;
        /** Steuergruppen, mit denen man den Stromabnehmer hebt und senkt (leer: immer oben). */
        final String[] pantographs;

        Info(boolean electric, String[] pantographs) {
            this.electric = electric;
            this.pantographs = pantographs;
        }
    }

    /** Was der Server ueber eine Lok weiss. */
    static final class State {
        boolean available;
        boolean wireSeen;
        boolean wire;
        boolean grid;
        boolean up;
        float factor = 1f;
        long rf;
        /** RF in den Akkus und ihr Fassungsvermoegen - Kommazahlen: Mekanisms Wuerfel fassen mehr als 2^31-1. */
        double stored;
        double capacity;
        int wireIn;
        int syncIn;
        int lastFlags = -1;
        /** Gleisstuecke mit Fahrdraht ueber/unter der Lok, und die Unterwerke ihres Netzes. */
        BlockPos[] pieces = CatenaryGraph.NO_POSITIONS;
        BlockPos[] feeders = CatenaryGraph.NO_POSITIONS;
        BlockPos[] feedersFor;
        int feedersVersion;
        /** Rueckgewonnen im letzten Tick (RF), und wohin. */
        long regen;
        boolean regenWire;
        boolean regenBattery;
        /** RF je Tick bei voller Leistung. */
        long rated;
        /** Tempo (m/s) und Position im letzten Tick; lastV < 0: noch keins. */
        double lastV = -1;
        double lastX;
        double lastY;
        double lastZ;
        /** In diesem Tick verlorene Bewegungs- und Lageenergie (J). */
        double lost;
        /** Gleitende Summen ueber die letzten RANGE_WINDOW Meter: Energie netto, verbraucht, Weg. */
        double emaNet;
        double emaGross;
        double emaDist;

        /**
         * Weg seit dem letzten Tick (0 bei einem Sprung - Portal, Teleport) und die dabei verlorene
         * Energie (lost, J): 1/2 m (v0^2 - v1^2) + m g (y0 - y1).
         */
        double motion(double v, double x, double y, double z, double mass, double skew) {
            double moved = 0;
            lost = 0;
            if (lastV >= 0) {
                double expected = Math.max(v, lastV) / 20.0 * Math.max(1, skew);
                double dx = x - lastX;
                double dy = y - lastY;
                double dz = z - lastZ;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d <= expected * 2 + 0.1 && d <= Odometer.MAX_STEP) {
                    moved = d;
                    double m = Math.max(0, mass);
                    lost = 0.5 * m * (lastV * lastV - v * v) + m * G * (lastY - y);
                }
            }
            lastV = v;
            lastX = x;
            lastY = y;
            lastZ = z;
            return moved;
        }

        /** Verbrauch (und Rueckgewinnung) eines Ticks fuer die Reichweite mitschreiben. */
        void record(double moved, long used, long recovered) {
            if (!(moved > 0)) {
                return;
            }
            double k = Math.exp(-moved / RANGE_WINDOW);
            emaNet = emaNet * k + (used - recovered);
            emaGross = emaGross * k + used;
            emaDist = emaDist * k + moved;
        }

        /** Ist der Verbrauch je Meter schon gemessen (sonst geschaetzt)? */
        boolean measured() {
            return emaDist >= MIN_HISTORY && Math.max(emaNet, 0.2 * emaGross) > 0;
        }

        /**
         * RF je Meter: gemessen ueber die letzten Kilometer (netto, die Rueckgewinnung zaehlt hoechstens
         * 80 Prozent), sonst geschaetzt - volle Leistung bei Hoechstgeschwindigkeit. <= 0: unbekannt.
         */
        double perMeter(double ratedRf, double maxBlocksPerTick) {
            if (measured()) {
                return Math.max(emaNet, 0.2 * emaGross) / emaDist;
            }
            return ratedRf > 0 && maxBlocksPerTick > 0 ? ratedRf / maxBlocksPerTick : -1;
        }
    }

    /** Zustand, wie ihn ein Client vom Server bekommt. */
    public static final class ClientState {
        public final int flags;
        public final long rf;
        /** Rueckgewonnen beim Bremsen (RF/t), 0 sonst. */
        public final long regen;
        public final int batteryPermille;
        public final float factor;
        public final long time;

        public ClientState(int flags, long rf, long regen, int batteryPermille, float factor) {
            this.flags = flags;
            this.rf = rf;
            this.regen = regen;
            this.batteryPermille = batteryPermille;
            this.factor = factor;
            this.time = System.currentTimeMillis();
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    // Bits im Zustand fuer die Clients
    public static final int AVAILABLE = 1;
    public static final int WIRE = 2;
    public static final int PANTOGRAPH_UP = 4;
    public static final int HAS_PANTOGRAPH = 8;
    public static final int BATTERY = 16;
    public static final int GRID = 32;
    public static final int WIRE_SEEN = 64;
    public static final int TURNED_ON = 128;
    /** Bremsenergie ging in diesem Tick in den Fahrdraht bzw. in die Akkus. */
    public static final int REGEN_WIRE = 256;
    public static final int REGEN_BATTERY = 512;
    /** Die Reichweite ist geschaetzt (noch zu wenig gefahren), nicht gemessen. */
    public static final int RANGE_ESTIMATED = 1024;

    private static final Map<String, Info> INFO = new ConcurrentHashMap<String, Info>();
    private static final Map<String, Boolean> TRACKS = new ConcurrentHashMap<String, Boolean>();
    private static final Map<LocomotiveDiesel, State> SERVER =
            Collections.synchronizedMap(new WeakHashMap<LocomotiveDiesel, State>());
    /** Vom Server gemeldeter Zustand je Entity-Nummer (nur auf dem Client gefuellt). */
    public static final Map<Integer, ClientState> CLIENT = new ConcurrentHashMap<Integer, ClientState>();

    /** Akkus statt Treibstoff in den beiden Plaetzen einer E-Lok. */
    static final SlotFilter BATTERY_SLOT = stack -> stack != null && stack.internal != null && !stack.internal.isEmpty()
            && stack.internal.hasCapability(CapabilityEnergy.ENERGY, null);

    private static volatile int configSignature;
    private static volatile long configCheckedAt;

    private ElectricTrains() {
    }

    // ------------------------------------------------------------------
    // Haken aus core/IrElectricTransformer
    // ------------------------------------------------------------------

    /** Faehrt diese Lok elektrisch? */
    public static boolean electric(LocomotiveDiesel loco) {
        try {
            return Milchmann77ConfigHandler.irElectric && info(loco).electric;
        } catch (RuntimeException e) {
            TickGuard.fail("Elektrische Loks", e);
            return false;
        }
    }

    /** LocomotiveDiesel.isRunning fuer eine E-Lok: eingeschaltet und Strom da. */
    public static boolean running(LocomotiveDiesel loco) {
        if (!loco.isTurnedOn()) {
            return false;
        }
        if (!Config.isFuelRequired(loco.gauge)) {
            return true;   // ohne Treibstoffpflicht auch ohne Strom - wie IR beim Diesel
        }
        World world = loco.getWorld();
        if (world != null && world.isClient) {
            ClientState state = CLIENT.get(loco.getId());
            return state == null || state.has(AVAILABLE);
        }
        State state = SERVER.get(loco);
        return state != null && state.available;
    }

    /** LocomotiveDiesel.getEngineTemperature: eine E-Lok ist immer "warm". */
    public static float temperature(LocomotiveDiesel loco) {
        return TEMPERATURE;
    }

    /** LocomotiveDiesel.getAppliedTractiveEffort: weniger Zugkraft, wenn der Strom nicht reicht. */
    public static double effort(double newtons, LocomotiveDiesel loco) {
        if (newtons == 0 || !electric(loco)) {
            return newtons;
        }
        World world = loco.getWorld();
        float factor;
        if (world != null && world.isClient) {
            ClientState state = CLIENT.get(loco.getId());
            factor = state == null ? 1f : state.factor;
        } else {
            if (raw) {
                return newtons;   // tractionShare fragt IRs Zugkraft ohne den Faktor
            }
            State state = SERVER.get(loco);
            factor = state == null ? 1f : state.factor;
        }
        return newtons * factor;
    }

    /** IR rechnet die Leistung einer Diesellok mit 745,7 W je PS und 82 Prozent Wirkungsgrad. */
    static final double IR_WATT_PER_HP = 745.7;
    static final double IR_EFFICIENCY = 0.82;

    /** Waehrend tractionShare IRs Zugkraft abfragt: effort ohne den Faktor fuer fehlenden Strom (nur Server). */
    private static boolean raw;

    /**
     * Anteil der vollen Leistung, den die Lok gerade wirklich auf die Schiene bringt (0 bis 1): IRs Zugkraft bei
     * diesem Tempo mal Tempo, geteilt durch die volle Leistung am Rad (PS x 745,7 W x 0,82 wie bei IR). Ueber der
     * Hoechstgeschwindigkeit gibt IR keine Zugkraft (0), an der Haftgrenze weniger als voll. Bis 26w51 zaehlte nur
     * die Stellung von Fahr- und Wendeschalter: Wer bei Hoechstgeschwindigkeit Vollgas gab, bezahlte die volle
     * Leistung, obwohl die Lok nicht schneller wurde.
     */
    static double tractionShare(LocomotiveDiesel loco, Speed speed) {
        if (speed == null) {
            return 0;
        }
        double full = loco.getDefinition().getHorsePower(loco.gauge) * IR_WATT_PER_HP * IR_EFFICIENCY;
        if (!(full > 0)) {
            return 0;
        }
        double newtons;
        raw = true;
        try {
            newtons = loco.getTractiveEffortNewtons(speed);
        } finally {
            raw = false;
        }
        return share(Math.abs(newtons) * Math.abs(speed.metersPerSecond()), full);
    }

    /** Ende von FreightTank.initContainerFilter: Akkus statt Treibstoff-Eimern. */
    public static void containerFilter(FreightTank tank) {
        if (!(tank instanceof LocomotiveDiesel)) {
            return;
        }
        LocomotiveDiesel loco = (LocomotiveDiesel) tank;
        if (electric(loco)) {
            batterySlots(loco);
        } else if (Milchmann77ConfigHandler.irDieselBatteries) {
            dieselSlots(loco);
        }
    }

    /** Ende von LocomotiveDiesel.onTick (Client und Server). */
    public static void tick(LocomotiveDiesel loco) {
        try {
            if (!electric(loco)) {
                dieselTick(loco);
                return;
            }
            batterySlots(loco);
            World world = loco.getWorld();
            if (world == null || world.isClient || DerailTrains.isWreck(loco)) {
                return;   // ein Wrack (DerailTrains) zieht keinen Strom mehr
            }
            serverTick(loco, world);
        } catch (RuntimeException e) {
            TickGuard.fail("Elektrische Loks", e);
        }
    }

    // ------------------------------------------------------------------
    // Server
    // ------------------------------------------------------------------

    static void serverTick(LocomotiveDiesel loco, World world) {
        State s = SERVER.get(loco);
        if (s == null) {
            s = new State();
            SERVER.put(loco, s);
        }
        Info info = info(loco);
        s.up = pantographUp(loco, info);
        if (--s.wireIn <= 0) {
            s.pieces = wirePieces(loco);
            s.wireSeen = s.pieces.length > 0;
            s.wireIn = WIRE_TICKS;
        }
        s.wire = s.up && s.wireSeen;

        boolean on = loco.isTurnedOn();
        double rated = ratedRf(loco);
        Speed speed = loco.getCurrentSpeed();
        double traction = on ? tractionShare(loco, speed) : 0;
        double idle = on ? Milchmann77ConfigHandler.irElectricIdlePercent / 100.0 : 0;
        long tractionRf = on ? (long) Math.ceil(rated * traction) : 0;
        long idleRf = (long) Math.ceil(rated * idle);
        long need = tractionRf + idleRf;

        ItemStackHandler slots = loco.cargoItems == null ? null : loco.cargoItems.internal;
        Vec3d pos = loco.getPosition();
        double skew = loco.getTickSkew();
        double moved = s.motion(speed == null ? 0 : Math.abs(speed.metersPerSecond()), pos.x, pos.y, pos.z,
                loco.getWeight(), skew);
        long supplied = 0;
        boolean grid = false;
        BlockPos[] feeders = null;
        if (s.wire) {
            feeders = feeders(world.internal, s);
            long space = charge(slots, Math.max(0, Milchmann77ConfigHandler.irBatteryChargeRate), true);
            long got = TileEntitySubstation.draw(world.internal, feeders, pos.x, pos.z, need + space);
            long forTrain = Math.min(got, need);
            supplied += forTrain;
            if (got > forTrain) {
                charge(slots, got - forTrain, false);
            }
            grid = got > 0 || TileEntitySubstation.available(world.internal, feeders) > 0;
        }
        if (supplied < need) {
            supplied += discharge(slots, need - supplied);
        }

        // Rueckgewinnung: erst in den Fahrdraht, was dort nicht hineinpasst, in die Akkus.
        s.regen = 0;
        s.regenWire = false;
        s.regenBattery = false;
        boolean brake = braking(loco);
        if (on && tractionRf == 0 && s.lost > 0
                && (brake || SpeedGovernor.held(loco, speed == null ? 0 : speed.metersPerSecond()))) {
            long amount = regenRf(recoverable(loco, s.lost, moved, brake),
                    Milchmann77ConfigHandler.irRegenerativeBraking,
                    Milchmann77ConfigHandler.irElectricConsumptionPercent, rated * Math.max(1, skew));
            long fed = amount > 0 && s.wire && feeders != null
                    ? TileEntitySubstation.feed(world.internal, feeders, pos.x, pos.z, amount) : 0;
            long charged = amount > fed ? charge(slots, amount - fed, false) : 0;
            s.regen = fed + charged;
            s.regenWire = fed > 0;
            s.regenBattery = charged > 0;
        }

        double[] battery = battery(slots);
        s.stored = battery[0];
        s.capacity = battery[1];
        s.grid = grid;
        s.available = grid || battery[0] > 0;
        s.factor = smooth(s.factor, factor(supplied, idleRf, tractionRf));
        s.rf = supplied;
        s.rated = (long) Math.ceil(rated);
        s.record(moved, supplied, s.regen);

        int flags = flags(s, info, on);
        if (--s.syncIn <= 0 || flags != s.lastFlags) {
            s.syncIn = SYNC_TICKS;
            s.lastFlags = flags;
            ElectricNetwork.send(loco, flags, s.rf, s.regen, permille(s.stored, s.capacity), s.factor);
        }
    }

    /**
     * Was von der verlorenen Energie eines Ticks zurueckkommen kann. Mit der Bremse alles (wie bisher). Haelt nur
     * der Begrenzer die Hoechstgeschwindigkeit (SpeedGovernor), ohne die Rollreibung: Sie haette die Lok ohnehin
     * gebremst - sonst bekaeme man auf ebener Strecke an der Grenze Strom aus dem Nichts.
     */
    static double recoverable(LocomotiveDiesel loco, double lost, double moved, boolean brake) {
        if (!(lost > 0)) {
            return 0;
        }
        if (brake) {
            return lost;
        }
        return Math.max(0, lost - rollingLoss(loco.getDefinition().rollingResistanceCoefficient, loco.getWeight(),
                moved));
    }

    /** Rollreibung ueber moved Meter wie bei IR: Beiwert x Masse x g x Weg (Joule). */
    static double rollingLoss(double coefficient, double massKg, double moved) {
        return Math.max(0, coefficient) * Math.max(0, massKg) * G * Math.max(0, moved);
    }

    // ------------------------------------------------------------------
    // Diesel: Akkus laden beim Bremsen (Alessandros Wunsch), nie zum Fahren
    // ------------------------------------------------------------------

    /** Die zwei Plaetze einer Diesellok: Treibstoff-Behaelter wie bei IR und dazu Akkus. */
    static final SlotFilter FUEL_OR_BATTERY = stack -> SlotFilter.FLUID_CONTAINER.apply(stack)
            || BATTERY_SLOT.apply(stack);

    static void dieselSlots(LocomotiveDiesel loco) {
        if (loco.cargoItems == null || loco.cargoItems.filter == null) {
            return;
        }
        int slots = loco.cargoItems.getSlotCount();
        for (int i = 0; i < slots; i++) {
            if (loco.cargoItems.filter.get(i) != FUEL_OR_BATTERY) {
                loco.cargoItems.filter.put(i, FUEL_OR_BATTERY);
            }
        }
    }

    /**
     * Diesellok: Akkus in ihren Plaetzen laden beim Bremsen - mit der Bremse oder wenn der Begrenzer die
     * Hoechstgeschwindigkeit haelt -, mit dem Wirkungsgrad der Rueckgewinnung, hoechstens die volle Leistung je Tick.
     * Zum Fahren nutzt sie sie nie. Ohne Akku rechnet sie nichts.
     */
    static void dieselTick(LocomotiveDiesel loco) {
        if (!Milchmann77ConfigHandler.irDieselBatteries) {
            return;
        }
        dieselSlots(loco);
        World world = loco.getWorld();
        if (world == null || world.isClient || DerailTrains.isWreck(loco)) {
            return;
        }
        ItemStackHandler slots = loco.cargoItems == null ? null : loco.cargoItems.internal;
        if (!hasBattery(slots)) {
            SERVER.remove(loco);
            return;
        }
        State s = SERVER.get(loco);
        if (s == null) {
            s = new State();
            SERVER.put(loco, s);
        }
        Vec3d pos = loco.getPosition();
        Speed speed = loco.getCurrentSpeed();
        double v = speed == null ? 0 : speed.metersPerSecond();
        double skew = loco.getTickSkew();
        double moved = s.motion(Math.abs(v), pos.x, pos.y, pos.z, loco.getWeight(), skew);
        boolean brake = braking(loco);
        s.regen = 0;
        s.regenBattery = false;
        if (s.lost > 0 && tractionShare(loco, speed) == 0 && (brake || SpeedGovernor.held(loco, v))) {
            double full = ratedRf(loco.getDefinition().getHorsePower(loco.gauge), 100);
            long amount = regenRf(recoverable(loco, s.lost, moved, brake),
                    Milchmann77ConfigHandler.irRegenerativeBraking, 100, full * Math.max(1, skew));
            long charged = amount > 0 ? charge(slots, amount, false) : 0;
            s.regen = charged;
            s.regenBattery = charged > 0;
        }
    }

    /** Liegt in den Plaetzen ein Akku (Forge Energy)? */
    static boolean hasBattery(ItemStackHandler slots) {
        if (slots != null) {
            for (int i = 0; i < slots.getSlots(); i++) {
                if (energy(slots.getStackInSlot(i)) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Bremst die Lok gerade (Zugbremse, Zusatzbremse oder Druck in der Hauptluftleitung)? */
    static boolean braking(LocomotiveDiesel loco) {
        return loco.getTrainBrake() > 0.01f || loco.getIndependentBrake() > 0.01f || loco.getBrakePressure() > 0.01f;
    }

    /**
     * RF eines Ticks aus der beim Bremsen verlorenen Energie: Joule (= RF) mal Wirkungsgrad mal
     * irElectricConsumptionPercent, hoechstens limit (die volle Leistung der Lok).
     */
    static long regenRf(double lostJoules, double efficiency, int percent, double limit) {
        if (!(lostJoules > 0) || !(efficiency > 0) || percent <= 0 || !(limit > 0)) {
            return 0;
        }
        double rf = lostJoules * Math.min(1.0, efficiency) * percent / 100.0;
        return (long) Math.floor(Math.min(rf, limit));
    }

    // ------------------------------------------------------------------
    // Fuer den Fuehrerstand (TrainCab)
    // ------------------------------------------------------------------

    /** Was der Server ueber diese Lok weiss - null, solange sie noch nicht gerechnet wurde. */
    static State serverState(LocomotiveDiesel loco) {
        return SERVER.get(loco);
    }

    /** Bits wie fuer die Anzeige beim Fahren, dazu RANGE_ESTIMATED. */
    static int cabFlags(LocomotiveDiesel loco, State s) {
        int flags = flags(s, info(loco), loco.isTurnedOn());
        return s.measured() ? flags : flags | RANGE_ESTIMATED;
    }

    /** Reichweite mit den Akkus in Metern; -1 ohne Akkus oder ohne Anhaltspunkt fuer den Verbrauch. */
    static double rangeMeters(LocomotiveDiesel loco, State s) {
        if (s.capacity <= 0) {
            return -1;
        }
        double vmax = 0;
        try {
            Speed max = loco.getDefinition().getMaxSpeed(loco.gauge);
            vmax = max == null ? 0 : Math.abs(max.minecraft());
        } catch (RuntimeException e) {
            vmax = 0;
        }
        double perMeter = s.perMeter(s.rated, vmax);
        return perMeter > 0 ? s.stored / perMeter : -1;
    }

    /** Die Unterwerke am Netz der Stuecke ueber der Lok (neu bestimmt, wenn sich etwas aendert). */
    static BlockPos[] feeders(net.minecraft.world.World world, State s) {
        int version = CatenaryGrid.version(world);
        if (s.feedersFor == null || s.feedersVersion != version || !Arrays.equals(s.feedersFor, s.pieces)) {
            s.feeders = CatenaryGrid.feeders(world, s.pieces);
            s.feedersFor = s.pieces;
            s.feedersVersion = CatenaryGrid.version(world);
        }
        return s.feeders;
    }

    /** RF je Tick bei voller Leistung: PS x 735,5 W / 20, mal irElectricConsumptionPercent. */
    static double ratedRf(LocomotiveDiesel loco) {
        double hp = loco.getDefinition().getHorsePower(loco.gauge);
        return ratedRf(hp, Milchmann77ConfigHandler.irElectricConsumptionPercent);
    }

    static double ratedRf(double horsepower, int percent) {
        return Math.max(0, horsepower) * WATT_PER_PS / 20.0 * Math.max(0, percent) / 100.0;
    }

    /** Anteil der Zugkraft, den der gelieferte Strom erlaubt (der Grundverbrauch geht vor). */
    static float factor(long supplied, long idleRf, long tractionRf) {
        if (tractionRf <= 0) {
            return 1f;
        }
        double forTraction = Math.max(0, supplied - idleRf);
        return (float) Math.min(1.0, forTraction / tractionRf);
    }

    /** Nicht springen: halb der alte, halb der neue Wert. */
    static float smooth(float old, float now) {
        return now >= old ? now : (old + now) * 0.5f;
    }

    static int flags(State s, Info info, boolean on) {
        int flags = 0;
        if (s.available) {
            flags |= AVAILABLE;
        }
        if (s.wire) {
            flags |= WIRE;
        }
        if (s.up) {
            flags |= PANTOGRAPH_UP;
        }
        if (info.pantographs.length > 0) {
            flags |= HAS_PANTOGRAPH;
        }
        if (s.capacity > 0) {
            flags |= BATTERY;
        }
        if (s.grid) {
            flags |= GRID;
        }
        if (s.wireSeen) {
            flags |= WIRE_SEEN;
        }
        if (on) {
            flags |= TURNED_ON;
        }
        if (s.regenWire) {
            flags |= REGEN_WIRE;
        }
        if (s.regenBattery) {
            flags |= REGEN_BATTERY;
        }
        return flags;
    }

    static int permille(double stored, double capacity) {
        return (int) Math.round(share(stored, capacity) * 1000);
    }

    /**
     * Anteil gespeichert / Fassungsvermoegen, 0 bis 1. Zwei kreative Wuerfel ergeben zusammen unendlich - unendlich
     * durch unendlich ist voll, nicht NaN.
     */
    public static double share(double stored, double capacity) {
        if (!(capacity > 0) || !(stored > 0)) {
            return 0;
        }
        double share = stored / capacity;
        if (Double.isNaN(share)) {
            return stored >= capacity ? 1 : 0;
        }
        return Math.max(0, Math.min(1, share));
    }

    // ------------------------------------------------------------------
    // Akkus in den Plaetzen der Lok
    // ------------------------------------------------------------------

    static void batterySlots(LocomotiveDiesel loco) {
        if (loco.cargoItems == null || loco.cargoItems.filter == null) {
            return;
        }
        int slots = loco.cargoItems.getSlotCount();
        for (int i = 0; i < slots; i++) {
            if (loco.cargoItems.filter.get(i) != BATTERY_SLOT) {
                loco.cargoItems.filter.put(i, BATTERY_SLOT);
            }
        }
    }

    static IEnergyStorage energy(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasCapability(CapabilityEnergy.ENERGY, null)) {
            return null;
        }
        return stack.getCapability(CapabilityEnergy.ENERGY, null);
    }

    /** Mekanism geladen? Dann zaehlen seine Items ueber MekanismItemEnergy. Erst beim ersten Bedarf (Tests: setzen). */
    static Boolean mekanism;

    static boolean mekanism() {
        Boolean loaded = mekanism;
        if (loaded == null) {
            try {
                loaded = Boolean.valueOf(Loader.isModLoaded("mekanism"));
            } catch (RuntimeException e) {
                loaded = Boolean.FALSE;   // ohne laufendes Forge
            }
            mekanism = loaded;
        }
        return loaded.booleanValue();
    }

    /**
     * Gespeichert und Fassungsvermoegen aller Akkus in RF. Items von Mekanism direkt aus Mekanism (ueber Forge Energy
     * hoechstens 2^31-1 je Item), alle anderen ueber Forge Energy.
     */
    static double[] battery(ItemStackHandler slots) {
        double stored = 0;
        double capacity = 0;
        if (slots != null) {
            for (int i = 0; i < slots.getSlots(); i++) {
                ItemStack stack = slots.getStackInSlot(i);
                double[] big = !stack.isEmpty() && mekanism() ? MekanismItemEnergy.energy(stack) : null;
                if (big != null) {
                    stored += big[0];
                    capacity += big[1];
                    continue;
                }
                IEnergyStorage e = energy(stack);
                if (e != null) {
                    stored += Math.max(0, e.getEnergyStored());
                    capacity += Math.max(0, e.getMaxEnergyStored());
                }
            }
        }
        return new double[] {stored, capacity};
    }

    /** Nimmt bis zu amount RF aus den Akkus, gibt zurueck, wie viel. */
    static long discharge(ItemStackHandler slots, long amount) {
        long got = 0;
        if (slots != null) {
            for (int i = 0; i < slots.getSlots() && got < amount; i++) {
                IEnergyStorage e = energy(slots.getStackInSlot(i));
                if (e != null && e.canExtract()) {
                    got += e.extractEnergy((int) Math.min(Integer.MAX_VALUE, amount - got), false);
                }
            }
        }
        return got;
    }

    /** Laedt bis zu amount RF in die Akkus (simulate: nur nachsehen), gibt zurueck, wie viel. */
    static long charge(ItemStackHandler slots, long amount, boolean simulate) {
        long put = 0;
        if (slots != null) {
            for (int i = 0; i < slots.getSlots() && put < amount; i++) {
                IEnergyStorage e = energy(slots.getStackInSlot(i));
                if (e != null && e.canReceive()) {
                    put += e.receiveEnergy((int) Math.min(Integer.MAX_VALUE, amount - put), simulate);
                }
            }
        }
        return put;
    }

    // ------------------------------------------------------------------
    // Stromabnehmer und Fahrdraht
    // ------------------------------------------------------------------

    /** Ist der Stromabnehmer oben? Ohne Steuerung dafuer: immer. */
    static boolean pantographUp(LocomotiveDiesel loco, Info info) {
        if (info.pantographs.length == 0) {
            return true;
        }
        for (String group : info.pantographs) {
            if (loco.getControlPosition(group) >= 0.5f) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gleisstuecke mit Fahrdraht ueber den Drehgestellen und der Mitte der Lok (Schluessel ihrer
     * Hauptbloecke, jedes nur einmal); leer, wenn kein Fahrdraht da ist.
     */
    static BlockPos[] wirePieces(LocomotiveDiesel loco) {
        EntityRollingStockDefinition def = loco.getDefinition();
        World world = loco.getWorld();
        Vec3d center = loco.getPosition();
        float yaw = loco.getRotationYaw();
        float[] offsets = {def.getBogeyFront(loco.gauge), def.getBogeyRear(loco.gauge), 0f};
        BlockPos[] found = new BlockPos[offsets.length];
        int n = 0;
        for (float offset : offsets) {
            BlockPos piece = wireAt(world, center.add(VecUtil.fromWrongYaw(offset, yaw)));
            if (piece == null) {
                continue;
            }
            boolean known = false;
            for (int i = 0; i < n; i++) {
                known |= found[i].equals(piece);
            }
            if (!known) {
                found[n++] = piece;
            }
        }
        return Arrays.copyOf(found, n);
    }

    /**
     * Das Gleisstueck mit Fahrdraht in dieser Spalte - das Gleis selbst, ein Draht darueber, oder
     * an einer Kreuzung das Gleis darunter. null, wenn keins da ist.
     */
    static BlockPos wireAt(World world, Vec3d at) {
        int x = (int) Math.floor(at.x);
        int y = (int) Math.floor(at.y);
        int z = (int) Math.floor(at.z);
        int height = Math.max(0, Milchmann77ConfigHandler.irCatenaryHeight);
        for (int dy = -1; dy <= height; dy++) {
            Vec3i pos = new Vec3i(x, y + dy, z);
            if (!world.isBlockLoaded(pos)) {
                continue;
            }
            TileRailBase base = world.getBlockEntity(pos, TileRailBase.class);
            if (base == null) {
                continue;
            }
            TileRail rail = TrackGeometry.own(base);
            if (rail != null && rail.info != null && catenary(rail.info.settings.track)) {
                Vec3i parent = base.getParent();
                return CatenaryGrid.WorldRails.key(parent != null ? parent : rail.getPos());
            }
            if (base.getReplaced() != null) {
                TileRailBase below = base.getReplacedTile();
                Vec3i parent = below == null ? null : below.getParent();
                TileRail other = below == null ? null : TrackGeometry.own(below);
                // auch ein Teilstueck eines langen Gleises (sein Hauptblock zeigt aufs erste Stueck)
                if (parent != null && other != null && other.info != null && catenary(other.info.settings.track)) {
                    return CatenaryGrid.WorldRails.key(parent);
                }
            }
        }
        return null;
    }

    /** Ist diese Gleisart ein Gleis mit Fahrdraht (oder ein Fahrdraht)? */
    public static boolean catenary(String trackId) {
        if (trackId == null) {
            return false;
        }
        checkConfig();
        Boolean known = TRACKS.get(trackId);
        if (known == null) {
            String name = null;
            try {
                TrackDefinition def = DefinitionManager.getTrack(trackId);
                name = def == null ? null : def.name;
            } catch (RuntimeException e) {
                // unbekannte Gleisart: nur der Name aus der ID zaehlt
            }
            known = Boolean.valueOf(catenary(trackId, name, Milchmann77ConfigHandler.irCatenaryTracks,
                    Milchmann77ConfigHandler.irCatenaryWords));
            TRACKS.put(trackId, known);
        }
        return known.booleanValue();
    }

    /** Die eigentliche Regel, ohne IR: ausdruecklich genannt, oder eines der Woerter im Namen. */
    static boolean catenary(String trackId, String name, String[] tracks, String[] words) {
        String id = trackId.toLowerCase(Locale.ROOT);
        String shortId = shortTrack(id);
        for (String entry : tracks) {
            String e = entry == null ? "" : entry.trim().toLowerCase(Locale.ROOT);
            if (!e.isEmpty() && (e.equals(id) || e.equals(shortId))) {
                return true;
            }
        }
        String text = shortId + " " + (name == null ? "" : name.toLowerCase(Locale.ROOT));
        for (String word : words) {
            String w = word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
            if (!w.isEmpty() && text.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /** "immersiverailroading:track/rails_wire.json" -> "rails_wire". */
    static String shortTrack(String id) {
        String s = id;
        int slash = s.lastIndexOf('/');
        if (slash >= 0) {
            s = s.substring(slash + 1);
        }
        int colon = s.indexOf(':');
        if (colon >= 0) {
            s = s.substring(colon + 1);
        }
        if (s.endsWith(".json") || s.endsWith(".caml")) {
            s = s.substring(0, s.length() - 5);
        }
        return s;
    }

    // ------------------------------------------------------------------
    // Erkennung
    // ------------------------------------------------------------------

    static Info info(LocomotiveDiesel loco) {
        EntityRollingStockDefinition def = loco.getDefinition();
        return def == null ? Info.NONE : info(def);
    }

    /** Erkennung einer Definition, gemerkt je defID. */
    public static boolean electric(EntityRollingStockDefinition def) {
        return Milchmann77ConfigHandler.irElectric && def != null && info(def).electric;
    }

    static Info info(EntityRollingStockDefinition def) {
        checkConfig();
        Info info = INFO.get(def.defID);
        if (info == null) {
            info = detect(def);
            INFO.put(def.defID, info);
        }
        return info;
    }

    static Info detect(EntityRollingStockDefinition def) {
        if (!(def instanceof LocomotiveDieselDefinition)) {
            return Info.NONE;
        }
        String id = def.defID;
        if (listed(Milchmann77ConfigHandler.irElectricNever, id)) {
            return Info.NONE;
        }
        Set<String> animated = new LinkedHashSet<String>();
        if (def.animations != null) {
            for (EntityRollingStockDefinition.AnimationDefinition a : def.animations) {
                if (a != null && pantograph(a.control_group)) {
                    animated.add(a.control_group);
                }
            }
        }
        Set<String> controls = new LinkedHashSet<String>();
        boolean modelPart = false;
        boolean modelKnown = false;
        StockModel<?, ?> model = null;
        try {
            model = ((LocomotiveDieselDefinition) def).getModel();
        } catch (RuntimeException e) {
            model = null;
        }
        if (model != null) {
            modelKnown = true;
            for (Control<?> control : model.getControls()) {
                if (control != null && control.controlGroup != null
                        && (pantograph(control.controlGroup) || pantograph(control.label))) {
                    controls.add(control.controlGroup);
                }
            }
            for (String group : model.groups()) {
                if (pantograph(group)) {
                    modelPart = true;
                    break;
                }
            }
        }
        boolean found = !animated.isEmpty() || !controls.isEmpty() || modelPart;
        if (!found && !listed(Milchmann77ConfigHandler.irElectricAlways, id)) {
            return Info.NONE;
        }
        // Heben und senken nur ueber Steuerungen, die es im Modell wirklich gibt.
        Set<String> groups = modelKnown ? controls : animated;
        return new Info(true, groups.toArray(new String[groups.size()]));
    }

    /** Steht diese Definition in der Liste (ganze ID oder Dateiname ohne Endung)? */
    static boolean listed(String[] list, String defId) {
        String id = defId.toLowerCase(Locale.ROOT);
        String shortId = shortTrack(id);
        for (String entry : list) {
            String e = entry == null ? "" : entry.trim().toLowerCase(Locale.ROOT);
            if (!e.isEmpty() && (e.equals(id) || e.equals(shortId))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Nennt dieser Name einen Stromabnehmer? Teile getrennt an allem, was kein Buchstabe oder
     * keine Ziffer ist: PANT, PANT1, PANTO, PANTO2, PANTOGRAPH..., PANTOGRAF..., STROMABNEHMER.
     * PANTRY oder PANTHER zaehlen nicht.
     */
    public static boolean pantograph(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        for (String token : name.toUpperCase(Locale.ROOT).split("[^A-Z0-9]+")) {
            if (token.matches("PANT[0-9]*|PANTO[0-9]*|PANTOGRA[PF].*|STROMABNEHMER[0-9]*|PANTOS?")) {
                return true;
            }
        }
        return false;
    }

    /** Hat sich die Config geaendert (hoechstens einmal je Sekunde nachgesehen)? Dann neu erkennen. */
    static void checkConfig() {
        long now = System.currentTimeMillis();
        if (now - configCheckedAt < 1000) {
            return;
        }
        configCheckedAt = now;
        int signature = Arrays.hashCode(new Object[] {Boolean.valueOf(Milchmann77ConfigHandler.irElectric),
                Arrays.hashCode(Milchmann77ConfigHandler.irElectricAlways),
                Arrays.hashCode(Milchmann77ConfigHandler.irElectricNever),
                Arrays.hashCode(Milchmann77ConfigHandler.irCatenaryWords),
                Arrays.hashCode(Milchmann77ConfigHandler.irCatenaryTracks)});
        if (signature != configSignature) {
            configSignature = signature;
            INFO.clear();
            TRACKS.clear();
        }
    }
}
