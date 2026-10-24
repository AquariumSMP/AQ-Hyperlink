# Hyperlink F2 — Route Creation and Editing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An administrator can create a route as a draft with `/hyperlink` commands, close its segments, finish it, and edit, rename or delete routes; drafts survive restarts; non-admins are rejected by the server (milestone H2).

**Architecture:** All rules live in one Minecraft-free class, `RouteService` (`common/edit/`), which loads a route from `RouteStore`, applies one change, validates it through the existing `Route` constructor and saves it atomically. The Brigadier command tree (`server/`) is a thin adapter: it reads the player's position, dimension and permission, calls the service, and turns the result or `InvalidRouteException` into a Spanish message. Everything runs on the server, so it works the same on dedicated and integrated servers (RNF-014).

**Tech Stack:** Same as F1 (Java 17, Fabric Loom 1.10.5, Fabric API 0.87.2+1.19.4, Yarn 1.19.4+build.2, JUnit 5). New: `CommandRegistrationCallback` from Fabric API, Brigadier (bundled with Minecraft).

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/ERS_AquariumSMP_Hyperlink_v0.2.docx` (ERS: RF-001 to RF-012, RN-001 to RN-005, RN-008, RF-027) and `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (phase F2 = T-011 to T-016, milestone H2). Builds on `docs/superpowers/plans/2026-10-24-hyperlink-f1-foundation.md` (tag `h1`).

**Scope:** Plan 2 of 6. T-011 to T-016 only. Deliberately left to later plans, each already owned by a task there:
- Sending changes to connected clients, and deactivating a deleted route on players who had it active (CA-012.1, CA-012.3) — F3 T-018 and F5 T-036.
- Listing, search and route-name tab completion — F3 T-017.
- Audit log lines for create/edit/delete/rejected (RNF-013) — F6 T-041.
- Admin tests with a real second player, and the host-is-admin checks on LAN — F6 T-039, T-049, T-050. F2 still enforces admin on every command (below), because shipping commands without it would break RF-027.
- Local mode on a server without the mod (P-11) — F6 T-040.
- T-001 and T-002 (clarifications, UX) are not code. Command names below are the analyst's proposals (ERS P-15) and are marked as assumptions.

## Global Constraints

- Everything in F1's Global Constraints still holds: Minecraft `1.19.4`, Java 17, one jar, mod ID `hyperlink`, package `com.judamar.hyperlink`, client-only classes only under `client/`, Spanish texts in `lang/es_es.json` (RNF-011), name rules (non-empty after trim, ≤ 64), a closed route has ≥ 1 segment with ≥ 2 points each, consecutive segments differ in dimension (RN-002), ≤ 10,000 points per route, coordinate ranges.
- Root command `/hyperlink`. `nueva`, `punto`, `tramo`, `terminar`, `deshacer` come from the brief and RF-001 to RF-006; the rest (`cancelar`, `renombrar`, `borrar`, `confirmar`, `editar`, `insertar`) are proposals (ERS P-15, assumption).
- Admin = operator level ≥ 2, or the host of an integrated server (RN-008). Checked inside every command at execution time, never cached (CA-027.3). Console and command blocks are not players and are rejected.
- A draft is visible and editable only by its author; closed routes are visible to all admins for editing (RN-003, RN-005).
- One open draft per author (CA-001.2). A draft's name is reserved like any other route name (case-insensitive after trim).
- Indexes shown to the user are 1-based, and `RouteService` takes them 1-based too (assumption: the ERS speaks of "punto número 3", "tramo 2"). Error args give the valid range.
- `version` (RN-004): editing a CLOSED route adds 1 and sets `updatedAt`; building a DRAFT never changes `version` (stays 1); `terminar` keeps `version` 1 (assumption: version counts changes since publication).
- `deshacer` removes the last point of the current segment; if the current segment is empty and not the only one, it removes that empty segment instead (undoes `tramo`) (P-08 resolution: last action only, no stack).
- A change that fails validation or a disk write leaves memory and disk exactly as they were.
- Dimension mapping: `minecraft:overworld`, `minecraft:the_nether`, `minecraft:the_end` only; any other dimension is rejected.
- `en_us.json` is a build-time copy of `es_es.json` so that any other game language falls back to Spanish (CA-011.2).

## Review Focus

