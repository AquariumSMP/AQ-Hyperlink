package com.judamar.hyperlink.common.storage;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RouteStoreTest {
    @TempDir Path dir;

    private static Route named(String name) {
        return route(name, Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 2));
    }

    private Path fileOf(Route r) {
        return dir.resolve(r.id() + ".json");
    }

    private void writeStored(Route r) throws IOException {
        Files.writeString(fileOf(r), RouteJson.toJson(r), StandardCharsets.UTF_8);
    }

    @Test
    void save_then_reload_in_new_store() throws Exception {
        RouteStore a = new RouteStore(dir);
        a.save(vacasetasStorage());

        RouteStore b = new RouteStore(dir);
        assertEquals(1, b.load().loaded());
        assertEquals(vacasetasStorage(), b.get(vacasetasStorage().id()).orElseThrow());
    }

    @Test
    void stray_tmp_does_not_replace_good_file() throws Exception {
        new RouteStore(dir).save(vacasetasStorage());
        Files.writeString(dir.resolve(vacasetasStorage().id() + ".json.tmp"), "{\"sch");

        RouteStore b = new RouteStore(dir);
        RouteStore.LoadResult result = b.load();
        assertEquals(1, result.loaded());
        assertTrue(result.errors().isEmpty());
        assertEquals(vacasetasStorage(), b.get(vacasetasStorage().id()).orElseThrow());
    }

    @Test
    void successful_save_leaves_no_tmp() throws Exception {
        new RouteStore(dir).save(vacasetasStorage());
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void corrupt_files_skipped_others_load() throws Exception {
        writeStored(vacasetasStorage());
        Path empty = Files.createFile(dir.resolve(UUID.randomUUID() + ".json"));
        Path truncated = dir.resolve(UUID.randomUUID() + ".json");
        String full = RouteJson.toJson(named("Otra"));
        Files.writeString(truncated, full.substring(0, full.length() / 2));
        String truncatedBefore = Files.readString(truncated);

        RouteStore store = new RouteStore(dir);
        RouteStore.LoadResult result = store.load();

        assertEquals(1, result.loaded());
        assertEquals(2, result.errors().size());
        assertEquals(0, Files.size(empty));
        assertEquals(truncatedBefore, Files.readString(truncated));
    }

    @Test
    void invalid_utf8_file_is_an_error_not_a_crash() throws Exception {
        Files.write(dir.resolve(UUID.randomUUID() + ".json"), new byte[] {(byte) 0xC3, (byte) 0x28});
        RouteStore.LoadResult result = new RouteStore(dir).load();
        assertEquals(0, result.loaded());
        assertEquals(1, result.errors().size());
    }

    @Test
    void newer_schema_file_untouched() throws Exception {
        Route r = vacasetasStorage();
        String newer = RouteJson.toJson(r).replace("\"schemaVersion\": 1", "\"schemaVersion\": 2");
        Files.writeString(fileOf(r), newer);

        RouteStore.LoadResult result = new RouteStore(dir).load();

        assertEquals(0, result.loaded());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).startsWith(r.id() + ".json"), result.errors().get(0));
        assertEquals(newer, Files.readString(fileOf(r)));
    }

    @Test
    void missing_directory_is_empty_and_created_on_first_save() throws Exception {
        Path sub = dir.resolve("hyperlink").resolve("routes");
        RouteStore store = new RouteStore(sub);
        RouteStore.LoadResult result = store.load();
        assertEquals(0, result.loaded());
        assertTrue(result.errors().isEmpty());
        assertFalse(Files.exists(sub));

        store.save(vacasetasStorage());
        assertTrue(Files.isRegularFile(sub.resolve(vacasetasStorage().id() + ".json")));
    }

    @Test
    void non_json_files_are_ignored() throws Exception {
        Files.writeString(dir.resolve("notes.txt"), "hola");
        Files.createDirectory(dir.resolve("sub.json"));
        RouteStore.LoadResult result = new RouteStore(dir).load();
        assertEquals(0, result.loaded());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void names_unique_case_insensitive_and_trimmed() throws Exception {
        RouteStore store = new RouteStore(dir);
        Route first = named("Vacasetas-Storage");
        store.save(first);

        Route clash = named(" vacasetas-storage ");
        InvalidRouteException e = assertThrows(InvalidRouteException.class, () -> store.save(clash));
        assertEquals(Errors.NAME_TAKEN, e.key());
        assertFalse(Files.exists(fileOf(clash)));
        assertTrue(store.get(clash.id()).isEmpty());

        assertDoesNotThrow(() -> store.save(first)); // updating the same route is not a clash
        assertEquals(first.id(), store.findByName("VACASETAS-STORAGE  ").orElseThrow().id());
    }

    @Test
    void delete_removes_file_and_entry_and_tolerates_unknown_id() throws Exception {
        RouteStore store = new RouteStore(dir);
        Route r = named("Borrame");
        store.save(r);
        store.delete(r.id());
        assertTrue(store.get(r.id()).isEmpty());
        assertFalse(Files.exists(fileOf(r)));
        assertDoesNotThrow(() -> store.delete(UUID.randomUUID()));
    }

    @Test
    void stores_in_different_dirs_are_isolated() throws Exception {
        Path other = Files.createDirectory(dir.resolve("otro-mundo"));
        RouteStore a = new RouteStore(dir.resolve("mundo-a"));
        RouteStore b = new RouteStore(other);
        a.save(named("Solo en A"));
        b.load();
        assertTrue(b.all().isEmpty());
        assertEquals(1, new RouteStore(dir.resolve("mundo-a")).load().loaded());
    }

    @Test
    void copied_file_is_rejected() throws Exception {
        Route r = vacasetasStorage();
        writeStored(r);
        Files.copy(fileOf(r), dir.resolve("copy of " + r.id() + ".json"));

        RouteStore store = new RouteStore(dir);
        RouteStore.LoadResult result = store.load();

        assertEquals(1, result.loaded());
        assertEquals(1, result.errors().size());
        assertEquals(1, store.all().size());
    }

    @Test
    void hand_edited_duplicate_name_skipped() throws Exception {
        writeStored(named("Misma"));
        writeStored(named("  misma"));
        RouteStore store = new RouteStore(dir);
        RouteStore.LoadResult result = store.load();
        assertEquals(1, result.loaded());
        assertEquals(1, result.errors().size());
        assertEquals(1, store.all().size());
    }

    @Test
    void loads_demo_route_resource() throws Exception {
        String file = "00000000-0000-0000-0000-0000000000a1.json";
        try (var in = RouteStoreTest.class.getResourceAsStream("/demo-route/" + file)) {
            assertNotNull(in);
            Files.write(dir.resolve(file), in.readAllBytes());
        }
        RouteStore store = new RouteStore(dir);
        assertEquals(1, store.load().loaded());
        assertEquals("Demo Vacasetas-Storage", store.all().iterator().next().name());
    }

    @Test
    void save_failure_leaves_memory_unchanged() throws Exception {
        Path notADir = Files.createFile(dir.resolve("archivo"));
        RouteStore store = new RouteStore(notADir);
        assertThrows(IOException.class, () -> store.save(named("Fallará")));
        assertTrue(store.all().isEmpty());
    }

    @Test
    void load_again_replaces_state_instead_of_duplicating() throws Exception {
        RouteStore store = new RouteStore(dir);
        store.save(named("Una"));
        store.load();
        store.load();
        assertEquals(1, store.all().size());
    }
}
