package com.judamar.hyperlink.common.edit;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import com.judamar.hyperlink.common.storage.AtomicFile;
import com.judamar.hyperlink.common.storage.RouteJson;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Every rule for creating and editing routes. Each call loads one route, builds the changed copy
 * (the {@link Route} constructor does most validation), then saves it atomically; any failure leaves
 * memory and disk as they were. Server thread only, like {@link RouteStore}.
 */
public final class RouteService {
    /** Import files above this are refused unread (a 10,000-point route is well under 1 MiB). */
    public static final long MAX_IMPORT_BYTES = 8L * 1024 * 1024;

    private final RouteStore store;
    private final Clock clock;
    private final RouteListener listener;

    public RouteService(RouteStore store, Clock clock) {
        this(store, clock, RouteListener.NONE);
    }

    public RouteService(RouteStore store, Clock clock, RouteListener listener) {
        this.store = store;
        this.clock = clock;
        this.listener = listener;
    }

    private void persist(Route route) throws IOException {
        store.save(route);
        listener.saved(route);
    }

    private void remove(Route route) throws IOException {
        store.delete(route.id());
        listener.deleted(route);
    }

    public Route startDraft(UUID author, String name, Dimension dim) throws IOException {
        if (store.draftOf(author).isPresent()) throw new InvalidRouteException(Errors.DRAFT_OPEN);
        String clean = Route.normalizeName(name);
        if (store.findByName(clean).isPresent()) throw new InvalidRouteException(Errors.NAME_TAKEN);
        var now = clock.instant();
        Route draft = new Route(UUID.randomUUID(), clean, author, Route.Status.DRAFT, 1, now, now,
                List.of(new Segment(dim, List.of())));
        persist(draft);
        return draft;
    }

    public Route addPoint(UUID author, Dimension dim, Point p) throws IOException {
        Route draft = draftOf(author);
        Segment current = last(draft);
        if (current.dimension() != dim) throw new InvalidRouteException(Errors.POINT_WRONG_DIMENSION);
        if (!current.points().isEmpty() && current.points().get(current.points().size() - 1).equals(p)) {
            throw new InvalidRouteException(Errors.POINT_DUPLICATE);
        }
        List<Point> points = new ArrayList<>(current.points());
        points.add(p);
        return saveDraft(draft, replaceLast(draft, new Segment(dim, points)));
    }

    /** Closes the current segment and opens the next one in {@code dim} (RN-002: it must differ). */
    public Route closeSegment(UUID author, Dimension dim) throws IOException {
        Route draft = draftOf(author);
        Segment current = last(draft);
        if (current.points().size() < Route.MIN_POINTS_PER_CLOSED_SEGMENT) {
            throw new InvalidRouteException(Errors.SEGMENT_TOO_SHORT);
        }
        List<Segment> segments = new ArrayList<>(draft.segments());
        segments.add(new Segment(dim, List.of()));
        return saveDraft(draft, segments);
    }

    /** Removes the last point, or the empty trailing segment when that is the last thing done. */
    public Route undo(UUID author) throws IOException {
        Route draft = draftOf(author);
        Segment current = last(draft);
        if (current.points().isEmpty()) {
            if (draft.segments().size() == 1) throw new InvalidRouteException(Errors.NOTHING_TO_UNDO);
            return saveDraft(draft, draft.segments().subList(0, draft.segments().size() - 1));
        }
        List<Point> points = new ArrayList<>(current.points());
        points.remove(points.size() - 1);
        return saveDraft(draft, replaceLast(draft, new Segment(current.dimension(), points)));
    }

    /** Publishes the draft; the {@link Route} constructor rejects short or missing segments. */
    public Route finish(UUID author) throws IOException {
        Route draft = draftOf(author);
        Route closed = new Route(draft.id(), draft.name(), draft.authorUuid(), Route.Status.CLOSED,
                draft.version(), draft.createdAt(), clock.instant(), draft.segments());
        persist(closed);
        return closed;
    }

