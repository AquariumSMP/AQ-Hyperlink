# Panel de rutas y mapa propio Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Everything `/hyperlink` does can be done from buttons in an extended route panel with its own schematic map. The panel opens with a key, with `/hyperlink` and from a button on Xaero's World Map. Phase 2 (protocol v2) shows the author's draft and the server's replies in the panel.

**Architecture:** Phase 1 changes only the client. Buttons build the existing command strings in a pure class (`PanelCommands`) and send them with `ClientPlayNetworkHandler.sendChatCommand`, so the server code stays as it is. The map is a pure projection (`MapProjection`) fed by the existing `RouteLines`, and it draws through the existing `RouteDraw.submit`. Phase 2 adds two server-to-client packets, `draft` and `reply`. Buttons still send commands, and the pure helpers `DraftPacket`, `DraftActions` and `RouteLines.dashes` hold the logic.

**Tech Stack:** Java 17, Fabric Loader 0.19.5, Fabric API 0.87.2+1.19.4 (screen-api-v1 `ScreenEvents`/`Screens`, key-binding-api-v1 `KeyBindingHelper`, client tick events), Yarn 1.19.4+build.2, vanilla widgets (`ButtonWidget`, `TextFieldWidget`, `AlwaysSelectedEntryListWidget`, `ConfirmScreen`), JUnit 5.10. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-16-panel-rutas-design.md` (both phases approved).

## Global Constraints

- Minecraft 1.19.4 only; no other Xaero's or Minecraft versions.
- No new libraries: Minecraft widgets only. "Widgets de Minecraft, sin librerías nuevas."
- The panel does not pause the game: `shouldPause()` returns `false`.
- Commands keep working the same way. The `/hyperlink` subcommand names are the existing Spanish ones (`nueva`, `punto`, `tramo`, `deshacer`, `terminar`, `cancelar confirmar`, `renombrar`, `borrar ... confirmar`, `exportar`, `importar`, `punto editar|insertar|borrar`, `tramo borrar`).
- Activate and Deactivate stay local `Catalog` calls. They send no command.
- A chat command is at most 256 characters (vanilla limit). A command that would be longer is not sent.
- All texts go in `es_es.json`. `en_us.json` is generated from it at build time and must not be edited.
- The panel works with keyboard and narrator, like vanilla widgets, and is usable at 320×240 (large GUI scale).
- Xaero's stays optional: no compile-time dependency, and the button is matched by the class name `xaero.map.gui.GuiMap`.
- Phase 1 ships alone with `Protocol.VERSION = 1`. Only Phase 2 bumps it to `2`.
- Drafts reach only their author (RN-003). Any player may manage routes (no admin check).
- No particles and no world line (dropped by the user).

## Review Focus

- **A route name with spaces, quotes or backslashes**, e.g. `di"jo \ ruta`. Every button must produce a command Brigadier parses back to the same name. Pinned in Task 1 (`renombrar_quotes_route_but_not_greedy_new_name`, `importar_quotes_file`).
- **A name or file that makes the command longer than 256 characters.** The button must do nothing and say why, instead of sending a truncated or failing command. Pinned in Task 1 (`too_long_is_empty`).
- **A route with a single point, or all points at the same x/z, in the panel map** (zero extent). It must not divide by zero or draw NaN. Pinned in Task 2 (`single_point_is_centred_with_finite_scale`).
- **A draft whose current segment is empty (just after `nueva` or `tramo`).** The draft drawing must not index `xs()[0]` of an empty polyline, which the current Xaero's marker loop would do. Pinned in Task 9 (`dashes_of_empty_and_single_point_lines_are_empty`) and by a guard in the draw loops.
- **A malformed or oversized `draft`/`reply` packet from an older or hostile server.** It must be logged and ignored, never crash, like the existing receivers. Pinned in Task 7 (`decode_rejects_garbage`).

---

## File Structure

| File | Phase | Role |
|---|---|---|
| `common/query/PanelCommands.java` (new) | 1 | Pure: builds each `/hyperlink` command string, without the leading slash, ≤256 chars |
| `common/geom/MapProjection.java` (new) | 1 | Pure: fits world x/z of a dimension's polylines (and the player) into a screen box |
| `client/screen/RouteListScreen.java` (modify) | 1 | The panel: list, map, buttons, mode gating |
| `client/screen/RouteMapWidget.java` (new) | 1 | Draws the schematic map in a rectangle |
| `client/screen/TextPromptScreen.java` (new) | 1 | One text field + OK/Cancel, used by Nueva, Renombrar, Importar, "Mover a x y z" |
| `client/screen/EditRouteScreen.java` (new) | 1 | Segments/points of one route and the edit buttons |
| `client/screen/PanelActions.java` (new) | 1 | Sends a `PanelCommands` result, or shows the "too long" text |
| `client/xaero/RouteDraw.java` (modify) | 1/2 | Becomes `public`; Phase 2 adds a draft colour |
| `client/HyperlinkClient.java` (modify) | 1/2 | Key bindings, Xaero button, Phase 2 receivers |
| `client/state/ClientState.java` (modify) | 1/2 | `canModify()`; Phase 2 `draft()`, `lastReply()` |
| `common/model/Msg.java`, `assets/hyperlink/lang/es_es.json` (modify) | 1/2 | New GUI texts |
| `common/net/Protocol.java`, `common/net/DraftPacket.java` (new), `common/edit/DraftActions.java` (new) | 2 | v2 packets and pure decisions |
| `server/RouteSync.java`, `server/HyperlinkCommands.java`, `server/HyperlinkServer.java` (modify) | 2 | Send `draft` and `reply` |
| `common/geom/RouteLines.java` (modify) | 2 | `dashes(...)` |
| `client/xaero/XaeroWorldMap.java`, `client/xaero/XaeroMinimap.java` (modify) | 2 | Also draw the draft, dashed |

