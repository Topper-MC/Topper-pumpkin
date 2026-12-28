package me.hsgamer.topper.pumpkin.util;

import wit.imports.pumpkin.plugin.Logging;

public final class WitUtil {
    private WitUtil() {
    }

    public static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to close resource: " + t);
        }
    }
}
