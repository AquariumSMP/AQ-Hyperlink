package com.judamar.hyperlink.common.notice;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The vacasetas route: Overworld ends (120,64,240), Nether ends (40,70,50), End ends (30,70,10). */
class ArrivalTrackerTest {
    static final Dimension OW = Dimension.OVERWORLD;
    static final Dimension NE = Dimension.NETHER;
    static final Dimension END = Dimension.END;

    private final Route vac = vacasetasStorage();
    private final ArrivalTracker tracker = new ArrivalTracker(5);

    private Optional<Notice> at(Route r, Dimension d, double x, double y, double z) {
        return tracker.update(r, d, x, y, z);
    }

    private static Route withVersion(Route r, int version) {
        return new Route(r.id(), r.name(), r.authorUuid(), r.status(), version, r.createdAt(), r.updatedAt(), r.segments());
    }

    @Test
    void enteringTheFirstSegmentEndFiresWithTheNextPoint() {
        Notice n = at(vac, OW, 118, 64, 240).orElseThrow();
        assertEquals(Notice.Kind.SEGMENT_END, n.kind());
        assertEquals(1, n.segment());
        assertEquals(NE, n.nextDimension());
        assertEquals(p(15, 70, 30), n.next());
        assertEquals("Vacasetas-Storage", n.routeName());
    }

    @Test
    void standingInsideDoesNotFireAgain() {
        assertTrue(at(vac, OW, 118, 64, 240).isPresent());
        for (int i = 0; i < 10; i++) assertTrue(at(vac, OW, 118, 64, 240).isEmpty());
    }

    @Test
    void leavingAndComingBackFiresAgain() {
        assertTrue(at(vac, OW, 118, 64, 240).isPresent());
        assertTrue(at(vac, OW, 140, 64, 240).isEmpty());
        assertTrue(at(vac, OW, 118, 64, 240).isPresent());
    }

    @Test
    void otherDimensionNeverFiresAndRearmsOnReturn() {
        assertTrue(at(vac, NE, 120, 64, 240).isEmpty());
        assertTrue(at(vac, OW, 120, 64, 240).isPresent());
        assertTrue(at(vac, NE, 120, 64, 240).isEmpty());
        assertTrue(at(vac, OW, 120, 64, 240).isPresent());
    }

    @Test
    void radiusIsThreeDimensionalAndInclusive() {
        assertTrue(new ArrivalTracker(5).update(vac, OW, 125, 64, 240).isPresent());
        assertTrue(new ArrivalTracker(5).update(vac, OW, 125.01, 64, 240).isEmpty());
        assertTrue(new ArrivalTracker(5).update(vac, OW, 120, 84, 244).isEmpty());
    }

    @Test
    void lastSegmentEndIsTheDestinationOnce() {
        Notice n = at(vac, END, 30, 70, 10).orElseThrow();
        assertEquals(Notice.Kind.DESTINATION, n.kind());
        assertEquals("Vacasetas-Storage", n.routeName());
        assertTrue(at(vac, END, 60, 70, 10).isEmpty());
        assertTrue(at(vac, END, 30, 70, 10).isEmpty());
    }

    @Test
    void resetRearmsTheDestination() {
        assertTrue(at(vac, END, 30, 70, 10).isPresent());
        tracker.reset();
        assertTrue(at(vac, END, 30, 70, 10).isPresent());
        assertTrue(tracker.update(null, null, 0, 0, 0).isEmpty());
        assertTrue(at(vac, END, 30, 70, 10).isPresent());
    }

    @Test
    void anUnknownDimensionDoesNotRearmTheDestination() {
        assertTrue(at(vac, END, 30, 70, 10).isPresent());
        assertTrue(tracker.update(vac, null, 30, 70, 10).isEmpty());
        assertTrue(at(vac, END, 30, 70, 10).isEmpty());
    }

    @Test
    void anotherRouteRearmsEverything() {
        assertTrue(at(vac, OW, 118, 64, 240).isPresent());
        Route other = route("Otra", Route.Status.CLOSED, seg(OW, p(0, 64, 0), p(120, 64, 240)), seg(NE, p(1, 70, 1), p(2, 70, 2)));
        assertTrue(at(other, OW, 118, 64, 240).isPresent());
    }

    @Test
    void anEditedVersionStandingInsideDoesNotRefire() {
        assertTrue(at(vac, OW, 118, 64, 240).isPresent());
        assertTrue(at(withVersion(vac, vac.version() + 1), OW, 118, 64, 240).isEmpty());
    }

    @Test
    void theFurthestAlongWinsWhenTwoFireInOneTick() {
        Route loop = route("Vuelta", Route.Status.CLOSED,
                seg(OW, p(0, 64, 0), p(100, 64, 0)),
                seg(NE, p(0, 70, 0), p(10, 70, 10)),
                seg(OW, p(50, 64, 50), p(100, 64, 3)));
        Notice n = at(loop, OW, 100, 64, 1).orElseThrow();
        assertEquals(Notice.Kind.DESTINATION, n.kind());
    }

    @Test
    void startingInsideTheRadiusFiresOnce() {
        assertTrue(at(vac, OW, 120, 64, 240).isPresent());
        assertTrue(at(vac, OW, 120, 64, 240).isEmpty());
    }

    @Test
    void aSingleSegmentRouteGoesStraightToTheDestination() {
        Route solo = route("Solo", Route.Status.CLOSED, seg(OW, p(0, 64, 0), p(50, 64, 0)));
        assertEquals(Notice.Kind.DESTINATION, at(solo, OW, 50, 64, 0).orElseThrow().kind());
    }

    @Test
    void nothingActiveNeverFires() {
        assertTrue(tracker.update(null, OW, 0, 0, 0).isEmpty());
    }
}
