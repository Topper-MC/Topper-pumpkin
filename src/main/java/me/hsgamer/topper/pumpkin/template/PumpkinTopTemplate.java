package me.hsgamer.topper.pumpkin.template;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import me.hsgamer.topper.agent.core.AgentHolder;
import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.config.PumpkinConfig;
import me.hsgamer.topper.storage.core.DataStorage;
import me.hsgamer.topper.template.topplayernumber.TopPlayerNumberTemplate;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;
import me.hsgamer.topper.value.core.ValueProvider;
import wit.imports.pumpkin.plugin.Logging;

public class PumpkinTopTemplate extends TopPlayerNumberTemplate {
    private final TopperPlugin plugin;

    public PumpkinTopTemplate(TopperPlugin plugin) {
        super(new Settings() {
            @Override
            public Map<String, NumberTopHolder.Settings> holders() {
                Map<String, NumberTopHolder.Settings> result = new LinkedHashMap<>();
                for (Map.Entry<String, Map<String, Object>> entry : plugin.getConfig().holders().entrySet()) {
                    result.put(entry.getKey(), new PumpkinTopHolderSettings(entry.getValue()));
                }
                return result;
            }

            @Override
            public int taskSaveEntryPerTick() {
                return plugin.getConfig().taskSaveEntryPerTick();
            }

            @Override
            public int taskUpdateEntryPerTick() {
                return plugin.getConfig().taskUpdateEntryPerTick();
            }

            @Override
            public int taskUpdateMaxSkips() {
                return plugin.getConfig().taskUpdateMaxSkips();
            }
        });
        this.plugin = plugin;
    }

    @Override
    public Function<String, DataStorage<UUID, Double>> getStorageSupplier() {
        return plugin.getStorageSupplierTemplate().getNumberStorageSupplier();
    }

    @Override
    public Optional<ValueProvider<UUID, Double>> createValueProvider(Map<String, Object> settings) {
        return plugin.getValueProviderManager().build(settings);
    }

    @Override
    public Runnable bindTask(AgentHolder<UUID, Double> holder, Runnable runnable, NumberTopHolder.TaskType taskType, Map<String, Object> settings) {
        PumpkinConfig config = plugin.getConfig();
        long delay;
        switch (taskType) {
            case SET:
                delay = config.taskUpdateSetDelay();
                break;
            case STORAGE:
                delay = config.taskSaveDelay();
                break;
            case UPDATE:
            default:
                delay = config.taskUpdateDelay();
                break;
        }
        return plugin.getTaskManager().schedule(runnable, delay);
    }

    @Override
    public void logWarning(String message, Throwable throwable) {
        Logging.log(Logging.Level.WARN, message + (throwable == null ? "" : ": " + throwable));
    }

    @Override
    public String getName(UUID uuid) {
        return plugin.getPlayerName(uuid);
    }
}
