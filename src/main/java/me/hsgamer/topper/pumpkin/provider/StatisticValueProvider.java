package me.hsgamer.topper.pumpkin.provider;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import me.hsgamer.topper.pumpkin.util.UuidUtil;
import me.hsgamer.topper.value.core.ValueProvider;
import me.hsgamer.topper.value.core.ValueWrapper;
import wit.imports.pumpkin.plugin.Logging;
import wit.imports.pumpkin.plugin.Player;
import wit.imports.pumpkin.plugin.Server;
import wit.imports.pumpkin.plugin.Statistics;

public class StatisticValueProvider implements ValueProvider<UUID, Double> {
    private final Supplier<Server.Server_> serverSupplier;
    private final Statistics.CustomStatistic statistic;

    public StatisticValueProvider(Supplier<Server.Server_> serverSupplier, Statistics.CustomStatistic statistic) {
        this.serverSupplier = serverSupplier;
        this.statistic = statistic;
    }

    public static ValueProvider<UUID, Double> fromRaw(Supplier<Server.Server_> serverSupplier, Object statisticValue) {
        if (statisticValue == null) {
            Logging.log(Logging.Level.WARN, "No statistic configured for value provider");
            return ValueProvider.error("No statistic configured for value provider");
        }
        String rawStatistic = String.valueOf(statisticValue)
            .trim()
            .toUpperCase(Locale.ROOT)
            .replace('-', '_')
            .replace(' ', '_');
        Statistics.CustomStatistic statistic;
        try {
            statistic = Statistics.CustomStatistic.valueOf(rawStatistic);
        } catch (IllegalArgumentException e) {
            Logging.log(Logging.Level.WARN, "Invalid statistic: " + statisticValue);
            return ValueProvider.error("Invalid statistic: " + statisticValue);
        }
        return new StatisticValueProvider(serverSupplier, statistic);
    }

    @Override
    public void accept(UUID uuid, Consumer<ValueWrapper<Double>> callback) {
        Server.Server_ server = serverSupplier.get();
        if (server == null) {
            callback.accept(ValueWrapper.notHandled());
            return;
        }
        try {
            Optional<Player.Player_> optional = server.getPlayerByUuid(UuidUtil.toWitUuid(uuid));
            if (!optional.isPresent()) {
                callback.accept(ValueWrapper.notHandled());
                return;
            }
            try (Player.Player_ player = optional.get()) {
                int value = player.getCustomStatistic(statistic);
                callback.accept(ValueWrapper.handled((double) value));
            }
        } catch (Throwable t) {
            callback.accept(ValueWrapper.error("Failed to read statistic " + statistic, t));
        }
    }

}
