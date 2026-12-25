package net.milchmann77.milifi.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Entfernungen der Wegpunkte von JourneyMap ab journeyMapKilometersFrom Metern in Kilometern:
 * bis 100 km mit einer Nachkommastelle ("12,3km"), darueber in ganzen Kilometern mit
 * Tausenderpunkt ("12.345km" statt "12345678m") - Komma und Punkt nach der Spielsprache.
 *
 * core/JourneyMapDistanceTransformer setzt format an die Stelle von String.format an den beiden
 * Stellen, die JourneyMap 5.7 dafuer hat:
 *   RenderWaypointBeacon.doRender   String.format(distanceLabel, entfernung)  -> "(12345678m)"
 *   WaypointManagerItem (Liste)     String.format("%sm", entfernung)          -> "12345678m"
 * Ersetzt wird die Zahl samt "m" im fertigen Text; steht dort etwas anderes (eine Sprache mit
 * eigener Einheit), bleibt der Text, wie JourneyMap ihn macht.
 */
@SideOnly(Side.CLIENT)
public final class JourneyMapDistance {

    /** Die Zahl und das "m" dahinter - "12345678m", "(8432m)", franzoesisch "(8432 m)". */
    private static final Pattern METERS = Pattern.compile("(\\d+)([ \u00a0]?)m(?![\\p{L}])");

    private JourneyMapDistance() {
    }

    /** Statt String.format(pattern, args) in JourneyMap. */
    public static String format(String pattern, Object... args) {
        String text = String.format(pattern, args);
        if (args == null || args.length != 1 || !(args[0] instanceof Number)) {
            return text;
        }
        try {
            return replace(text, ((Number) args[0]).doubleValue(), Milchmann77ConfigHandler.journeyMapKilometersFrom,
                    GaugeNumbers.comma());
        } catch (RuntimeException e) {
            return text;
        }
    }

    /** Im fertigen Text die Meter durch Kilometer ersetzen, wenn es weit genug ist. */
    static String replace(String text, double meters, int from, boolean comma) {
        String km = kilometers(meters, from, comma);
        if (km == null) {
            return text;
        }
        Matcher matcher = METERS.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        return text.substring(0, matcher.start()) + km + matcher.group(2) + "km" + text.substring(matcher.end());
    }

    /** Die Kilometer als Text, oder null unterhalb von from Metern (from <= 0: nie). */
    static String kilometers(double meters, int from, boolean comma) {
        if (from <= 0 || !(meters >= from)) {
            return null;
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(comma ? Locale.GERMAN : Locale.ENGLISH);
        double tenths = Math.round(meters / 100.0D) / 10.0D;
        if (tenths < 100.0D) {
            return new DecimalFormat("#,##0.0", symbols).format(tenths);
        }
        return new DecimalFormat("#,##0", symbols).format(Math.round(meters / 1000.0D));
    }
}
