# Hyperlink F3 — Listing, Activation and Import/Export Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Players can list and search the closed routes, activate one (client-local, one at a time), see the same list in a screen, and any player can export a route to a JSON file and import one from a JSON file (milestone H3).

**Architecture:** Searching, paging and the client catalog are Minecraft-free classes in `common/` with plain JUnit tests. The server keeps being the source of truth: it lists and searches with a server command, and pushes each closed route to every client that did the mod handshake (one packet per route, JSON inside), so the client holds a `Catalog`. Activation is pure client state on top of that catalog, driven by client commands and by a screen. Export and import are `RouteService` methods that read and write files in the world folder.

**Tech Stack:** Same as F1/F2. New: Fabric `ClientCommandManager` (fabric-command-api-v2), Fabric `ServerPlayNetworking`/`ClientPlayNetworking` for two new channels, a vanilla `Screen`.

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/ERS_AquariumSMP_Hyperlink_v0.2.docx` (RF-013 to RF-017, RF-029, RF-030, RN-003, RN-007, RN-009, RNF-010) and `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (phase F3 = T-017 to T-022, milestone H3). Builds on tag `h2`.

**Scope:** Plan 3 of 6. T-017 to T-022, with one deliberate change to the Plan de Trabajo:
- **Decision of this plan (assumption, needs the user's OK):** the basic catalog sync (RF-023 initial send, and RF-024 live propagation as "resend the changed route") moves from F6 T-036 to Task 2 here. Without it the client has no routes to activate or show on a dedicated server, and F4 (map drawing) and F5 (HUD) both read the active route from client memory. F6 keeps what is genuinely about robustness: version conflict detection and resync after reconnect (T-037, T-038, RF-025), and multi-client integration tests (T-042).
- Permissions stay dropped (user decision in F2: any player may do everything, including export and import).
- Local mode on a server without the mod (T-040): the screen and `activar` then see an empty catalog and say so; local routes arrive in F6.
- Activation is not saved between sessions (the ERS does not ask for it). Reconnecting resets it.
- Xaero's drawing and HUD notices use the active route but are F4/F5.
- T-001/T-002 are not code. Command names and texts below are the analyst's proposals (ERS P-15) and are assumptions.

## Global Constraints

- Everything in F1 and F2's Global Constraints still holds (Java 17, one jar, client-only classes only under `client/`, Spanish texts in `es_es.json` with the `en_us.json` build copy, 1-based numbers shown to users, drafts private to their author, failed operations change nothing).
- Only CLOSED routes are listed, searched, sent to clients or activatable (RN-003, RF-026, CA-026.2). A draft never leaves the server.
- At most one active route per player; activating another replaces it (RN-007, CA-015.3). Activation is local to each client and is never sent to the server (RN-009).
- Search is a plain, case-insensitive substring of the name (`Locale.ROOT` lower-casing, no regex); an empty text lists everything (RF-014, CA-014.3). Results sorted by name, case-insensitive.
- Listing is paged, 10 routes per page (assumption; ERS only requires paging above 50, CA-013.3).
- Import never trusts the file's `id`, `authorUuid`, `status`, `version` or timestamps: the new route gets a fresh id, the importer as author, status CLOSED, version 1. A name already in use is rejected, or replaced by the optional new name given in the command (CA-030.3).
- Export files go to `<world>/hyperlink/export/<slug>.json`, import files come from `<world>/hyperlink/import/<file>.json`; the file argument is a bare file name (no path separators, no `..`, ends in `.json`) and at most 8 MiB (assumption; a 10,000-point route is well under 1 MiB).
- Export/import JSON is the stored format of F1 (`RouteJson`, `schemaVersion` 1); a newer schema is rejected with `Errors.SCHEMA_NEWER` (CA-030.4).
- One network packet carries at most one route, as a JSON string; the 10,000-point route must fit well under the 1 MiB custom-payload limit.
- Protocol: the handshake `Protocol.VERSION` stays `1` (pre-release; both sides ship in the same jar). New channels `hyperlink:route` (S2C, one route as JSON) and `hyperlink:route_removed` (S2C, route UUID).

## Review Focus

1. Search text with regex characters (`.*`, `(`), accents or Unicode case pairs, a 10,000-character string, or only spaces: treated as plain text, never throws. → Task 1.
2. Import file arguments `../x.json`, `/etc/passwd`, `a/b.json`, `""`, a directory, a missing file, a 0-byte file, a file over the size cap, and a file whose `id` equals an existing route's id: rejected or imported as a new route, never overwriting another route, nothing created on rejection. → Task 4.
3. An active route that is deleted, renamed or edited while active, a reconnect, and a disconnect: the active route is dropped on delete and disconnect, and a new version replaces the old one in place. → Task 2 and Task 3.
4. A route with 10,000 points still fits in one packet, and a malformed or unknown packet on the client is ignored with a log line, never a disconnect. → Task 2.
5. Page `0`, `-1`, past the last page, exactly 10 and 11 routes, and an empty list: a clear message with the valid range or the "no routes" text. → Task 1.

---

## File Structure

```
src/main/java/com/judamar/hyperlink/
  common/query/    RouteQuery (search, page, quote)
  common/catalog/  Catalog (client route cache + active route; pure)
  common/edit/     RouteService (+ RouteListener, importRoute, exportRoute)
  common/net/      Protocol (+ ROUTE, ROUTE_REMOVED)
  common/model/    Errors (+keys), Msg (+keys)
  server/          HyperlinkServer (+ sync), HyperlinkCommands (+ listar, exportar, importar, suggestions), RouteSync (new)
  client/          HyperlinkClient (+ receivers, client commands), HyperlinkClientCommands (new)
  client/state/    ClientState (+ catalog())
  client/screen/   RouteListScreen (new)
src/main/resources/assets/hyperlink/lang/es_es.json   (+ keys)
src/test/java/com/judamar/hyperlink/
  common/query/RouteQueryTest, common/catalog/CatalogTest,
  common/edit/RouteServiceImportExportTest, common/edit/RouteServiceListenerTest,
  common/net/RoutePacketSizeTest
```

---

### Task 1: Search, paging and name quoting; `listar` command (T-017, RF-013, RF-014)

**Files:**
- Create: `common/query/RouteQuery.java`, test `common/query/RouteQueryTest.java`
- Modify: `common/model/Errors.java`, `common/model/Msg.java`, `lang/es_es.json`, `server/HyperlinkCommands.java`

**Interfaces:**
- Consumes: `Route`, `RouteStore.all()`.
- Produces:
  - `RouteQuery.PAGE_SIZE = 10`.
  - `List<Route> RouteQuery.search(Collection<Route> routes, String text)` — only `Status.CLOSED`, substring of the name ignoring case, blank text = all, sorted by name ignoring case.
  - `record RouteQuery.Page<T>(List<T> items, int page, int pages, int total)` and `<T> Page<T> RouteQuery.page(List<T> all, int page)` — `page` 1-based; empty list gives `Page(empty, 1, 1, 0)`; out of range throws `InvalidRouteException(Errors.PAGE_INVALID, 1, pages)`.
  - `String RouteQuery.quote(String name)` — the name as a Brigadier argument: unchanged if it matches `[A-Za-z0-9_.+-]+`, else wrapped in `"` with `\` and `"` escaped.
  - New `Errors.PAGE_INVALID` (args min, max); new `Msg` keys `LIST_HEADER` (page, pages, total), `LIST_ENTRY` (name, segment count), `LIST_EMPTY`, `SEARCH_EMPTY` (text).
  - Command `/hyperlink listar [<texto>] [<pagina>]` and a name suggestion provider on every `<ruta>` argument of F2 (suggest `quote(name)` for closed routes plus the caller's own draft).

- [ ] **Step 1: Write the failing tests** in `RouteQueryTest`:
  - `search_matchesSubstringIgnoringCase` — routes "Vacasetas-Storage", "Spawn-Granja": `"vaca"` gives only the first (CA-014.1); `"GRANJA"` gives the second.
  - `search_blankReturnsAllClosedSortedAndSkipsDrafts` — `""`, `"   "` give both closed routes sorted; a DRAFT with a matching name is never returned (CA-014.3, CA-026.2).
  - `search_isPlainTextNotRegex` — names `"a.b"` and `"axb"`: `".*"` and `"a.b"` match only what contains that literal text; `"("`, `"["` return empty without throwing; a 10,000-char text returns empty.
  - `search_unicodeCase` — `"Ágora"` found by `"ágora"`.
  - `search_noMatchReturnsEmpty` (CA-014.2).
  - `page_boundaries` — 10 items: 1 page; 11 items: 2 pages and page 2 has 1 item; `total` correct; empty list gives `Page(empty, 1, 1, 0)` for page 1 (CA-013.1/013.2/013.3).
  - `page_outOfRange` — `0`, `-1`, `pages + 1`, `Integer.MAX_VALUE` throw `PAGE_INVALID` with `args == [1, pages]`.
  - `quote` — `"Vacasetas-Storage"` unchanged; `"Mi ruta"` becomes `"\"Mi ruta\""`; `"di\"jo"` becomes `"\"di\\\"jo\""`; `"a\\b"` becomes `"\"a\\\\b\""`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteQueryTest'`
Expected: FAIL (compilation: `RouteQuery` missing).

- [ ] **Step 3: Implement** `RouteQuery`, the new keys and Spanish texts, and the `listar` command: arguments `texto` (`StringArgumentType.string()`, optional) and `pagina` (`IntegerArgumentType.integer(1)`, optional; with only a number as the first argument it is the page, so define `listar`, `listar <pagina>` and `listar <texto> [<pagina>]`, where the integer literal wins by being registered first). Output: header line, then one line per route (`name`, number of segments), or `LIST_EMPTY` / `SEARCH_EMPTY`. Add the suggestion provider (`SuggestionProvider<ServerCommandSource>` reading `HyperlinkServer.store()` and `source.getPlayer()`'s UUID) to the `ruta` arguments of F2's commands. Visibility: `RouteQuery.search` already hides drafts; the suggestion provider adds the caller's own draft by hand.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS (all earlier tests too). Then start `./gradlew runServer` and type `hyperlink listar` in its console: expect "Este comando solo puede usarlo un jugador." (it needs a player like the rest).

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: /hyperlink listar with search, paging and route-name suggestions"
```

---

### Task 2: Route catalog on the client and live sync from the server (RF-023 initial, RF-024 basic; moved up from T-036)

**Files:**
- Create: `common/catalog/Catalog.java`, `server/RouteSync.java`, tests `common/catalog/CatalogTest.java`, `common/edit/RouteServiceListenerTest.java`, `common/net/RoutePacketSizeTest.java`
- Modify: `common/edit/RouteService.java`, `common/net/Protocol.java`, `server/HyperlinkServer.java`, `client/HyperlinkClient.java`, `client/state/ClientState.java`

**Interfaces:**
- Consumes: `RouteJson.toJson/fromJson`, F1 handshake receiver in `HyperlinkServer`, `ClientState`.
- Produces:
  - `interface RouteListener { void saved(Route r); void deleted(Route r); RouteListener NONE = …; }` and `new RouteService(RouteStore, Clock, RouteListener)` (the two-argument constructor stays and uses `NONE`). Every successful `store.save`/`store.delete` inside `RouteService` calls the listener once after the write: `saved` for startDraft/addPoint/…/finish/edit/rename/import, `deleted` for delete/cancelDraft.
  - `Protocol.ROUTE`, `Protocol.ROUTE_REMOVED` (`Identifier`s `hyperlink:route`, `hyperlink:route_removed`).
  - `Catalog` (pure): `void put(Route r)` (CLOSED only, a draft is ignored; replaces the same id), `void remove(UUID id)`, `void clear()`, `List<Route> all()` (sorted by name ignoring case), `Optional<Route> get(UUID)`, `Optional<Route> findByName(String)` (ignoring case and surrounding spaces). Activation methods are added in Task 3.
  - `ClientState.catalog(): Catalog` (one instance, cleared on JOIN and DISCONNECT, next to the mode reset already there).
  - `RouteSync` (server): tracks the players that sent the handshake hello (`Set<UUID>`, removed on disconnect); `void sendAll(ServerPlayerEntity, RouteStore)` after the handshake reply; implements `RouteListener`: for a CLOSED `saved` route sends `ROUTE` to every tracked online player, for a `deleted` CLOSED route sends `ROUTE_REMOVED`; a draft event sends nothing; a draft that became CLOSED is `saved` CLOSED so it goes out; a closed route can never become a draft.

- [ ] **Step 1: Write the failing tests.**
  - `CatalogTest`: `put_replacesSameIdAndKeepsSortedOrder`; `put_ignoresDrafts`; `remove_unknownIsNoop`; `clear_empties`; `findByName_ignoresCaseAndSpaces`.
  - `RouteServiceListenerTest` (a recording listener, `@TempDir` store): `startDraft` reports `saved(draft)`; `finish` reports `saved` with status CLOSED; `rename`/`replacePoint` of a closed route report `saved` with the new version; `delete` reports `deleted` with the removed route; `cancelDraft` reports `deleted` with a DRAFT; a rejected operation (`InvalidRouteException`) and a failed write (`IOException`) report nothing.
  - `RoutePacketSizeTest`: `RouteJson.toJson` of a closed route with 10,000 points (two segments of 5,000 in different dimensions) is under 900,000 bytes in UTF-8, and `RouteJson.fromJson` of it equals the route. If it is not under the limit, make the wire format compact (no pretty-printing) in `RouteJson.toJson` for packets only and say so in the commit.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*CatalogTest' --tests '*RouteServiceListenerTest' --tests '*RoutePacketSizeTest'`
Expected: FAIL (compilation).

- [ ] **Step 3: Implement.** `RouteService` calls the listener after each successful write. Server: after sending the handshake reply, add the player to `RouteSync`'s set and send every CLOSED route; construct the service with `RouteSync` as listener in `HyperlinkServer` (SERVER_STARTING); remove the player on `ServerPlayConnectionEvents.DISCONNECT`. Packet body: `buf.writeString(json, 1_000_000)` for `ROUTE`; `buf.writeUuid(id)` for `ROUTE_REMOVED`. Client: register both receivers with `ClientPlayNetworking.registerGlobalReceiver`; each does `client.execute(() -> …)`, wraps parsing in try/catch, logs `Hyperlink: ignored bad route packet: …` and never throws; a route that fails `RouteJson.fromJson` is dropped.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS. Live check is part of Task 6.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: client route catalog fed by server sync (initial send and live updates)"
```

---

### Task 3: Activate and deactivate (T-018, RF-015, RF-016)

**Files:**
- Create: `client/HyperlinkClientCommands.java`
- Modify: `common/catalog/Catalog.java`, `common/model/Errors.java`, `common/model/Msg.java`, `lang/es_es.json`, `client/HyperlinkClient.java`
- Test: `common/catalog/CatalogTest.java`

**Interfaces:**
- Consumes: `Catalog` (Task 2), `ClientState.catalog()`, `RouteQuery.quote`.
- Produces on `Catalog`:
  - `Route activate(String name)` — makes the named route the only active one and returns it; unknown name throws `InvalidRouteException(Errors.ROUTE_NOT_FOUND)` and keeps the previous active route.
  - `boolean deactivate()` — `false` when nothing was active.
  - `Optional<Route> active()` — always the current catalog copy, so a `put` of a newer version is seen immediately.
  - `remove(id)` and `clear()` also drop the active route when it is that route.
  - Client commands `/hyperlink activar <ruta>` (suggestions from the catalog, quoted with `RouteQuery.quote`) and `/hyperlink desactivar`, plus `Msg.ACTIVATED` (name), `Msg.DEACTIVATED`, `Msg.NOTHING_ACTIVE`. The client command tree shares the root literal `hyperlink`; commands the client tree does not know are forwarded to the server by Fabric.

- [ ] **Step 1: Write the failing tests** in `CatalogTest`: `activate_setsTheOnlyActiveRoute` (CA-015.1); `activate_unknownKeepsPrevious` (CA-015.2); `activate_replacesPrevious` (CA-015.3); `deactivate_clearsAndReports` returns `true` then `false` (CA-016.1, CA-016.2); `put_newVersionIsSeenThroughActive` (activate, `put` the same id with version+1, `active().get().version()` is the new one); `remove_activeRouteDeactivates`; `remove_otherRouteKeepsActive`; `clear_deactivates`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*CatalogTest'`
Expected: FAIL (methods missing).

- [ ] **Step 3: Implement** the `Catalog` methods (store the active id, resolve it through the map in `active()`), `HyperlinkClientCommands.register()` called from `HyperlinkClient.onInitializeClient()` through `ClientCommandRegistrationCallback.EVENT`, replies with `Text.translatable` on the client chat (`context.getSource().sendFeedback` / `sendError`).

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: /hyperlink activar and desactivar on the client catalog"
```

---

### Task 4: Export and import (T-019, T-020, RF-029, RF-030)

**Files:**
- Modify: `common/edit/RouteService.java`, `common/model/Errors.java`, `common/model/Msg.java`, `lang/es_es.json`, `server/HyperlinkCommands.java`, `server/HyperlinkServer.java`
- Test: `common/edit/RouteServiceImportExportTest.java`

**Interfaces:**
- Consumes: `RouteJson`, `RouteStore`, F2's name lookup (`find(viewer, name)`).
- Produces on `RouteService` (the folders are passed by the caller):
  - `Path exportRoute(UUID viewer, String route, Path exportDir) throws IOException` — writes `<slug>.json` with `RouteJson.toJson`, atomically (`.tmp` then move), returns the path; slug = name lower-cased, every run of characters outside `[a-z0-9]` becomes `-`, trimmed of `-`, `route` if empty.
  - `Route importRoute(UUID author, Path importDir, String fileName, Optional<String> newName) throws IOException` — validates `fileName` (bare name, ends `.json`, resolves inside `importDir`, regular file, ≤ 8 MiB), parses with `RouteJson.fromJson`, then saves a new CLOSED route (fresh `UUID.randomUUID()` id, `author`, version 1, timestamps from the clock, the file's name unless `newName` is present).
  - New `Errors`: `FILE_NAME_INVALID`, `FILE_NOT_FOUND`, `FILE_TOO_BIG`; `Msg`: `EXPORTED` (route, file name), `IMPORTED` (route, segment count).
  - Commands `/hyperlink exportar <ruta>` and `/hyperlink importar <archivo> [<nuevoNombre>]`; the server creates `<world>/hyperlink/export` and `<world>/hyperlink/import` next to `routes/` and passes them in.

- [ ] **Step 1: Write the failing tests** in `RouteServiceImportExportTest` (`@TempDir`, a store with `vacasetasStorage()` saved):
  - `export_writesValidJsonWithAllSegments` — file `vacasetas-storage.json` exists, `RouteJson.fromJson` of it equals the route (CA-029.1); no `.tmp` left behind.
  - `export_fiveThousandPoints` — a route with 5,000 points exports complete (CA-029.3).
  - `export_unwritableDirectory` — export dir is a regular file: `IOException`, nothing else changes (CA-029.2).
  - `export_unknownRouteAndOthersDraft` — `ROUTE_NOT_FOUND`.
  - `export_slug` — "Mi Ruta Ñ!!" gives `mi-ruta.json`; "!!!" gives `route.json`; the same route twice overwrites the same file.
  - `import_roundTripCreatesNewRouteWithSameSegments` — export, delete the route, import: same name and segments, **different id**, author = importer, version 1, CLOSED, saved in the store and on disk (CA-030.1).
  - `import_neverTrustsFileIdentity` — a file whose `id` is the id of an existing route and whose `version` is 99: imported under a new name as a new route, the existing route unchanged (Review Focus 2).
  - `import_rejectsMalformedAndMissingFields` — `"{ not json"`, `"{}"`, a route with a 1-point segment: matching `Errors.*` key, store and folder unchanged (CA-030.2).
  - `import_nameTakenOrReplacedByNewName` — same name as an existing route (other casing) gives `NAME_TAKEN`; with `Optional.of("Otro")` it imports as "Otro" (CA-030.3).
  - `import_newerSchemaRejected` — `schemaVersion: 2` gives `SCHEMA_NEWER` (CA-030.4).
  - `import_badFileNames` — `"../x.json"`, `"/etc/passwd"`, `"a/b.json"`, `"a\\b.json"`, `""`, `"x.txt"`, `".json"`, `"x.json\0"` give `FILE_NAME_INVALID`; a name that is a directory or missing gives `FILE_NOT_FOUND`; nothing is read or created.
  - `import_fileTooBigIsRejectedBeforeReading` — a sparse/9 MiB file gives `FILE_TOO_BIG`.
  - `import_zeroByteFile` gives `JSON_MALFORMED`.
  - `import_failedWriteKeepsStoreUnchanged` — store directory replaced by a file: `IOException`, no new route in memory.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteServiceImportExportTest'`
Expected: FAIL (methods missing).

- [ ] **Step 3: Implement** both methods. Import: check the name and the size (`Files.size`) before `Files.readString`; the parsed route's identity fields are ignored (rebuild the `Route`); the existing `RouteStore.save` guards `NAME_TAKEN`. Commands: `importar`'s first argument is `StringArgumentType.string()`; the second is `greedyString`. Add a suggestion provider for `importar` listing the `*.json` names in the import folder.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: export routes to and import routes from JSON files in the world folder"
```

---

### Task 5: Route list screen (T-021, RF-017)

**Files:**
- Create: `client/screen/RouteListScreen.java`
- Modify: `client/HyperlinkClientCommands.java`, `common/model/Msg.java`, `lang/es_es.json`

**Interfaces:**
- Consumes: `ClientState.catalog()`, `ClientState.mode()`, `RouteQuery.search`, `Catalog.activate/deactivate/active`.
- Produces: `new RouteListScreen()` (a `net.minecraft.client.gui.screen.Screen`) opened by the client command `/hyperlink` with no arguments (the root literal of the client tree gets an executor; open the screen with `MinecraftClient.getInstance().send(() -> setScreen(...))` so the chat screen has closed first). Texts `Msg.GUI_TITLE`, `GUI_SEARCH_HINT`, `GUI_ACTIVATE`, `GUI_DEACTIVATE`, `GUI_NO_ROUTES`, `GUI_NO_SERVER_MOD`, `GUI_ACTIVE_MARK`.

- [ ] **Step 1: Implement the screen.** Layout: title, a `TextFieldWidget` (search, re-filters on every change with `RouteQuery.search(catalog.all(), text)`), a scrolling `AlwaysSelectedEntryListWidget` of rows showing name and segment count with the active route marked, buttons "Activar" (enabled only with a selection; calls `catalog.activate(name)` and closes) and "Desactivar" (enabled when `catalog.active()` is present), and "Cerrar". An empty filtered list shows `GUI_NO_ROUTES`; when `ClientState.mode()` is `LOCAL_NO_SERVER_MOD` or `LOCAL_INCOMPATIBLE` it shows `GUI_NO_SERVER_MOD` instead (CA-017.2, local routes arrive in F6). Rows rebuild when the catalog changes while the screen is open (`init`/`tick` check a change counter on `Catalog`, add `int Catalog.revision()` that increments on every mutation, with a `CatalogTest` case `revision_changesOnEveryMutation`).

- [ ] **Step 2: Add the `revision()` test first, watch it fail, then implement it.**

Run: `./gradlew test --tests '*CatalogTest'`
Expected: FAIL, then PASS after adding `revision()`.

- [ ] **Step 3: Build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL. The screen is checked by eye in Task 6 (no automated UI test).

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat: route list and search screen opened with /hyperlink"
```

---

### Task 6: Real-game verification, README and H3 (T-022)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Full test run.** `./gradlew clean build`. Expected: BUILD SUCCESSFUL; report the test count.

- [ ] **Step 2: Dedicated server + client.** Start `./gradlew runServer` and join with `./gradlew runClient --args="--server localhost --port 25565"` (the demo route `Demo Vacasetas-Storage` is already in `run/world`). Check: log `client mode = SYNCED`; `/hyperlink` opens the screen with the demo route; typing "vaca" in the search keeps it, "zzz" shows the empty text; select it and press Activar, then `/hyperlink desactivar` says it was deactivated and a second one says nothing is active (CA-016.2); `/hyperlink activar Demo` tab-completes the quoted name.
- [ ] **Step 3: Live sync.** With the client still connected, create and finish a route with the F2 commands: it appears in the screen without reconnecting. Rename it, then delete it with `confirmar`: the screen follows, and if it was active it is deactivated.
- [ ] **Step 4: Listing and paging.** `/hyperlink listar`, `/hyperlink listar vaca`, `/hyperlink listar zzz`, `/hyperlink listar 99`. To see paging create 11 routes quickly by importing the same exported file with 11 different new names (this also exercises Task 4).
- [ ] **Step 5: Export/import.** `/hyperlink exportar "Demo Vacasetas-Storage"` writes `run/world/hyperlink/export/demo-vacasetas-storage.json`; copy it to `run/world/hyperlink/import/` and run `/hyperlink importar demo-vacasetas-storage.json` (expect the name-taken message), then `/hyperlink importar demo-vacasetas-storage.json Copia` (expect success and a new id in the file). Try `/hyperlink importar ../routes/00000000-0000-0000-0000-0000000000a1.json` (expect the invalid file name message).
- [ ] **Step 6: Single player and a server without the mod.** Open `run/saves/HyperlinkDemo`: list, activate and the screen work. Join the plain Fabric server in the scratchpad (see README): the screen shows the "server without the mod" text and `activar X` says the route does not exist.
- [ ] **Step 7: README and tag.** Add the new commands to the table and the export/import folders. Commit, ask the user for the H3 sign-off (names and texts), then:

```bash
git add README.md
git commit -m "docs: F3 command reference"
git tag -a h3 -m "H3: listing, search, activation, import and export"
```

---

## Self-review

- **Spec coverage:** RF-013 → T1 (paging, empty, list); RF-014 → T1; RF-015 → T3; RF-016 → T3; RF-017 → T5 and T6 step 2/6; RF-029 → T4; RF-030 → T4; RF-026/CA-026.2 → T1 `search` hides drafts and T2 `put` ignores them; RN-007 → T3; RN-009 → T3 (client-only); RNF-010 → T4 `SCHEMA_NEWER`. H3 criteria (RF-013 to RF-016, RF-029, RF-030) all have named tests.
- **Types:** `Catalog` is created in T2 and extended in T3 and T5 (`revision()`); `RouteListener` is defined in T2 and used by T4's `importRoute` through the shared save path; `RouteQuery.quote` from T1 is used by T3's suggestions.
- **Proportion:** four classes of pure logic with tests, three thin Fabric adapters (server sync, client commands, screen).
- **Risks to watch live (T6):** client and server command trees sharing the `hyperlink` root (Fabric forwards unknown subcommands; if it does not, rename the client commands' root), and quoted-name tab completion.

## Post-H3 correction

The risk noted under "Self-review" happened: Fabric forwards a command to the server only when its root literal is unknown
to the client tree (`ClientCommandInternals.isIgnoredException`), so client commands under `/hyperlink` made every server
subcommand fail with "Incorrect argument for command". Found by the user after H3 when `/hyperlink nueva` stopped working.
Fix: there are no client commands any more. `activar`, `desactivar` and the bare `/hyperlink` are server commands that
send `hyperlink:active` / `hyperlink:open_screen` to the player's client, which applies and prints the result. Local mode
(F6 T-040) will need client commands again and must give them a root that does not collide (or `requires` the local mode).
