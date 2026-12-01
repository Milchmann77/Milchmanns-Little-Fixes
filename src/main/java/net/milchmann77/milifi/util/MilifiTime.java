package net.milchmann77.milifi.util;

import java.lang.reflect.Method;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.world.World;

/**
 * Das Milifi-Format fuer Datum und Uhrzeit.
 *
 * Gezaehlt wird von Tick 0 an, und Tick 0 ist der 1.1.0001 um 06:00:00 - die
 * Sonne geht in Minecraft bei Tick 0 auf. Jeder Tick der Weltzeit sind 3,6
 * Sekunden: ein Minecraft-Tag hat 24000 Ticks, 24000 x 3,6 s = 24 Stunden.
 * Tick 1 ist also 06:00:03,6, Tick 2 06:00:07,2, Tick 18000 Mitternacht und
 * Tick 24000 der 2.1.0001 um 06:00:00. Der Kalender ist der gregorianische,
 * auch rueckwirkend - der 1.1.0001 war danach ein Montag.
 *
 * Gezaehlt wird die Weltzeit (World.getWorldTime), nicht die Laufzeit der Welt:
 * die Uhr soll zur Sonne passen, auch wenn jemand geschlafen oder /time
 * benutzt hat.
 *
 * B3M kann die Tage verlaengern (config/B3M.cfg, TimeMultiplier). Bei 72 rueckt
 * die Weltzeit nur noch alle 72 Ticks um einen weiter - genau alle 3,6
 * Sekunden, die Minecraft-Uhr laeuft dann in Echtzeit. Damit die Sekunden
 * trotzdem im Sekundentakt weiterlaufen und nicht in Spruengen von 3,6, rechnet
 * interpolated() den Teil des laufenden Weltzeit-Ticks dazu: B3M schaltet,
 * sobald die Laufzeit der Welt durch den Multiplikator teilbar ist, also steht
 * der laufende Tick bei (Laufzeit mod Multiplikator) / Multiplikator.
 *
 * B3M wird nur per Reflection gefragt - ohne B3M laeuft alles wie gewohnt.
 */
public final class MilifiTime {

    /** Tick 0 der Weltzeit. */
    public static final LocalDateTime EPOCH = LocalDateTime.of(1, 1, 1, 6, 0, 0);

    /** So viele Millisekunden auf der Uhr sind ein Tick der Weltzeit. */
    public static final long MILLIS_PER_TICK = 3600L;

    public static final String DEFAULT_DATE_FORMAT = "d.M.yyyy";
    public static final String DEFAULT_TIME_FORMAT = "HH:mm:ss";

    private static boolean b3mChecked;
    private static Method b3mMultiplier;
    private static Method b3mEnabled;

    private MilifiTime() {
    }

    // ------------------------------------------------------------------
    // Rechnen
    // ------------------------------------------------------------------

    /**
     * Datum und Uhrzeit zu einer Weltzeit.
     *
     * @param worldTime Ticks seit Tick 0
     * @param fraction  der Teil des laufenden Ticks (0 bis unter 1), oder mehr,
     *                  wenn B3M die Zeit schneller laufen laesst
     */
    public static LocalDateTime at(long worldTime, double fraction) {
        long millis;
        try {
            millis = Math.addExact(Math.multiplyExact(worldTime, MILLIS_PER_TICK),
                    Math.round(fraction * MILLIS_PER_TICK));
        } catch (ArithmeticException e) {
            millis = worldTime < 0 ? Long.MIN_VALUE / 2 : Long.MAX_VALUE / 2;
        }
        try {
            return EPOCH.plus(millis, ChronoUnit.MILLIS);
        } catch (RuntimeException e) {
            // Jenseits des Jahres 999999999 - wer so lange spielt, sieht das Ende der Zeit.
            return millis < 0 ? LocalDateTime.MIN : LocalDateTime.MAX;
        }
    }

    /** Wie at, aber fuer genau diesen Moment der Welt - mit dem Teil des laufenden Ticks. */
    public static LocalDateTime now(World world, float partialTicks) {
        return at(world.getWorldTime(), fraction(world, partialTicks));
    }

