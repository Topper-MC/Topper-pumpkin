package me.hsgamer.topper.pumpkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import me.hsgamer.topper.pumpkin.config.PumpkinConfig;
import me.hsgamer.topper.pumpkin.manager.TaskManager;
import me.hsgamer.topper.pumpkin.manager.ValueProviderManager;
import me.hsgamer.topper.pumpkin.provider.StatisticValueProvider;
import me.hsgamer.topper.pumpkin.template.PumpkinStorageSupplierTemplate;
import me.hsgamer.topper.pumpkin.template.PumpkinTopDisplayLine;
import me.hsgamer.topper.pumpkin.template.PumpkinTopTemplate;
import me.hsgamer.topper.pumpkin.util.UuidUtil;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;
import org.pumpkinmc.api.PumpkinPlugin;
import wit.exports.pumpkin.plugin.Metadata;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Event;
import wit.imports.pumpkin.plugin.Logging;
import wit.imports.pumpkin.plugin.Permission;
import wit.imports.pumpkin.plugin.Player;
import wit.imports.pumpkin.plugin.Server;
import wit.imports.pumpkin.plugin.Text;
import wit.worlds.Plugin;

public class TopperPlugin extends PumpkinPlugin {
    private static final String PERMISSION_COMMAND = "topper:command.topper";
    private static final int JOIN_EVENT_HANDLER_ID = 1;
    private static final int DEFAULT_TOP_COUNT = 10;
    private static final String MESSAGE_PREFIX = "&7[&bTopper&7] &r";

    private final Map<UUID, String> playerNames = new HashMap<>();
    private final ValueProviderManager valueProviderManager = new ValueProviderManager();
    private final TaskManager taskManager = new TaskManager();
    private final PumpkinStorageSupplierTemplate storageSupplierTemplate = new PumpkinStorageSupplierTemplate();

    private Server.Server_ server;
    private PumpkinConfig config;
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

            Plugin.Result<Plugin.Tuple0, String> permissionResult = context.registerPermission(
                new Permission.Permission_(
                    PERMISSION_COMMAND,
                    "Allows using the /topper command",
                    Permission.PermissionDefault.allow(),
                    new ArrayList<>()
                )
            );
            if (permissionResult.tag != Plugin.Result.OK) {
                closeQuietly(server);
                server = null;
                return err("Failed to register permission: " + permissionResult.getErr());
            }

            context.registerEvent(
                JOIN_EVENT_HANDLER_ID,
                Event.EventType.PLAYER_JOIN,
                Event.EventPriority.NORMAL,
                false
            );
            registerCommand(context);

