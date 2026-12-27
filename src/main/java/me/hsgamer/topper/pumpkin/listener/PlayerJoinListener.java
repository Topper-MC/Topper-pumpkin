package me.hsgamer.topper.pumpkin.listener;

import java.util.UUID;

import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.util.UuidUtil;
import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Event;
import wit.imports.pumpkin.plugin.Player;
import wit.imports.pumpkin.plugin.Text;
import wit.worlds.Plugin;

public class PlayerJoinListener {
    public static final int HANDLER_ID = 1;

    private final TopperPlugin plugin;

    public PlayerJoinListener(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(Context.Context_ context) {
        context.registerEvent(
            HANDLER_ID,
            Event.EventType.PLAYER_JOIN,
            Event.EventPriority.NORMAL,
            false
        );
    }

    public void handle(Event.Event_ event) {
        Plugin.Result<Event.PlayerJoinEvent, Plugin.Tuple0> result = event.getPlayerJoin();
        if (result.tag != Plugin.Result.OK) {
            return;
        }
        Event.PlayerJoinEvent joinEvent = result.getOk();
        Player.Player_ player = joinEvent.player();
        Text.TextComponent joinMessage = joinEvent.joinMessage();
        try {
            UUID uuid = UuidUtil.toJavaUuid(player.getId());
            plugin.onPlayerJoin(uuid, player.getName());
        } finally {
            player.close();
            joinMessage.close();
        }
    }
}
