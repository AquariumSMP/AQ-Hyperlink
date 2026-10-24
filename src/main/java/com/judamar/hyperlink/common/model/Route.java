package com.judamar.hyperlink.common.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record Route(
        UUID id,
        String name,
        UUID authorUuid,
        Status status,
        int version,
        Instant createdAt,
        Instant updatedAt,
        List<Segment> segments) {

    public enum Status { DRAFT, CLOSED }

    public static final int MAX_NAME = 64;
    public static final int MAX_POINTS = 10_000;
    public static final int MIN_POINTS_PER_CLOSED_SEGMENT = 2;
    public static final UUID NO_AUTHOR = new UUID(0, 0);

    public Route {
        Objects.requireNonNull(id);
        Objects.requireNonNull(authorUuid);
        Objects.requireNonNull(status);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(updatedAt);
        name = normalizeName(name);
        if (version < 1) throw new InvalidRouteException(Errors.VERSION_INVALID);
        segments = List.copyOf(segments);

        if (status == Status.CLOSED && segments.isEmpty()) throw new InvalidRouteException(Errors.ROUTE_EMPTY);
        int total = 0;
        for (int i = 0; i < segments.size(); i++) {
            Segment s = segments.get(i);
            if (i > 0 && s.dimension() == segments.get(i - 1).dimension()) {
                throw new InvalidRouteException(Errors.SEGMENT_SAME_DIMENSION);
            }
            if (status == Status.CLOSED && s.points().size() < MIN_POINTS_PER_CLOSED_SEGMENT) {
                throw new InvalidRouteException(Errors.SEGMENT_TOO_SHORT);
            }
            total += s.points().size();
        }
        if (total > MAX_POINTS) throw new InvalidRouteException(Errors.TOO_MANY_POINTS);
    }

    /** Trims and validates a route name. */
    public static String normalizeName(String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty()) throw new InvalidRouteException(Errors.NAME_EMPTY);
        if (name.length() > MAX_NAME) throw new InvalidRouteException(Errors.NAME_TOO_LONG);
        return name;
    }
}
