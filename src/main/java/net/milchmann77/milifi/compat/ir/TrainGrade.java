package net.milchmann77.milifi.compat.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import cam72cam.immersiverailroading.Config;
import cam72cam.immersiverailroading.entity.EntityCoupleableRollingStock;
import cam72cam.immersiverailroading.entity.Locomotive;
import cam72cam.immersiverailroading.library.Gauge;
import cam72cam.immersiverailroading.library.PhysicalMaterials;
import cam72cam.immersiverailroading.registry.EntityRollingStockDefinition;
import cam72cam.immersiverailroading.registry.HandCarDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveDieselDefinition;
import cam72cam.immersiverailroading.registry.LocomotiveSteamDefinition;
import cam72cam.immersiverailroading.util.Speed;

/**
 * Welche Steigung ein Zug von Immersive Railroading schafft (seit 17.12.2026) - mit IRs eigener Physik (1.10):
 * die Zugkraft aller Loks gegen Hangabtrieb und Rollwiderstand aller Fahrzeuge.
 *
 * - Hangabtrieb: Masse x 9,8 x sin(Neigung) x slopeMultiplier (SimulationState.forcesNewtons).
 * - Rollwiderstand: rolling_resistance_coefficient x Masse x 9,8, im Stand dazu 0,001 x Masse x 9,8
 *   (SimulationState.frictionNewtons).
 * - Haftgrenze einer Lok (Locomotive.getStaticTractiveEffort): Gewicht x 9,8 x Haftreibung Stahl auf Stahl x
 *   Schienenzustand (trocken 0,5, Regen x 0,6, Schnee x 0,4) x 4 / factor_of_adhesion x tractionMultiplier.
 *   Schleudert sie, rechnet IR mit der halben Gleitreibung statt der Haftreibung - so lange, bis ihre Zugkraft
 *   darunter faellt.
 * - Diesel (auch die elektrischen Loks von milifi): PS x 745,7 W x 0,82 / Tempo, im Stand durch 0,001 m/s - beim
 *   Anfahren also immer ueber der Haftgrenze. Ohne Schleuderschutz (dynamic traction control) schleudert sie dann,
 *   mit bekommt sie 95 Prozent der Haftgrenze. Draisine: dieselbe Formel, hier mit einer Person.
 * - Dampf: die groessere von Anfahrzugkraft und PS x 375 / mph, mal (1 - 0,25 x Tempo / Hoechstgeschwindigkeit)
 *   hoch 3 bei vollem Regler und ganz ausgelegter Steuerung, bei vollem Kesseldruck. Mit dem Regler laesst sie
 *   sich knapp unter der Haftgrenze halten.
 *
 * Zwei Werte: anfahren (aus dem Stand, mit dem Anfahrwiderstand) und bei der Hoechstgeschwindigkeit der
 * langsamsten Lok im Zug. Alle Loks ziehen mit voller Kraft. Zahnradloks haben auf Zahnstange keine Haftgrenze -
 * hier gerechnet wie auf gewoehnlichem Gleis.
 */
public final class TrainGrade {

    /** Erdbeschleunigung bei IR. */
    static final double G = 9.8;
    /** Anfahrwiderstand im Stand, Anteil des Gewichts (SimulationState.frictionNewtons). */
    static final double START_FRICTION = 0.001;
    /** Schienenzustand trocken (Locomotive.slipCoefficient). */
    static final double DRY = 0.5;
    /** Schleuderschutz: so viel der Haftgrenze (LocomotiveDiesel.getAppliedTractiveEffort). */
    static final double DTC = 0.95;
    /** Diesel: kleinstes Tempo in der Formel (m/s). */
    static final double MIN_SPEED = 0.001;
    /** Dampf: so viel weniger Fuellung bei Hoechstgeschwindigkeit. */
    static final double STEAM_FALLOFF = 0.25;
    /** Dampf: PS x 375 / mph. */
    static final double STEAM_HP = 375;
    /** m/s in mph. */
    static final double MPH = 2.2369362920544;

    private TrainGrade() {
    }

    /** Antrieb einer Lok, mit allem, was die Zugkraft braucht. */
    static final class Drive {
        final boolean steam;
        /** Diesel: PS x 745,7 W. */
        final double watts;
        /** Dampf: PS und Anfahrzugkraft (N). */
        final double horsePower;
        final double startNewtons;
        /** Hoechstgeschwindigkeit (m/s). */
        final double topSpeed;
        final boolean dtc;
        /** Haftgrenze (N), und dieselbe beim Schleudern. */
        final double adhesion;
        final double slipping;
        final boolean cog;