1. Index inputs `0`, negative, one past the end, `Integer.MAX_VALUE`, on an empty segment or a draft with no points: rejected with the valid range, nothing changes. → Task 2.
2. A player who is not admin, an op demoted mid-draft, a LAN guest, a modified client, the console: every command re-checks and rejects. → Task 3 (and live in Task 5).
3. Admin B naming admin A's draft, or reusing its name with other casing: B gets "not found" for editing, "name taken" for creating, and never changes A's draft. → Tasks 1 and 2.
4. Disk failure on save (unwritable or replaced directory): the draft and the closed routes in memory and on disk are unchanged, and the player gets a message, not a stack trace. → Tasks 1 and 2.
5. Player in a modded dimension, above y=319 or below y=-64, or crossing dimensions without `tramo`: rejected with a clear message, draft intact. → Tasks 1 and 3.

---

## File Structure

```
src/main/java/com/judamar/hyperlink/
  common/model/  Dimension (+fromWorldId), InvalidRouteException (+args), Errors (+keys), Msg (new, success keys)
  common/auth/   Admin
  common/edit/   RouteService
  common/storage/ RouteStore (+draftOf)
  server/        HyperlinkServer (+service()), HyperlinkCommands (new)
src/main/resources/assets/hyperlink/lang/es_es.json   (+ new keys)
build.gradle                                          (copy es_es.json -> en_us.json)
src/test/java/com/judamar/hyperlink/
  common/model/DimensionTest, common/model/LangKeysTest (extended)
  common/auth/AdminTest
  common/edit/RouteServiceDraftTest, RouteServiceEditTest
```

---

### Task 1: Draft lifecycle in `RouteService` (T-011 core, T-012, T-013 undo)

**Files:**
- Create: `common/edit/RouteService.java`, `common/model/Msg.java`
- Modify: `common/model/InvalidRouteException.java`, `common/model/Errors.java`, `common/model/Dimension.java`, `common/storage/RouteStore.java`, `lang/es_es.json`, `build.gradle`
- Test: `common/edit/RouteServiceDraftTest.java`, `common/model/DimensionTest.java`, `common/model/LangKeysTest.java` (extend)

**Interfaces:**
- Consumes: F1 `Route`, `Segment`, `Point`, `Dimension`, `RouteStore.save/get/findByName/all`, `Errors`.
- Produces:
  - `InvalidRouteException(String key, Object... args)` plus `Object[] args()`; the existing `(String key)` constructor keeps working.
  - New `Errors` keys: `NO_DRAFT`, `DRAFT_OPEN`, `POINT_WRONG_DIMENSION`, `POINT_DUPLICATE`, `NOTHING_TO_UNDO`, `POINT_INDEX_INVALID` (args: min, max), `SEGMENT_INDEX_INVALID` (args: min, max), `ROUTE_NOT_FOUND`, `NOT_ADMIN`, `DIMENSION_UNSUPPORTED`, `IO_ERROR`, all `hyperlink.error.<lowercase>`.
  - `Dimension.fromWorldId(String): Optional<Dimension>` (the three vanilla ids above).
  - `RouteStore.draftOf(UUID author): Optional<Route>` (the DRAFT whose `authorUuid` matches).
  - `new RouteService(RouteStore store, Clock clock)` with:
    `Route startDraft(UUID author, String name, Dimension dim) throws IOException`,
    `Route addPoint(UUID author, Dimension dim, Point p) throws IOException`,
    `Route closeSegment(UUID author, Dimension dim) throws IOException`,
    `Route undo(UUID author) throws IOException`,
    `Route finish(UUID author) throws IOException`,
    `Route cancelDraft(UUID author) throws IOException` (returns the removed draft).
    All throw `InvalidRouteException` for rule violations and return the saved route.

