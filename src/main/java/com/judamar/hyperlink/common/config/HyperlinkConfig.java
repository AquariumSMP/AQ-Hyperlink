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

/** Client settings from {@code config/hyperlink.json}. Reading never throws: bad input means defaults and a warning. */
public record HyperlinkConfig(double arrivalRadius, int noticeSeconds) {
    public static final HyperlinkConfig DEFAULTS = new HyperlinkConfig(5.0, 10);

    private static final double MIN_RADIUS = 1;
    private static final double MAX_RADIUS = 64;
    private static final double MIN_SECONDS = 1;
    private static final double MAX_SECONDS = 60;

    public static HyperlinkConfig parse(String json, Consumer<String> warn) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            warn.accept("not valid JSON, using the defaults: " + e.getMessage());
            return DEFAULTS;
        }
        if (!root.isJsonObject()) {
            warn.accept("expected a JSON object, using the defaults");
            return DEFAULTS;
        }
        JsonObject o = root.getAsJsonObject();
        double radius = number(o, "arrivalRadius", DEFAULTS.arrivalRadius, MIN_RADIUS, MAX_RADIUS, warn);
        double seconds = number(o, "noticeSeconds", DEFAULTS.noticeSeconds, MIN_SECONDS, MAX_SECONDS, warn);
        return new HyperlinkConfig(radius, (int) Math.round(seconds));
    }

    /** Creates the file with the defaults when it is missing, so there is something to edit. */
    public static HyperlinkConfig load(Path file, Consumer<String> warn) {
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                JsonObject defaults = new JsonObject();
                defaults.addProperty("arrivalRadius", DEFAULTS.arrivalRadius);
                defaults.addProperty("noticeSeconds", DEFAULTS.noticeSeconds);
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(defaults), StandardCharsets.UTF_8);
                return DEFAULTS;
            }
            return parse(Files.readString(file, StandardCharsets.UTF_8), warn);
        } catch (IOException e) {
            warn.accept("could not use " + file + ", using the defaults: " + e);
            return DEFAULTS;
        }
    }

    private static double number(JsonObject o, String key, double fallback, double min, double max, Consumer<String> warn) {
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
        if (v < min || v > max) {
            double clamped = Math.max(min, Math.min(max, v));
            warn.accept(key + " must be between " + min + " and " + max + ", using " + clamped);
            return clamped;
        }
        return v;
    }
}
