package com.judamar.hyperlink.common.net;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DraftPacketTest {
    @Test
    void round_trip_and_empty() {
        Route draft = route("Borrador", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2), seg(Dimension.NETHER));
        assertEquals(Optional.of(draft), DraftPacket.decode(DraftPacket.encode(Optional.of(draft))));
        assertEquals("", DraftPacket.encode(Optional.empty()));
        assertEquals(Optional.empty(), DraftPacket.decode(""));
    }

    @Test
    void closed_routes_are_never_drafts() {
        assertThrows(IllegalArgumentException.class, () -> DraftPacket.encode(Optional.of(vacasetasStorage())));
        String closed = com.judamar.hyperlink.common.storage.RouteJson.toJson(vacasetasStorage());
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode(closed));
    }

    @Test
    void decode_rejects_garbage() {
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode("{"));
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode("null"));
        String empty = DraftPacket.encode(Optional.of(route("Vacío", Route.Status.DRAFT)));
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode(empty));
    }
}
