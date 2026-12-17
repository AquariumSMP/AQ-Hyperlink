package com.judamar.hyperlink.common.net;

import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.storage.RouteJson;
import java.util.Optional;

/** The body of the {@link Protocol#DRAFT} packet: the draft as route JSON, or "" for none. */
public final class DraftPacket {
    private DraftPacket() {}

    public static String encode(Optional<Route> draft) {
        draft.ifPresent(r -> {
            if (r.status() != Route.Status.DRAFT) throw new IllegalArgumentException("not a draft: " + r.id());
        });
        return draft.map(RouteJson::toJson).orElse("");
    }

    /** @throws InvalidRouteException for unreadable JSON, a route that is not a draft, or a draft with no segments */
    public static Optional<Route> decode(String body) {
        if (body.isEmpty()) return Optional.empty();
        Route route = RouteJson.fromJson(body);
        // Route allows a draft without segments, but the screen always reads the last one.
        if (route.status() != Route.Status.DRAFT || route.segments().isEmpty()) throw new InvalidRouteException(Errors.JSON_MALFORMED);
        return Optional.of(route);
    }
}