- [ ] **Step 1: Write the failing tests** in `RouteServiceDraftTest` (`@TempDir`, `Clock.fixed(TestRoutes.T0, UTC)`, authors `A` and `B` are fixed UUIDs). Each name below is a test; assert `e.key()` with `assertThrows(InvalidRouteException.class, …)` and, on every rejection, that the stored route is unchanged:
  - `startDraft_createsDraftWithOneEmptySegmentInCurrentDimension` — `startDraft(A, "Vacasetas-Storage", OVERWORLD)` gives `status DRAFT`, `version 1`, `authorUuid A`, `segments == [Segment(OVERWORLD, [])]`, and `store.draftOf(A)` equals it (CA-001.1).
  - `startDraft_rejectsSecondDraftOfSameAuthor` → `Errors.DRAFT_OPEN`; author `B` can start one with another name (CA-001.2).
  - `startDraft_rejectsBadNames` — `"  "` → `NAME_EMPTY`; 65 chars → `NAME_TOO_LONG`; 64 chars accepted; `"vacasetas-storage"` with an existing `"Vacasetas-Storage"` → `NAME_TAKEN`; same against another author's draft (CA-001.3, CA-001.4).
  - `addPoint_appendsToCurrentSegment` (CA-002.1); `addPoint_wrongDimension` → `POINT_WRONG_DIMENSION` (CA-002.2); `addPoint_withoutDraft` → `NO_DRAFT`, also when only `B` has a draft (CA-002.3); `addPoint_duplicateOfLastPoint` → `POINT_DUPLICATE`, while the same coordinates in a different segment are accepted (CA-002.4); `addPoint_outOfRange` (y=320) → `POINT_OUT_OF_RANGE`; `addPoint_overMaxPoints` — seed via `store.save` a draft with 10,000 points, then one more → `TOO_MANY_POINTS`.
  - `closeSegment_opensNextSegmentInPlayerDimension` — OW segment with 2 points, `closeSegment(A, NETHER)` gives `[OW(2 points), NETHER(0)]` (CA-003.1); 1 point → `SEGMENT_TOO_SHORT` (CA-003.2); same dimension → `SEGMENT_SAME_DIMENSION` (CA-003.3).
  - `undo_removesLastPoint` 4 → 3 (CA-006.1); `undo_nothingToUndo` on a fresh draft → `NOTHING_TO_UNDO` (CA-006.2); `undo_singlePointLeavesEmptySegment` and the draft still exists (CA-006.3); `undo_onEmptyTrailingSegmentRemovesIt` — `[OW(2), NETHER(0)]` becomes `[OW(2)]`.
  - `finish_closesAndPublishes` — 3 valid segments (OW, NETHER, END) give `CLOSED`, `version 1`, `draftOf(A)` empty, `store.get(id)` is the closed route (CA-004.1); `finish_rejectsTrailingEmptySegment` → `SEGMENT_TOO_SHORT` and the draft is still a draft; `finish_rejectsNoValidSegment` (CA-004.2).
  - `draft_survivesRestart` — 5 points, then `new RouteStore(dir)` + `load()`: `draftOf(A)` has 5 points and can take `addPoint` (CA-005.1); `draft_corruptNeighbourFileDoesNotLoseIt` — a garbage `x.json` next to it: `load().errors().size() == 1` and the draft is restored (CA-005.2).
  - `cancelDraft_removesDraftAndFile`; `cancelDraft_withoutDraft` → `NO_DRAFT`.
  - `writeFailure_leavesStateUnchanged` — a store whose directory path is a regular file: `startDraft` throws `IOException` and `store.all()` is empty; on a good store, replace the directory by a file after a draft exists, then `addPoint` throws `IOException` and `store.draftOf(A)` still has the old points.

  `DimensionTest`: `fromWorldId("minecraft:overworld"|"minecraft:the_nether"|"minecraft:the_end")` map to the three constants; `"mymod:void"` and `""` give empty.
  `LangKeysTest`: also reflect over `Msg` (same rule: every constant has Spanish text) and assert `en_us.json` on the classpath equals `es_es.json`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteServiceDraftTest' --tests '*DimensionTest' --tests '*LangKeysTest'`
