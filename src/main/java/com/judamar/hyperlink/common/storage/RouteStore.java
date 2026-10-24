package com.judamar.hyperlink.common.storage;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Routes of one world, one {@code <id>.json} file each. Not thread-safe: use from the server thread.
 */
public final class RouteStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");
    private static final String EXT = ".json";

    public record LoadResult(int loaded, List<String> errors) {}

    private final Path dir;
    private final Map<UUID, Route> routes = new LinkedHashMap<>();

    public RouteStore(Path dir) {
        this.dir = dir;
    }

    /** Replaces the in-memory state with what is on disk. Bad files are reported, never modified. */
    public LoadResult load() {
        routes.clear();
        List<String> errors = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            for (Path file : listJson(errors)) loadFile(file, errors);
        }
        for (String error : errors) LOGGER.warn("Hyperlink: skipped route file {}", error);
        return new LoadResult(routes.size(), List.copyOf(errors));
    }

    private List<Path> listJson(List<String> errors) {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(EXT)).filter(Files::isRegularFile).sorted().toList();
        } catch (IOException e) {
            errors.add(dir + ": " + e);
            return List.of();
        }
    }

    private void loadFile(Path file, List<String> errors) {
        String fileName = file.getFileName().toString();
        try {
            Route route = RouteJson.fromJson(Files.readString(file, StandardCharsets.UTF_8));
            if (!fileName.equals(route.id() + EXT)) {
                errors.add(fileName + ": file name does not match route id " + route.id());
            } else if (findByName(route.name()).isPresent()) {
                errors.add(fileName + ": name already used by another route: " + route.name());
            } else {
                routes.put(route.id(), route);
            }
        } catch (InvalidRouteException e) {
            errors.add(fileName + ": " + e.key());
        } catch (IOException e) {
            errors.add(fileName + ": " + e);
        }
    }

    public Collection<Route> all() {
        return List.copyOf(routes.values());
    }

    public Optional<Route> get(UUID id) {
        return Optional.ofNullable(routes.get(id));
    }

    /** The open draft of {@code author}, if any (one per author). */
    public Optional<Route> draftOf(UUID author) {
        return routes.values().stream()
                .filter(r -> r.status() == Route.Status.DRAFT && r.authorUuid().equals(author))
                .findFirst();
    }

    /** Case-insensitive, ignoring surrounding whitespace. */
    public Optional<Route> findByName(String name) {
        String wanted = nameKey(name);
        return routes.values().stream().filter(r -> nameKey(r.name()).equals(wanted)).findFirst();
    }

    private static String nameKey(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    /** Writes {@code <id>.json.tmp} then atomically moves it over {@code <id>.json}. */
    public void save(Route route) throws IOException {
        if (findByName(route.name()).filter(other -> !other.id().equals(route.id())).isPresent()) {
            throw new InvalidRouteException(Errors.NAME_TAKEN);
        }
        Files.createDirectories(dir);
        Path target = dir.resolve(route.id() + EXT);
        Path tmp = dir.resolve(route.id() + EXT + ".tmp");
        try {
            Files.writeString(tmp, RouteJson.toJson(route), StandardCharsets.UTF_8);
            Files.move(tmp, target, ATOMIC_MOVE, REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        routes.put(route.id(), route);
    }

    public void delete(UUID id) throws IOException {
        Files.deleteIfExists(dir.resolve(id + EXT));
        routes.remove(id);
    }
}
