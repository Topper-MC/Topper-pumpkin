package me.hsgamer.topper.pumpkin.config;

import java.util.LinkedHashMap;
import java.util.Map;

import me.hsgamer.topper.pumpkin.util.FlatProperties;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import wit.imports.pumpkin.plugin.Logging;

public final class PumpkinConfig {
    private static final String FILE_NAME = "config.properties";
    private static final String DEFAULT_CONFIG = String.join("\n",
        "# Topper configuration",
        "# Format: key=value (lines starting with # or ! are comments)",
        "",
        "# Ticks between update/save task runs (20 ticks = 1 second)",
        "task.update.delay=1",
        "task.update.set.delay=1",
        "task.save.delay=20",
        "",
        "# How many entries are processed per task run",
        "task.update.entry-per-tick=10",
        "task.save.entry-per-tick=10",
        "task.update.max-skips=1",
        "",
        "# Holders: holder.<name>.<option>=<value>",
        "#   type=statistic (currently the only value provider)",
        "#   statistic=<vanilla custom statistic> (deaths, mob_kills, player_kills, play_time, ...)",
        "#   reverse=true to sort lowest first (default false = highest first)",
        "#   Other NumberTopHolder options: default-value, default-value-display,",
        "#   null-name, null-uuid, null-value, show-errors, reset-on-error",
        "#   line=<display line template> with {index}, {key}, {name}, {value}, {value_<format>}",
        "#   (supports & color codes; default: &7[&b{index}&7] &b{name} &7- &b{value})",
        "holder.deaths.type=statistic",
        "holder.deaths.statistic=deaths",
        "holder.deaths.reverse=false",
        "",
        "holder.mob_kills.type=statistic",
        "holder.mob_kills.statistic=mob_kills",
        "holder.mob_kills.reverse=false",
        ""
    );

    private Map<String, String> values;

    private PumpkinConfig(Map<String, String> values) {
        this.values = values;
    }

    public static PumpkinConfig loadOrCreate() {
        String text = HostFiles.readText(FILE_NAME);
        if (text == null) {
            HostFiles.writeText(FILE_NAME, DEFAULT_CONFIG);
            text = DEFAULT_CONFIG;
        }
        return new PumpkinConfig(FlatProperties.parse(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    public void reload() {
        String text = HostFiles.readText(FILE_NAME);
        if (text == null) {
            HostFiles.writeText(FILE_NAME, DEFAULT_CONFIG);
            text = DEFAULT_CONFIG;
        }
        values = FlatProperties.parse(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public Map<String, Map<String, Object>> holders() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("holder.")) {
                continue;
            }
            String rest = key.substring("holder.".length());
            int dot = rest.indexOf('.');
            if (dot <= 0 || dot == rest.length() - 1) {
                continue;
            }
            String holder = rest.substring(0, dot);
            String option = rest.substring(dot + 1);
            result.computeIfAbsent(holder, k -> new LinkedHashMap<>()).put(option, entry.getValue());
        }
        return result;
    }

    public int taskUpdateDelay() {
        return Math.max(1, getInt("task.update.delay", 1));
    }

    public int taskUpdateSetDelay() {
        return Math.max(1, getInt("task.update.set.delay", 1));
    }

    public int taskSaveDelay() {
        return Math.max(1, getInt("task.save.delay", 20));
    }

    public int taskUpdateEntryPerTick() {
        return Math.max(1, getInt("task.update.entry-per-tick", 10));
    }

    public int taskSaveEntryPerTick() {
        return Math.max(1, getInt("task.save.entry-per-tick", 10));
    }

    public int taskUpdateMaxSkips() {
        return Math.max(0, getInt("task.update.max-skips", 1));
    }

    private int getInt(String key, int defaultValue) {
        String raw = values.get(key);
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            Logging.log(Logging.Level.WARN, "Invalid number for " + key + ": " + raw + " (using " + defaultValue + ")");
            return defaultValue;
        }
    }
}
