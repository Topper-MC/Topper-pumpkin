package me.hsgamer.topper.pumpkin.util;

import me.hsgamer.topper.pumpkin.config.MessageConfig;
import wit.imports.pumpkin.plugin.Command;
import wit.imports.pumpkin.plugin.Text;

public final class MessageUtil {
    private MessageUtil() {
    }

    public static Text.TextComponent color(String legacyText) {
        return Text.TextComponent.fromLegacyStringWithCode(legacyText, '&');
    }

    public static void sendMessage(Command.CommandSender sender, MessageConfig messageConfig, String legacyBody) {
        try (Text.TextComponent component = color(messageConfig.getPrefix() + legacyBody)) {
            sender.sendMessage(component);
        }
    }
}
