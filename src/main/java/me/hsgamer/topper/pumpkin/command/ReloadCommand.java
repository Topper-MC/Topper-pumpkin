package me.hsgamer.topper.pumpkin.command;

import java.util.ArrayList;
import java.util.List;

import me.hsgamer.topper.pumpkin.Permissions;
import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.util.MessageUtil;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Logging;
import wit.worlds.Plugin;

public class ReloadCommand {
    private final TopperPlugin plugin;

    public ReloadCommand(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(Context.Context_ context) {
        Command.Command_ command = Command.Command_.constructor(
            new ArrayList<>(List.of("reloadtop", "rltop")),
            "Reload the plugin"
        );
        plugin.execute(command, (sender, server, args) -> {
            try {
                plugin.reload();
                MessageUtil.sendMessage(sender, plugin.getMessageConfig(), plugin.getMessageConfig().getSuccess());
            } catch (Throwable t) {
                Logging.log(Logging.Level.WARN, "Failed to reload Topper: " + t);
                MessageUtil.sendMessage(sender, plugin.getMessageConfig(), "&cFailed to reload Topper: &f" + t);
            }
            return Plugin.Result.ok(1);
        });
        context.registerCommand(command, Permissions.RELOAD);
    }
}
