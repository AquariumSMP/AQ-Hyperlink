package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.storage.RouteJson;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class RouteServiceImportExportTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final String VAC = "Vacasetas-Storage";

    @TempDir Path tmp;
    Path routesDir;
    Path exportDir;
    Path importDir;
    RouteStore store;
    RouteService svc;

    @BeforeEach
    void setUp() throws IOException {
        routesDir = tmp.resolve("routes");
        exportDir = tmp.resolve("export");
        importDir = tmp.resolve("import");
        Files.createDirectories(importDir);
        store = new RouteStore(routesDir);
        svc = new RouteService(store, Clock.fixed(T0, ZoneOffset.UTC));
        store.save(vacasetasStorage());
    }

    static String key(Executable e) {
        return assertThrows(InvalidRouteException.class, e).key();
    }

    private void write(String fileName, String content) throws IOException {
        Files.writeString(importDir.resolve(fileName), content, StandardCharsets.UTF_8);
    }

    private long routeFiles() throws IOException {
        try (Stream<Path> s = Files.list(routesDir)) {
            return s.count();
        }
    }

    @Test
    void export_writesValidJsonWithAllSegments() throws IOException {
        Path out = svc.exportRoute(A, VAC, exportDir);
        assertEquals("vacasetas-storage.json", out.getFileName().toString());
        assertEquals(vacasetasStorage(), RouteJson.fromJson(Files.readString(out)));
        try (Stream<Path> s = Files.list(exportDir)) {
            assertEquals(List.of("vacasetas-storage.json"), s.map(p -> p.getFileName().toString()).toList());
        }
    }

    @Test
    void export_fiveThousandPoints() throws IOException {
        Route big = route("Grande", Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 5_000), segOf(Dimension.NETHER, 2));
        store.save(big);
        Path out = svc.exportRoute(A, "Grande", exportDir);
        assertEquals(big, RouteJson.fromJson(Files.readString(out)));
    }

    @Test
    void export_unwritableDirectory() throws IOException {
        Path asFile = tmp.resolve("not-a-dir");
        Files.writeString(asFile, "x");
        assertThrows(IOException.class, () -> svc.exportRoute(A, VAC, asFile));
        assertEquals(vacasetasStorage(), store.get(vacasetasStorage().id()).orElseThrow());
    }

    @Test
    void export_unknownRouteAndOthersDraft() throws IOException {
        svc.startDraft(A, "Borrador", Dimension.OVERWORLD);
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.exportRoute(A, "No existe", exportDir)));
        assertEquals(Errors.ROUTE_NOT_FOUND, key(() -> svc.exportRoute(B, "Borrador", exportDir)));
        assertFalse(Files.exists(exportDir));
    }

    @Test
    void export_slugAndOverwrite() throws IOException {
        store.save(route("Mi Ruta Ñ!!", Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 2)));
        store.save(route("!!!", Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 2)));
        assertEquals("mi-ruta.json", svc.exportRoute(A, "Mi Ruta Ñ!!", exportDir).getFileName().toString());
        assertEquals("route.json", svc.exportRoute(A, "!!!", exportDir).getFileName().toString());
        svc.exportRoute(A, VAC, exportDir);
        svc.exportRoute(A, VAC, exportDir);
        try (Stream<Path> s = Files.list(exportDir)) {
            assertEquals(3, s.count());
        }
    }

    @Test
    void import_roundTripCreatesNewRouteWithSameSegments() throws IOException {
        Path out = svc.exportRoute(A, VAC, exportDir);
        UUID oldId = vacasetasStorage().id();
        svc.delete(A, VAC);
        Files.copy(out, importDir.resolve("v.json"));

        Route r = svc.importRoute(B, importDir, "v.json", Optional.empty());
        assertEquals(VAC, r.name());
        assertNotEquals(oldId, r.id());
        assertEquals(B, r.authorUuid());
        assertEquals(1, r.version());
        assertEquals(Route.Status.CLOSED, r.status());
        assertEquals(vacasetasStorage().segments(), r.segments());
        assertEquals(r, store.get(r.id()).orElseThrow());
        assertTrue(Files.exists(routesDir.resolve(r.id() + ".json")));
    }

    @Test
    void import_neverTrustsFileIdentity() throws IOException {
        Route v = vacasetasStorage();
        Route hostile = new Route(v.id(), v.name(), A, Route.Status.CLOSED, 99, T0, T0, v.segments());
        write("h.json", RouteJson.toJson(hostile));
        assertEquals(Errors.NAME_TAKEN, key(() -> svc.importRoute(B, importDir, "h.json", Optional.empty())));
        Route r = svc.importRoute(B, importDir, "h.json", Optional.of("Nueva"));
        assertNotEquals(v.id(), r.id());
        assertEquals(1, r.version());
        assertEquals(v, store.get(v.id()).orElseThrow());
        assertEquals(2, store.all().size());
    }

    @Test
    void import_rejectsMalformedAndInvalidContentAndCreatesNothing() throws IOException {
        long before = routeFiles();
        write("bad.json", "{ not json");
        assertEquals(Errors.JSON_MALFORMED, key(() -> svc.importRoute(A, importDir, "bad.json", Optional.empty())));
        write("empty.json", "{}");
        String k = key(() -> svc.importRoute(A, importDir, "empty.json", Optional.empty()));
        assertTrue(k.equals(Errors.JSON_MISSING_FIELD) || k.equals(Errors.JSON_MALFORMED), k);
        write("short.json", "{\"schemaVersion\":1,\"route\":{\"name\":\"Corta\",\"status\":\"closed\","
                + "\"segments\":[{\"dimension\":\"overworld\",\"points\":[[1,64,1]]}]}}");
        assertEquals(Errors.SEGMENT_TOO_SHORT, key(() -> svc.importRoute(A, importDir, "short.json", Optional.empty())));
        assertEquals(1, store.all().size());
        assertEquals(before, routeFiles());
    }

    @Test
    void import_nameTakenIsRejectedInAnyCase_orReplacedByNewName() throws IOException {
        Route v = vacasetasStorage();
        write("otra-mayuscula.json", RouteJson.toJson(new Route(UUID.randomUUID(), "VACASETAS-STORAGE", A,
                Route.Status.CLOSED, 1, T0, T0, v.segments())));
        assertEquals(Errors.NAME_TAKEN, key(() -> svc.importRoute(A, importDir, "otra-mayuscula.json", Optional.empty())));
        assertEquals("Otro", svc.importRoute(A, importDir, "otra-mayuscula.json", Optional.of("Otro")).name());
    }

    @Test
    void import_newerSchemaRejected() throws IOException {
        write("n.json", RouteJson.toJson(vacasetasStorage()).replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"));
        assertEquals(Errors.SCHEMA_NEWER, key(() -> svc.importRoute(A, importDir, "n.json", Optional.of("Nueva"))));
    }

    @Test
    void import_badFileNames() throws IOException {
        Files.createDirectory(importDir.resolve("carpeta.json"));
        for (String bad : new String[] {"../x.json", "/etc/passwd", "a/b.json", "a\\b.json", "", "x.txt", ".json", "x.json\0"}) {
            assertEquals(Errors.FILE_NAME_INVALID, key(() -> svc.importRoute(A, importDir, bad, Optional.empty())), "name: " + bad);
        }
        assertEquals(Errors.FILE_NOT_FOUND, key(() -> svc.importRoute(A, importDir, "carpeta.json", Optional.empty())));
        assertEquals(Errors.FILE_NOT_FOUND, key(() -> svc.importRoute(A, importDir, "no-existe.json", Optional.empty())));
        assertEquals(1, store.all().size());
    }

    @Test
    void import_fileTooBigIsRejectedBeforeReading() throws IOException {
        Files.write(importDir.resolve("grande.json"), new byte[9 * 1024 * 1024]);
        assertEquals(Errors.FILE_TOO_BIG, key(() -> svc.importRoute(A, importDir, "grande.json", Optional.empty())));
    }

    @Test
    void import_zeroByteAndNonUtf8Files() throws IOException {
        Files.write(importDir.resolve("cero.json"), new byte[0]);
        assertEquals(Errors.JSON_MALFORMED, key(() -> svc.importRoute(A, importDir, "cero.json", Optional.empty())));
        Files.write(importDir.resolve("latin1.json"), new byte[] {(byte) 0xE9, (byte) 0xFF, '{'});
        assertEquals(Errors.JSON_MALFORMED, key(() -> svc.importRoute(A, importDir, "latin1.json", Optional.empty())));
    }

    @Test
    void import_failedWriteKeepsStoreUnchanged() throws IOException {
        write("v.json", RouteJson.toJson(vacasetasStorage()));
        try (Stream<Path> s = Files.list(routesDir)) {
            for (Path f : s.toList()) Files.delete(f);
        }
        Files.delete(routesDir);
        Files.writeString(routesDir, "now a file");
        assertThrows(IOException.class, () -> svc.importRoute(A, importDir, "v.json", Optional.of("Nueva")));
        assertEquals(1, store.all().size());
    }
}
