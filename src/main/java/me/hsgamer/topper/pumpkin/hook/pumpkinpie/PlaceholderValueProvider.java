package me.hsgamer.topper.pumpkin.hook.pumpkinpie;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonWriter;
import me.hsgamer.topper.value.core.ValueProvider;
import me.hsgamer.topper.value.core.ValueWrapper;
import wit.imports.pumpkin.plugin.Ipc;
import wit.imports.pumpkin.plugin.Logging;
import wit.worlds.Plugin;

public class PlaceholderValueProvider implements ValueProvider<UUID, Double> {
    private final String placeholder;
    private final Function<UUID, String> viewerNameSupplier;

    public PlaceholderValueProvider(String placeholder, Function<UUID, String> viewerNameSupplier) {
        this.placeholder = normalizePlaceholder(placeholder);
        this.viewerNameSupplier = viewerNameSupplier;
    }

    public static ValueProvider<UUID, Double> fromRaw(Function<UUID, String> viewerNameSupplier, Map<String, Object> settings) {
        Object placeholderValue = settings.get("placeholder");
        if (placeholderValue == null) {
            Logging.log(Logging.Level.WARN, "No placeholder configured for value provider");
            return ValueProvider.error("No placeholder configured for value provider");
        }
        return new PlaceholderValueProvider(String.valueOf(placeholderValue), viewerNameSupplier);
    }

    @Override
    public void accept(UUID uuid, Consumer<ValueWrapper<Double>> callback) {
        String viewer = viewerNameSupplier.apply(uuid);
        if (viewer == null) {
            callback.accept(ValueWrapper.notHandled());
            return;
        }
        try {
            JsonObject request = new JsonObject();
            request.put("op", "set_placeholders");
            request.put("text", placeholder);
            request.put("viewer", viewer);
            byte[] reply = send(JsonWriter.string(request).getBytes(StandardCharsets.UTF_8));
            JsonObject response = JsonParser.object().from(new String(reply, StandardCharsets.UTF_8));
            if (!response.getBoolean("ok", false)) {
                callback.accept(ValueWrapper.error("PumpkinPIE refused the request: " + response.getString("error", "")));
                return;
            }
            JsonObject resolved = response.getObject("resolved");
            if (resolved == null) {
                callback.accept(ValueWrapper.error("PumpkinPIE returned an unexpected response"));
                return;
            }
            String text = resolved.getString("text", "");
            if (placeholder.equals(text)) {
                callback.accept(ValueWrapper.notHandled());
                return;
            }
            callback.accept(ValueWrapper.handled(Double.parseDouble(text)));
        } catch (NumberFormatException e) {
            callback.accept(ValueWrapper.error("Failed to parse the placeholder value as a number: " + placeholder, e));
        } catch (Throwable t) {
            callback.accept(ValueWrapper.error("Error while parsing the placeholder: " + placeholder, t));
        }
    }

    private static byte[] send(byte[] request) {
        try (Plugin.Result<Plugin.Result<byte[], String>, Plugin.Tuple0> result = Ipc.sendIpcMessage(PumpkinPieExpansion.PROVIDER, request)) {
            if (result.tag != Plugin.Result.OK) {
                throw new IllegalStateException("PumpkinPIE is not reachable");
            }
            try (Plugin.Result<byte[], String> inner = result.getOk()) {
                if (inner.tag != Plugin.Result.OK) {
                    throw new IllegalStateException("PumpkinPIE refused the request: " + inner.getErr());
                }
                return inner.getOk();
            }
        }
    }

    private static String normalizePlaceholder(String placeholder) {
        return placeholder.isEmpty() || placeholder.startsWith("%") || placeholder.endsWith("%")
            ? placeholder
            : "%" + placeholder + "%";
    }

}
