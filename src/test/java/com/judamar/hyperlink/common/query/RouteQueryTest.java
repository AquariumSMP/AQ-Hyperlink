package com.judamar.hyperlink.common.query;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class RouteQueryTest {
    private static Route closed(String name) {
        return route(name, Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 2));
    }

    private static List<String> names(List<Route> routes) {
        return routes.stream().map(Route::name).toList();
    }

    @Test
    void search_matchesSubstringIgnoringCase() {
        List<Route> all = List.of(closed("Vacasetas-Storage"), closed("Spawn-Granja"));
        assertEquals(List.of("Vacasetas-Storage"), names(RouteQuery.search(all, "vaca")));
        assertEquals(List.of("Spawn-Granja"), names(RouteQuery.search(all, "GRANJA")));
    }

    @Test
    void search_blankReturnsAllClosedSortedAndSkipsDrafts() {
        List<Route> all = List.of(closed("b-ruta"), closed("A-ruta"),
                route("a-borrador", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 1)));
        assertEquals(List.of("A-ruta", "b-ruta"), names(RouteQuery.search(all, "")));
        assertEquals(List.of("A-ruta", "b-ruta"), names(RouteQuery.search(all, "   ")));
        assertEquals(List.of(), names(RouteQuery.search(all, "borrador")));
    }

    @Test
    void search_isPlainTextNotRegex() {
        List<Route> all = List.of(closed("a.b"), closed("axb"));
        assertEquals(List.of(), names(RouteQuery.search(all, ".*")));
        assertEquals(List.of("a.b"), names(RouteQuery.search(all, "a.b")));
        assertEquals(List.of(), names(RouteQuery.search(all, "(")));
        assertEquals(List.of(), names(RouteQuery.search(all, "[")));
        assertEquals(List.of(), names(RouteQuery.search(all, "x".repeat(10_000))));
    }

    @Test
    void search_unicodeCase() {
        assertEquals(List.of("Ágora"), names(RouteQuery.search(List.of(closed("Ágora")), "ágora")));
    }

    @Test
    void search_noMatchReturnsEmpty() {
        assertTrue(RouteQuery.search(List.of(closed("Spawn")), "zzz").isEmpty());
    }

    private static List<Integer> numbers(int n) {
        List<Integer> l = new ArrayList<>();
        for (int i = 1; i <= n; i++) l.add(i);
        return l;
    }

    @Test
    void page_boundaries() {
        RouteQuery.Page<Integer> ten = RouteQuery.page(numbers(10), 1);
        assertEquals(1, ten.pages());
        assertEquals(10, ten.items().size());
        assertEquals(10, ten.total());

        RouteQuery.Page<Integer> eleven = RouteQuery.page(numbers(11), 2);
        assertEquals(2, eleven.pages());
        assertEquals(List.of(11), eleven.items());
        assertEquals(11, eleven.total());

        assertEquals(new RouteQuery.Page<Integer>(List.of(), 1, 1, 0), RouteQuery.page(List.<Integer>of(), 1));
    }

    private static void assertPageInvalid(Executable e, int pages) {
        InvalidRouteException x = assertThrows(InvalidRouteException.class, e);
        assertEquals(Errors.PAGE_INVALID, x.key());
        assertArrayEquals(new Object[] {1, pages}, x.args());
    }

    @Test
    void page_outOfRange() {
        List<Integer> eleven = numbers(11);
        for (int bad : new int[] {0, -1, 3, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertPageInvalid(() -> RouteQuery.page(eleven, bad), 2);
        }
        assertPageInvalid(() -> RouteQuery.page(List.<Integer>of(), 2), 1);
    }

    @Test
    void quote() {
        assertEquals("Vacasetas-Storage", RouteQuery.quote("Vacasetas-Storage"));
        assertEquals("\"Mi ruta\"", RouteQuery.quote("Mi ruta"));
        assertEquals("\"di\\\"jo\"", RouteQuery.quote("di\"jo"));
        assertEquals("\"a\\\\b\"", RouteQuery.quote("a\\b"));
    }
}