All paths are under `src/main/java/com/judamar/hyperlink/` unless they start with `assets/` (`src/main/resources/`). Tests are under `src/test/java/com/judamar/hyperlink/`.

---

# Phase 1: panel (protocol v1, server unchanged)

### Task 1: Command strings for the buttons

**Files:**
- Create: `src/main/java/com/judamar/hyperlink/common/query/PanelCommands.java`
- Test: `src/test/java/com/judamar/hyperlink/common/query/PanelCommandsTest.java`

**Interfaces:**
- Consumes: `RouteQuery.quote(String) -> String` (existing).
- Produces, all `public static Optional<String>`: the command **without** the leading `/` (the form `sendChatCommand` takes). Empty when the result is longer than `MAX_LENGTH`.
  - `public static final int MAX_LENGTH = 256;`
  - `nueva(String name)`, `punto()`, `tramo()`, `deshacer()`, `terminar()`, `cancelar()` (→ `hyperlink cancelar confirmar`)
  - `renombrar(String route, String newName)`, `borrar(String route)` (→ `... borrar <q> confirmar`), `exportar(String route)`
  - `importar(String file, Optional<String> newName)`
  - `moverAqui(String route, int segment, int point)` (→ `punto editar <q> s n`)
  - `moverA(String route, int segment, int point, int x, int y, int z)`
  - `insertarAqui(String route, int segment, int point)`, `borrarPunto(String route, int segment, int point)`, `borrarTramo(String route, int segment)`
- Rule: arguments that are `StringArgumentType.string()` (`ruta`, `archivo`) go through `quote`. Greedy ones (`nombre`, `nuevo`) go in raw after `strip()`.

- [ ] **Step 1: Write the failing test**

```java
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
}
```

- [ ] **Step 2: Run the test and check that it fails**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.query.PanelCommandsTest'`
Expected: FAIL, compilation error "cannot find symbol PanelCommands".

- [ ] **Step 3: Implement `PanelCommands`**

Use one private `Optional<String> of(String... parts)` that joins with a space and returns empty above `MAX_LENGTH`.

