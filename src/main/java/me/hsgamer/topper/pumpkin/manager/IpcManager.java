package me.hsgamer.topper.pumpkin.manager;

import java.util.HashMap;
import java.util.Map;

public class IpcManager {
    @FunctionalInterface
    public interface Handler {
        byte[] handle(byte[] message);
    }

    private final Map<String, Handler> handlers = new HashMap<>();

    public void register(String plugin, Handler handler) {
        handlers.put(plugin, handler);
    }

    public void unregister(String plugin) {
        handlers.remove(plugin);
    }

    public byte[] handle(String sender, byte[] message) {
        Handler handler = handlers.get(sender);
        if (handler == null) {
            throw new IllegalArgumentException("Unexpected IPC sender: " + sender);
        }
        return handler.handle(message);
    }
}
