package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class RouteServiceDraftTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final Dimension OW = Dimension.OVERWORLD;
    static final Dimension NE = Dimension.NETHER;

    @TempDir Path tmp;
    Path dir;
    RouteStore store;
    RouteService svc;

    @BeforeEach
    void setUp() {
        dir = tmp.resolve("routes");
        store = new RouteStore(dir);
        svc = new RouteService(store, Clock.fixed(T0, ZoneOffset.UTC));
    }

    static String key(Executable e) {
        return assertThrows(InvalidRouteException.class, e).key();
    }

    /** Fills the draft of A with {@code n} points in its current (overworld) segment. */
    private void points(int n) throws IOException {
        for (int i = 0; i < n; i++) svc.addPoint(A, OW, p(i, 64, 0));
    }

    @Test
    void startDraft_createsDraftWithOneEmptySegmentInCurrentDimension() throws IOException {
        Route d = svc.startDraft(A, "Vacasetas-Storage", OW);
        assertEquals(Route.Status.DRAFT, d.status());
        assertEquals(1, d.version());
        assertEquals(A, d.authorUuid());
        assertEquals(List.of(new Segment(OW, List.of())), d.segments());
        assertEquals(d, store.draftOf(A).orElseThrow());
    }

    @Test
    void startDraft_rejectsSecondDraftOfSameAuthor() throws IOException {
        svc.startDraft(A, "Uno", OW);
        assertEquals(Errors.DRAFT_OPEN, key(() -> svc.startDraft(A, "Dos", OW)));
        assertEquals("Uno", store.draftOf(A).orElseThrow().name());
        svc.startDraft(B, "Dos", OW);
    }

    @Test
    void startDraft_rejectsBadNames() throws IOException {
        assertEquals(Errors.NAME_EMPTY, key(() -> svc.startDraft(A, "  ", OW)));
        assertEquals(Errors.NAME_TOO_LONG, key(() -> svc.startDraft(A, "x".repeat(65), OW)));
        svc.startDraft(A, "x".repeat(64), OW);
        svc.cancelDraft(A);

        store.save(vacasetasStorage());
        assertEquals(Errors.NAME_TAKEN, key(() -> svc.startDraft(A, " vacasetas-storage ", OW)));
        assertTrue(store.draftOf(A).isEmpty());

        svc.startDraft(B, "Borrador de B", OW);
        assertEquals(Errors.NAME_TAKEN, key(() -> svc.startDraft(A, "BORRADOR DE B", OW)));
    }

    @Test
    void addPoint_appendsToCurrentSegment() throws IOException {
        svc.startDraft(A, "R", OW);
        svc.addPoint(A, OW, p(1, 64, 2));
        Route d = svc.addPoint(A, OW, p(3, 64, 4));
        assertEquals(List.of(p(1, 64, 2), p(3, 64, 4)), d.segments().get(0).points());
        assertEquals(d, store.draftOf(A).orElseThrow());
    }

    @Test
    void addPoint_wrongDimension() throws IOException {
        svc.startDraft(A, "R", OW);
        Route before = svc.addPoint(A, OW, p(1, 64, 2));
        assertEquals(Errors.POINT_WRONG_DIMENSION, key(() -> svc.addPoint(A, NE, p(1, 64, 2))));
        assertEquals(before, store.draftOf(A).orElseThrow());
    }

    @Test
    void addPoint_withoutDraft() throws IOException {
        assertEquals(Errors.NO_DRAFT, key(() -> svc.addPoint(A, OW, p(1, 64, 2))));
        svc.startDraft(B, "R", OW);
        assertEquals(Errors.NO_DRAFT, key(() -> svc.addPoint(A, OW, p(1, 64, 2))));
        assertTrue(store.draftOf(B).orElseThrow().segments().get(0).points().isEmpty());
    }

    @Test
    void addPoint_duplicateOfLastPoint() throws IOException {
        svc.startDraft(A, "R", OW);
        svc.addPoint(A, OW, p(1, 64, 2));
        assertEquals(Errors.POINT_DUPLICATE, key(() -> svc.addPoint(A, OW, p(1, 64, 2))));
        svc.addPoint(A, OW, p(5, 64, 2));
        svc.addPoint(A, OW, p(1, 64, 2)); // equal to the first point, not to the last: accepted
        svc.addPoint(A, OW, p(7, 64, 2));
        svc.closeSegment(A, NE);
        svc.addPoint(A, NE, p(7, 64, 2)); // same coordinates in the next segment: accepted
    }

    @Test
    void addPoint_outOfRange() throws IOException {
        svc.startDraft(A, "R", OW);
        assertEquals(Errors.POINT_OUT_OF_RANGE, key(() -> svc.addPoint(A, OW, p(0, 320, 0))));
        assertEquals(Errors.POINT_OUT_OF_RANGE, key(() -> svc.addPoint(A, OW, p(0, -65, 0))));
        assertTrue(store.draftOf(A).orElseThrow().segments().get(0).points().isEmpty());
    }

    @Test
    void addPoint_overMaxPoints() throws IOException {
        store.save(new Route(UUID.randomUUID(), "Big", A, Route.Status.DRAFT, 1, T0, T0,
                List.of(segOf(OW, Route.MAX_POINTS))));
        assertEquals(Errors.TOO_MANY_POINTS, key(() -> svc.addPoint(A, OW, p(-1, 64, 0))));
        assertEquals(Route.MAX_POINTS, store.draftOf(A).orElseThrow().segments().get(0).points().size());
    }

    @Test
    void closeSegment_opensNextSegmentInPlayerDimension() throws IOException {
        svc.startDraft(A, "R", OW);
        points(2);
        Route d = svc.closeSegment(A, NE);
        assertEquals(2, d.segments().size());
        assertEquals(2, d.segments().get(0).points().size());
        assertEquals(new Segment(NE, List.of()), d.segments().get(1));
        assertEquals(d, store.draftOf(A).orElseThrow());
    }

    @Test
    void closeSegment_rejectsTooFewPointsAndSameDimension() throws IOException {
        svc.startDraft(A, "R", OW);
        points(1);
        assertEquals(Errors.SEGMENT_TOO_SHORT, key(() -> svc.closeSegment(A, NE)));
        svc.addPoint(A, OW, p(9, 64, 9));
        assertEquals(Errors.SEGMENT_SAME_DIMENSION, key(() -> svc.closeSegment(A, OW)));
        assertEquals(1, store.draftOf(A).orElseThrow().segments().size());
    }

    @Test
    void undo_removesLastPoint() throws IOException {
        svc.startDraft(A, "R", OW);
        points(4);
        Route d = svc.undo(A);
        assertEquals(3, d.segments().get(0).points().size());
        assertEquals(p(2, 64, 0), d.segments().get(0).points().get(2));
        assertEquals(d, store.draftOf(A).orElseThrow());
    }

    @Test
    void undo_nothingToUndo() throws IOException {
        svc.startDraft(A, "R", OW);
        assertEquals(Errors.NOTHING_TO_UNDO, key(() -> svc.undo(A)));
        assertEquals(Errors.NO_DRAFT, key(() -> svc.undo(B)));
    }

    @Test
    void undo_singlePointLeavesEmptySegment() throws IOException {
        svc.startDraft(A, "R", OW);
        points(1);
        Route d = svc.undo(A);
        assertEquals(List.of(new Segment(OW, List.of())), d.segments());
        assertTrue(store.draftOf(A).isPresent());
    }

    @Test
    void undo_onEmptyTrailingSegmentRemovesIt() throws IOException {
        svc.startDraft(A, "R", OW);
        points(2);
        svc.closeSegment(A, NE);
        Route d = svc.undo(A);
        assertEquals(1, d.segments().size());
        assertEquals(2, d.segments().get(0).points().size());
    }

    private void threeSegments() throws IOException {
        svc.startDraft(A, "Vacasetas-Storage", OW);
        points(2);
        svc.closeSegment(A, NE);
        svc.addPoint(A, NE, p(1, 70, 1));
        svc.addPoint(A, NE, p(2, 70, 2));
        svc.closeSegment(A, Dimension.END);
        svc.addPoint(A, Dimension.END, p(0, 70, 0));
        svc.addPoint(A, Dimension.END, p(5, 70, 5));
    }

    @Test
    void finish_closesAndPublishes() throws IOException {
        threeSegments();
        UUID id = store.draftOf(A).orElseThrow().id();
        Route r = svc.finish(A);
        assertEquals(Route.Status.CLOSED, r.status());
        assertEquals(1, r.version());
        assertEquals(3, r.segments().size());
        assertEquals(id, r.id());
        assertTrue(store.draftOf(A).isEmpty());
        assertEquals(r, store.get(id).orElseThrow());
    }

    @Test
    void finish_rejectsTrailingEmptySegmentAndKeepsDraft() throws IOException {
        svc.startDraft(A, "R", OW);
        points(2);
        svc.closeSegment(A, NE);
        assertEquals(Errors.SEGMENT_TOO_SHORT, key(() -> svc.finish(A)));
        assertEquals(Route.Status.DRAFT, store.draftOf(A).orElseThrow().status());
    }

    @Test
    void finish_rejectsDraftWithoutValidSegment() throws IOException {
        svc.startDraft(A, "R", OW);
        points(1);
        assertEquals(Errors.SEGMENT_TOO_SHORT, key(() -> svc.finish(A)));
        assertEquals(Route.Status.DRAFT, store.draftOf(A).orElseThrow().status());
        assertEquals(Errors.NO_DRAFT, key(() -> svc.finish(B)));
    }

    @Test
    void draft_survivesRestart() throws IOException {
        svc.startDraft(A, "R", OW);
        points(5);
        RouteStore again = new RouteStore(dir);
        assertEquals(1, again.load().loaded());
        RouteService svc2 = new RouteService(again, Clock.fixed(T0, ZoneOffset.UTC));
        assertEquals(5, again.draftOf(A).orElseThrow().segments().get(0).points().size());
        assertEquals(6, svc2.addPoint(A, OW, p(99, 64, 0)).segments().get(0).points().size());
    }

    @Test
    void draft_corruptNeighbourFileDoesNotLoseIt() throws IOException {
        svc.startDraft(A, "R", OW);
        points(2);
        Files.writeString(dir.resolve("garbage.json"), "{ not json");
        RouteStore again = new RouteStore(dir);
        RouteStore.LoadResult res = again.load();
        assertEquals(1, res.loaded());
        assertEquals(1, res.errors().size());
        assertEquals(2, again.draftOf(A).orElseThrow().segments().get(0).points().size());
    }

    @Test
    void cancelDraft_removesDraftAndFile() throws IOException {
        Route d = svc.startDraft(A, "R", OW);
        assertEquals(d, svc.cancelDraft(A));
        assertTrue(store.draftOf(A).isEmpty());
        assertFalse(Files.exists(dir.resolve(d.id() + ".json")));
        assertEquals(Errors.NO_DRAFT, key(() -> svc.cancelDraft(A)));
    }

    @Test
    void writeFailure_onNewDraftLeavesNothing() throws IOException {
        Path asFile = tmp.resolve("not-a-dir");
        Files.writeString(asFile, "x");
        RouteStore broken = new RouteStore(asFile);
        RouteService s = new RouteService(broken, Clock.fixed(T0, ZoneOffset.UTC));
        assertThrows(IOException.class, () -> s.startDraft(A, "R", OW));
        assertTrue(broken.all().isEmpty());
    }

    @Test
    void writeFailure_keepsPreviousDraftInMemory() throws IOException {
        svc.startDraft(A, "R", OW);
        points(2);
        Route before = store.draftOf(A).orElseThrow();
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) Files.delete(f);
        }
        Files.delete(dir);
        Files.writeString(dir, "now a file");
        assertThrows(IOException.class, () -> svc.addPoint(A, OW, p(50, 64, 0)));
        assertEquals(before, store.draftOf(A).orElseThrow());
    }
}
