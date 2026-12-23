package me.hsgamer.topper.pumpkin.storage;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.eclipsesource.json.Json;
import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import me.hsgamer.topper.storage.flat.core.FlatDataStorage;
import me.hsgamer.topper.storage.flat.core.FlatValueConverter;
import wit.imports.pumpkin.plugin.Logging;

/**
 * Flat storage backed by the host's WASI "data" preopen.
 * Files are {@code <name>.json} containing a JSON object of key/value strings.
 */
public class PumpkinJsonFlatDataStorage<K, V> extends FlatDataStorage<PumpkinJsonFlatDataStorage.HostFile, K, V> {
    private static final String FILE_EXTENSION = ".json";

    public PumpkinJsonFlatDataStorage(String name, FlatValueConverter<K> keyConverter, FlatValueConverter<V> valueConverter) {
        // baseFolder is unused; files resolve inside the host's "data" preopen.
        super(null, name, keyConverter, valueConverter);
    }

    @Override
    protected HostFile setupFile(java.io.File baseFolder, String name) {
        String fileName = name + FILE_EXTENSION;
        HostFile hostFile = new HostFile(fileName);
        String text = HostFiles.readText(fileName);
        if (text != null) {
            hostFile.data.putAll(parse(fileName, text));
        }
        return hostFile;
    }

    @Override
    protected Map<String, String> loadFromFile(HostFile file) {
        return new HashMap<>(file.data);
    }

    @Override
    protected Optional<String> loadFromFile(HostFile file, String key) {
        return Optional.ofNullable(file.data.get(key));
    }

    @Override
    protected void saveFile(HostFile file) {
        HostFiles.write(file.fileName, serialize(file.data));
    }

    @Override
    protected void setValue(HostFile file, String key, String value) {
        file.data.put(key, value);
    }

    @Override
    protected void removeValue(HostFile file, String key) {
        file.data.remove(key);
    }

    private static Map<String, String> parse(String fileName, String text) {
        Map<String, String> result = new LinkedHashMap<>();
        try {
            JsonValue root = Json.parse(text);
            if (!root.isObject()) {
                Logging.log(Logging.Level.WARN, "Invalid JSON data file " + fileName + ": root must be an object");
                return result;
            }
            for (JsonObject.Member member : root.asObject()) {
                JsonValue value = member.getValue();
                if (value.isNull()) {
                    continue;
                }
                result.put(member.getName(), value.isString() ? value.asString() : value.toString());
            }
        } catch (RuntimeException e) {
            Logging.log(Logging.Level.WARN, "Failed to parse JSON data file " + fileName + ": " + e);
        }
        return result;
    }

    private static byte[] serialize(Map<String, String> data) {
        JsonObject object = new JsonObject();
        for (Map.Entry<String, String> entry : data.entrySet()) {
            if (entry.getValue() == null) {
                object.add(entry.getKey(), Json.NULL);
            } else {
                object.add(entry.getKey(), entry.getValue());
            }
        }
        return object.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static final class HostFile {
        private final String fileName;
        private final Map<String, String> data = new LinkedHashMap<>();

        private HostFile(String fileName) {
            this.fileName = fileName;
        }
    }
}
