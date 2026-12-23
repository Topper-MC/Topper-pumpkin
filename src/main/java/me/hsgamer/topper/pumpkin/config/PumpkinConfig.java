package me.hsgamer.topper.pumpkin.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.eclipsesource.json.Json;
import com.eclipsesource.json.JsonArray;
import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import wit.imports.pumpkin.plugin.Logging;

public final class PumpkinConfig {
    private static final String FILE_NAME = "config.json";
    private static final String DEFAULT_CONFIG = String.join("\n",
        "{",
        "  \"storage-type\": \"properties\",",
        "  \"task\": {",
        "    \"update\": {",
        "      \"delay\": 1,",
        "      \"set-delay\": 1,",
        "      \"entry-per-tick\": 10,",
        "      \"max-skips\": 1",
        "    },",
        "    \"save\": {",
        "      \"delay\": 20,",
        "      \"entry-per-tick\": 10",
        "    }",
        "  },",
        "  \"holders\": {",
        "    \"deaths\": {",
        "      \"type\": \"statistic\",",
        "      \"statistic\": \"deaths\",",
        "      \"reverse\": false",
        "    },",
        "    \"mob_kills\": {",
        "      \"type\": \"statistic\",",
        "      \"statistic\": \"mob_kills\",",
        "      \"reverse\": false",
        "    },",
        "    \"jump\": {",
        "      \"type\": \"statistic\",",
        "      \"statistic\": \"jump\",",
        "      \"reverse\": false",
        "    }",
        "  }",
        "}",
        ""
    );

    private Map<String, Object> values;

    private PumpkinConfig(Map<String, Object> values) {
        this.values = values;
    }

    public static PumpkinConfig loadOrCreate() {
        return new PumpkinConfig(parse(readOrCreate()));
    }

    public void reload() {
        values = parse(readOrCreate());
    }

    public Map<String, Map<String, Object>> holders() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        Object rawHolders = get("holders");
        if (!(rawHolders instanceof Map)) {
            return result;
        }
        for (Map.Entry<?, ?> holderEntry : ((Map<?, ?>) rawHolders).entrySet()) {
            if (!(holderEntry.getValue() instanceof Map)) {
                continue;
            }
            Map<String, Object> options = new LinkedHashMap<>();
            for (Map.Entry<?, ?> optionEntry : ((Map<?, ?>) holderEntry.getValue()).entrySet()) {
                options.put(String.valueOf(optionEntry.getKey()), optionEntry.getValue());
            }
            result.put(String.valueOf(holderEntry.getKey()), options);
        }
        return result;
    }

    public String storageType() {
        Object raw = get("storage-type");
        if (raw == null) {
            return "properties";
        }
        String value = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
        if (value.equals("properties") || value.equals("json")) {
            return value;
        }
        Logging.log(Logging.Level.WARN, "Invalid storage-type: " + raw + " (using properties)");
        return "properties";
    }

    public int taskUpdateDelay() {
        return Math.max(1, getInt(1, "task", "update", "delay"));
    }

    public int taskUpdateSetDelay() {
        return Math.max(1, getInt(1, "task", "update", "set-delay"));
    }

    public int taskSaveDelay() {
        return Math.max(1, getInt(20, "task", "save", "delay"));
    }

    public int taskUpdateEntryPerTick() {
        return Math.max(1, getInt(10, "task", "update", "entry-per-tick"));
    }

    public int taskSaveEntryPerTick() {
        return Math.max(1, getInt(10, "task", "save", "entry-per-tick"));
    }

    public int taskUpdateMaxSkips() {
        return Math.max(0, getInt(1, "task", "update", "max-skips"));
    }

    private int getInt(int defaultValue, String... path) {
        Object raw = get(path);
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            Logging.log(Logging.Level.WARN, "Invalid number for " + String.join(".", path) + ": " + raw + " (using " + defaultValue + ")");
            return defaultValue;
        }
    }

    private Object get(String... path) {
        Object current = values;
        for (String key : path) {
            if (!(current instanceof Map)) {
                return null;
            }
            current = ((Map<?, ?>) current).get(key);
        }
        return current;
    }

    private static String readOrCreate() {
        String text = HostFiles.readText(FILE_NAME);
        if (text == null) {
            HostFiles.writeText(FILE_NAME, DEFAULT_CONFIG);
            return DEFAULT_CONFIG;
        }
        return text;
    }

    private static Map<String, Object> parse(String text) {
        try {
            JsonValue root = Json.parse(text);
            if (!root.isObject()) {
                Logging.log(Logging.Level.WARN, "Invalid Topper config: root must be a JSON object");
                return defaultValues();
            }
            return toMap(root.asObject());
        } catch (RuntimeException e) {
            Logging.log(Logging.Level.WARN, "Failed to parse Topper config: " + e);
            return defaultValues();
        }
    }

    private static Map<String, Object> defaultValues() {
        return toMap(Json.parse(DEFAULT_CONFIG).asObject());
    }

    private static Map<String, Object> toMap(JsonObject object) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (JsonObject.Member member : object) {
            result.put(member.getName(), toJava(member.getValue()));
        }
        return result;
    }

    private static Object toJava(JsonValue value) {
        if (value.isNull()) {
            return null;
        }
        if (value.isString()) {
            return value.asString();
        }
        if (value.isBoolean()) {
            return value.asBoolean();
        }
        if (value.isNumber()) {
            String raw = value.toString();
            try {
                return Long.parseLong(raw);
            } catch (NumberFormatException e) {
                return value.asDouble();
            }
        }
        if (value.isArray()) {
            List<Object> list = new ArrayList<>();
            JsonArray array = value.asArray();
            for (JsonValue item : array) {
                list.add(toJava(item));
            }
            return list;
        }
        if (value.isObject()) {
            return toMap(value.asObject());
        }
        return null;
    }
}
