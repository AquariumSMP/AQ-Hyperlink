package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class RouteServiceEditTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final Dimension OW = Dimension.OVERWORLD;
    static final Dimension NE = Dimension.NETHER;
    static final Instant LATER = T0.plus(Duration.ofHours(1));
    static final String VAC = "Vacasetas-Storage";

    @TempDir Path tmp;
    Path dir;
    RouteStore store;
    RouteService svc;
    UUID vacId;

    @BeforeEach
    void setUp() throws IOException {
        dir = tmp.resolve("routes");
        store = new RouteStore(dir);
        svc = new RouteService(store, Clock.fixed(LATER, ZoneOffset.UTC));
        store.save(vacasetasStorage());
        vacId = vacasetasStorage().id();
    }

    static InvalidRouteException ex(Executable e) {
        return assertThrows(InvalidRouteException.class, e);
    }

    static String key(Executable e) {
        return ex(e).key();
    }

    private Route vac() {
        return store.get(vacId).orElseThrow();
    }

    /** Closed route "Cuatro": 4 points in the overworld, then 2 in the nether. */
    private Route cuatro() throws IOException {
        Route r = route("Cuatro", Route.Status.CLOSED, segOf(OW, 4), segOf(NE, 2));
        store.save(r);
        return r;
    }

    @Test
    void replacePoint_here_updatesCoordinatesAndBumpsVersion() throws IOException {
        Route r = svc.replacePoint(A, VAC, 1, 2, p(500, 70, 600), Optional.of(OW));
        assertEquals(List.of(p(100, 64, 200), p(500, 70, 600)), r.segments().get(0).points());
        assertEquals(vacasetasStorage().segments().get(1), r.segments().get(1));
        assertEquals(4, r.version());
        assertEquals(LATER, r.updatedAt());
        assertEquals(r, vac());
        RouteStore again = new RouteStore(dir);
        again.load();
        assertEquals(r, again.get(vacId).orElseThrow());
    }

    @Test
    void replacePoint_wrongDimensionIsRejected_typedCoordinatesAreNot() throws IOException {
        assertEquals(Errors.POINT_WRONG_DIMENSION,
                key(() -> svc.replacePoint(A, VAC, 1, 2, p(1, 64, 1), Optional.of(NE))));
        assertEquals(vacasetasStorage(), vac());
        assertEquals(4, svc.replacePoint(A, VAC, 1, 2, p(1, 64, 1), Optional.empty()).version());
    }

    private void assertSegmentRange(Executable e) {
        InvalidRouteException x = ex(e);
        assertEquals(Errors.SEGMENT_INDEX_INVALID, x.key());
        assertArrayEquals(new Object[] {1, 3}, x.args());
        assertEquals(vacasetasStorage(), vac());
    }

    private void assertPointRange(Executable e, int max) {
        InvalidRouteException x = ex(e);
        assertEquals(Errors.POINT_INDEX_INVALID, x.key());
        assertArrayEquals(new Object[] {1, max}, x.args());
        assertEquals(vacasetasStorage(), vac());
    }

    @Test
    void segmentIndexOutOfRange_isRejectedWithRange() {
        for (int bad : new int[] {0, -1, 4, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertSegmentRange(() -> svc.replacePoint(A, VAC, bad, 1, p(1, 64, 1), Optional.empty()));
            assertSegmentRange(() -> svc.deletePoint(A, VAC, bad, 1));
            assertSegmentRange(() -> svc.insertPoint(A, VAC, bad, 1, OW, p(1, 64, 1)));
            assertSegmentRange(() -> svc.deleteSegment(A, VAC, bad));
        }
    }

    @Test
    void pointIndexOutOfRange_isRejectedWithRange() {
        for (int bad : new int[] {0, -1, 3, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertPointRange(() -> svc.replacePoint(A, VAC, 1, bad, p(1, 64, 1), Optional.empty()), 2);
            assertPointRange(() -> svc.deletePoint(A, VAC, 1, bad), 2);
        }
        for (int bad : new int[] {0, -1, 4, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertPointRange(() -> svc.insertPoint(A, VAC, 1, bad, OW, p(1, 64, 1)), 3);
        }
    }

    @Test
    void pointIndexOnEmptySegment_reportsEmptyRange() throws IOException {
        svc.startDraft(A, "Borrador", OW);
        InvalidRouteException x = ex(() -> svc.deletePoint(A, "Borrador", 1, 1));
        assertEquals(Errors.POINT_INDEX_INVALID, x.key());
        assertArrayEquals(new Object[] {1, 0}, x.args());
        assertEquals(Errors.POINT_INDEX_INVALID,
                key(() -> svc.replacePoint(A, "Borrador", 1, 1, p(1, 64, 1), Optional.empty())));
        svc.insertPoint(A, "Borrador", 1, 1, OW, p(1, 64, 1)); // position 1 of an empty segment is valid
    }

    @Test
    void deletePoint_keepsRelativeOrderAndBumpsVersion() throws IOException {
        cuatro();
        Route r = svc.deletePoint(A, "Cuatro", 1, 2);
        assertEquals(List.of(p(0, 64, 0), p(2, 64, 0), p(3, 64, 0)), r.segments().get(0).points());
        assertEquals(2, r.version());
    }

    @Test
    void deletePoint_belowMinimumOnClosedSegment_isRejected() {
        assertEquals(Errors.SEGMENT_TOO_SHORT, key(() -> svc.deletePoint(A, VAC, 1, 1)));
        assertEquals(vacasetasStorage(), vac());
    }

    @Test
    void deletePoint_onDraftAllowsEmptyingAndKeepsVersion() throws IOException {
        svc.startDraft(A, "Borrador", OW);
        svc.addPoint(A, OW, p(1, 64, 1));
        Route r = svc.deletePoint(A, "Borrador", 1, 1);
        assertTrue(r.segments().get(0).points().isEmpty());
        assertEquals(1, r.version());
    }

    @Test
    void insertPoint_becomesTheNthPoint() throws IOException {
        Route r = route("Tres", Route.Status.CLOSED, segOf(OW, 3), segOf(NE, 2));
        store.save(r);
        Route out = svc.insertPoint(A, "Tres", 1, 2, OW, p(9, 70, 9));
        assertEquals(List.of(p(0, 64, 0), p(9, 70, 9), p(1, 64, 0), p(2, 64, 0)), out.segments().get(0).points());
        assertEquals(2, out.version());
    }

    @Test
    void insertPoint_atSizePlusOneAppends_wrongDimensionIsRejected() throws IOException {
        Route out = svc.insertPoint(A, VAC, 2, 3, NE, p(60, 70, 60));
        assertEquals(p(60, 70, 60), out.segments().get(1).points().get(2));
        assertEquals(Errors.POINT_WRONG_DIMENSION, key(() -> svc.insertPoint(A, VAC, 1, 2, NE, p(1, 64, 1))));
        assertEquals(4, vac().version());
    }

    @Test
    void deleteSegment_removesItAndBumpsVersion() throws IOException {
        Route r = svc.deleteSegment(A, VAC, 2);
        assertEquals(List.of(OW, Dimension.END), r.segments().stream().map(Segment::dimension).toList());
        assertEquals(4, r.version());
        assertEquals(r, vac());
    }

    @Test
    void deleteSegment_rejectsConsecutiveSameDimensionAndEmptyRoute() throws IOException {
        store.save(route("Triple", Route.Status.CLOSED, segOf(OW, 2), segOf(NE, 2), segOf(OW, 2)));
        assertEquals(Errors.SEGMENT_SAME_DIMENSION, key(() -> svc.deleteSegment(A, "Triple", 2)));
        store.save(route("Solo", Route.Status.CLOSED, segOf(OW, 2)));
        assertEquals(Errors.ROUTE_EMPTY, key(() -> svc.deleteSegment(A, "Solo", 1)));
        svc.startDraft(A, "Borrador", OW);
        assertEquals(Errors.ROUTE_EMPTY, key(() -> svc.deleteSegment(A, "Borrador", 1)));
        assertTrue(store.draftOf(A).isPresent());
    }

    @Test
    void rename_freeName() throws IOException {
        Route r = svc.rename(A, VAC, "  Nuevo nombre ");
        assertEquals("Nuevo nombre", r.name());
        assertEquals(4, r.version());
        RouteStore again = new RouteStore(dir);
        again.load();
        assertEquals(r, again.get(vacId).orElseThrow());
    }

    @Test
    void rename_rejectsTakenEmptyAndAllowsOwnNameInOtherCase() throws IOException {
        cuatro();
        assertEquals(Errors.NAME_TAKEN, key(() -> svc.rename(A, "Cuatro", "VACASETAS-STORAGE")));
        assertEquals(Errors.NAME_EMPTY, key(() -> svc.rename(A, "Cuatro", "  ")));
        assertEquals(1, store.findByName("Cuatro").orElseThrow().version());
        assertEquals("vacasetas-storage", svc.rename(A, VAC, "vacasetas-storage").name());
    }

    @Test
    void rename_draftKeepsVersion() throws IOException {
        svc.startDraft(A, "Borrador", OW);
        Route r = svc.rename(A, "Borrador", "Otro");
        assertEquals("Otro", r.name());
        assertEquals(1, r.version());
        assertEquals(Route.Status.DRAFT, r.status());
    }

    @Test
    void delete_removesRouteFromMemoryAndDisk() throws IOException {
        Route removed = svc.delete(A, VAC);
        assertEquals(vacasetasStorage(), removed);
        assertTrue(store.get(vacId).isEmpty());
        assertFalse(Files.exists(dir.resolve(vacId + ".json")));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.delete(A, VAC)));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.delete(A, "No existe")));
    }

    @Test
    void draftOfAnotherAuthor_isNotFoundForEveryOperation() throws IOException {
        svc.startDraft(A, "Borrador", OW);
        svc.addPoint(A, OW, p(1, 64, 1));
        svc.addPoint(A, OW, p(2, 64, 2));
        Route before = store.draftOf(A).orElseThrow();

        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.replacePoint(B, "borrador", 1, 1, p(5, 64, 5), Optional.empty())));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.deletePoint(B, "Borrador", 1, 1)));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.insertPoint(B, "Borrador", 1, 1, OW, p(5, 64, 5))));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.deleteSegment(B, "Borrador", 1)));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.rename(B, "Borrador", "Robado")));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.delete(B, "Borrador")));
        assertEquals(before, store.draftOf(A).orElseThrow());

        assertEquals(4, svc.rename(B, VAC, "Editada por B").version()); // closed routes are editable by any player
        assertEquals("Otro", svc.rename(A, "borrador", "Otro").name()); // the author reaches it by name
    }

    @Test
    void writeFailure_leavesRouteUnchanged() throws IOException {
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) Files.delete(f);
        }
        Files.delete(dir);
        Files.writeString(dir, "now a file");
        assertThrows(IOException.class, () -> svc.replacePoint(A, VAC, 1, 1, p(1, 64, 1), Optional.empty()));
        assertThrows(IOException.class, () -> svc.rename(A, VAC, "Otro"));
        assertEquals(vacasetasStorage(), vac());
    }

    @Test
    void visibleRoutes_closedOnesPlusTheViewersOwnDraft() throws IOException {
        svc.startDraft(A, "Borrador de A", OW);
        svc.startDraft(B, "Borrador de B", OW);
        assertEquals(List.of("Borrador de A", VAC), svc.visibleRoutes(A).stream().map(Route::name).sorted().toList());
        assertEquals(List.of("Borrador de B", VAC), svc.visibleRoutes(B).stream().map(Route::name).sorted().toList());
    }

    @Test
    void closedByName_findsOnlyClosedRoutesIgnoringCaseAndSpaces() throws IOException {
        svc.startDraft(A, "Borrador", OW);
        assertEquals(vacId, svc.closedByName("  VACASETAS-storage ").id());
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.closedByName("Borrador")));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.closedByName("No existe")));
    }
}
