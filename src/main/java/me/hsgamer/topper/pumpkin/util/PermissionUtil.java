package me.hsgamer.topper.pumpkin.util;

import java.util.ArrayList;

import wit.imports.pumpkin.plugin.Context;
import wit.imports.pumpkin.plugin.Permission;
import wit.worlds.Plugin;

public final class PermissionUtil {
    private PermissionUtil() {
    }

    public static String registerPermission(Context.Context_ context, String node, String description, Permission.PermissionLevel level) {
        Plugin.Result<Plugin.Tuple0, String> result = context.registerPermission(
            new Permission.Permission_(
                node,
                description,
                Permission.PermissionDefault.op(level),
                new ArrayList<>()
            )
        );
        return result.tag == Plugin.Result.OK ? null : "Failed to register permission " + node + ": " + result.getErr();
    }
}
