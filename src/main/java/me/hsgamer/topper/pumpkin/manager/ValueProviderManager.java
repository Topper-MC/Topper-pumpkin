package me.hsgamer.topper.pumpkin.manager;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import me.hsgamer.topper.value.core.ValueProvider;

public class ValueProviderManager {
    private final Map<String, Function<Map<String, Object>, ValueProvider<UUID, Double>>> builders = new HashMap<>();

    public void register(Function<Map<String, Object>, ValueProvider<UUID, Double>> builder, String... types) {
        for (String type : types) {
            builders.put(type.toLowerCase(Locale.ROOT), builder);
        }
    }

    public Optional<ValueProvider<UUID, Double>> build(Map<String, Object> settings) {
        String type = Objects.toString(settings.get("type"), "statistic")
            .trim()
            .toLowerCase(Locale.ROOT);
        Function<Map<String, Object>, ValueProvider<UUID, Double>> builder = builders.get(type);
        return builder == null ? Optional.empty() : Optional.ofNullable(builder.apply(settings));
    }
}
