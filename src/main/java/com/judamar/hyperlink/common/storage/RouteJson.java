package com.judamar.hyperlink.common.storage;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Reads and writes the versioned route file used for storage and for import/export. */
public final class RouteJson {
    private RouteJson() {}

    public static final int SCHEMA_VERSION = 1;

    public static String toJson(Route route) {
        JsonObject r = new JsonObject();
        r.addProperty("id", route.id().toString());
        r.addProperty("name", route.name());
        r.addProperty("authorUuid", route.authorUuid().toString());
        r.addProperty("status", route.status().name().toLowerCase(Locale.ROOT));
        r.addProperty("version", route.version());
        r.addProperty("createdAt", route.createdAt().toString());
        r.addProperty("updatedAt", route.updatedAt().toString());
        JsonArray segments = new JsonArray();
        for (Segment s : route.segments()) {
            JsonObject so = new JsonObject();
            so.addProperty("dimension", s.dimension().id());
            JsonArray points = new JsonArray();
            for (Point p : s.points()) {
                JsonArray pa = new JsonArray();
                pa.add(p.x());
                pa.add(p.y());
                pa.add(p.z());
                points.add(pa);
            }
            so.add("points", points);
            segments.add(so);
        }
        r.add("segments", segments);
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);
        root.add("route", r);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** @throws InvalidRouteException (never anything else) with an {@link Errors} key. */
    public static Route fromJson(String json) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json.startsWith("﻿") ? json.substring(1) : json);
        } catch (JsonParseException e) {
            throw new InvalidRouteException(Errors.JSON_MALFORMED);
        }
        JsonObject root = asObject(parsed);

        long schema = integral(required(root, "schemaVersion"), Errors.JSON_MALFORMED, Errors.JSON_MALFORMED);
        if (schema < 1) throw new InvalidRouteException(Errors.JSON_MALFORMED);
        if (schema > SCHEMA_VERSION) throw new InvalidRouteException(Errors.SCHEMA_NEWER);

        JsonObject r = asObject(required(root, "route"));
        String name = asString(required(r, "name"));
        List<Segment> segments = readSegments(asArray(required(r, "segments")));

        int version = 1;
        if (r.has("version")) {
            long v = integral(r.get("version"), Errors.VERSION_INVALID, Errors.VERSION_INVALID);
            if (v > Integer.MAX_VALUE) throw new InvalidRouteException(Errors.VERSION_INVALID);
            version = (int) v;
        }
        UUID id = r.has("id") ? uuid(r.get("id")) : UUID.randomUUID();
        UUID author = r.has("authorUuid") ? uuid(r.get("authorUuid")) : Route.NO_AUTHOR;
        Route.Status status = r.has("status") ? status(r.get("status")) : Route.Status.CLOSED;
        Instant now = Instant.now();
        Instant created = r.has("createdAt") ? instant(r.get("createdAt")) : now;
        Instant updated = r.has("updatedAt") ? instant(r.get("updatedAt")) : now;
        return new Route(id, name, author, status, version, created, updated, segments);
    }

    private static List<Segment> readSegments(JsonArray array) {
        List<Segment> segments = new ArrayList<>();
        for (JsonElement e : array) {
            JsonObject so = asObject(e);
            String dim = asString(required(so, "dimension"));
            Dimension dimension = Dimension.fromId(dim)
                    .orElseThrow(() -> new InvalidRouteException(Errors.DIMENSION_UNKNOWN));
            List<Point> points = new ArrayList<>();
            for (JsonElement pe : asArray(required(so, "points"))) points.add(readPoint(pe));
            segments.add(new Segment(dimension, points));
        }
        return segments;
    }

    private static Point readPoint(JsonElement e) {
        if (!e.isJsonArray() || e.getAsJsonArray().size() != 3) {
            throw new InvalidRouteException(Errors.POINT_MALFORMED);
        }
        JsonArray a = e.getAsJsonArray();
        long[] c = new long[3];
        for (int i = 0; i < 3; i++) c[i] = integral(a.get(i), Errors.POINT_MALFORMED, Errors.POINT_OUT_OF_RANGE);
        for (long v : c) if (v < Integer.MIN_VALUE || v > Integer.MAX_VALUE) {
            throw new InvalidRouteException(Errors.POINT_OUT_OF_RANGE);
        }
        return new Point((int) c[0], (int) c[1], (int) c[2]);
    }

    /**
     * Exact integer value of a JSON number. Never uses getAsInt()/getAsLong(), which wrap silently
     * (4294967396 would read as 100).
     *
     * @param notIntegral key thrown for non-numbers and non-integral numbers
     * @param tooBig key thrown when the value does not fit a long
     */
    private static long integral(JsonElement e, String notIntegral, String tooBig) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new InvalidRouteException(notIntegral);
        BigDecimal d;
        try {
            d = new BigDecimal(e.getAsString());
        } catch (NumberFormatException ex) {
            throw new InvalidRouteException(notIntegral);
        }
        // Check magnitude before converting: 1e999999999 would otherwise allocate a gigantic BigInteger.
        if (d.signum() != 0 && (long) d.precision() - d.scale() > 19) throw new InvalidRouteException(tooBig);
        try {
            return d.longValueExact();
        } catch (ArithmeticException ex) {
            throw new InvalidRouteException(d.stripTrailingZeros().scale() > 0 ? notIntegral : tooBig);
        }
    }

    private static JsonElement required(JsonObject o, String field) {
        JsonElement e = o.get(field);
        if (e == null || e.isJsonNull()) throw new InvalidRouteException(Errors.JSON_MISSING_FIELD);
        return e;
    }

    private static JsonObject asObject(JsonElement e) {
        if (!e.isJsonObject()) throw new InvalidRouteException(Errors.JSON_MALFORMED);
        return e.getAsJsonObject();
    }

    private static JsonArray asArray(JsonElement e) {
        if (!e.isJsonArray()) throw new InvalidRouteException(Errors.JSON_MALFORMED);
        return e.getAsJsonArray();
    }

    private static String asString(JsonElement e) {
        if (!e.isJsonPrimitive() || !((JsonPrimitive) e).isString()) throw new InvalidRouteException(Errors.JSON_MALFORMED);
        return e.getAsString();
    }

    private static UUID uuid(JsonElement e) {
        try {
            return UUID.fromString(asString(e));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRouteException(Errors.JSON_MALFORMED);
        }
    }

    private static Route.Status status(JsonElement e) {
        return switch (asString(e)) {
            case "draft" -> Route.Status.DRAFT;
            case "closed" -> Route.Status.CLOSED;
            default -> throw new InvalidRouteException(Errors.JSON_MALFORMED);
        };
    }

    private static Instant instant(JsonElement e) {
        try {
            return Instant.parse(asString(e));
        } catch (DateTimeParseException ex) {
            throw new InvalidRouteException(Errors.JSON_MALFORMED);
        }
    }
}