    /**
     * Wie weit der laufende Tick der Weltzeit schon ist.
     *
     * Ohne B3M rueckt die Weltzeit jeden Tick um eins weiter - dann ist es der
     * Teil des Ticks, den der Client gerade zeichnet. Mit B3M und einem
     * Multiplikator ueber 1 steht der Tick (Laufzeit mod M) / M; bei einem
     * negativen Multiplikator (schneller) springt die Weltzeit um -M je Tick.
     */
    public static double fraction(World world, float partialTicks) {
        return fraction(world.getGameRules().getBoolean("doDaylightCycle"), world.getTotalWorldTime(),
                timeMultiplier(), partialTicks);
    }

    /** Die Rechnung hinter fraction(World, float) - ohne Welt, damit sie sich pruefen laesst. */
    static double fraction(boolean daylightCycle, long totalWorldTime, int multiplier, float partialTicks) {
        if (!daylightCycle) {
            return 0.0D;
        }
        float partial = Math.max(0.0F, Math.min(1.0F, partialTicks));
        if (multiplier > 1) {
            long step = Math.floorMod(totalWorldTime, (long) multiplier);
            return Math.min((step + partial) / multiplier, 0.999999D);
        }
        if (multiplier == 0) {
            return 0.0D;   // B3M haelt die Zeit an
        }
        if (multiplier < -1) {
            return partial * -multiplier;
        }
        return partial;
    }

    /**
     * Der Zeitmultiplikator von B3M, oder 1 ohne B3M. Bei 72 ist ein Tag 72-mal
     * so lang wie gewohnt.
     */
    public static int timeMultiplier() {
        if (!b3mChecked) {
            b3mChecked = true;
            try {
                Class<?> api = Class.forName("sedridor.B3M.api.B3MAPI");
                b3mMultiplier = api.getMethod("getTimeMultiplier");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                b3mMultiplier = null;
            }
            try {
                Class<?> mod = Class.forName("sedridor.B3M.ModAPI");
                b3mEnabled = mod.getMethod("isModEnabled");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                b3mEnabled = null;
            }
        }
        if (b3mMultiplier == null) {
            return 1;
        }
        try {
            if (b3mEnabled != null && !((Boolean) b3mEnabled.invoke(null)).booleanValue()) {
                return 1;
            }
            return ((Integer) b3mMultiplier.invoke(null)).intValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1;
        }
    }

    // ------------------------------------------------------------------
    // Schreiben
    // ------------------------------------------------------------------

    /** Das Datum, so wie es in der Config steht (Standard d.M.yyyy, also 1.1.0001). */
    public static String date(LocalDateTime time) {
        return format(time, Milchmann77ConfigHandler.clockDateFormat, DEFAULT_DATE_FORMAT);
    }

    /** Die Uhrzeit, so wie es in der Config steht (Standard HH:mm:ss). */
    public static String time(LocalDateTime time) {
        return format(time, Milchmann77ConfigHandler.clockTimeFormat, DEFAULT_TIME_FORMAT);
    }

    /** Datum und Uhrzeit hintereinander, etwa 1.1.0001 06:00:00. */
    public static String dateTime(LocalDateTime time) {
        return date(time) + " " + time(time);
    }

    /** Schluessel fuer den Namen des Wochentags in den Sprachdateien (weekday.monday ...). */
    public static String weekdayKey(LocalDateTime time) {
        DayOfWeek day = time.getDayOfWeek();
        return "weekday." + day.name().toLowerCase(Locale.ROOT);
    }

    static String format(LocalDateTime time, String pattern, String fallback) {
        String use = pattern == null || pattern.trim().isEmpty() ? fallback : pattern;
        try {
            return DateTimeFormatter.ofPattern(use, Locale.ROOT).format(time);
        } catch (RuntimeException e) {
            // Ein Tippfehler in der Config soll die Uhr nicht kaputtmachen.
            return DateTimeFormatter.ofPattern(fallback, Locale.ROOT).format(time);
        }
    }
}