        Drive(boolean steam, double watts, double horsePower, double startNewtons, double topSpeed, boolean dtc,
                double adhesion, double slipping, boolean cog) {
            this.steam = steam;
            this.watts = watts;
            this.horsePower = horsePower;
            this.startNewtons = startNewtons;
            this.topSpeed = topSpeed;
            this.dtc = dtc;
            this.adhesion = adhesion;
            this.slipping = slipping;
            this.cog = cog;
        }
    }

    /** Ein Fahrzeug im Zug: Masse (kg), Rollwiderstandsbeiwert und, wenn es zieht, sein Antrieb. */
    static final class Car {
        final double mass;
        final double rolling;
        @Nullable
        final Drive drive;

        Car(double mass, double rolling, @Nullable Drive drive) {
            this.mass = mass;
            this.rolling = rolling;
            this.drive = drive;
        }
    }

    /** Was der Zug schafft. Steigungen als Sinus der Neigung; NaN, wenn nichts zieht. */
    public static final class Result {
        /** Masse aller Fahrzeuge (kg). */
        public final double mass;
        /** So viele Loks ziehen. */
        public final int drives;
        /** Groesste Steigung, auf der er anfaehrt (0 oder weniger: kommt auch eben nicht vom Fleck). */
        public final double start;
        /** Groesste Steigung, auf der er die Hoechstgeschwindigkeit haelt. */
        public final double top;
        /** Hoechstgeschwindigkeit der langsamsten Lok (m/s). */
        public final double topSpeed;
        /** Eine Zahnradlok dabei? */
        public final boolean cog;

        Result(double mass, int drives, double start, double top, double topSpeed, boolean cog) {
            this.mass = mass;
            this.drives = drives;
            this.start = start;
            this.top = top;
            this.topSpeed = topSpeed;
            this.cog = cog;
        }
    }

    // ------------------------------------------------------------------
    // Rechnung
    // ------------------------------------------------------------------

    /** Zugkraft (N) einer Lok bei v m/s mit vollem Regler; start: gerade aus dem Stand angefahren. */
    static double effort(Drive d, double v, boolean start) {
        double speed = Math.abs(v);
        if (d.steam) {
            double fill = Math.max(0, Math.min(1, 1 - speed / d.topSpeed * STEAM_FALLOFF));
            double applied = Math.max(d.startNewtons, d.horsePower * STEAM_HP / Math.max(1, speed * MPH))
                    * fill * fill * fill;
            return Math.min(applied, d.adhesion);
        }
        double applied = d.watts * ElectricTrains.IR_EFFICIENCY / Math.max(MIN_SPEED, speed);
        if (d.dtc) {
            return applied > d.adhesion ? DTC * d.adhesion : applied;
        }
        if (start && applied > d.adhesion) {
            return d.slipping;
        }
        return Math.min(applied, d.adhesion);
    }

    /** Was der Zug aus diesen Fahrzeugen schafft, mit dem Hangabtrieb mal slope (slopeMultiplier). */
    static Result of(List<Car> cars, double slope) {
        double mass = 0;
        double rolling = 0;
        int drives = 0;
        double top = Double.POSITIVE_INFINITY;
        boolean cog = false;
        for (Car car : cars) {
            mass += car.mass;
            rolling += car.rolling * car.mass * G;
            if (car.drive != null) {
                drives++;
                top = Math.min(top, car.drive.topSpeed);
                cog |= car.drive.cog;
            }
        }
        if (drives == 0 || !(mass > 0)) {
            return new Result(mass, 0, Double.NaN, Double.NaN, Double.NaN, false);
        }
        double startForce = 0;
        double topForce = 0;
        for (Car car : cars) {
            if (car.drive != null) {
                startForce += effort(car.drive, 0, true);
                topForce += top > 0 ? effort(car.drive, top, false) : 0;
            }
        }
        double weight = mass * G;
        double start = sine(startForce - rolling - START_FRICTION * weight, weight, slope);
        double atTop = top > 0 ? sine(topForce - rolling, weight, slope) : Double.NaN;
        return new Result(mass, drives, start, atTop, top, cog);
    }

