package com.judamar.hyperlink.common.net;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.storage.RouteJson;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class RoutePacketSizeTest {
    @Test
    void aMaxSizeRouteFitsInOnePacketWithRoom() {
        Route r = route("Enorme", Route.Status.CLOSED,
                segOf(Dimension.OVERWORLD, 5_000), segOf(Dimension.NETHER, 5_000));
        String json = RouteJson.toJson(r);
        assertTrue(json.getBytes(StandardCharsets.UTF_8).length < 900_000, "wire size " + json.length());
        assertEquals(r, RouteJson.fromJson(json));
    }
}
