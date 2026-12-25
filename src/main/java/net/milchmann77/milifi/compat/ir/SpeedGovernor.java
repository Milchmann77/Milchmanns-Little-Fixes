package net.milchmann77.milifi.compat.ir;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

import cam72cam.immersiverailroading.entity.EntityCoupleableRollingStock;
import cam72cam.immersiverailroading.entity.Locomotive;
import cam72cam.immersiverailroading.entity.physics.Consist;
import cam72cam.immersiverailroading.entity.physics.SimulationState;
import cam72cam.immersiverailroading.util.Speed;
import cam72cam.mod.world.World;
import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.util.TickGuard;

/**
 * Hoechstgeschwindigkeit laut Hersteller fuer alle Fahrzeuge (Alessandros Wunsch): Ein Zug faehrt nie schneller als
 * die langsamste Lok darin (getMaxSpeed ihrer Definition) - Wagen allein haben keine Grenze. Wuerde er schneller
 * (bergab, geschoben), bremst er selbst, ohne den Fahrschalter des Spielers zu bewegen.
 * <p>
 * In IRs Physik: Am Anfang von Consist$Particle.computePosition (core/IrGovernorTransformer) - nach Zugkraft und
 * Reibung, bevor das Tempo zu Weg wird - kappt limit das Tempo auf die Grenze des Zuges mal OVER. Knapp ueber der
 * Grenze gibt IR keine Zugkraft mehr (Locomotive.getTractiveEffortNewtons: "> Hoechstgeschwindigkeit" -> 0), so
 * ziehen Lok und Begrenzer nie gleichzeitig. IR rechnet die Zustaende einige Ticks voraus; der Begrenzer ist darin
 * deterministisch, gezaehlt wird die Energie erst im echten Tick (ElectricTrains: held).
 * <p>
 * Die frei werdende Energie gewinnen die Loks zurueck (ElectricTrains): E-Lok in den Fahrdraht, dann in die Akkus;
 * Diesel nur in Akkus in ihren zwei Plaetzen - die sie nie zum Fahren nutzen.
 */
public final class SpeedGovernor {

    /** So weit ueber der Grenze haelt der Begrenzer (0,1 Prozent: bei 160 km/h 160,16 km/h). */
    static final double OVER = 1.001;
    /** Ab diesem Anteil der Grenze gilt ein Zug als vom Begrenzer gehalten (fuer die Rueckgewinnung). */
    static final double HELD = 0.998;
    /** So lange gilt die Hoechstgeschwindigkeit eines Fahrzeugs als bekannt (ms). */
    static final long REFRESH_MS = 5000L;

    /** Je Fahrzeug: {Grenze in m/s (unendlich: keine Lok), Zeitpunkt}. */
    private static final Map<UUID, double[]> VEHICLES = new ConcurrentHashMap<UUID, double[]>();
    /** Je Zug-Gruppe einer Physik-Runde (IR legt sie je Runde neu an): ihre Grenze. */
    private static final Map<Consist, Double> CONSISTS =
            Collections.synchronizedMap(new WeakHashMap<Consist, Double>());

    /** Fuer Tests: Grenze (m/s) je Fahrzeug von Hand statt aus der Welt; null = aus der Welt. */
    @Nullable
    static Function<UUID, Double> lookup;

    private SpeedGovernor() {
    }

    /** Anfang von Consist$Particle.computePosition: Tempo auf die Grenze des Zuges kappen. */
    public static void limit(Consist.Particle particle) {
        try {
            if (!Milchmann77ConfigHandler.irSpeedGovernor || particle == null || particle.state == null) {
                return;
            }
            double vmax = limitOf(particle.state);
            double cap = vmax * OVER;
            if (cap < Double.POSITIVE_INFINITY && Math.abs(particle.velocity_M_S) > cap) {
                particle.velocity_M_S = Math.copySign(cap, particle.velocity_M_S);
            }
        } catch (RuntimeException e) {
            TickGuard.fail("Geschwindigkeitsbegrenzer", e);
        }
    }

    /** Grenze (m/s) des Zuges, zu dem dieser Zustand gehoert: die langsamste Lok darin; unendlich ohne Lok. */
    static double limitOf(SimulationState state) {
        Consist consist = state.consist;
        World world = state.config == null ? null : state.config.world;
        if (consist == null || consist.ids == null) {
            return state.config == null ? Double.POSITIVE_INFINITY : vehicle(world, state.config.id);
        }
        Double known = CONSISTS.get(consist);
        if (known != null) {
            return known.doubleValue();
        }
        double min = slowest(world, consist.ids);
        CONSISTS.put(consist, Double.valueOf(min));
        return min;
    }

    static double slowest(@Nullable World world, List<UUID> ids) {
        double min = Double.POSITIVE_INFINITY;
        for (UUID id : ids) {
            min = Math.min(min, vehicle(world, id));
        }
        return min;
    }

    /** Hoechstgeschwindigkeit eines Fahrzeugs laut Hersteller in m/s; unendlich, wenn es keine Lok ist. */
    static double vehicle(@Nullable World world, @Nullable UUID id) {
        if (id == null) {
            return Double.POSITIVE_INFINITY;
        }
        Function<UUID, Double> test = lookup;
        if (test != null) {
            Double v = test.apply(id);
            return v == null ? Double.POSITIVE_INFINITY : v.doubleValue();
        }
        long now = System.currentTimeMillis();
        if (VEHICLES.size() > 8192) {
            VEHICLES.clear();   // nur Fahrzeuge, die es einmal gab - nie viele, aber nicht ohne Ende
        }
        double[] known = VEHICLES.get(id);
        if (known != null && now - (long) known[1] < REFRESH_MS) {
            return known[0];
        }
        double vmax = Double.POSITIVE_INFINITY;
        Locomotive loco = world == null ? null : world.getEntity(id, Locomotive.class);
        if (loco != null) {
            vmax = metersPerSecond(loco);
        } else if (known != null) {
            vmax = known[0];   // gerade nicht zu finden (Chunkgrenze): bei der alten Grenze bleiben
        }
        VEHICLES.put(id, new double[] {vmax, now});
        return vmax;
    }

    /** getMaxSpeed der Definition in m/s; unendlich ohne Angabe. */
    static double metersPerSecond(Locomotive loco) {
        Speed max = loco.getDefinition().getMaxSpeed(loco.gauge);
        double v = max == null ? 0 : Math.abs(max.metersPerSecond());
        return v > 0 ? v : Double.POSITIVE_INFINITY;
    }

    /**
     * Haelt der Begrenzer diesen Zug gerade - faehrt er an der Grenze seiner langsamsten Lok? Fuer die
     * Rueckgewinnung im echten Tick (nicht in IRs Vorausrechnung).
     */
    static boolean held(EntityCoupleableRollingStock stock, double speedMs) {
        if (!Milchmann77ConfigHandler.irSpeedGovernor) {
            return false;
        }
        Consist consist = stock.consist;
        double vmax = consist != null && consist.ids != null && !consist.ids.isEmpty()
                ? slowest(stock.getWorld(), consist.ids) : vehicle(stock.getWorld(), stock.getUUID());
        return vmax < Double.POSITIVE_INFINITY && Math.abs(speedMs) >= vmax * HELD;
    }

    /** Fuer Tests: alles vergessen. */
    static void reset() {
        VEHICLES.clear();
        CONSISTS.clear();
    }
}