    public Route cancelDraft(UUID author) throws IOException {
        Route draft = draftOf(author);
        remove(draft);
        return draft;
    }

    private Route draftOf(UUID author) {
        return store.draftOf(author).orElseThrow(() -> new InvalidRouteException(Errors.NO_DRAFT));
    }

    /** A draft always has at least one segment: {@link #startDraft} creates it and edits keep it. */
    private static Segment last(Route draft) {
        return draft.segments().get(draft.segments().size() - 1);
    }

    private static List<Segment> replaceLast(Route draft, Segment segment) {
        List<Segment> segments = new ArrayList<>(draft.segments());
        segments.set(segments.size() - 1, segment);
        return segments;
    }

    // ---- editing existing routes: indexes are 1-based, as the player sees them ----

    /**
     * Replaces a point. {@code from} is the player's dimension when the new position is "here" and must
     * match the segment; empty when the coordinates were typed.
     */
    public Route replacePoint(UUID viewer, String route, int segment, int index, Point p, Optional<Dimension> from)
            throws IOException {
        Route r = find(viewer, route);
        Segment seg = segmentAt(r, segment);
        checkIndex(index, seg.points().size(), Errors.POINT_INDEX_INVALID);
        from.ifPresent(d -> requireDimension(seg, d));
        List<Point> points = new ArrayList<>(seg.points());
        points.set(index - 1, p);
        return saveEdited(r, r.name(), replaceAt(r, segment, new Segment(seg.dimension(), points)));
    }

    public Route deletePoint(UUID viewer, String route, int segment, int index) throws IOException {
        Route r = find(viewer, route);
        Segment seg = segmentAt(r, segment);
        checkIndex(index, seg.points().size(), Errors.POINT_INDEX_INVALID);
        List<Point> points = new ArrayList<>(seg.points());
        points.remove(index - 1);
        return saveEdited(r, r.name(), replaceAt(r, segment, new Segment(seg.dimension(), points)));
    }

    /** Inserts so the new point ends up at position {@code index} (1..size+1). */
    public Route insertPoint(UUID viewer, String route, int segment, int index, Dimension from, Point p)
            throws IOException {
        Route r = find(viewer, route);
        Segment seg = segmentAt(r, segment);
        checkIndex(index, seg.points().size() + 1, Errors.POINT_INDEX_INVALID);
        requireDimension(seg, from);
        List<Point> points = new ArrayList<>(seg.points());
        points.add(index - 1, p);
        return saveEdited(r, r.name(), replaceAt(r, segment, new Segment(seg.dimension(), points)));
    }

    public Route deleteSegment(UUID viewer, String route, int segment) throws IOException {
        Route r = find(viewer, route);
        segmentAt(r, segment);
        // The Route constructor only requires a segment for CLOSED routes; a draft must keep its current one.
        if (r.segments().size() == 1) throw new InvalidRouteException(Errors.ROUTE_EMPTY);
        List<Segment> segments = new ArrayList<>(r.segments());
        segments.remove(segment - 1);
        return saveEdited(r, r.name(), segments);
    }

    public Route rename(UUID viewer, String route, String newName) throws IOException {
        Route r = find(viewer, route);
        return saveEdited(r, newName, r.segments());
    }

    public Route delete(UUID viewer, String route) throws IOException {
        Route r = find(viewer, route);
        remove(r);
        return r;
    }

    // ---- export / import (RF-029, RF-030) ----

    /** Writes the route to {@code <exportDir>/<slug>.json}, replacing a previous export of the same name. */
    public Path exportRoute(UUID viewer, String route, Path exportDir) throws IOException {
        Route r = find(viewer, route);
        String slug = r.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        Path target = exportDir.resolve((slug.isEmpty() ? "route" : slug) + ".json");
        AtomicFile.write(target, RouteJson.toJson(r));
        return target;
    }

