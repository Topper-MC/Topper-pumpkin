package me.hsgamer.topper.pumpkin.manager;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;
import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.wasi.HostFiles;
import wit.imports.pumpkin.plugin.Logging;

public class NameManager {
    private static final String FILE_NAME = "names.json";

    private final TopperPlugin plugin;
    private final Map<UUID, String> names = new LinkedHashMap<>();
    private final Map<String, UUID> uuidsByName = new HashMap<>();
    private boolean dirty;
    private Runnable saveTask;

    public NameManager(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        names.clear();
        uuidsByName.clear();
        dirty = false;
        String text = HostFiles.readText(FILE_NAME);
        if (text == null) {
            return;
        }
        try {
            Object root = JsonParser.any().from(text);
            if (!(root instanceof Map)) {
                Logging.log(Logging.Level.WARN, "Invalid JSON data file " + FILE_NAME + ": root must be an object");
                return;
            }
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) root).entrySet()) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(String.valueOf(entry.getKey()));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                Object value = entry.getValue();
                if (value != null) {
                    String name = String.valueOf(value);
                    names.put(uuid, name);
                    uuidsByName.put(name.toLowerCase(Locale.ROOT), uuid);
                }
            }
        } catch (JsonParserException | RuntimeException e) {
            Logging.log(Logging.Level.WARN, "Failed to parse JSON data file " + FILE_NAME + ": " + e);
        }
    }

    public String getName(UUID uuid) {
        return names.get(uuid);
    }

    public UUID getUuid(String name) {
        return name == null ? null : uuidsByName.get(name.toLowerCase(Locale.ROOT));
    }

    public void put(UUID uuid, String name) {
        if (uuid == null || name == null) {
            return;
        }
        String oldName = names.get(uuid);
        if (name.equals(oldName)) {
            return;
        }
        if (oldName != null) {
            uuidsByName.remove(oldName.toLowerCase(Locale.ROOT));
        }
        names.put(uuid, name);
        uuidsByName.put(name.toLowerCase(Locale.ROOT), uuid);
        dirty = true;
        if (saveTask == null) {
            saveTask = plugin.getTaskManager().schedule(this::flush, 20);
        }
    }

    public void disable() {
        if (saveTask != null) {
            saveTask.run();
            saveTask = null;
        }
        flush();
    }

    private void flush() {
        if (dirty) {
            dirty = false;
            save();
        }
        if (saveTask != null) {
            saveTask.run();
            saveTask = null;
        }
    }

    private void save() {
        JsonObject object = new JsonObject();
        for (Map.Entry<UUID, String> entry : names.entrySet()) {
            object.put(entry.getKey().toString(), entry.getValue());
        }
        HostFiles.writeText(FILE_NAME, JsonWriter.string(object));
    }
}