Expected: FAIL (compilation errors: `RouteService`, `Dimension.fromWorldId`, `Msg`, the new `Errors` keys don't exist).

- [ ] **Step 3: Implement** `InvalidRouteException` args, the new `Errors` keys with Spanish text in `es_es.json` (point-index and segment-index messages take `%s` min and max: "El punto debe estar entre %s y %s."), `Dimension.fromWorldId`, `RouteStore.draftOf`, and `RouteService` for the six methods above. Rules:
  - Every method resolves the author's draft with `store.draftOf(author)` (missing → `NO_DRAFT`), builds the new `Route` (same id, author, `createdAt`; `updatedAt = clock.instant()`; version unchanged) and persists through `store.save`. Validation comes from the `Route` constructor wherever it already covers the rule (`TOO_MANY_POINTS`, `SEGMENT_SAME_DIMENSION`, and `SEGMENT_TOO_SHORT`/`ROUTE_EMPTY` on `finish` by constructing it as `CLOSED`); the service checks only what the constructor doesn't: draft already open, wrong dimension, duplicate last point, minimum points before `closeSegment`, nothing to undo.
  - `startDraft` rejects a name used by any route (including drafts of other authors) through `store.findByName` before saving; `store.save` still guards `NAME_TAKEN`.
  - `Msg` holds the success keys used in Tasks 3 and 4 (`hyperlink.msg.draft_started`, `point_added`, `segment_closed`, `undone`, `route_finished`, `draft_cancelled`, `confirm_required`, `point_edited`, `point_deleted`, `point_inserted`, `segment_deleted`, `route_renamed`, `route_deleted`) and their Spanish text in `es_es.json`. Define all of them now so `LangKeysTest` covers them once.
  - `build.gradle`: in `processResources`, add a copy of `assets/hyperlink/lang/es_es.json` to the same folder renamed `en_us.json`.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew test`
Expected: PASS, all F1 tests still green.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: route draft lifecycle service (new, point, segment, undo, finish, cancel)"
```

---

### Task 2: Editing and deleting existing routes (T-013, T-014, T-015 core)

**Files:**
- Modify: `common/edit/RouteService.java`
- Test: `common/edit/RouteServiceEditTest.java`

**Interfaces:**
- Consumes: Task 1's `RouteService`, `Errors`, and `RouteStore`.
- Produces, all on `RouteService`, all taking `UUID viewer` (the acting admin) and the route's name; all return the saved route and throw `InvalidRouteException` / `IOException`. `segment` and `index` are 1-based:
  - `Route replacePoint(UUID viewer, String route, int segment, int index, Point p, Optional<Dimension> from)` — `from` is the player's dimension for "here"; `Optional.empty()` for typed coordinates (no dimension check).
  - `Route deletePoint(UUID viewer, String route, int segment, int index)`
  - `Route insertPoint(UUID viewer, String route, int segment, int index, Dimension from, Point p)` — `index` may be `1..size+1`; the new point ends up at position `index`.
  - `Route deleteSegment(UUID viewer, String route, int segment)`
  - `Route rename(UUID viewer, String route, String newName)`
  - `Route delete(UUID viewer, String route)` — returns the removed route.
  - Lookup: closed routes by name for anyone; a DRAFT only when `authorUuid == viewer`; otherwise `ROUTE_NOT_FOUND`.

- [ ] **Step 1: Write the failing tests** in `RouteServiceEditTest` (service clock fixed at `T0 + 1h`; closed fixture `TestRoutes.vacasetasStorage()` is saved first, version 3; a second fixture has OW with 4 points then NETHER with 2). Names, with assertions:
  - `replacePoint_here_updatesCoordinatesAndBumpsVersion` — segment 1, index 2, `Optional.of(OVERWORLD)`: that point changes, others keep order, `version == 4`, `updatedAt == T0 + 1h`, and `store.get(id)` and a reloaded store agree (CA-007.1).
  - `replacePoint_wrongDimension` — `Optional.of(NETHER)` on the OW segment → `POINT_WRONG_DIMENSION`, version still 3 (CA-007.2); `replacePoint_typedCoordinates` with `Optional.empty()` works.
  - `indexOutOfRange_isRejectedWithRange` — parameterized over `replacePoint`, `deletePoint`, `insertPoint`, `deleteSegment`: indexes `0`, `-1`, `size+1` (`size+2` for insert), `Integer.MAX_VALUE` → `POINT_INDEX_INVALID` with `args == [1, size]` (`[1, size+1]` for insert); segment `0`, `4`, `Integer.MIN_VALUE` → `SEGMENT_INDEX_INVALID` with `args == [1, 3]`; route unchanged each time (CA-007.3, CA-008.2, CA-010.2).
  - `deletePoint_keepsOrder` — 4 points, delete 2 → 3 points in original relative order, version +1 (CA-008.1); `deletePoint_belowMinimumOnClosedSegment` → `SEGMENT_TOO_SHORT`, unchanged (CA-008.3); on a DRAFT with one point it empties the segment and `version` stays 1.
  - `insertPoint_becomesNth` — 3 points, insert at 2 → 4 points, new one second (CA-009.1); at `size+1` appends; wrong dimension → `POINT_WRONG_DIMENSION` (CA-009.2).
  - `deleteSegment_removesAndBumps` — vacasetas, delete 2 → `[OW, END]`, version 4 (CA-010.1); `[OW, NETHER, OW]` delete middle → `SEGMENT_SAME_DIMENSION` (CA-010.3); deleting the only segment of a closed route or of a draft → `ROUTE_EMPTY`.
  - `rename_freeName` — new name, version +1 (CA-011.1); another route's name in other casing → `NAME_TAKEN` (CA-011.2); own name in other casing is accepted; `"  "` → `NAME_EMPTY`; a draft renamed keeps `version 1`.
  - `delete_removesRouteAndFile` — `store.get` empty, file gone, a reloaded store doesn't have it; unknown name → `ROUTE_NOT_FOUND`.
  - `draftOfAnotherAuthor_isNotFound` — admin B calling every method above on A's draft name → `ROUTE_NOT_FOUND`, A's draft unchanged; B can still edit the closed route; A reaches own draft by name.
  - `writeFailure_leavesRouteUnchanged` — directory replaced by a file: `replacePoint` throws `IOException`, `store.get(id).version() == 3`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteServiceEditTest'`
Expected: FAIL (methods don't exist).

- [ ] **Step 3: Implement the six methods in `RouteService`.** One private helper resolves the route by name for a viewer and one applies "new segment list → new `Route` → save". Bump `version` and set `updatedAt` only when the route is CLOSED; leave `version` for DRAFT. Index checks happen before any list access and report the real range. Deleting the last remaining segment of a draft throws `ROUTE_EMPTY` explicitly (the `Route` constructor allows an empty draft); for closed routes the constructor already does.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: edit, insert, delete, rename and remove routes with version bumps"
```

---

### Task 3: Admin gate and the draft commands (T-011)

**Files:**
- Create: `common/auth/Admin.java`, `server/HyperlinkCommands.java`
- Modify: `server/HyperlinkServer.java`
- Test: `common/auth/AdminTest.java`

**Interfaces:**
- Consumes: Tasks 1 and 2, `Dimension.fromWorldId`, `Msg`, `Errors`.
- Produces:
  - `Admin.isAdmin(int opLevel, boolean worldHost): boolean` — `opLevel >= 2 || worldHost`; `Admin.MIN_OP_LEVEL = 2`.
  - `HyperlinkServer.service(): Optional<RouteService>`, created next to the store in `SERVER_STARTING` with `Clock.systemUTC()` and cleared in `SERVER_STOPPED`.
  - `HyperlinkCommands.register()` called from `HyperlinkServer.init()` through `CommandRegistrationCallback.EVENT` (no `requires()` on the nodes: a non-admin must get the Spanish "not admin" message, not "unknown command").

- [ ] **Step 1: Write the failing test** `AdminTest.isAdmin`: `(0,false)`, `(1,false)` are false; `(2,false)`, `(4,false)`, `(0,true)` are true.

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew test --tests '*AdminTest'`
Expected: FAIL (class missing).

- [ ] **Step 3: Implement `Admin` and `HyperlinkCommands`.**
  Command tree (names are assumptions, P-15):
  `/hyperlink nueva <nombre: greedy string>`, `/hyperlink punto`, `/hyperlink tramo`, `/hyperlink terminar`, `/hyperlink deshacer`, `/hyperlink cancelar [confirmar]`.
  One private `run(CommandContext, Op)` adapter does, in this order: take the player (`getPlayerOrThrow`; console is not a player) → admin check with `Admin.isAdmin(source.hasPermissionLevel(Admin.MIN_OP_LEVEL), server.isHost(player.getGameProfile()))` (if the Yarn name of `isHost` differs, find it with `./gradlew genSources`) → resolve `Dimension.fromWorldId(world.getRegistryKey().getValue().toString())` (empty → `DIMENSION_UNSUPPORTED`) and the block position → call the service → `sendFeedback` with `Text.translatable(Msg.…, args)`. `InvalidRouteException` → red `Text.translatable(e.key(), e.args())` and return 0; `IOException` → log with `HyperlinkMod.LOGGER.error` and reply `Errors.IO_ERROR`; if `HyperlinkServer.service()` is empty reply `IO_ERROR` too. A non-admin gets `Errors.NOT_ADMIN`. `cancelar` without `confirmar` replies `Msg.CONFIRM_REQUIRED` and changes nothing.
  Success messages echo the facts the admin needs (draft name, point number and coordinates, segment count, dimension).

- [ ] **Step 4: Run to verify it passes and the mod still builds**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL, tests pass. Command behaviour is checked live in Task 5.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: /hyperlink nueva, punto, tramo, terminar, deshacer, cancelar with admin check"
```

---

### Task 4: Edit commands (T-013, T-014, T-015)

**Files:**
- Modify: `server/HyperlinkCommands.java`

**Interfaces:**
- Consumes: Task 2's service methods, Task 3's `run` adapter.
- Produces: commands (route is a quoted-string argument, numbers are integers ≥ 1 in the parser so `0` and negatives get the parser's own error, larger invalid ones the service's range error):
  `/hyperlink punto editar <ruta> <tramo> <n>` (current position), `… <n> <x> <y> <z>` (typed), `/hyperlink punto borrar <ruta> <tramo> <n>`, `/hyperlink punto insertar <ruta> <tramo> <n>` (current position), `/hyperlink tramo borrar <ruta> <tramo>`, `/hyperlink renombrar <ruta> <nuevo: greedy string>`, `/hyperlink borrar <ruta> [confirmar]`.

- [ ] **Step 1: Add the commands** to the tree; `punto` and `tramo` keep their Task 3 executors on the literal node and gain these children. They go through the same `run` adapter, so admin check, dimension mapping, IO handling and messages are shared. `borrar` without `confirmar` replies `Msg.CONFIRM_REQUIRED` and changes nothing. Typed coordinates call `replacePoint(..., Optional.empty())`; "here" passes `Optional.of(dimension)`.

- [ ] **Step 2: Verify it compiles and all tests pass**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add -A
git commit -m "feat: /hyperlink punto editar|borrar|insertar, tramo borrar, renombrar, borrar"
```

---

### Task 5: Real-server verification, README and H2 (T-016)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Full test run**

Run: `./gradlew clean build`
Expected: BUILD SUCCESSFUL; report the test count.

- [ ] **Step 2: Dedicated server, as an admin.** Start `./gradlew runServer` (EULA and `online-mode=false` already set in `run/`), join with `./gradlew runClient --args="--server localhost --port 25565"`, `/op` the player from the server console, then in the game: `/hyperlink nueva Vacasetas-Storage`, `/hyperlink punto` twice at different spots (Overworld), `/hyperlink tramo` after going through a Nether portal (or `/execute in minecraft:the_nether run tp …`), `/hyperlink punto` twice, `/hyperlink terminar`. Expect: Spanish confirmations; `run/world/hyperlink/routes/<uuid>.json` holds a CLOSED route with 2 segments and `"version": 1`. Then `/hyperlink punto editar "Vacasetas-Storage" 1 1` and expect `"version": 2` in the file.

- [ ] **Step 3: Restart persistence.** `/hyperlink nueva Borrador`, `/hyperlink punto` ×3, stop the server (`stop` in its console), start it again, rejoin: log shows `2 route(s) loaded`, `/hyperlink punto` continues the draft (point 4).

- [ ] **Step 4: Non-admin.** From the server console `deop` the player; run `/hyperlink punto`, `/hyperlink borrar Borrador confirmar`, `/hyperlink nueva X` as that player. Expect the Spanish "no eres administrador" message each time and no file changes (compare `sha256sum run/world/hyperlink/routes/*`). `op` again afterwards.

- [ ] **Step 5: Single player.** Open `run/saves/HyperlinkDemo`, cheats off: the world owner can run `/hyperlink nueva Prueba` and `/hyperlink punto`; after "Open to LAN" with cheats off a second Minecraft instance, if available, is rejected — otherwise note it as not run (F6 T-050 covers it with two clients).

- [ ] **Step 6: README and tag.** Add a "Commands" table (every command, who may run it, example) and the note that indexes are 1-based. Commit, then ask the user for the H2 sign-off on command names and texts (milestone H2 needs client approval of names and texts), and tag after approval:

```bash
git add README.md
git commit -m "docs: F2 command reference"
git tag -a h2 -m "H2: route creation and editing by command"
```

---

## Self-review

- **Spec coverage:** RF-001 → T1, T3; RF-002 → T1, T3; RF-003 → T1, T3; RF-004 → T1, T3; RF-005 → T1 (restart + corrupt neighbour) and T5 step 3; RF-006 → T1, T3; RF-007 → T2, T4; RF-008 → T2, T4; RF-009 → T2, T4; RF-010 → T2, T4; RF-011 → T2, T4; RF-012 → T2, T4 (CA-012.1 client removal and CA-012.3 deactivation deferred to F5/F3, listed in Scope); RF-027 basics → T3 + T5 step 4 (full F6 T-039). H2 criteria (RF-001 to RF-004, RF-006, RF-008, RF-010) are all covered by named tests.
- **Types:** `RouteService` signatures in Task 1 and Task 2 Interfaces are the ones Tasks 3 and 4 call; 1-based indexes everywhere; `Optional<Dimension> from` only on `replacePoint`.
- **Proportion:** four code tasks, one class holds all rules, command layer has no logic of its own.
