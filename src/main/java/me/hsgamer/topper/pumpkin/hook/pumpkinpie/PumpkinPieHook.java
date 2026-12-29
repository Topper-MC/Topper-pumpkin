package me.hsgamer.topper.pumpkin.hook.pumpkinpie;

import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.hook.Hook;

public class PumpkinPieHook implements Hook {
    private final TopperPlugin plugin;
    private final PumpkinPieExpansion expansion;

    public PumpkinPieHook(TopperPlugin plugin) {
        this.plugin = plugin;
        this.expansion = new PumpkinPieExpansion(plugin);
    }

    @Override
    public void load() {
        plugin.getValueProviderManager().register(
            settings -> PlaceholderValueProvider.fromRaw(plugin::getPlayerName, settings),
            "pumpkinpie", "placeholder", "pie", "placeholderapi", "papi"
        );
        plugin.getQueryManager().addForwarder(expansion);
        plugin.getIpcManager().register(PumpkinPieExpansion.PROVIDER, expansion::handleMessage);
    }

    @Override
    public void disable() {
        expansion.disable();
        plugin.getIpcManager().unregister(PumpkinPieExpansion.PROVIDER);
    }
}
