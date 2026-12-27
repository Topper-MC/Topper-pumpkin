package me.hsgamer.topper.pumpkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import me.hsgamer.topper.pumpkin.command.GetTopListCommand;
import me.hsgamer.topper.pumpkin.command.ReloadCommand;
import me.hsgamer.topper.pumpkin.config.MessageConfig;
import me.hsgamer.topper.pumpkin.config.PumpkinConfig;
import me.hsgamer.topper.pumpkin.listener.PlayerJoinListener;
import me.hsgamer.topper.pumpkin.manager.TaskManager;
import me.hsgamer.topper.pumpkin.manager.ValueProviderManager;
import me.hsgamer.topper.pumpkin.provider.StatisticValueProvider;
import me.hsgamer.topper.pumpkin.template.PumpkinStorageSupplierTemplate;
import me.hsgamer.topper.pumpkin.template.PumpkinTopTemplate;
import me.hsgamer.topper.pumpkin.util.PermissionUtil;
import me.hsgamer.topper.pumpkin.util.UuidUtil;
import me.hsgamer.topper.pumpkin.util.WitUtil;
import org.pumpkinmc.api.PumpkinPlugin;
import wit.exports.pumpkin.plugin.Metadata;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Event;
import wit.imports.pumpkin.plugin.Logging;
import wit.imports.pumpkin.plugin.Permission;
import wit.imports.pumpkin.plugin.Player;
import wit.imports.pumpkin.plugin.Server;
import wit.worlds.Plugin;

public class TopperPlugin extends PumpkinPlugin {
    private final Map<UUID, String> playerNames = new HashMap<>();
    private final ValueProviderManager valueProviderManager = new ValueProviderManager();
    private final TaskManager taskManager = new TaskManager();
    private final PumpkinStorageSupplierTemplate storageSupplierTemplate = new PumpkinStorageSupplierTemplate();
    private final GetTopListCommand getTopListCommand = new GetTopListCommand(this);
    private final ReloadCommand reloadCommand = new ReloadCommand(this);
    private final PlayerJoinListener playerJoinListener = new PlayerJoinListener(this);

    private Server.Server_ server;
    private PumpkinConfig config;
    private MessageConfig messageConfig;
    private PumpkinTopTemplate template;

    public TopperPlugin() {
        valueProviderManager.register(settings -> {
            Object statisticValue = settings.get("statistic");
            if (statisticValue == null) {
                statisticValue = settings.get("stat");
            }
            return StatisticValueProvider.fromRaw(this::getServer, statisticValue);
        }, "statistic", "stat");
    }

    @Override
    public Metadata.PluginMetadata metadata() {
        return new Metadata.PluginMetadata(
            "topper",
            "0.1.0",
            new ArrayList<>(List.of("HSGamer")),
            "Topper leaderboards for Pumpkin",
            new ArrayList<>(),
            new ArrayList<>(List.of("fs.read.data", "fs.write.data"))
        );
    }

    @Override
    public Plugin.Result<Plugin.Tuple0, String> onLoad(Context.Context_ context) {
        try {
            server = context.getServer();
            config = PumpkinConfig.loadOrCreate();
            messageConfig = MessageConfig.loadOrCreate();

            String permissionError = PermissionUtil.registerPermission(context, Permissions.TOP, "Allows using /gettop", Permission.PermissionLevel.TWO);
            if (permissionError == null) {
                permissionError = PermissionUtil.registerPermission(context, Permissions.RELOAD, "Allows using /reloadtop", Permission.PermissionLevel.FOUR);
            }
            if (permissionError != null) {
                WitUtil.closeQuietly(server);
                server = null;
                return err(permissionError);
            }

            playerJoinListener.register(context);
            getTopListCommand.register(context);
            reloadCommand.register(context);

            template = new PumpkinTopTemplate(this);
            template.enable();
            createEntriesForOnlinePlayers();
            return ok();
        } catch (Throwable t) {
            Logging.log(Logging.Level.ERROR, "Failed to load Topper: " + t);
            WitUtil.closeQuietly(server);
            server = null;
            return err("Failed to load Topper: " + t);
        } finally {
            WitUtil.closeQuietly(context);
        }
    }

