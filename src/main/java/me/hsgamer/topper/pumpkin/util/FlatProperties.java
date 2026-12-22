package me.hsgamer.topper.pumpkin.util;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * UTF-8 {@code key=value} properties format.
 * Skips blank lines and comment lines starting with {@code #} or {@code !}.
 * Backslash, '=', CR and LF in keys/values are escaped.
 */
public final class FlatProperties {
    private FlatProperties() {
    }

    public static Map<String, String> parse(byte[] bytes) {
        Map<String, String> result = new LinkedHashMap<>();
        String text = new String(bytes, StandardCharsets.UTF_8);
        for (String line : text.split("\n")) {
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) {
                continue;
            }
            int separator = line.indexOf('=');
            if (separator < 0) {
                continue;
            }
            result.put(unescape(line.substring(0, separator)), unescape(line.substring(separator + 1)));
        }
        return result;
    }

    public static byte[] serialize(Map<String, String> data) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : data.entrySet()) {
            builder.append(escape(entry.getKey()))
                .append('=')
                .append(escape(entry.getValue()))
                .append('\n');
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String escape(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\':
                    builder.append("\\\\");
                    break;
                case '=':
                    builder.append("\\=");
                    break;
                case '\n':
                    builder.append("\\n");
                    break;
                case '\r':
                    builder.append("\\r");
                    break;
                default:
                    builder.append(c);
            }
        }
        return builder.toString();
    }

    private static String unescape(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case 'n':
                        builder.append('\n');
                        break;
                    case 'r':
                        builder.append('\r');
                        break;
                    default:
                        builder.append(next);
                }
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }
}
