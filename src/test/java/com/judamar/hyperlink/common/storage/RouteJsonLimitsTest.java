package com.judamar.hyperlink.common.storage;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import com.judamar.hyperlink.common.net.Protocol;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RouteJsonLimitsTest {
    /** The widest route the model allows: 10,000 nine-digit coordinates and a 64-character name (about 870,000 of the 1,000,000 characters allowed). */
    private static Route worstCase() {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < Route.MAX_POINTS; i++) points.add(new Point(-30_000_000 + i % 100, -64, -30_000_000 + i));
        return new Route(UUID.randomUUID(), "é".repeat(Route.MAX_NAME), UUID.randomUUID(), Route.Status.CLOSED,
                Integer.MAX_VALUE, T0, T0, List.of(new Segment(Dimension.OVERWORLD, points)));
    }

    @Test
    void worstCaseRouteFitsInOnePacket() {
        Route route = worstCase();
        String json = RouteJson.toJson(route);
        assertTrue(json.length() <= Protocol.MAX_ROUTE_JSON, "packet JSON is " + json.length() + " chars");
        assertEquals(route, RouteJson.fromJson(json));
    }

    @Test
    void catalogOf200RoutesRoundTripsQuickly() {
        List<Route> routes = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            routes.add(route("ruta " + i, Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 50), segOf(Dimension.NETHER, 50)));
        }
        long start = System.nanoTime();
        for (Route r : routes) assertEquals(r, RouteJson.fromJson(RouteJson.toJson(r)));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue(ms < 1_000, "200 routes took " + ms + " ms");
    }

    @Test
    void anyMalformedPacketIsAnInvalidRouteException() {
        for (String bad : new String[] {"", "{", "[]", "null", "\"x\"", "{\"schemaVersion\":1}", "{\"schemaVersion\":1,\"route\":null}"}) {
            assertThrows(InvalidRouteException.class, () -> RouteJson.fromJson(bad), "input: " + bad);
        }
    }
}
