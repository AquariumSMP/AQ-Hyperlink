package com.judamar.hyperlink.common.query;

import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Search, paging and command-argument quoting over route lists. */
public final class RouteQuery {
    private RouteQuery() {}

    public static final int PAGE_SIZE = 10;

    public record Page<T>(List<T> items, int page, int pages, int total) {}

    /** Closed routes whose name contains {@code text} (plain text, any case), sorted by name; blank text = all. */
    public static List<Route> search(Collection<Route> routes, String text) {
        String wanted = text.strip().toLowerCase(Locale.ROOT);
        return routes.stream()
                .filter(r -> r.status() == Route.Status.CLOSED)
                .filter(r -> r.name().toLowerCase(Locale.ROOT).contains(wanted))
                .sorted((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.name(), b.name()))
                .toList();
    }

    /** {@code page} is 1-based; an empty list has one empty page. */
    public static <T> Page<T> page(List<T> all, int page) {
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page < 1 || page > pages) throw new InvalidRouteException(Errors.PAGE_INVALID, 1, pages);
        int from = (page - 1) * PAGE_SIZE;
        return new Page<>(all.subList(from, Math.min(all.size(), from + PAGE_SIZE)), page, pages, all.size());
    }

    /** The name as a Brigadier string argument: bare when safe, otherwise quoted with {@code \} and {@code "} escaped. */
    public static String quote(String name) {
        if (name.matches("[A-Za-z0-9_.+-]+")) return name;
        return "\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
