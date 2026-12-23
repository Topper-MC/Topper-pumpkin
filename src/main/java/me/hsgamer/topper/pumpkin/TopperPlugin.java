package me.hsgamer.topper.pumpkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import me.hsgamer.topper.agent.core.AgentHolder;
import me.hsgamer.topper.agent.update.UpdateAgent;
import me.hsgamer.topper.pumpkin.config.PumpkinConfig;
import me.hsgamer.topper.pumpkin.storage.PumpkinFlatDataStorage;
import me.hsgamer.topper.pumpkin.storage.PumpkinJsonFlatDataStorage;
import me.hsgamer.topper.pumpkin.template.PumpkinTopDisplayLine;
import me.hsgamer.topper.storage.core.DataStorage;
import me.hsgamer.topper.storage.flat.converter.NumberFlatValueConverter;
import me.hsgamer.topper.storage.flat.converter.UUIDFlatValueConverter;
import me.hsgamer.topper.template.topplayernumber.TopPlayerNumberTemplate;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;
import me.hsgamer.topper.value.core.ValueProvider;
import me.hsgamer.topper.value.core.ValueWrapper;
import org.pumpkinmc.api.PumpkinPlugin;
import wit.exports.pumpkin.plugin.Metadata;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Event;
import wit.imports.pumpkin.plugin.Logging;
import wit.imports.pumpkin.plugin.Permission;
import wit.imports.pumpkin.plugin.Player;
import wit.imports.pumpkin.plugin.Scheduler;
import wit.imports.pumpkin.plugin.Server;
import wit.imports.pumpkin.plugin.Statistics;
import wit.imports.pumpkin.plugin.Text;
import wit.imports.pumpkin.plugin.Uuid;
import wit.worlds.Plugin;

public class TopperPlugin extends PumpkinPlugin {
    private static final String PERMISSION_COMMAND = "topper:command.topper";
    private static final int JOIN_EVENT_HANDLER_ID = 1;
    private static final int DEFAULT_TOP_COUNT = 10;
    private static final String MESSAGE_PREFIX = "&7[&bTopper&7] &r";
    private static final String DEFAULT_DISPLAY_LINE = "&7[&b{index}&7] &b{name} &7- &b{value}";

    private final Map<Integer, Runnable> taskRunnables = new HashMap<>();
    private final Map<Integer, Integer> taskIds = new HashMap<>();
    private final Map<UUID, String> playerNames = new HashMap<>();
    private int nextTaskHandlerId = 1;

    private Server.Server_ server;
    private PumpkinConfig config;
    private TopPlayerNumberTemplate template;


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

