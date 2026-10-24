package com.judamar.hyperlink.common.storage;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Errors;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class RouteJsonTest {
    private static String specExample() throws Exception {
        try (var in = RouteJsonTest.class.getResourceAsStream("/vacasetas-storage.json")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** A schema-1 document with the given {@code segments} array text. */
    private static String doc(String segments) {
        return "{\"schemaVersion\":1,\"route\":{\"name\":\"R\",\"segments\":" + segments + "}}";
    }

    private static String twoPoints(String dimension) {
        return "{\"dimension\":\"" + dimension + "\",\"points\":[[0,64,0],[1,64,1]]}";
    }

    private static void assertRejected(String key, String json) {
        assertEquals(key, assertThrows(InvalidRouteException.class, () -> RouteJson.fromJson(json)).key(), json);
    }

    @Test
    void reads_spec_example() throws Exception {
        Route r = RouteJson.fromJson(specExample());
        assertEquals("Vacasetas-Storage", r.name());
        assertEquals(3, r.version());
        assertEquals(Route.Status.CLOSED, r.status());
        assertEquals(List.of(Dimension.OVERWORLD, Dimension.NETHER, Dimension.END),
                r.segments().stream().map(s -> s.dimension()).toList());
        assertEquals(p(100, 64, 200), r.segments().get(0).points().get(0));
        assertNotNull(r.id());
    }

    @Test
    void roundtrip_preserves_route() {
        Route draft = route("Borrador", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 0));
        for (Route r : List.of(vacasetasStorage(), draft)) {
            assertEquals(r, RouteJson.fromJson(RouteJson.toJson(r)));
        }
    }

    @Test
    void newer_schema_rejected() throws Exception {
        assertRejected(Errors.SCHEMA_NEWER, specExample().replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"));
    }

    @Test
    void schema_version_must_be_a_positive_integer() {
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":\"1\",\"route\":{}}");
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":0,\"route\":{}}");
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":1.5,\"route\":{}}");
    }

    @Test
    void malformed_input_rejected() {
        for (String bad : List.of("", "{", "[]", "null", "\"x\"", "{\"schemaVersion\":1,\"route\":[]}")) {
            assertRejected(Errors.JSON_MALFORMED, bad);
        }
    }

    @Test
    void missing_fields_rejected() {
        assertRejected(Errors.JSON_MISSING_FIELD, "{\"route\":{\"name\":\"R\",\"segments\":[]}}");
        assertRejected(Errors.JSON_MISSING_FIELD, "{\"schemaVersion\":1}");
        assertRejected(Errors.JSON_MISSING_FIELD, "{\"schemaVersion\":1,\"route\":{\"segments\":[]}}");
        assertRejected(Errors.JSON_MISSING_FIELD, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"}}");
        assertRejected(Errors.JSON_MISSING_FIELD, doc("[{\"points\":[]}]"));
        assertRejected(Errors.JSON_MISSING_FIELD, doc("[{\"dimension\":\"nether\"}]"));
    }

    @Test
    void unknown_dimension_rejected() {
        assertRejected(Errors.DIMENSION_UNKNOWN, doc("[" + twoPoints("the_nether") + "]"));
        assertRejected(Errors.DIMENSION_UNKNOWN, doc("[" + twoPoints("Nether") + "]"));
    }

    @Test
    void malformed_points_rejected() {
        for (String point : List.of("[1,2]", "[1,2,3,4]", "[1.5,2,3]", "[\"a\",2,3]", "[1,2,null]", "5", "{}")) {
            assertRejected(Errors.POINT_MALFORMED,
                    doc("[{\"dimension\":\"overworld\",\"points\":[" + point + "]}]"));
        }
    }

    @Test
    void overflowing_coordinates_rejected() {
        // 4294967396 = 2^32 + 100: getAsInt() would silently wrap it to 100.
        for (String x : List.of("3000000000", "4294967396", "-4294967396", "1e999999999", "99999999999999999999999")) {
            assertRejected(Errors.POINT_OUT_OF_RANGE,
                    doc("[{\"dimension\":\"overworld\",\"points\":[[" + x + ",64,0]]}]"));
        }
        assertRejected(Errors.POINT_OUT_OF_RANGE, doc("[{\"dimension\":\"overworld\",\"points\":[[0,320,0]]}]"));
    }

    @Test
    void integral_numbers_written_with_a_fraction_or_exponent_are_accepted() {
        Route r = RouteJson.fromJson(doc("[{\"dimension\":\"overworld\",\"points\":[[1.0,6.4e1,0],[2,64,0]]}]"));
        assertEquals(p(1, 64, 0), r.segments().get(0).points().get(0));
    }

    @Test
    void bad_optional_fields_rejected() {
        String body = "\"segments\":[" + twoPoints("overworld") + "]";
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"," + body + ",\"id\":\"nope\"}}");
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"," + body + ",\"status\":\"published\"}}");
        assertRejected(Errors.JSON_MALFORMED, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"," + body + ",\"createdAt\":\"yesterday\"}}");
        assertRejected(Errors.VERSION_INVALID, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"," + body + ",\"version\":0}}");
        assertRejected(Errors.VERSION_INVALID, "{\"schemaVersion\":1,\"route\":{\"name\":\"R\"," + body + ",\"version\":4294967297}}");
    }

    @Test
    void absent_optional_fields_get_defaults() {
        Route a = RouteJson.fromJson(doc("[" + twoPoints("overworld") + "]"));
        Route b = RouteJson.fromJson(doc("[" + twoPoints("overworld") + "]"));
        assertEquals(1, a.version());
        assertEquals(Route.Status.CLOSED, a.status());
        assertEquals(Route.NO_AUTHOR, a.authorUuid());
        assertNotEquals(a.id(), b.id());
    }

    @Test
    void bom_prefix_tolerated() throws Exception {
        assertEquals("Vacasetas-Storage", RouteJson.fromJson("﻿" + specExample()).name());
    }

    @Test
    void unknown_fields_ignored() {
        String json = "{\"schemaVersion\":1,\"extra\":true,\"route\":{\"name\":\"R\",\"color\":\"red\",\"segments\":["
                + twoPoints("overworld") + "]}}";
        assertEquals("R", RouteJson.fromJson(json).name());
    }

    @Test
    void model_rules_propagate() {
        assertRejected(Errors.SEGMENT_TOO_SHORT,
                doc("[{\"dimension\":\"overworld\",\"points\":[[0,64,0]]}]"));
        assertRejected(Errors.SEGMENT_SAME_DIMENSION,
                doc("[" + twoPoints("nether") + "," + twoPoints("nether") + "]"));
        assertRejected(Errors.NAME_EMPTY,
                "{\"schemaVersion\":1,\"route\":{\"name\":\"  \",\"segments\":[" + twoPoints("end") + "]}}");
    }
}