- [ ] **Step 4: Run the test and check that it passes**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.query.PanelCommandsTest'`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/common/query/PanelCommands.java src/test/java/com/judamar/hyperlink/common/query/PanelCommandsTest.java
git commit -m "feat: build /hyperlink command strings for the panel buttons"
```

### Task 2: Map projection

**Files:**
- Create: `src/main/java/com/judamar/hyperlink/common/geom/MapProjection.java`
- Test: `src/test/java/com/judamar/hyperlink/common/geom/MapProjectionTest.java`

**Interfaces:**
- Consumes: `Polyline(int[] xs, int[] zs)` (existing).
- Produces:
  - `public record MapProjection(double centerX, double centerZ, double scale, int boxX, int boxY, int boxW, int boxH)`. `scale` is screen pixels per block and is always finite and > 0.
  - `public static MapProjection fit(List<Polyline> lines, OptionalDouble playerX, OptionalDouble playerZ, int boxX, int boxY, int boxW, int boxH, int margin)`: the bounding box of every point (and the player when present) is centred and scaled uniformly to fit inside the box minus `margin`. North (−z) is up. A zero extent uses a minimum span of `MIN_SPAN_BLOCKS = 16`. No points at all gives scale 1, centred on the player or on 0,0.
  - `public double screenX(double worldX)` = `boxX + boxW/2.0 + (worldX - centerX) * scale`; `public double screenY(double worldZ)` likewise with `boxY`, `boxH`, `centerZ`.
  - `public boolean contains(double sx, double sy)`: inside the box. The player arrow is drawn only when it is inside.

- [ ] **Step 1: Write the failing test**

```java
package com.judamar.hyperlink.common.geom;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class MapProjectionTest {
    private static final OptionalDouble NONE = OptionalDouble.empty();

    @Test
    void fits_bounding_box_with_north_up() {
        Polyline line = new Polyline(new int[] {0, 100}, new int[] {0, -50});
        MapProjection p = MapProjection.fit(List.of(line), NONE, NONE, 10, 20, 120, 120, 10);
        assertEquals(1.0, p.scale(), 1e-9); // 100 blocks into 120 - 2*10 px
        assertEquals(20.0, p.screenX(0), 1e-9);
        assertEquals(120.0, p.screenX(100), 1e-9);
        assertTrue(p.screenY(-50) < p.screenY(0), "north (-z) is up");
        assertEquals(80.0, (p.screenY(-50) + p.screenY(0)) / 2, 1e-9); // centred vertically
    }

    @Test
    void player_extends_the_box() {
        Polyline line = new Polyline(new int[] {0, 10}, new int[] {0, 0});
        MapProjection p = MapProjection.fit(List.of(line), OptionalDouble.of(200), OptionalDouble.of(0), 0, 0, 100, 100, 0);
        assertTrue(p.contains(p.screenX(200), p.screenY(0)));
        assertTrue(p.contains(p.screenX(0), p.screenY(0)));
    }

    @Test
    void single_point_is_centred_with_finite_scale() {
        Polyline one = new Polyline(new int[] {5}, new int[] {7});
        MapProjection p = MapProjection.fit(List.of(one), NONE, NONE, 0, 0, 80, 80, 4);
        assertTrue(Double.isFinite(p.scale()) && p.scale() > 0);
        assertEquals(40.0, p.screenX(5), 1e-9);
        assertEquals(40.0, p.screenY(7), 1e-9);
    }

    @Test
    void nothing_to_show_is_identity_around_origin() {
        MapProjection p = MapProjection.fit(List.of(), NONE, NONE, 0, 0, 80, 80, 4);
        assertEquals(1.0, p.scale(), 1e-9);
        assertEquals(40.0, p.screenX(0), 1e-9);
    }

    @Test
    void far_coordinates_stay_finite() {
        Polyline far = new Polyline(new int[] {-30_000_000, 30_000_000}, new int[] {-30_000_000, 30_000_000});
        MapProjection p = MapProjection.fit(List.of(far), NONE, NONE, 0, 0, 100, 100, 0);
        assertEquals(0.0, p.screenX(-30_000_000), 1e-6);
        assertEquals(100.0, p.screenY(30_000_000), 1e-6);
    }
}
```

- [ ] **Step 2: Run the test and check that it fails**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.geom.MapProjectionTest'`
Expected: FAIL, "cannot find symbol MapProjection".

- [ ] **Step 3: Implement `MapProjection`**, following the interface above. Do the extent arithmetic in `double` so the ±30M range does not overflow.

- [ ] **Step 4: Run the test and check that it passes.** Same command. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/common/geom/MapProjection.java src/test/java/com/judamar/hyperlink/common/geom/MapProjectionTest.java
git commit -m "feat: fit a route's polylines into a screen box, north up"
```

### Task 3: The panel (list, buttons, prompts, confirmations, gating)

**Files:**
- Modify: `src/main/java/com/judamar/hyperlink/client/screen/RouteListScreen.java`
- Create: `src/main/java/com/judamar/hyperlink/client/screen/TextPromptScreen.java`, `src/main/java/com/judamar/hyperlink/client/screen/PanelActions.java`
- Modify: `src/main/java/com/judamar/hyperlink/client/state/ClientState.java`, `src/main/java/com/judamar/hyperlink/common/model/Msg.java`, `src/main/resources/assets/hyperlink/lang/es_es.json`
- Test: existing `LangKeysTest` (it covers the new `Msg` keys automatically)

**Interfaces:**
- Consumes: `PanelCommands.*` (Task 1), `Catalog.activate/deactivate/active` (existing), vanilla `net.minecraft.client.gui.screen.ConfirmScreen(BooleanConsumer, Text, Text)` for confirmations.
- Produces:
  - `ClientState.canModify() -> boolean`: `mode() == ClientMode.SYNCED`.
  - `PanelActions.send(MinecraftClient client, Optional<String> command) -> boolean`: sends with `client.player.networkHandler.sendChatCommand(cmd)`. When the command is empty, it shows `Msg.GUI_TOO_LONG` in red with `player.sendMessage` and returns false.
  - `TextPromptScreen(Screen parent, Text title, String initial, int maxLength, Consumer<String> onOk)`: one `TextFieldWidget` with `setMaxLength(maxLength)`, OK and Cancel buttons, Enter = OK. Both buttons return to `parent`, except when `onOk` opens another screen itself.
  - `RouteListScreen` keeps its public no-arg constructor and keeps `@Override shouldPause() -> false`. It adds a package-private `Optional<Route> selected()`.
  - New `Msg` keys (prefix `hyperlink.msg.gui_`): `GUI_NEW`, `GUI_IMPORT`, `GUI_EDIT`, `GUI_RENAME`, `GUI_EXPORT`, `GUI_DELETE`, `GUI_CREATION`, `GUI_POINT_HERE`, `GUI_SEGMENT`, `GUI_UNDO`, `GUI_FINISH`, `GUI_CANCEL`, `GUI_OK`, `GUI_CONFIRM_DELETE` (`%s` = route), `GUI_CONFIRM_CANCEL`, `GUI_CONFIRM_DELETE_SEGMENT` (`%s` tramo, `%s` route), `GUI_PROMPT_NAME`, `GUI_PROMPT_FILE`, `GUI_PROMPT_XYZ`, `GUI_TOO_LONG`, `GUI_BAD_XYZ`, `GUI_OPEN_PANEL` (Xaero's button label "Hyperlink").

Layout: the list is on the left half and the map (Task 4) on the right half, between the search row and the button rows. At 320×240 that leaves rows of four 74-px buttons. Each button's label must fit at 74 px; check `textRenderer.getWidth`.

Behaviour, matching the spec:
- The search field, Nueva and Importar are on the top row. Below the list come Activar, Desactivar, Editar, Renombrar, Exportar, Borrar. Then come the "Creación:" buttons (Punto aquí, Tramo, Deshacer, Terminar, Cancelar) and Cerrar.
- Activar and Desactivar call `catalog` directly, as today. Activar no longer closes the panel, so the map updates in place.
- Borrar and Cancelar open `ConfirmScreen` first. On yes they send the `... confirmar` command and return to the panel.
- Nueva, Renombrar and Importar open `TextPromptScreen` (max length `Route.MAX_NAME` for names, 255 for the file name). Importar takes only the file name; `newName` is `Optional.empty()`.
- Punto aquí and Tramo send the command, then `close()`.
- When `!ClientState.canModify()`, every button that sends a command is `active = false`. The existing `GUI_NO_SERVER_MOD` notice stays. Activar and Desactivar stay usable.
- Buttons that need a selected route are inactive with no selection. The creation buttons are always active when `canModify()`.

- [ ] **Step 1: Add the `Msg` constants and their `es_es.json` texts, then run the language test**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.model.LangKeysTest'`
Expected: PASS (it fails if any new key has no Spanish text).

