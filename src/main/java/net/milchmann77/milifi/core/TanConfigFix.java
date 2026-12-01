package net.milchmann77.milifi.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.apache.logging.log4j.LogManager;

/** Wird von {@link TanConfigTransformer} in Tough As Nails eingehängt. */
public final class TanConfigFix {

    private TanConfigFix() {
    }

    public static <T> void populateDataMap(List<T> dataList, Map<String, List<T>> dataMap, Function<T, String> keyGetter) {
        if (dataList == null) {
            return;
        }
        int skipped = 0;
        String type = null;
        for (T data : dataList) {
            String key;
            try {
                key = keyGetter.apply(data);
            } catch (RuntimeException e) {
                key = null;
            }
            if (key == null) {
                skipped++;
                if (type == null && data != null) {
                    type = data.getClass().getSimpleName();
                }
                continue;
            }
            List<T> entries = dataMap.get(key);
            if (entries == null) {
                entries = new ArrayList<>();
                dataMap.put(key, entries);
            }
            entries.add(data);
        }
        if (skipped > 0) {
            String file = "BlockTemperatureData".equals(type) ? "block_temperature.json"
                    : "DrinkData".equals(type) ? "drink_stats.json" : "its JSON config";
            LogManager.getLogger("Milifi").warn("Tough As Nails: skipped {} of {} entries in {} because they name blocks "
                    + "or items of mods that are not installed.", skipped, dataList.size(), file);
        }
    }
}
