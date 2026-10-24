package com.judamar.hyperlink.common.edit;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Every rule for creating and editing routes. Each call loads one route, builds the changed copy
 * (the {@link Route} constructor does most validation), then saves it atomically; any failure leaves
 * memory and disk as they were. Server thread only, like {@link RouteStore}.
 */
public final class RouteService {
    private final RouteStore store;
    private final Clock clock;

    public RouteService(RouteStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public Route startDraft(UUID author, String name, Dimension dim) throws IOException {
        if (store.draftOf(author).isPresent()) throw new InvalidRouteException(Errors.DRAFT_OPEN);
        String clean = Route.normalizeName(name);
        if (store.findByName(clean).isPresent()) throw new InvalidRouteException(Errors.NAME_TAKEN);
        var now = clock.instant();
        Route draft = new Route(UUID.randomUUID(), clean, author, Route.Status.DRAFT, 1, now, now,
                List.of(new Segment(dim, List.of())));
        store.save(draft);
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
        store.save(closed);
        return closed;
    }

    public Route cancelDraft(UUID author) throws IOException {
        Route draft = draftOf(author);
        store.delete(draft.id());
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

    /** Drafts keep their version: it counts changes since publication. */
    private Route saveDraft(Route draft, List<Segment> segments) throws IOException {
        Route next = new Route(draft.id(), draft.name(), draft.authorUuid(), draft.status(), draft.version(),
                draft.createdAt(), clock.instant(), segments);
        store.save(next);
        return next;
    }
}
