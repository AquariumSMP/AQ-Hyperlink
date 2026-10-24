package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.storage.RouteStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RouteServiceListenerTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final Dimension OW = Dimension.OVERWORLD;

    @TempDir Path tmp;
    Path dir;
    RouteStore store;
    RouteService svc;
    List<String> events;

    @BeforeEach
    void setUp() {
        dir = tmp.resolve("routes");
        store = new RouteStore(dir);
        events = new ArrayList<>();
        svc = new RouteService(store, Clock.fixed(T0, ZoneOffset.UTC), new RouteListener() {
            @Override public void saved(Route r) { events.add("saved:" + r.name() + ":" + r.status() + ":v" + r.version()); }
            @Override public void deleted(Route r) { events.add("deleted:" + r.name() + ":" + r.status()); }
        });
    }

    @Test
    void draftLifecycleIsReported() throws IOException {
        svc.startDraft(A, "R", OW);
        svc.addPoint(A, OW, p(1, 64, 1));
        svc.addPoint(A, OW, p(2, 64, 2));
        svc.finish(A);
        assertEquals(List.of("saved:R:DRAFT:v1", "saved:R:DRAFT:v1", "saved:R:DRAFT:v1", "saved:R:CLOSED:v1"), events);
    }

    @Test
    void editsOfClosedRoutesReportTheNewVersion() throws IOException {
        store.save(vacasetasStorage());
        svc.rename(A, "Vacasetas-Storage", "Otra");
        svc.replacePoint(A, "Otra", 1, 1, p(5, 64, 5), Optional.empty());
        assertEquals(List.of("saved:Otra:CLOSED:v4", "saved:Otra:CLOSED:v5"), events);
    }

    @Test
    void deletesAreReportedWithTheRemovedRoute() throws IOException {
        store.save(vacasetasStorage());
        svc.delete(A, "Vacasetas-Storage");
        svc.startDraft(A, "Borrador", OW);
        svc.cancelDraft(A);
        assertEquals(List.of("deleted:Vacasetas-Storage:CLOSED", "saved:Borrador:DRAFT:v1", "deleted:Borrador:DRAFT"), events);
    }

    @Test
    void rejectedAndFailedOperationsReportNothing() throws IOException {
        assertThrows(InvalidRouteException.class, () -> svc.addPoint(A, OW, new Point(0, 64, 0)));
        svc.startDraft(A, "R", OW);
        events.clear();
        assertThrows(InvalidRouteException.class, () -> svc.undo(A));
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) Files.delete(f);
        }
        Files.delete(dir);
        Files.writeString(dir, "now a file");
        assertThrows(IOException.class, () -> svc.addPoint(A, OW, p(9, 64, 9)));
        assertEquals(List.of(), events);
    }
}