- [ ] **Step 2: Implement `ClientState.canModify`, `PanelActions`, `TextPromptScreen` and the new `RouteListScreen` layout and behaviour above**

- [ ] **Step 3: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`, all tests green.

- [ ] **Step 4: In-game check (singleplayer, `./gradlew runClient`)**

Do these with GUI scale "Grande" at a 640×480 window (320×240 GUI):
- `/hyperlink` opens the panel.
- Nueva "Mi ruta", then Punto aquí: the panel closes and the chat shows the server's reply.
- Walk, `/hyperlink` again, Punto aquí, then Terminar: the route appears in the list.
- Renombrar works on the name `di"jo`.
- Borrar asks before deleting.
- On a vanilla server (`runServer` without the mod is not available: use a plain vanilla 1.19.4 server), the modifying buttons are greyed out.
- Tab and the arrow keys reach every button, and the narrator reads the labels.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/client src/main/java/com/judamar/hyperlink/common/model/Msg.java src/main/resources/assets/hyperlink/lang/es_es.json
git commit -m "feat: route panel with buttons for every /hyperlink command"
```

### Task 4: Own map in the panel

**Files:**
- Create: `src/main/java/com/judamar/hyperlink/client/screen/RouteMapWidget.java`
- Modify: `src/main/java/com/judamar/hyperlink/client/xaero/RouteDraw.java` (class and `submit`, `LINE_WIDTH_PX`, `MARKER_HALF_PX` become `public`)
- Modify: `src/main/java/com/judamar/hyperlink/client/screen/RouteListScreen.java`, `Msg.java`, `es_es.json` (keys `GUI_DIM_OVERWORLD_SHORT` "Over", `GUI_DIM_NETHER_SHORT` "Nether", `GUI_DIM_END_SHORT` "End", `GUI_MAP_EMPTY`)

**Interfaces:**
- Consumes: `MapProjection.fit(...)` (Task 2), `RouteLines.forDimension(Route, Dimension)`, `RouteLines.lineQuads(Polyline, double camX, double camZ, double halfWidth, float[] out, int at)` (existing), `RouteDraw.submit(Matrix4f, float[], int, float[], int)`.
- Produces: `final class RouteMapWidget` with
  - `RouteMapWidget(int x, int y, int width, int height)`
  - `void show(Optional<Route> route, Dimension dimension)`
  - `void render(MatrixStack matrices, TextRenderer text, float tickDelta)`

Drawing: the route is the list selection, else the active route. Three small buttons (Over, Nether, End) choose the dimension; it defaults to the player's dimension. Push the matrix, translate to `projection.screenX(centerX)`/`screenY(centerZ)`, scale by `projection.scale()`, and submit `lineQuads` with `camX = centerX`, `camZ = centerZ` and `halfWidth = RouteDraw.LINE_WIDTH_PX / 2.0 / scale`. Draw "I" at the first point of the route's first polyline and "F" at the last point of its last polyline with `textRenderer.drawWithShadow`. Letters make the ends distinguishable without colour. Draw small `DrawableHelper.fill` squares for the other points. The player is drawn when `Dimension.fromWorldId(player.world)` equals the shown dimension and `projection.contains`: push, translate, `matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(player.getYaw(tickDelta) + 180))`, and a triangle drawn as a degenerate quad via `RouteDraw`-style submit (or `DrawableHelper.fill` steps). Use `enableScissor(x, y, x+w, y+h)` around the drawing. With nothing to show, draw `GUI_MAP_EMPTY` centred.

- [ ] **Step 1: Implement `RouteMapWidget`, make `RouteDraw` public and place the widget plus the dimension buttons in `RouteListScreen`**

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: In-game check**

- Select the 3-dimension route: lines, I and F show up, Over/Nether/End switch segments, and the arrow turns when you turn.
- A route with a single point per segment in the chosen dimension draws without errors.
- Test both with Xaero's installed and without it (remove the jars from `run/mods`).

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/client src/main/java/com/judamar/hyperlink/common/model/Msg.java src/main/resources/assets/hyperlink/lang/es_es.json
git commit -m "feat: schematic route map inside the panel"
```

