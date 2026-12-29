package me.hsgamer.topper.pumpkin.hook.pumpkinpie;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonWriter;
import me.hsgamer.topper.pumpkin.TopperPlugin;
import me.hsgamer.topper.pumpkin.template.PumpkinTopTemplate;
import me.hsgamer.topper.query.core.QueryResult;
import me.hsgamer.topper.query.forward.QueryForwardContext;
import wit.imports.pumpkin.plugin.Ipc;
import wit.imports.pumpkin.plugin.Logging;
import wit.worlds.Plugin;

public class PumpkinPieExpansion implements Consumer<QueryForwardContext<UUID>> {
    public static final String PROVIDER = "PumpkinPIE";

    private final TopperPlugin plugin;
    private final Map<String, QueryForwardContext<UUID>> contexts = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final Set<String> failureLogged = new HashSet<>();
    private Runnable retryTask;

    public PumpkinPieExpansion(TopperPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void accept(QueryForwardContext<UUID> context) {
        if (context == null || context.getName() == null) {
            return;
        }
        String namespace = context.getName().toLowerCase(Locale.ROOT);
        contexts.put(namespace, context);
        pending.add(namespace);
        tryRegister();
    }

    public void disable() {
        if (retryTask != null) {
            retryTask.run();
            retryTask = null;
        }
        contexts.clear();
        pending.clear();
        failureLogged.clear();
    }

    private void tryRegister() {
        for (String namespace : new ArrayList<>(pending)) {
            if (register(namespace, contexts.get(namespace))) {
                pending.remove(namespace);
                failureLogged.remove(namespace);
            }
        }
        if (pending.isEmpty()) {
            if (retryTask != null) {
                retryTask.run();
                retryTask = null;
            }
        } else if (retryTask == null) {
            retryTask = plugin.getTaskManager().schedule(this::tryRegister, 20);
        }
    }

    private boolean register(String namespace, QueryForwardContext<UUID> context) {
        if (context == null) {
            return false;
        }
        try {
            JsonObject request = new JsonObject();
            request.put("op", "register_expansion");
            request.put("namespace", namespace);
            try (Plugin.Result<Plugin.Result<byte[], String>, Plugin.Tuple0> result =
                Ipc.sendIpcMessage(PROVIDER, JsonWriter.string(request).getBytes(StandardCharsets.UTF_8))) {
                if (result.tag != Plugin.Result.OK) {
                    logFailure(namespace, "PumpkinPIE is not reachable; placeholder expansion '" + namespace + "' is not registered yet");
                    return false;
                }
                try (Plugin.Result<byte[], String> inner = result.getOk()) {
                    if (inner.tag != Plugin.Result.OK) {
                        logFailure(namespace, "PumpkinPIE refused the expansion registration '" + namespace + "': " + inner.getErr());
                        return false;
                    }
                    JsonObject response = JsonParser.object().from(new String(inner.getOk(), StandardCharsets.UTF_8));
                    if (!response.getBoolean("ok", false)) {
                        logFailure(namespace, "PumpkinPIE refused the expansion registration '" + namespace + "': " + response.getString("error", ""));
                        return false;
                    }
                    return true;
                }
            }
        } catch (Throwable t) {
            logFailure(namespace, "Failed to register placeholder expansion '" + namespace + "' with PumpkinPIE: " + t);
            return false;
        }
    }

    private void logFailure(String namespace, String message) {
        if (failureLogged.add(namespace)) {
            Logging.log(Logging.Level.WARN, message);
        }
    }

    public byte[] handleMessage(byte[] message) {
        try {
            JsonObject request = JsonParser.object().from(new String(message, StandardCharsets.UTF_8));
            String op = request.getString("op", "");
            if (!"on_request".equals(op)) {
                return errorResponse("Unsupported operation: " + op);
            }
            QueryForwardContext<UUID> context = contexts.get(request.getString("namespace", ""));
            if (context == null) {
                return declineResponse();
            }
            String query = toQuery(request.getString("name", ""), request.getString("argument"));
            if (query == null) {
                return declineResponse();
            }
            String viewer = request.getString("viewer");
            UUID uuid = viewer == null ? null : plugin.getPlayerUuid(viewer);
            QueryResult result = context.getQuery().apply(uuid, query);
            if (!result.handled || result.result == null) {
                return declineResponse();
            }
            JsonObject onRequest = new JsonObject();
            onRequest.put("value", result.result);
            JsonObject response = new JsonObject();
            response.put("ok", true);
            response.put("on_request", onRequest);
            return JsonWriter.string(response).getBytes(StandardCharsets.UTF_8);
        } catch (Throwable t) {
            Logging.log(Logging.Level.WARN, "Failed to handle placeholder request: " + t);
            return errorResponse(String.valueOf(t));
        }
    }

    private String toQuery(String name, String argument) {
        PumpkinTopTemplate template = plugin.getTemplate();
        if (template == null || name.isEmpty() || argument == null || argument.isEmpty()) {
            return null;
        }
        String holder = name;
        for (String candidate : template.getTopManager().getHolderNames()) {
            if (candidate.equalsIgnoreCase(name)) {
                holder = candidate;
                break;
            }
        }
        return holder + ";" + argument.replace(':', ';');
    }

    private static byte[] declineResponse() {
        JsonObject response = new JsonObject();
        response.put("ok", true);
        response.put("on_request", new JsonObject());
        return JsonWriter.string(response).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] errorResponse(String message) {
        JsonObject response = new JsonObject();
        response.put("ok", false);
        response.put("error", message);
        return JsonWriter.string(response).getBytes(StandardCharsets.UTF_8);
    }
}
