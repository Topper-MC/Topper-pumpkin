package me.hsgamer.topper.pumpkin.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import me.hsgamer.topper.pumpkin.Permissions;
import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.template.PumpkinTopDisplayLine;
import me.hsgamer.topper.pumpkin.template.PumpkinTopTemplate;
import me.hsgamer.topper.pumpkin.util.MessageUtil;
import me.hsgamer.topper.template.topplayernumber.holder.NumberTopHolder;
import org.pumpkinmc.api.PumpkinPlugin;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Logging;
import wit.worlds.Plugin;

public class GetTopListCommand {
    private static final int DEFAULT_TOP_TO_INDEX = 10;

    private final TopperPlugin plugin;

    public GetTopListCommand(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(Context.Context_ context) {
        Command.CommandNode holderArg = Command.CommandNode.argument(
            "holder",
            Command.ArgumentType.string(Command.StringType.SINGLE_WORD)
        );
        plugin.suggest(holderArg, (sender, server, request) -> {
            String remaining = request.remaining().toLowerCase(Locale.ROOT);
            ArrayList<Command.CommandSuggestion> values = new ArrayList<>();
            PumpkinTopTemplate template = plugin.getTemplate();
            if (template != null) {
                for (String name : template.getTopManager().getHolderNames()) {
                    if (remaining.isEmpty() || name.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                        values.add(new Command.CommandSuggestion(name, Optional.empty()));
                    }
                }
            }
            return new Command.CommandSuggestions(request.start(), request.remaining().length(), values);
        });
        plugin.execute(holderArg, (sender, server, args) -> {
            showTop(sender, getStringArg(args, "holder"), 1, DEFAULT_TOP_TO_INDEX);
            return Plugin.Result.ok(1);
        });

        Command.CommandNode i1Arg = Command.CommandNode.argument(
            "i1",
            Command.ArgumentType.integer(new Plugin.Tuple2<>(Optional.of(1), Optional.empty()))
        );
        plugin.execute(i1Arg, (sender, server, args) -> {
            showTop(sender, getStringArg(args, "holder"), 1, getIntArg(args, "i1", DEFAULT_TOP_TO_INDEX));
            return Plugin.Result.ok(1);
        });
        Command.CommandNode i2Arg = Command.CommandNode.argument(
            "i2",
            Command.ArgumentType.integer(new Plugin.Tuple2<>(Optional.of(1), Optional.empty()))
        );
        plugin.execute(i2Arg, (sender, server, args) -> {
            showTop(sender, getStringArg(args, "holder"), getIntArg(args, "i1", 1), getIntArg(args, "i2", DEFAULT_TOP_TO_INDEX));
            return Plugin.Result.ok(1);
        });
        i1Arg.then(i2Arg);
        holderArg.then(i1Arg);

        Command.Command_ command = Command.Command_.constructor(
            new ArrayList<>(List.of("gettop", "gettoplist", "toplist")),
            "Get Top List"
        );
        command.then(holderArg);
        plugin.execute(command, (sender, server, args) -> {
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), "&c/gettop <holder> [from_index] [to_index]");
            return Plugin.Result.ok(1);
        });
        context.registerCommand(command, Permissions.TOP);
    }

    private void showTop(Command.CommandSender sender, String holderName, int fromIndex, int toIndex) {
        try {
            showTopInternal(sender, holderName, fromIndex, toIndex);
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to show top: " + t);
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), "&cFailed to show top: &f" + t);
        }
    }

    private void showTopInternal(Command.CommandSender sender, String holderName, int fromIndex, int toIndex) {
        if (holderName == null || holderName.isEmpty()) {
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), "&c/gettop <holder> [from_index] [to_index]");
            return;
        }
        PumpkinTopTemplate template = plugin.getTemplate();
        Optional<NumberTopHolder> optional = template == null
            ? Optional.empty()
            : template.getTopManager().getHolder(holderName);
        if (!optional.isPresent()) {
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), plugin.getMessageConfig().getTopHolderNotFound());
            return;
        }
        if (fromIndex > toIndex) {
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), plugin.getMessageConfig().getIllegalFromToIndex());
            return;
        }
        NumberTopHolder holder = optional.get();
        PumpkinTopDisplayLine displayLine = new PumpkinTopDisplayLine(holder);
        ArrayList<String> topList = new ArrayList<>();
        for (int i = fromIndex; i <= toIndex; i++) {
            topList.add(displayLine.display(i));
        }
        if (topList.isEmpty()) {
            MessageUtil.sendMessage(sender, plugin.getMessageConfig(), plugin.getMessageConfig().getTopEmpty());
        } else {
            for (String line : topList) {
                MessageUtil.sendMessage(sender, plugin.getMessageConfig(), line);
            }
        }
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

    private static int getIntArg(Command.ConsumedArgs args, String name, int defaultValue) {
        Command.Arg arg = args.getValue(name);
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
}
