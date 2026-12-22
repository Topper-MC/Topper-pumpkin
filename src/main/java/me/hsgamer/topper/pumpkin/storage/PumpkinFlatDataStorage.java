package me.hsgamer.topper.pumpkin.storage;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import me.hsgamer.topper.pumpkin.util.FlatProperties;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import me.hsgamer.topper.storage.flat.core.FlatDataStorage;
import me.hsgamer.topper.storage.flat.core.FlatValueConverter;

/**
 * Flat storage backed by the host's WASI "data" preopen.
 * Files are {@code <name>.properties} in the UTF-8 key=value format.
 */
public class PumpkinFlatDataStorage<K, V> extends FlatDataStorage<PumpkinFlatDataStorage.HostFile, K, V> {
    private static final String FILE_EXTENSION = ".properties";

    public PumpkinFlatDataStorage(String name, FlatValueConverter<K> keyConverter, FlatValueConverter<V> valueConverter) {
        // baseFolder is unused; files resolve inside the host's "data" preopen.
        super(null, name, keyConverter, valueConverter);
    }

    @Override
    protected HostFile setupFile(java.io.File baseFolder, String name) {
        String fileName = name + FILE_EXTENSION;
        HostFile hostFile = new HostFile(fileName);
        String text = HostFiles.readText(fileName);
        if (text != null) {
            hostFile.data.putAll(FlatProperties.parse(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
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
        HostFiles.write(file.fileName, FlatProperties.serialize(file.data));
    }

    @Override
    protected void setValue(HostFile file, String key, String value) {
        file.data.put(key, value);
    }

    @Override
    protected void removeValue(HostFile file, String key) {
        file.data.remove(key);
    }

    public static final class HostFile {
        private final String fileName;
        private final Map<String, String> data = new LinkedHashMap<>();

        private HostFile(String fileName) {
            this.fileName = fileName;
        }
    }
}
