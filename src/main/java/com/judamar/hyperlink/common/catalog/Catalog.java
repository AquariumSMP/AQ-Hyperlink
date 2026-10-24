package com.judamar.hyperlink.common.catalog;

import com.judamar.hyperlink.common.model.Route;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The closed routes a client knows about. Render thread only. */
public final class Catalog {
    private final Map<UUID, Route> routes = new LinkedHashMap<>();

    /** Adds or replaces a route; drafts are never part of a catalog (RN-003). */
    public void put(Route route) {
        if (route.status() == Route.Status.CLOSED) routes.put(route.id(), route);
    }

    public void remove(UUID id) {
        routes.remove(id);
    }

    public void clear() {
        routes.clear();
    }

    public List<Route> all() {
        return routes.values().stream()
                .sorted((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.name(), b.name()))
                .toList();
    }

    public Optional<Route> get(UUID id) {
        return Optional.ofNullable(routes.get(id));
    }

    /** Ignoring case and surrounding spaces, like {@code RouteStore.findByName}. */
    public Optional<Route> findByName(String name) {
        String wanted = name.strip().toLowerCase(Locale.ROOT);
        return routes.values().stream().filter(r -> r.name().strip().toLowerCase(Locale.ROOT).equals(wanted)).findFirst();
    }
}
