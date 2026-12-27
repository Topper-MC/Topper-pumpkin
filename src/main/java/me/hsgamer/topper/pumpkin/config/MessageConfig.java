package me.hsgamer.topper.pumpkin.config;

import java.util.LinkedHashMap;
import java.util.Map;

import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import wit.imports.pumpkin.plugin.Logging;

public final class MessageConfig {
    private static final String FILE_NAME = "messages.json";
    private static final String DEFAULT_PREFIX = "&7[&bTopper&7] &r";
    private static final String DEFAULT_SUCCESS = "&aSuccess";
    private static final String DEFAULT_NUMBER_REQUIRED = "&cNumber is required";
    private static final String DEFAULT_ILLEGAL_FROM_TO_INDEX = "&cThe from index should be less than the to index";
    private static final String DEFAULT_TOP_EMPTY = "&cNo top entry";
    private static final String DEFAULT_TOP_HOLDER_NOT_FOUND = "&cThe top holder is not found";
    private static final String DEFAULT_CONFIG = String.join("\n",
        "{",
        "  \"prefix\": \"" + DEFAULT_PREFIX + "\",",
        "  \"success\": \"" + DEFAULT_SUCCESS + "\",",
        "  \"number-required\": \"" + DEFAULT_NUMBER_REQUIRED + "\",",
        "  \"illegal-from-to-index\": \"" + DEFAULT_ILLEGAL_FROM_TO_INDEX + "\",",
        "  \"top-empty\": \"" + DEFAULT_TOP_EMPTY + "\",",
        "  \"top-holder-not-found\": \"" + DEFAULT_TOP_HOLDER_NOT_FOUND + "\"",
        "}",
        ""
    );

    private Map<String, String> values;

    private MessageConfig(Map<String, String> values) {
        this.values = values;
    }

    public static MessageConfig loadOrCreate() {
        return new MessageConfig(parse(readOrCreate()));
    }

    public void reload() {
        values = parse(readOrCreate());
    }

    public String getPrefix() {
        return get("prefix", DEFAULT_PREFIX);
    }

    public String getSuccess() {
        return get("success", DEFAULT_SUCCESS);
    }

    public String getNumberRequired() {
        return get("number-required", DEFAULT_NUMBER_REQUIRED);
    }

    public String getIllegalFromToIndex() {
        return get("illegal-from-to-index", DEFAULT_ILLEGAL_FROM_TO_INDEX);
    }

    public String getTopEmpty() {
        return get("top-empty", DEFAULT_TOP_EMPTY);
    }

    public String getTopHolderNotFound() {
        return get("top-holder-not-found", DEFAULT_TOP_HOLDER_NOT_FOUND);
    }

    private String get(String key, String defaultValue) {
        String value = values.get(key);
        return value == null ? defaultValue : value;
    }

    private static String readOrCreate() {
        String text = HostFiles.readText(FILE_NAME);
        if (text == null) {
            HostFiles.writeText(FILE_NAME, DEFAULT_CONFIG);
            return DEFAULT_CONFIG;
        }
        return text;
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> result = new LinkedHashMap<>();
        try {
            Object root = JsonParser.any().from(text);
            if (!(root instanceof Map)) {
                Logging.log(Logging.Level.WARN, "Invalid Topper messages: root must be a JSON object");
                return result;
            }
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) root).entrySet()) {
                Object value = entry.getValue();
                if (value != null) {
                    result.put(String.valueOf(entry.getKey()), String.valueOf(value));
                }
            }
        } catch (JsonParserException | RuntimeException e) {
            Logging.log(Logging.Level.WARN, "Failed to parse Topper messages: " + e);
        }
        return result;
    }
}