    /**
     * Creates a new closed route from {@code importDir/fileName}. Nothing in the file but name and segments is
     * trusted: the id is fresh (a file can never overwrite a route), the importer is the author, version is 1.
     */
    public Route importRoute(UUID author, Path importDir, String fileName, Optional<String> newName) throws IOException {
        Path file = importFile(importDir, fileName);
        if (Files.size(file) > MAX_IMPORT_BYTES) throw new InvalidRouteException(Errors.FILE_TOO_BIG);
        Route parsed;
        try {
            parsed = RouteJson.fromJson(Files.readString(file, StandardCharsets.UTF_8));
        } catch (CharacterCodingException e) {
            throw new InvalidRouteException(Errors.JSON_MALFORMED);
        }
        var now = clock.instant();
        Route imported = new Route(UUID.randomUUID(), newName.orElse(parsed.name()), author, Route.Status.CLOSED, 1,
                now, now, parsed.segments());
        persist(imported);
        return imported;
    }

    /** A bare {@code *.json} name inside {@code importDir}: no separators, no NUL, no traversal. */
    private static Path importFile(Path importDir, String fileName) {
        boolean bare = fileName.length() > ".json".length() && fileName.endsWith(".json")
                && fileName.indexOf('/') < 0 && fileName.indexOf('\\') < 0 && fileName.indexOf('\0') < 0;
        if (!bare) throw new InvalidRouteException(Errors.FILE_NAME_INVALID);
        Path file;
        try {
            file = importDir.resolve(fileName).normalize();
        } catch (InvalidPathException e) {
            throw new InvalidRouteException(Errors.FILE_NAME_INVALID);
        }
        if (!file.startsWith(importDir.normalize())) throw new InvalidRouteException(Errors.FILE_NAME_INVALID);
        if (!Files.isRegularFile(file)) throw new InvalidRouteException(Errors.FILE_NOT_FOUND);
        return file;
    }

    /** A closed route by name, for activation: drafts are never activatable (RN-003). */
    public Route closedByName(String name) {
        return store.findByName(name)
                .filter(r -> r.status() == Route.Status.CLOSED)
                .orElseThrow(() -> new InvalidRouteException(Errors.ROUTE_NOT_FOUND));
    }

    /** What {@code viewer} can see: every closed route and their own draft (RN-003). */
    public List<Route> visibleRoutes(UUID viewer) {
        return store.all().stream()
                .filter(r -> r.status() == Route.Status.CLOSED || r.authorUuid().equals(viewer))
                .toList();
    }

    /** Closed routes are visible to every player; a draft only to its author (RN-003). */
    private Route find(UUID viewer, String name) {
        return store.findByName(name)
                .filter(r -> r.status() == Route.Status.CLOSED || r.authorUuid().equals(viewer))
                .orElseThrow(() -> new InvalidRouteException(Errors.ROUTE_NOT_FOUND));
    }

    private static Segment segmentAt(Route r, int segment) {
        checkIndex(segment, r.segments().size(), Errors.SEGMENT_INDEX_INVALID);
        return r.segments().get(segment - 1);
    }

    private static void checkIndex(int index, int max, String errorKey) {
        if (index < 1 || index > max) throw new InvalidRouteException(errorKey, 1, max);
    }

    private static void requireDimension(Segment segment, Dimension dim) {
        if (segment.dimension() != dim) throw new InvalidRouteException(Errors.POINT_WRONG_DIMENSION);
    }

    private static List<Segment> replaceAt(Route r, int segment, Segment replacement) {
        List<Segment> segments = new ArrayList<>(r.segments());
        segments.set(segment - 1, replacement);
        return segments;
    }

    private Route saveDraft(Route draft, List<Segment> segments) throws IOException {
        return saveEdited(draft, draft.name(), segments);
    }

    /**
     * Saves the changed copy. A CLOSED route gains one version per change (RN-004); a draft keeps its
     * version, which counts changes since publication.
     */
    private Route saveEdited(Route r, String name, List<Segment> segments) throws IOException {
        int version = r.status() == Route.Status.CLOSED ? r.version() + 1 : r.version();
        Route next = new Route(r.id(), name, r.authorUuid(), r.status(), version, r.createdAt(), clock.instant(),
                segments);
        persist(next);
        return next;
    }
}
