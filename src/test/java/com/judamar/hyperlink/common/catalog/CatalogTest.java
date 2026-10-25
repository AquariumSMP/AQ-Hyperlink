package com.judamar.hyperlink.common.catalog;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CatalogTest {
    private static Route closed(String name) {
        return route(name, Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 2));
    }

    private static Route withVersion(Route r, int version) {
        return new Route(r.id(), r.name(), r.authorUuid(), r.status(), version, r.createdAt(), r.updatedAt(), r.segments());
    }

    @Test
    void put_replacesSameIdAndKeepsSortedOrder() {
        Catalog c = new Catalog();
        Route b = closed("beta");
        c.put(closed("Alfa"));
        c.put(b);
        assertEquals(List.of("Alfa", "beta"), c.all().stream().map(Route::name).toList());
        c.put(withVersion(b, 5));
        assertEquals(2, c.all().size());
        assertEquals(5, c.get(b.id()).orElseThrow().version());
    }

    @Test
    void put_ignoresALowerVersionOfTheSameRoute() {
        Catalog c = new Catalog();
        Route r = closed("ruta");
        c.put(withVersion(r, 5));
        int revision = c.revision();
        c.put(withVersion(r, 3));
        assertEquals(5, c.get(r.id()).orElseThrow().version());
        assertEquals(revision, c.revision());
    }

    @Test
    void put_replacesWithEqualOrHigherVersion() {
        Catalog c = new Catalog();
        Route r = closed("ruta");
        c.put(withVersion(r, 3));
        int revision = c.revision();
        c.put(new Route(r.id(), "otra", r.authorUuid(), r.status(), 3, r.createdAt(), r.updatedAt(), r.segments()));
        assertEquals("otra", c.get(r.id()).orElseThrow().name());
        assertTrue(c.revision() > revision);
        c.put(withVersion(r, 5));
        assertEquals(5, c.get(r.id()).orElseThrow().version());
    }

    @Test
    void put_aRecreatedRouteWithANewIdIsNotBlockedByTheOldVersion() {
        Catalog c = new Catalog();
        Route old = closed("ruta");
        c.put(withVersion(old, 7));
        c.remove(old.id());
        Route again = closed("ruta");
        c.put(again);
        assertEquals(1, c.all().size());
        assertEquals(1, c.get(again.id()).orElseThrow().version());
    }

    @Test
    void put_activeRouteSeesTheNewerVersion() {
        Catalog c = new Catalog();
        Route r = closed("ruta");
        c.put(r);
        c.activate("ruta");
        c.put(withVersion(r, 4));
        assertEquals(4, c.active().orElseThrow().version());
    }

    @Test
    void put_ignoresDrafts() {
        Catalog c = new Catalog();
        c.put(route("borrador", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 1)));
        assertTrue(c.all().isEmpty());
    }

    @Test
    void remove_unknownIsNoop_clearEmpties() {
        Catalog c = new Catalog();
        Route a = closed("a");
        c.put(a);
        c.remove(UUID.randomUUID());
        assertEquals(1, c.all().size());
        c.remove(a.id());
        assertTrue(c.all().isEmpty());
        c.put(a);
        c.clear();
        assertTrue(c.all().isEmpty());
    }

    @Test
    void findByName_ignoresCaseAndSpaces() {
        Catalog c = new Catalog();
        Route a = closed("Vacasetas-Storage");
        c.put(a);
        assertEquals(a, c.findByName("  vacasetas-STORAGE ").orElseThrow());
        assertTrue(c.findByName("otra").isEmpty());
    }

    @Test
    void activate_setsTheOnlyActiveRoute() {
        Catalog c = new Catalog();
        Route a = closed("Vacasetas-Storage");
        c.put(a);
        assertTrue(c.active().isEmpty());
        assertEquals(a, c.activate(" vacasetas-storage "));
        assertEquals(a, c.active().orElseThrow());
    }

    @Test
    void activate_unknownKeepsPrevious() {
        Catalog c = new Catalog();
        Route a = closed("a");
        c.put(a);
        c.activate("a");
        InvalidRouteException e = assertThrows(InvalidRouteException.class, () -> c.activate("nope"));
        assertEquals(Errors.ROUTE_NOT_FOUND, e.key());
        assertEquals(a, c.active().orElseThrow());
    }

    @Test
    void activate_replacesPrevious() {
        Catalog c = new Catalog();
        Route a = closed("a");
        Route b = closed("b");
        c.put(a);
        c.put(b);
        c.activate("a");
        c.activate("b");
        assertEquals(b, c.active().orElseThrow());
    }

    @Test
    void deactivate_clearsAndReports() {
        Catalog c = new Catalog();
        c.put(closed("a"));
        c.activate("a");
        assertTrue(c.deactivate());
        assertTrue(c.active().isEmpty());
        assertFalse(c.deactivate());
    }

    @Test
    void put_newVersionIsSeenThroughActive() {
        Catalog c = new Catalog();
        Route a = closed("a");
        c.put(a);
        c.activate("a");
        c.put(withVersion(a, 7));
        assertEquals(7, c.active().orElseThrow().version());
    }

    @Test
    void remove_activeRouteDeactivates_otherKeepsActive() {
        Catalog c = new Catalog();
        Route a = closed("a");
        Route b = closed("b");
        c.put(a);
        c.put(b);
        c.activate("a");
        c.remove(b.id());
        assertEquals(a, c.active().orElseThrow());
        c.remove(a.id());
        assertTrue(c.active().isEmpty());
    }

    @Test
    void clear_deactivates() {
        Catalog c = new Catalog();
        c.put(closed("a"));
        c.activate("a");
        c.clear();
        assertTrue(c.active().isEmpty());
    }

    @Test
    void revision_changesOnEveryMutation() {
        Catalog c = new Catalog();
        Route a = closed("a");
        int r0 = c.revision();
        c.put(a);
        int r1 = c.revision();
        c.activate("a");
        int r2 = c.revision();
        c.deactivate();
        int r3 = c.revision();
        c.remove(a.id());
        int r4 = c.revision();
        assertTrue(r0 < r1 && r1 < r2 && r2 < r3 && r3 < r4);
    }
}