    @Override
    public Plugin.Result<Plugin.Tuple0, String> onUnload(Context.Context_ context) {
        try {
            if (template != null) {
                template.disable();
                template = null;
            }
            taskManager.shutdown();
            if (server != null) {
                server.close();
                server = null;
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to unload Topper: " + t);
        }
        return ok();
    }

    @Override
    public void handleTask(int handlerId, Server.Server_ server) {
        try {
            taskManager.handleTask(handlerId);
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Task failed: " + t);
        }
    }

    @Override
    public Plugin.Result<Integer, Command.CommandError> handleCommand(
        int commandId,
        Command.CommandSender sender,
        Server.Server_ server,
        Command.ConsumedArgs args
    ) {
        try {
            return super.handleCommand(commandId, sender, server, args);
        } finally {
            WitUtil.closeQuietly(args);
            WitUtil.closeQuietly(server);
            WitUtil.closeQuietly(sender);
        }
    }

    @Override
    public Command.CommandSuggestions handleCommandSuggestion(
        int handlerId,
        Command.CommandSender sender,
        Server.Server_ server,
        Command.SuggestionRequest request
    ) {
        try {
            return super.handleCommandSuggestion(handlerId, sender, server, request);
        } finally {
            WitUtil.closeQuietly(server);
            WitUtil.closeQuietly(sender);
        }
    }

    @Override
    public void handleEvent(int eventId, Server.Server_ server, Event.Event_ event) {
        try {
            if (eventId == PlayerJoinListener.HANDLER_ID) {
                playerJoinListener.handle(event);
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to handle event " + eventId + ": " + t);
        } finally {
            // workaround: wit-bindgen-java does not drop borrowed export resources;
            // the resulting dangling borrow makes Wasmtime trap on task.return.
            WitUtil.releaseBorrowedEvent(event);
            WitUtil.closeQuietly(server);
        }
    }

    @Override
    public Command.Command_ execute(Command.Command_ command, PumpkinPlugin.CommandHandler handler) {
        return super.execute(command, handler);
    }

    @Override
    public Command.CommandNode execute(Command.CommandNode node, PumpkinPlugin.CommandHandler handler) {
        return super.execute(node, handler);
    }

    @Override
    public Command.CommandNode suggest(Command.CommandNode node, PumpkinPlugin.CommandSuggestionHandler handler) {
        return super.suggest(node, handler);
    }

    public void onPlayerJoin(UUID uuid, String name) {
        playerNames.put(uuid, name);
        if (template != null) {
            template.getTopManager().create(uuid);
        }
    }

    public void reload() {
        if (template != null) {
            template.disable();
        }
        config.reload();
        messageConfig.reload();
        if (template == null) {
            template = new PumpkinTopTemplate(this);
        }
        template.enable();
        createEntriesForOnlinePlayers();
        Logging.log(Logging.Level.INFO, "Reloaded Topper configuration");
    }

    private void createEntriesForOnlinePlayers() {
        if (server == null || template == null) {
            return;
        }
        try {
            ArrayList<Player.Player_> players = server.getAllPlayers();
            for (Player.Player_ player : players) {
                try {
                    UUID uuid = UuidUtil.toJavaUuid(player.getId());
                    playerNames.put(uuid, player.getName());
                    template.getTopManager().create(uuid);
                } catch (Throwable t) {
                    Logging.log(Logging.Level.WARN, "Failed to create entries for an online player: " + t);
                } finally {
                    player.close();
                }
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to list online players: " + t);
        }
    }

    public String getPlayerName(UUID uuid) {
        String cached = playerNames.get(uuid);
        if (cached != null) {
            return cached;
        }
        if (server != null) {
            try {
                Optional<Player.Player_> optional = server.getPlayerByUuid(UuidUtil.toWitUuid(uuid));
                if (optional.isPresent()) {
                    try (Player.Player_ player = optional.get()) {
                        String name = player.getName();
                        playerNames.put(uuid, name);
                        return name;
                    }
                }
            } catch (Throwable t) {
                Logging.log(Logging.Level.WARN, "Failed to resolve name for " + uuid + ": " + t);
            }
        }
        return uuid.toString();
    }

    public PumpkinTopTemplate getTemplate() {
        return template;
    }

    public PumpkinConfig getConfig() {
        return config;
    }

    public MessageConfig getMessageConfig() {
        return messageConfig;
    }

    public ValueProviderManager getValueProviderManager() {
        return valueProviderManager;
    }

    public TaskManager getTaskManager() {
        return taskManager;
    }

    public PumpkinStorageSupplierTemplate getStorageSupplierTemplate() {
        return storageSupplierTemplate;
    }

    public Server.Server_ getServer() {
        return server;
    }
}
