package com.judamar.hyperlink.common.catalog;

import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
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
    private UUID activeId;
    private int revision;

    /** Grows on every change, so a screen can tell when to rebuild. */
    public int revision() {
        return revision;
    }

    /** Adds or replaces a route; drafts are never part of a catalog (RN-003), and an older version never replaces a newer one. */
    public void put(Route route) {
        if (route.status() != Route.Status.CLOSED) return;
        Route held = routes.get(route.id());
        if (held != null && route.version() < held.version()) return;
        routes.put(route.id(), route);
        revision++;
    }

    public void remove(UUID id) {
        if (routes.remove(id) == null) return;
        if (id.equals(activeId)) activeId = null;
        revision++;
    }

    public void clear() {
        routes.clear();
        activeId = null;
        revision++;
    }

    /** Makes the named route the only active one (RN-007); an unknown name keeps the previous one. */
    public Route activate(String name) {
        Route route = findByName(name).orElseThrow(() -> new InvalidRouteException(Errors.ROUTE_NOT_FOUND));
        activeId = route.id();
        revision++;
        return route;
    }

    /** Returns false when nothing was active. */
    public boolean deactivate() {
        if (activeId == null) return false;
        activeId = null;
        revision++;
        return true;
    }

    /** Always the current copy in the catalog, so a newer version sent by the server is seen at once. */
    public Optional<Route> active() {
        return activeId == null ? Optional.empty() : get(activeId);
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
