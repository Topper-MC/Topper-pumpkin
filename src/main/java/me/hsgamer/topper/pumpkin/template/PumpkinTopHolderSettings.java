package me.hsgamer.topper.pumpkin.template;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import me.hsgamer.topper.agent.update.UpdateAgent;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;

public class PumpkinTopHolderSettings extends NumberTopHolder.MapSettings {
    public PumpkinTopHolderSettings(Map<String, Object> map) {
        super(map);
    }

    public String defaultLine() {
        return Objects.toString(map.get("line"), null);
    }

    @Override
    public UpdateAgent.FilterResult filter(UUID uuid) {
        return UpdateAgent.FilterResult.CONTINUE;
    }
}
