package com.judamar.hyperlink.common.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Settings of the route minimap drawn in a corner of the HUD ({@code config/hyperlink-minimap.json}).
 * {@code zoom} is the radius in blocks around the player; 0 fits the whole route instead.
 */
public record MinimapSettings(boolean enabled, Corner corner, int size, int zoom, int opacity) {
    public enum Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    public static final int[] SIZES = {64, 96, 128, 160};
    public static final int[] ZOOMS = {0, 32, 64, 128, 256};
    public static final int[] OPACITIES = {25, 50, 75, 100};
    public static final MinimapSettings DEFAULTS = new MinimapSettings(true, Corner.BOTTOM_RIGHT, 96, 0, 50);

    public MinimapSettings toggled() {
        return new MinimapSettings(!enabled, corner, size, zoom, opacity);
    }

    public MinimapSettings nextCorner() {
        return new MinimapSettings(enabled, Corner.values()[(corner.ordinal() + 1) % 4], size, zoom, opacity);
    }

    public MinimapSettings nextSize() {
        return new MinimapSettings(enabled, corner, next(SIZES, size), zoom, opacity);
    }

    public MinimapSettings nextZoom() {
        return new MinimapSettings(enabled, corner, size, next(ZOOMS, zoom), opacity);
    }

    public MinimapSettings nextOpacity() {
        return new MinimapSettings(enabled, corner, size, zoom, next(OPACITIES, opacity));
    }

    /** The next value of the list, wrapping; a value not in the list goes to the first. */
    static int next(int[] values, int current) {
        for (int i = 0; i < values.length; i++) if (values[i] == current) return values[(i + 1) % values.length];
        return values[0];
    }

    public static MinimapSettings parse(String json, Consumer<String> warn) {
        JsonObject o;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) throw new IllegalArgumentException("expected a JSON object");
            o = root.getAsJsonObject();
        } catch (RuntimeException e) {
            warn.accept("not a valid settings file, using the defaults: " + e.getMessage());
            return DEFAULTS;
        }
        Corner corner = DEFAULTS.corner;
        if (o.has("corner")) {
            try {
                corner = Corner.valueOf(o.get("corner").getAsString().toUpperCase(java.util.Locale.ROOT));
            } catch (RuntimeException e) {
                warn.accept("corner must be TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT or BOTTOM_RIGHT, using " + corner);
            }
        }
        boolean enabled = DEFAULTS.enabled;
        if (o.has("enabled")) {
            JsonElement e = o.get("enabled");
            if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) enabled = e.getAsBoolean();
            else warn.accept("enabled must be true or false, using " + enabled);
        }
        return new MinimapSettings(enabled, corner,
                number(o, "size", DEFAULTS.size, 48, 256, warn),
                number(o, "zoom", DEFAULTS.zoom, 0, 1024, warn),
                number(o, "opacity", DEFAULTS.opacity, 10, 100, warn));
    }

    public static MinimapSettings load(Path file, Consumer<String> warn) {
        try {
            if (!Files.exists(file)) return DEFAULTS;
            return parse(Files.readString(file, StandardCharsets.UTF_8), warn);
        } catch (IOException e) {
            warn.accept("could not read " + file + ", using the defaults: " + e);
            return DEFAULTS;
        }
    }

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("corner", corner.name());
        o.addProperty("size", size);
        o.addProperty("zoom", zoom);
        o.addProperty("opacity", opacity);
        return new GsonBuilder().setPrettyPrinting().create().toJson(o);
    }

    public void save(Path file, Consumer<String> warn) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, toJson(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            warn.accept("could not save " + file + ": " + e);
        }
    }

    private static int number(JsonObject o, String key, int fallback, int min, int max, Consumer<String> warn) {
        JsonElement e = o.get(key);
        if (e == null) return fallback;
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            warn.accept(key + " must be a number, using " + fallback);
            return fallback;
        }
        double v = e.getAsDouble();
        if (!Double.isFinite(v)) {
            warn.accept(key + " must be a finite number, using " + fallback);
            return fallback;
        }
        int clamped = (int) Math.max(min, Math.min(max, Math.round(v)));
        if (clamped != v) warn.accept(key + " must be between " + min + " and " + max + ", using " + clamped);
        return clamped;
    }
}