    /** Sinus der Neigung, auf der net Newton Ueberschuss gerade den Hangabtrieb tragen. */
    static double sine(double net, double weight, double slope) {
        if (!(slope > 0)) {
            return net > 0 ? Double.POSITIVE_INFINITY : net / weight;
        }
        return net / (weight * slope);
    }

    /** Sinus der Neigung als Steigung in Promille (Hoehe je Laenge, wie das Gleisbogenmessgeraet). */
    public static double permille(double sine) {
        if (Double.isNaN(sine) || sine <= 0) {
            return sine * 1000;
        }
        return sine >= 1 ? Double.POSITIVE_INFINITY : Math.tan(Math.asin(sine)) * 1000;
    }

    // ------------------------------------------------------------------
    // Immersive Railroading
    // ------------------------------------------------------------------

    /** Eine Lok allein, leer, auf trockener Schiene - fuer den Tooltip ihres Items; null ohne Antrieb. */
    @Nullable
    public static Result alone(LocomotiveDefinition def, Gauge gauge) {
        double weight = def.getWeight(gauge);
        Drive drive = drive(def, gauge, weight, DRY);
        if (drive == null) {
            return null;
        }
        return of(Collections.singletonList(new Car(weight, def.rollingResistanceCoefficient, drive)), slope());
    }

    /** Der ganze Zug, zu dem stock gehoert, so beladen, wie er ist, bei dem Wetter an jeder Lok. */
    public static Result train(EntityCoupleableRollingStock stock) {
        List<Car> cars = new ArrayList<Car>();
        for (EntityCoupleableRollingStock s : stock.getTrain()) {
            EntityRollingStockDefinition def = s.getDefinition();
            if (def == null) {
                continue;
            }
            Drive drive = null;
            if (s instanceof Locomotive) {
                Locomotive loco = (Locomotive) s;
                double adhesive = fuelRequired() ? s.getWeight() : s.getMaxWeight();
                drive = drive(loco.getDefinition(), s.gauge, adhesive, loco.slipCoefficient(Speed.ZERO));
            }
            cars.add(new Car(s.getWeight(), def.rollingResistanceCoefficient, drive));
        }
        return of(cars, slope());
    }

    /** Antrieb einer Lok mit weight kg auf den Raedern und diesem Schienenzustand; null: zieht nicht. */
    @Nullable
    static Drive drive(LocomotiveDefinition def, Gauge gauge, double weight, double rail) {
        if (def.isCabCar()) {
            return null;
        }
        double factor = def.factorOfAdhesion() > 0 ? 4 / def.factorOfAdhesion() : 1;
        double base = weight * G * rail * factor * traction();
        PhysicalMaterials steel = PhysicalMaterials.STEEL;
        double adhesion = base * steel.staticFriction(steel);
        double slipping = base * steel.kineticFriction(steel) / 2;
        double top = def.getMaxSpeed(gauge).metersPerSecond();
        int hp = def.getHorsePower(gauge);
        if (def instanceof LocomotiveSteamDefinition) {
            double startNewtons = def.getStartingTractionNewtons(gauge);
            if (!(top > 0) || hp <= 0 && startNewtons <= 0) {
                return null;
            }
            return new Drive(true, 0, hp, startNewtons, top, false, adhesion, slipping, def.isCog());
        }
        boolean dtc;
        if (def instanceof LocomotiveDieselDefinition) {
            dtc = ((LocomotiveDieselDefinition) def).hasDynamicTractionControl;
        } else if (def instanceof HandCarDefinition) {
            dtc = false;
        } else {
            return null;
        }
        if (hp <= 0 || !(top > 0)) {
            return null;
        }
        return new Drive(false, hp * ElectricTrains.IR_WATT_PER_HP, 0, 0, top, dtc, adhesion, slipping, def.isCog());
    }

    /** Config.ConfigBalance.FuelRequired (ohne IR-Einstellungen: true). */
    static boolean fuelRequired() {
        try {
            return Config.ConfigBalance.FuelRequired;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** Config.ConfigBalance.slopeMultiplier (sonst 1). */
    static double slope() {
        try {
            return Config.ConfigBalance.slopeMultiplier;
        } catch (RuntimeException | LinkageError e) {
            return 1;
        }
    }

    /** Config.ConfigBalance.tractionMultiplier (sonst 1). */
    static double traction() {
        try {
            return Config.ConfigBalance.tractionMultiplier;
        } catch (RuntimeException | LinkageError e) {
            return 1;
        }
    }
}