### Task 5: Edit sub-screen

**Files:**
- Create: `src/main/java/com/judamar/hyperlink/client/screen/EditRouteScreen.java`
- Modify: `RouteListScreen.java` (the Editar button opens it), `Msg.java`, `es_es.json` (keys `GUI_EDIT_TITLE` `%s`, `GUI_MOVE_HERE`, `GUI_MOVE_TO`, `GUI_INSERT_HERE`, `GUI_DELETE_POINT`, `GUI_DELETE_SEGMENT`, `GUI_POINT_ROW` `%s %s: %s, %s, %s`)

**Interfaces:**
- Consumes: `PanelCommands.moverAqui/moverA/insertarAqui/borrarPunto/borrarTramo` (Task 1), `PanelActions.send` (Task 3), `TextPromptScreen` (Task 3), `ConfirmScreen`.
- Produces: `EditRouteScreen(Screen parent, UUID routeId)`, with `shouldPause() -> false`. It re-reads the route from `ClientState.catalog().get(routeId)` when `catalog.revision()` changes, and goes back to `parent` when the route is gone.

Behaviour:
- An `AlwaysSelectedEntryListWidget` with one row per point, labelled "Tramo s · n: x, y, z" and grouped by segment. Indexes are 1-based.
- Mover aquí, Mover a x y z, Borrar punto and Borrar tramo need a selected point (Borrar tramo uses that point's segment).
- Insertar aquí inserts before the selected point (`n`). With no selection it appends to the last segment (`size + 1`).
- "Mover a x y z" uses a `TextPromptScreen` that parses three integers separated by spaces or commas. Bad input shows `GUI_BAD_XYZ` and sends nothing.
- Borrar tramo asks first with `GUI_CONFIRM_DELETE_SEGMENT`.
- All buttons are inactive when `!ClientState.canModify()`.

- [ ] **Step 1: Implement `EditRouteScreen`**

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: In-game check**

For each of Mover aquí, Mover a `10 64 -5`, Insertar aquí (with and without a selection), Borrar punto and Borrar tramo, check that the list and the map update after the server's reply.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/client src/main/java/com/judamar/hyperlink/common/model/Msg.java src/main/resources/assets/hyperlink/lang/es_es.json
git commit -m "feat: edit a finished route's points and segments from the panel"
```

### Task 6: Keys and the Xaero's World Map button

**Files:**
- Modify: `src/main/java/com/judamar/hyperlink/client/HyperlinkClient.java`, `es_es.json` (keys `key.hyperlink.open_panel` "Abrir panel de Hyperlink", `key.hyperlink.add_point` "Añadir punto aquí", `key.categories.hyperlink` "Hyperlink"; they are outside `Msg` because vanilla `KeyBinding` takes the key strings directly)

**Interfaces:**
- Consumes: `KeyBindingHelper.registerKeyBinding(KeyBinding)` (`net.fabricmc.fabric.api.client.keybinding.v1`), `new KeyBinding(String, InputUtil.Type.KEYSYM, int, String)`, `ClientTickEvents.END_CLIENT_TICK`, `ScreenEvents.AFTER_INIT`, `Screens.getButtons(Screen) -> List<ClickableWidget>`, `PanelCommands.punto()`, `PanelActions.send`.
- Produces: nothing used by later tasks.

Behaviour:
- "Abrir panel" defaults to `GLFW.GLFW_KEY_H`. On `while (key.wasPressed())` with `client.currentScreen == null`, call `client.setScreen(new RouteListScreen())`. This works without a server mod: the panel still shows the local catalog and the map.
- "Añadir punto aquí" defaults to `InputUtil.UNKNOWN_KEY.getCode()` (unassigned). When `ClientState.canModify()`, it sends `PanelCommands.punto()`.
- Xaero's button: in `AFTER_INIT`, if `screen.getClass().getName().equals("xaero.map.gui.GuiMap")`, add `ButtonWidget` "Hyperlink" (`GUI_OPEN_PANEL`) at the bottom-left (`x = 4`, `y = scaledHeight - 24`, 70×20) to `Screens.getButtons(screen)`. Its action is `client.setScreen(new RouteListScreen())`. Any other class adds nothing. Wrap the body in `try/catch (RuntimeException | LinkageError)`, log once and continue, like `XaeroWorldMap`.

- [ ] **Step 1: Register both keys, the tick handler and the `AFTER_INIT` handler**

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: In-game check**

- `H` opens the panel. Both keys appear under "Hyperlink" in Controles and can be rebound.
- The bound add-point key adds a point.
- Open Xaero's World Map (`M`): the "Hyperlink" button is there, does not cover Xaero's own buttons, and opens the panel.
- Without Xaero's installed nothing changes and nothing is logged as an error.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/client/HyperlinkClient.java src/main/resources/assets/hyperlink/lang/es_es.json
git commit -m "feat: panel key, add-point key and a Hyperlink button on Xaero's map"
```

Phase 1 is shippable here: `./gradlew build` is green, and the protocol is still v1.

---

# Phase 2: draft and replies in the panel (protocol v2)

### Task 7: Protocol v2 and the pure packet helpers

**Files:**
- Modify: `src/main/java/com/judamar/hyperlink/common/net/Protocol.java`
- Create: `src/main/java/com/judamar/hyperlink/common/net/DraftPacket.java`, `src/main/java/com/judamar/hyperlink/common/edit/DraftActions.java`
- Test: `src/test/java/com/judamar/hyperlink/common/net/DraftPacketTest.java`, `src/test/java/com/judamar/hyperlink/common/edit/DraftActionsTest.java`, modify `src/test/java/com/judamar/hyperlink/common/net/HandshakeTest.java`

**Interfaces:**
- Consumes: `RouteJson.toJson(Route) -> String`, `RouteJson.fromJson(String) -> Route` (throws `InvalidRouteException`), `Protocol.MAX_ROUTE_JSON`.
- Produces:
  - `Protocol.VERSION = 2`.
  - `Protocol.DRAFT = new Identifier("hyperlink", "draft")`. Server → author: a string, `""` for no draft, otherwise the draft's `RouteJson`.
  - `Protocol.REPLY = new Identifier("hyperlink", "reply")`. Server → player: `boolean error`, then `Text` (`buf.writeText`).
  - `DraftPacket.encode(Optional<Route> draft) -> String`. It throws `IllegalArgumentException` for a non-draft route.
  - `DraftPacket.decode(String body) -> Optional<Route>`: `""` gives empty. It throws `InvalidRouteException` for bad JSON or for a CLOSED route.
  - `record DraftActions(boolean start, boolean point, boolean segment, boolean undo, boolean finish, boolean cancel)` with `static DraftActions of(Optional<Route> draft)`. It mirrors `RouteService`: without a draft only `start`. With a draft, `point` and `cancel` are always true. `segment` needs the last segment to have ≥ `Route.MIN_POINTS_PER_CLOSED_SEGMENT` points. `undo` needs the last segment to be non-empty or more than one segment. `finish` needs every segment to have ≥ 2 points.

- [ ] **Step 1: Write the failing tests**

```java
package com.judamar.hyperlink.common.net;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Route;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DraftPacketTest {
    @Test
    void round_trip_and_empty() {
        Route draft = route("Borrador", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2), seg(Dimension.NETHER));
        assertEquals(Optional.of(draft), DraftPacket.decode(DraftPacket.encode(Optional.of(draft))));
        assertEquals("", DraftPacket.encode(Optional.empty()));
        assertEquals(Optional.empty(), DraftPacket.decode(""));
    }

    @Test
    void closed_routes_are_never_drafts() {
        assertThrows(IllegalArgumentException.class, () -> DraftPacket.encode(Optional.of(vacasetasStorage())));
        String closed = com.judamar.hyperlink.common.storage.RouteJson.toJson(vacasetasStorage());
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode(closed));
    }

    @Test
    void decode_rejects_garbage() {
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode("{"));
        assertThrows(InvalidRouteException.class, () -> DraftPacket.decode("null"));
    }
}
```

```java
package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DraftActionsTest {
    @Test
    void no_draft_only_start() {
        assertEquals(new DraftActions(true, false, false, false, false, false), DraftActions.of(Optional.empty()));
    }

    @Test
    void fresh_draft() {
        Route d = route("d", Route.Status.DRAFT, seg(Dimension.OVERWORLD));
        assertEquals(new DraftActions(false, true, false, false, false, true), DraftActions.of(Optional.of(d)));
    }

    @Test
    void two_points_can_close_segment_and_finish() {
        Route d = route("d", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2));
        assertEquals(new DraftActions(false, true, true, true, true, true), DraftActions.of(Optional.of(d)));
    }

    @Test
    void empty_trailing_segment_can_undo_but_not_finish() {
        Route d = route("d", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2), seg(Dimension.NETHER));
        assertEquals(new DraftActions(false, true, false, true, false, true), DraftActions.of(Optional.of(d)));
    }
}
```

In `HandshakeTest`, rename `this_build_speaks_protocol_1` to `this_build_speaks_protocol_2`, change it to `assertEquals(2, Protocol.VERSION)`, and add `assertEquals("hyperlink:draft", Protocol.DRAFT.toString()); assertEquals("hyperlink:reply", Protocol.REPLY.toString());`.

- [ ] **Step 2: Run the tests and check that they fail**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.net.*' --tests 'com.judamar.hyperlink.common.edit.DraftActionsTest'`
Expected: FAIL, "cannot find symbol DraftPacket / DraftActions / Protocol.DRAFT".

- [ ] **Step 3: Implement the `Protocol` constants, `DraftPacket` and `DraftActions`**

- [ ] **Step 4: Run the tests and check that they pass.** Same command. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/common src/test/java/com/judamar/hyperlink/common
git commit -m "feat: protocol v2 draft and reply packets"
```

### Task 8: Server sends `draft` and `reply`

**Files:**
- Modify: `src/main/java/com/judamar/hyperlink/server/RouteSync.java`, `src/main/java/com/judamar/hyperlink/server/HyperlinkServer.java`, `src/main/java/com/judamar/hyperlink/server/HyperlinkCommands.java`

**Interfaces:**
- Consumes: `DraftPacket.encode` (Task 7), `RouteStore.draftOf(UUID) -> Optional<Route>` (existing), `Protocol.DRAFT`, `Protocol.REPLY`.
- Produces: package-private `boolean RouteSync.isSynced(UUID player)` and `void RouteSync.sendDraft(ServerPlayerEntity player, Optional<Route> draft)`.

Behaviour:
- `RouteSync.add(...)` also sends `sendDraft(player, store.draftOf(player))`. Pass the draft as an extra parameter from `HyperlinkServer`'s handshake handler, which already holds `routes`.
- In `saved(route)` and `deleted(route)`: if the author (`route.authorUuid()`) is synced and online, send their current draft. That is `Optional.of(route)` when `saved` gets a DRAFT, and `Optional.empty()` when `saved` gets a CLOSED route with the same id as a draft just finished, or when `deleted` gets a DRAFT. It goes only to the author (RN-003). The existing CLOSED broadcast is unchanged.
- In `HyperlinkCommands.run`: after `sendFeedback(reply)` or `sendError(...)`, when `HyperlinkServer` reports the player as synced, send a `REPLY` with `(false, reply)` or `(true, errorText)`. Build the error text once and use it for both. A `null` reply (relay) sends nothing.

- [ ] **Step 1: Implement**

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`, `RouteServiceListenerTest` still green.

- [ ] **Step 3: Commit**

```bash
git add src/main/java/com/judamar/hyperlink/server
git commit -m "feat: server sends the author's draft and command replies to modded clients"
```

### Task 9: Client shows the draft and replies, and draws the draft dashed

**Files:**
- Modify: `src/main/java/com/judamar/hyperlink/common/geom/RouteLines.java`
- Test: `src/test/java/com/judamar/hyperlink/common/geom/RouteLinesTest.java` (add tests)
- Modify: `client/HyperlinkClient.java`, `client/state/ClientState.java`, `client/screen/RouteListScreen.java`, `client/screen/RouteMapWidget.java`, `client/screen/EditRouteScreen.java`, `client/xaero/RouteDraw.java`, `client/xaero/XaeroWorldMap.java`, `client/xaero/XaeroMinimap.java`, `Msg.java`, `es_es.json` (keys `GUI_DRAFT_STATUS` `%s · tramo %s · %s punto(s)`, `GUI_NO_DRAFT`)

**Interfaces:**
- Consumes: `DraftPacket.decode`, `DraftActions.of` (Task 7).
- Produces:
  - `public static List<Polyline> RouteLines.dashes(Polyline line, double dash, double gap)`: splits the line into polylines of length `dash` separated by `gap` (in blocks), following the path. Lines with fewer than 2 points give an empty list.
  - `ClientState.draft() -> Optional<Route>` and `setDraft(Optional<Route>)`, render thread. They are cleared on join and disconnect. `ClientState.lastReply() -> Optional<Text>`, `lastReplyError() -> boolean`, `setReply(Text, boolean)`.
  - `RouteDraw.submit(Matrix4f, float[] lines, int lineEnd, float[] markers, int markerEnd, int[] lineRgba)`, an overload that takes the line colour. `RouteDraw.DRAFT = {0xFF, 0xB0, 0x20, 0xFF}`. The old signature delegates with `LINE`.

- [ ] **Step 1: Write the failing tests (add to `RouteLinesTest`)**

```java
    @Test
    void dashes_split_a_straight_line() {
        Polyline line = new Polyline(new int[] {0, 10}, new int[] {0, 0});
        List<Polyline> d = RouteLines.dashes(line, 2, 2);
        assertEquals(3, d.size()); // 0-2, 4-6, 8-10
        assertArrayEquals(new int[] {4, 6}, d.get(1).xs());
    }

    @Test
    void dashes_follow_corners() {
        Polyline corner = new Polyline(new int[] {0, 3, 3}, new int[] {0, 0, 3});
        List<Polyline> d = RouteLines.dashes(corner, 4, 1);
        assertArrayEquals(new int[] {0, 3, 3}, d.get(0).xs());
        assertArrayEquals(new int[] {0, 0, 1}, d.get(0).zs());
    }

    @Test
    void dashes_of_empty_and_single_point_lines_are_empty() {
        assertTrue(RouteLines.dashes(new Polyline(new int[0], new int[0]), 2, 2).isEmpty());
        assertTrue(RouteLines.dashes(new Polyline(new int[] {1}, new int[] {1}), 2, 2).isEmpty());
    }
```

- [ ] **Step 2: Run the tests and check that they fail**

Run: `./gradlew test --tests 'com.judamar.hyperlink.common.geom.RouteLinesTest'`
Expected: FAIL, "cannot find symbol dashes".

- [ ] **Step 3: Implement `RouteLines.dashes`**

Walk the segments and accumulate distance. Round the cut points to the nearest block, because `Polyline` holds ints.

- [ ] **Step 4: Run the tests and check that they pass.** Same command. Expected: PASS.

- [ ] **Step 5: Wire the client**

- Register the `DRAFT` and `REPLY` receivers in `HyperlinkClient`, in the same read-on-network-thread, apply-with-`client.execute`, log-and-ignore style as `ROUTE`. Read `DRAFT` with `buf.readString(Protocol.MAX_ROUTE_JSON)` and `REPLY` with `buf.readBoolean()` then `buf.readText()`.
- `RouteListScreen` shows `GUI_DRAFT_STATUS` (name, number of segments, points in the last one) or `GUI_NO_DRAFT` next to "Creación:". The creation buttons use `DraftActions.of(ClientState.draft())` when `canModify()`. The last reply is drawn in one line above the bottom row, red when it is an error. The map shows the draft when the shown route is absent or when "Punto aquí" was the last action. The draft is drawn as `dashes(line, 4 / scale, 3 / scale)`, which gives 4-px dashes and 3-px gaps on screen, in `RouteDraw.DRAFT`.
- `EditRouteScreen` and the Editar button also accept the draft. Its name resolves through `visibleRoutes` on the server.
- `XaeroWorldMap` and `XaeroMinimap` also draw `ClientState.draft()` dashed in `RouteDraw.DRAFT`. Use a second `LineCache`, and skip polylines with fewer than 2 points before building markers (an empty draft segment must not reach `xs()[0]`).

- [ ] **Step 6: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: In-game check, with both client and server on v2**

- Nueva "x": the status shows "x · tramo 1 · 0 punto(s)" and only Punto aquí and Cancelar are active.
- Add 2 points: Tramo and Terminar become active, and the dashed orange draft shows on the panel map and on Xaero's World Map and Minimap.
- A failing command (Nueva with a taken name) shows its error in red in the panel and still in the chat.
- A v1 server shows the existing incompatibility notice, and the modifying buttons are greyed out.
- A second player never sees your draft.

- [ ] **Step 8: Commit**

```bash
git add src/main/java src/main/resources src/test/java
git commit -m "feat: panel shows the draft and server replies; draft drawn dashed on every map"
```

---

## Not verified (check while building)

- `Screens.getButtons(Screen)` and `ScreenEvents.AFTER_INIT` are in `fabric-screen-api-v1` (classes confirmed in the jar; the exact signatures were not opened). Xaero's `GuiMap` may re-run `init` on resize, which is fine, or draw over vanilla buttons. Whether the button is visible and clickable on `GuiMap` is checked only by Task 6, Step 3.
- `ClientPlayNetworkHandler.sendChatCommand(String)` exists in 1.19.4 Yarn (confirmed with `javap`). `KeyBinding.wasPressed()` and `DrawableHelper.fill` are confirmed. `ConfirmScreen`, `RotationAxis`, `enableScissor` and `PacketByteBuf.writeText/readText` names are from memory of 1.19.4 Yarn.
- `RouteJson` round-trips DRAFT routes (it writes `status` and reads `"draft"`), but the round trip of a draft with an empty trailing segment is only pinned by the new `DraftPacketTest`.