            template = createTemplate();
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
            for (Integer taskId : taskIds.values()) {
                Scheduler.cancelTask(taskId);
            }
            taskIds.clear();
            taskRunnables.clear();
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
        Runnable runnable = taskRunnables.get(handlerId);
        if (runnable == null) {
            return;
        }
        try {
            runnable.run();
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
            UUID uuid = toJavaUuid(player.getId());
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
        Map<String, Object> holderSettings = config.holders().get(holderName);
        Object lineSetting = holderSettings == null ? null : holderSettings.get("line");
        String lineTemplate = lineSetting == null ? DEFAULT_DISPLAY_LINE : String.valueOf(lineSetting);
        PumpkinTopDisplayLine displayLine = new PumpkinTopDisplayLine(holder, lineTemplate);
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
            template = createTemplate();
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
                    UUID uuid = toJavaUuid(player.getId());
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

    private TopPlayerNumberTemplate createTemplate() {
        return new TopPlayerNumberTemplate(new TopPlayerNumberTemplate.Settings() {
            @Override
            public Map<String, NumberTopHolder.Settings> holders() {
                Map<String, NumberTopHolder.Settings> result = new LinkedHashMap<>();
                for (Map.Entry<String, Map<String, Object>> entry : config.holders().entrySet()) {
                    Map<String, Object> settingsMap = new LinkedHashMap<>(entry.getValue());
                    NumberTopHolder.Settings settings = new NumberTopHolder.MapSettings(settingsMap) {
                        @Override
                        public UpdateAgent.FilterResult filter(UUID uuid) {
                            return UpdateAgent.FilterResult.CONTINUE;
                        }
                    };
                    result.put(entry.getKey(), settings);
                }
                return result;
            }

            @Override
            public int taskSaveEntryPerTick() {
                return config.taskSaveEntryPerTick();
            }

            @Override
            public int taskUpdateEntryPerTick() {
                return config.taskUpdateEntryPerTick();
            }

            @Override
            public int taskUpdateMaxSkips() {
                return config.taskUpdateMaxSkips();
            }
        }) {
            @Override
            public Function<String, DataStorage<UUID, Double>> getStorageSupplier() {
                return name -> createStorage(name);
            }

            @Override
            public Optional<ValueProvider<UUID, Double>> createValueProvider(Map<String, Object> settings) {
                return buildValueProvider(settings);
            }

            @Override
            public Runnable bindTask(AgentHolder<UUID, Double> holder, Runnable runnable, NumberTopHolder.TaskType taskType, Map<String, Object> settings) {
                return scheduleTask(runnable, taskType);
            }

            @Override
            public void logWarning(String message, Throwable throwable) {
                Logging.log(Logging.Level.WARN, message + (throwable == null ? "" : ": " + throwable));
            }

            @Override
            public String getName(UUID uuid) {
                return resolvePlayerName(uuid);
            }
        };
    }

    private DataStorage<UUID, Double> createStorage(String name) {
        if ("json".equals(config.storageType())) {
            return new PumpkinJsonFlatDataStorage<>(
                name,
                new UUIDFlatValueConverter(),
                new NumberFlatValueConverter<>(Number::doubleValue)
            );
        }
        return new PumpkinFlatDataStorage<>(
            name,
            new UUIDFlatValueConverter(),
            new NumberFlatValueConverter<>(Number::doubleValue)
        );
    }

    private Optional<ValueProvider<UUID, Double>> buildValueProvider(Map<String, Object> settings) {
        Object typeValue = settings.get("type");
        String type = typeValue == null ? "statistic" : String.valueOf(typeValue);
        if (!type.equalsIgnoreCase("statistic") && !type.equalsIgnoreCase("stat")) {
            Logging.log(Logging.Level.WARN, "Unsupported value provider type: " + type);
            return Optional.empty();
        }
        Object statisticValue = settings.get("statistic");
        if (statisticValue == null) {
            statisticValue = settings.get("stat");
        }
        if (statisticValue == null) {
            Logging.log(Logging.Level.WARN, "No statistic configured for value provider");
            return Optional.empty();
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
            return Optional.empty();
        }
        final Statistics.CustomStatistic selectedStatistic = statistic;
        ValueProvider<UUID, Double> provider = (uuid, callback) -> {
            if (server == null) {
                callback.accept(ValueWrapper.notHandled());
                return;
            }
            try {
                Optional<Player.Player_> optional = server.getPlayerByUuid(toWitUuid(uuid));
                if (!optional.isPresent()) {
                    callback.accept(ValueWrapper.notHandled());
                    return;
                }
                try (Player.Player_ player = optional.get()) {
                    int value = player.getCustomStatistic(selectedStatistic);
                    callback.accept(ValueWrapper.handled((double) value));
                }
            } catch (Throwable t) {
                callback.accept(ValueWrapper.error("Failed to read statistic " + selectedStatistic, t));
            }
        };
        return Optional.of(provider);
    }

    private Runnable scheduleTask(Runnable runnable, NumberTopHolder.TaskType taskType) {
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
        int handlerId = nextTaskHandlerId++;
        taskRunnables.put(handlerId, runnable);
        int taskId = Scheduler.scheduleRepeatingTask(handlerId, delay, delay);
        taskIds.put(handlerId, taskId);
        return () -> {
            taskRunnables.remove(handlerId);
            Integer id = taskIds.remove(handlerId);
            if (id != null) {
                Scheduler.cancelTask(id);
            }
        };
    }

    private String resolvePlayerName(UUID uuid) {
        String cached = playerNames.get(uuid);
        if (cached != null) {
            return cached;
        }
        if (server != null) {
            try {
                Optional<Player.Player_> optional = server.getPlayerByUuid(toWitUuid(uuid));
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

    private static Uuid.Uuid_ toWitUuid(UUID uuid) {
        Optional<Uuid.Uuid_> parsed = Uuid.parse(uuid.toString());
        if (!parsed.isPresent()) {
            throw new IllegalArgumentException("Invalid UUID: " + uuid);
        }
        return parsed.get();
    }

    private static UUID toJavaUuid(Uuid.Uuid_ uuid) {
        return UUID.fromString(Uuid.toString(uuid));
    }
}
