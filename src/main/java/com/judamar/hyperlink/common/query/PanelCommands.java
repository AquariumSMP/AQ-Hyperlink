package com.judamar.hyperlink.common.query;

import java.util.Optional;

/**
 * The {@code /hyperlink} command each panel button sends, without the leading slash. Empty when the game would
 * not take it: longer than a chat command may be, or holding a character the server kicks the sender for.
 */
public final class PanelCommands {
    private PanelCommands() {}

    public static final int MAX_LENGTH = 256;

    public static Optional<String> nueva(String name) {
        return of("nueva", name.strip());
    }

    public static Optional<String> punto() {
        return of("punto");
    }

    public static Optional<String> tramo() {
        return of("tramo");
    }

    public static Optional<String> deshacer() {
        return of("deshacer");
    }

    public static Optional<String> terminar() {
        return of("terminar");
    }

    public static Optional<String> cancelar() {
        return of("cancelar confirmar");
    }

    public static Optional<String> renombrar(String route, String newName) {
        return of("renombrar", RouteQuery.quote(route), newName.strip());
    }

    public static Optional<String> borrar(String route) {
        return of("borrar", RouteQuery.quote(route), "confirmar");
    }

    public static Optional<String> exportar(String route) {
        return of("exportar", RouteQuery.quote(route));
    }

    public static Optional<String> importar(String file, Optional<String> newName) {
        return newName.isPresent()
                ? of("importar", RouteQuery.quote(file), newName.get().strip())
                : of("importar", RouteQuery.quote(file));
    }

    public static Optional<String> moverAqui(String route, int segment, int point) {
        return at("punto editar", route, segment, point);
    }

    public static Optional<String> moverA(String route, int segment, int point, int x, int y, int z) {
        return of("punto editar", RouteQuery.quote(route), segment + " " + point, x + " " + y + " " + z);
    }

    public static Optional<String> insertarAqui(String route, int segment, int point) {
        return at("punto insertar", route, segment, point);
    }

    public static Optional<String> borrarPunto(String route, int segment, int point) {
        return at("punto borrar", route, segment, point);
    }

    public static Optional<String> borrarTramo(String route, int segment) {
        return of("tramo borrar", RouteQuery.quote(route), String.valueOf(segment));
    }

    /** Three integers separated by spaces or commas, as typed in the "move to" box. */
    public static Optional<int[]> parseXyz(String text) {
        String[] parts = text.strip().split("[\\s,]+");
        if (parts.length != 3) return Optional.empty();
        try {
            return Optional.of(new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])});
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<String> at(String verb, String route, int segment, int point) {
        return of(verb, RouteQuery.quote(route), segment + " " + point);
    }

    private static Optional<String> of(String... parts) {
        String command = "hyperlink " + String.join(" ", parts);
        boolean sendable = command.length() <= MAX_LENGTH
                && command.chars().allMatch(c -> c != '§' && c >= ' ' && c != 127);
        return sendable ? Optional.of(command) : Optional.empty();
    }
}