            template = new PumpkinTopTemplate(this);
            template.enable();
            createEntriesForOnlinePlayers();
            return ok();
        } catch (Throwable t) {
            Logging.log(Logging.Level.ERROR, "Failed to load Topper: " + t);
            closeQuietly(server);
            server = null;
            return err("Failed to load Topper: " + t);
        } finally {
            closeQuietly(context);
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
            closeQuietly(args);
            closeQuietly(server);
            closeQuietly(sender);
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
            closeQuietly(server);
            closeQuietly(sender);
        }
    }

    @Override
    public void handleEvent(int eventId, Server.Server_ server, Event.Event_ event) {
        try {
            if (eventId == JOIN_EVENT_HANDLER_ID) {
                handlePlayerJoin(event);
            }
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to handle event " + eventId + ": " + t);
        } finally {
            // workaround: wit-bindgen-java does not drop borrowed export resources;
            // the resulting dangling borrow makes Wasmtime trap on task.return.
            releaseBorrowedEvent(event);
            closeQuietly(server);
        }
    }

    private void handlePlayerJoin(Event.Event_ event) {
        Plugin.Result<Event.PlayerJoinEvent, Plugin.Tuple0> result = event.getPlayerJoin();
        if (result.tag != Plugin.Result.OK) {
            return;
        }
        Event.PlayerJoinEvent joinEvent = result.getOk();
        Player.Player_ player = joinEvent.player();
        Text.TextComponent joinMessage = joinEvent.joinMessage();
        try {
            UUID uuid = UuidUtil.toJavaUuid(player.getId());
            playerNames.put(uuid, player.getName());
            if (template != null) {
                template.getTopManager().create(uuid);
            }
        } finally {
            player.close();
            joinMessage.close();
        }
    }

    private void registerCommand(Context.Context_ context) {
        Command.CommandNode holderArg = Command.CommandNode.argument(
            "holder",
            Command.ArgumentType.string(Command.StringType.SINGLE_WORD)
        );
        suggest(holderArg, (sender, server, request) -> {
            String remaining = request.remaining().toLowerCase(Locale.ROOT);
            ArrayList<Command.CommandSuggestion> values = new ArrayList<>();
            for (String name : config.holders().keySet()) {
                if (remaining.isEmpty() || name.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                    values.add(new Command.CommandSuggestion(name, Optional.empty()));
                }
            }
            return new Command.CommandSuggestions(request.start(), request.remaining().length(), values);
        });
        execute(holderArg, (sender, server, args) -> {
            showTop(sender, getStringArg(args, "holder"), DEFAULT_TOP_COUNT);
            return Plugin.Result.ok(1);
        });

        Command.CommandNode countArg = Command.CommandNode.argument(
            "count",
            Command.ArgumentType.integer(new Plugin.Tuple2<>(Optional.of(1), Optional.of(50)))
        );
        execute(countArg, (sender, server, args) -> {
            showTop(sender, getStringArg(args, "holder"), getCountArg(args, DEFAULT_TOP_COUNT));
            return Plugin.Result.ok(1);
        });
        holderArg.then(countArg);

        Command.CommandNode reloadNode = Command.CommandNode.literal("reload");
        execute(reloadNode, (sender, server, args) -> {
            try {
                reload();
                sender.sendMessage(message("&aSuccess"));
            } catch (Throwable t) {
                Logging.log(Logging.Level.WARN, "Failed to reload Topper: " + t);
                sender.sendMessage(message("&cFailed to reload Topper: &f" + t));
            }
            return Plugin.Result.ok(1);
        });

        Command.Command_ command = Command.Command_.constructor(
            new ArrayList<>(List.of("topper")),
            "Topper leaderboard command"
        );
        command.then(holderArg);
        command.then(reloadNode);
        execute(command, (sender, server, args) -> {
            Map<String, Map<String, Object>> holders = config.holders();
            if (holders.isEmpty()) {
                sender.sendMessage(message("&cNo Topper holders configured"));
            } else {
                sender.sendMessage(message("&bHolders: &f" + String.join("&7, &f", holders.keySet())));
            }
            return Plugin.Result.ok(1);
        });
        context.registerCommand(command, PERMISSION_COMMAND);
    }

    private void showTop(Command.CommandSender sender, String holderName, int count) {
        try {
            showTopInternal(sender, holderName, count);
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to show top: " + t);
            sender.sendMessage(message("&cFailed to show top: &f" + t));
        }
    }

    private void showTopInternal(Command.CommandSender sender, String holderName, int count) {
        if (holderName == null || holderName.isEmpty()) {
            sender.sendMessage(message("&cUsage: /topper <holder> [count]"));
            return;
        }
        Optional<NumberTopHolder> optional = template == null
            ? Optional.empty()
            : template.getTopManager().getHolder(holderName);
        if (!optional.isPresent()) {
            sender.sendMessage(message("&cThe top holder is not found: &f" + holderName));
            return;
        }
        NumberTopHolder holder = optional.get();
        var snapshot = holder.getSnapshotAgent().getSnapshot();
        if (snapshot.isEmpty()) {
            sender.sendMessage(message("&cNo top entry"));
            return;
        }
        PumpkinTopDisplayLine displayLine = new PumpkinTopDisplayLine(holder);
        int countToShow = Math.min(count, snapshot.size());
        for (int i = 1; i <= countToShow; i++) {
            sender.sendMessage(colored(displayLine.display(i)));
        }
        if (countToShow == 0) {
            sender.sendMessage(message("&cNo top entry"));
        }
    }

    private static Text.TextComponent colored(String legacyText) {
        return Text.TextComponent.fromLegacyStringWithCode(legacyText, '&');
    }

    private static Text.TextComponent message(String legacyBody) {
        return colored(MESSAGE_PREFIX + legacyBody);
    }

    private static void releaseBorrowedEvent(Event.Event_ event) {
        if (event == null) {
            return;
        }
        int eventHandle = event.takeHandle();
        if (eventHandle != 0) {
            Event.Event_.fromOwn(eventHandle).close();
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to close resource: " + t);
        }
    }

    private void reload() {
        if (template != null) {
            template.disable();
        }
        config.reload();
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

    private static String getStringArg(Command.ConsumedArgs args, String name) {
        Command.Arg arg = args.getValue(name);
        if (arg instanceof Command.Arg.Simple) {
            return ((Command.Arg.Simple) arg).value();
        }
        if (arg instanceof Command.Arg.Msg) {
            return ((Command.Arg.Msg) arg).value();
        }
        return null;
    }

    private static int getCountArg(Command.ConsumedArgs args, int defaultValue) {
        Command.Arg arg = args.getValue("count");
        if (arg instanceof Command.Arg.Num) {
            Plugin.Result<Command.Number, Command.NotInBounds> result = ((Command.Arg.Num) arg).value();
            if (result.tag == Plugin.Result.OK) {
                Command.Number number = result.getOk();
                if (number instanceof Command.Number.Int32) {
                    return ((Command.Number.Int32) number).value();
                }
                if (number instanceof Command.Number.Int64) {
                    return (int) ((Command.Number.Int64) number).value();
                }
                if (number instanceof Command.Number.Float64) {
                    return (int) ((Command.Number.Float64) number).value();
                }
                if (number instanceof Command.Number.Float32) {
                    return (int) ((Command.Number.Float32) number).value();
                }
            }
        }
        return defaultValue;
    }

    public PumpkinConfig getConfig() {
        return config;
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
