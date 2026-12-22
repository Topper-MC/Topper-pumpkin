package me.hsgamer.topper.pumpkin.storage;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;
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
            Object root = JsonParser.any().from(text);
            if (!(root instanceof Map)) {
                Logging.log(Logging.Level.WARN, "Invalid JSON data file " + fileName + ": root must be an object");
                return result;
            }
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) root).entrySet()) {
                Object value = entry.getValue();
                if (value == null) {
                    continue;
                }
                result.put(String.valueOf(entry.getKey()), value instanceof String ? (String) value : String.valueOf(value));
            }
        } catch (JsonParserException | RuntimeException e) {
            Logging.log(Logging.Level.WARN, "Failed to parse JSON data file " + fileName + ": " + e);
        }
        return result;
    }

    private static byte[] serialize(Map<String, String> data) {
        JsonObject object = new JsonObject();
        for (Map.Entry<String, String> entry : data.entrySet()) {
            object.put(entry.getKey(), entry.getValue());
        }
        return JsonWriter.string(object).getBytes(StandardCharsets.UTF_8);
    }

    public static final class HostFile {
        private final String fileName;
        private final Map<String, String> data = new LinkedHashMap<>();

        private HostFile(String fileName) {
            this.fileName = fileName;
        }
    }
}
