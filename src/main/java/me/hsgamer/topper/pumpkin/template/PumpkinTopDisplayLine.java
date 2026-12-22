package me.hsgamer.topper.pumpkin.template;

import java.util.UUID;

import me.hsgamer.topper.agent.snapshot.SnapshotAgent;
import me.hsgamer.topper.query.simple.SimpleQueryDisplay;
import me.hsgamer.topper.template.snapshotdisplayline.SnapshotDisplayLine;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;

public class PumpkinTopDisplayLine implements SnapshotDisplayLine<UUID, Double> {
    private final NumberTopHolder holder;
    private final String displayLine;

    public PumpkinTopDisplayLine(NumberTopHolder holder, String displayLine) {
        this.holder = holder;
        this.displayLine = displayLine;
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
