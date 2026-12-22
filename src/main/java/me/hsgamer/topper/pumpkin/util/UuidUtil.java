package me.hsgamer.topper.pumpkin.util;

import java.util.Optional;
import java.util.UUID;

import wit.imports.pumpkin.plugin.Uuid;

public final class UuidUtil {
    private UuidUtil() {
    }

    public static Uuid.Uuid_ toWitUuid(UUID uuid) {
        Optional<Uuid.Uuid_> parsed = Uuid.parse(uuid.toString());
        if (!parsed.isPresent()) {
            throw new IllegalArgumentException("Invalid UUID: " + uuid);
        }
        return parsed.get();
    }

    public static UUID toJavaUuid(Uuid.Uuid_ uuid) {
        return UUID.fromString(Uuid.toString(uuid));
    }
}
