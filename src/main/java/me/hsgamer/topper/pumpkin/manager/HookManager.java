package me.hsgamer.topper.pumpkin.manager;

import java.util.ArrayList;
import java.util.List;

import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.hook.Hook;
import me.hsgamer.topper.pumpkin.hook.pumpkinpie.PumpkinPieHook;

public class HookManager {
    private final List<Hook> hooks = new ArrayList<>();

    public HookManager(TopperPlugin plugin) {
        addHook(new PumpkinPieHook(plugin));
    }

    public void addHook(Hook hook) {
        hooks.add(hook);
    }

    public ArrayList<String> getDependencies() {
        ArrayList<String> dependencies = new ArrayList<>();
        for (Hook hook : hooks) {
            dependencies.addAll(hook.dependencies());
        }
        return dependencies;
    }

    public void load() {
        hooks.forEach(Hook::load);
    }

    public void disable() {
        hooks.forEach(Hook::disable);
    }
}
