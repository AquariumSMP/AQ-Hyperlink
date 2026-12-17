package com.judamar.hyperlink.common.query;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PanelCommandsTest {
    @Test
    void draft_commands() {
        assertEquals(Optional.of("hyperlink nueva Mi ruta"), PanelCommands.nueva("  Mi ruta "));
        assertEquals(Optional.of("hyperlink punto"), PanelCommands.punto());
        assertEquals(Optional.of("hyperlink tramo"), PanelCommands.tramo());
        assertEquals(Optional.of("hyperlink deshacer"), PanelCommands.deshacer());
        assertEquals(Optional.of("hyperlink terminar"), PanelCommands.terminar());
        assertEquals(Optional.of("hyperlink cancelar confirmar"), PanelCommands.cancelar());
    }

    @Test
    void renombrar_quotes_route_but_not_greedy_new_name() {
        assertEquals(Optional.of("hyperlink renombrar \"di\\\"jo \\\\ ruta\" Nuevo nombre"),
                PanelCommands.renombrar("di\"jo \\ ruta", "Nuevo nombre"));
    }

    @Test
    void route_commands() {
        assertEquals(Optional.of("hyperlink borrar \"Mi ruta\" confirmar"), PanelCommands.borrar("Mi ruta"));
        assertEquals(Optional.of("hyperlink exportar Base"), PanelCommands.exportar("Base"));
        assertEquals(Optional.of("hyperlink tramo borrar Base 2"), PanelCommands.borrarTramo("Base", 2));
    }

    @Test
    void point_commands() {
        assertEquals(Optional.of("hyperlink punto editar Base 1 3"), PanelCommands.moverAqui("Base", 1, 3));
        assertEquals(Optional.of("hyperlink punto editar Base 1 3 -10 64 20"), PanelCommands.moverA("Base", 1, 3, -10, 64, 20));
        assertEquals(Optional.of("hyperlink punto insertar Base 2 5"), PanelCommands.insertarAqui("Base", 2, 5));
        assertEquals(Optional.of("hyperlink punto borrar Base 2 5"), PanelCommands.borrarPunto("Base", 2, 5));
    }

    @Test
    void importar_quotes_file() {
        assertEquals(Optional.of("hyperlink importar \"mi ruta.json\""), PanelCommands.importar("mi ruta.json", Optional.empty()));
        assertEquals(Optional.of("hyperlink importar a.json Otra"), PanelCommands.importar("a.json", Optional.of("Otra")));
    }

    @Test
    void too_long_is_empty() {
        String longName = "\"".repeat(64); // quotes to 130 chars
        assertTrue(PanelCommands.renombrar(longName, "x".repeat(64)).isPresent()); // a real 64-char name still fits
        assertEquals(Optional.empty(), PanelCommands.importar("a".repeat(300), Optional.empty()));
        assertEquals(256, PanelCommands.MAX_LENGTH);
    }

    @Test
    void characters_the_server_kicks_for_are_never_sent() {
        assertEquals(Optional.empty(), PanelCommands.exportar("a\u00a7b"));
        assertEquals(Optional.empty(), PanelCommands.borrar("a\nb"));
    }

    @Test
    void parses_typed_coordinates() {
        assertArrayEquals(new int[] {10, 64, -5}, PanelCommands.parseXyz(" 10, 64 -5 ").orElseThrow());
        assertTrue(PanelCommands.parseXyz("10 64").isEmpty());
        assertTrue(PanelCommands.parseXyz("10 64 x").isEmpty());
        assertTrue(PanelCommands.parseXyz("10 64 99999999999").isEmpty());
    }
}
