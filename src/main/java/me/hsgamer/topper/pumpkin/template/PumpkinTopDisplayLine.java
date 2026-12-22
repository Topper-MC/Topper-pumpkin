package me.hsgamer.topper.pumpkin.template;

import java.util.Optional;
import java.util.UUID;

import me.hsgamer.topper.agent.snapshot.SnapshotAgent;
import me.hsgamer.topper.query.simple.SimpleQueryDisplay;
import me.hsgamer.topper.template.snapshotdisplayline.SnapshotDisplayLine;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;

public class PumpkinTopDisplayLine implements SnapshotDisplayLine<UUID, Double> {
    private static final String DEFAULT_LINE = "&7[&b{index}&7] &b{name} &7- &b{value}";

    private final NumberTopHolder holder;
    private final String displayLine;

    public PumpkinTopDisplayLine(NumberTopHolder holder) {
        this.holder = holder;
        this.displayLine = Optional.of(holder.getSettings())
            .filter(PumpkinTopHolderSettings.class::isInstance)
            .map(PumpkinTopHolderSettings.class::cast)
            .map(PumpkinTopHolderSettings::defaultLine)
            .orElse(DEFAULT_LINE);
    }

    @Override
    public SimpleQueryDisplay<UUID, Double> getDisplay() {
        return holder.getValueDisplay();
    }

    @Override
    public SnapshotAgent<UUID, Double> getSnapshotAgent() {
        return holder.getSnapshotAgent();
    }

    @Override
    public String getDisplayLine() {
        return displayLine;
    }
}
