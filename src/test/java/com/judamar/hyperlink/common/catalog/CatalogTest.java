package com.judamar.hyperlink.common.catalog;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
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
}
