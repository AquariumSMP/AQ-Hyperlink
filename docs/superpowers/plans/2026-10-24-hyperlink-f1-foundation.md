# Hyperlink F1 — Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A single Fabric jar for Minecraft 1.19.4 that loads on client and dedicated server, holds a validated route model, persists routes atomically per world, and negotiates a version handshake (milestone H1).

**Architecture:** Minecraft-free core in `common/` (model, JSON, store, handshake decision) so it is unit-testable with plain JUnit. Thin Fabric wiring in `server/` and `client/` (events, one network channel, log lines). The store lives under the world save folder, so the integrated server (single player / LAN) and the dedicated server share one code path (RNF-014).

**Tech Stack:** Java 17, Gradle + Fabric Loom 1.10.5 (newest Loom whose Gradle JVM requirement is 17; 1.11+ need 21, 1.19.3 needs 25), Fabric Loader 0.19.5, Fabric API 0.87.2+1.19.4, Yarn 1.19.4+build.2, Gson (bundled with Minecraft), JUnit 5.

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/ERS_AquariumSMP_Hyperlink_v0.2.docx` (ERS) and `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (Plan de Trabajo, phase F1 = T-003 to T-010).

**Scope:** This is plan 1 of 6, one per phase of the Plan de Trabajo. F2–F6 get their own plans once H1 passes (F4 can't be planned before its Xaero's spike, T-023). T-001 (clarifications with the client) and T-002 (command/text UX design) are not code and are not in this plan.

## Global Constraints

- Minecraft `1.19.4`, Fabric, Java 17 (RNF-002). Fabric Loader `0.19.5`. Fabric API `0.87.2+1.19.4`, fixed by the team (ERS §6; chosen here).
- One jar for client and server (RNF-003): `fabric.mod.json` `"environment": "*"`; client-only classes only under `com.judamar.hyperlink.client` and reachable only from the `client` entrypoint.
- Mod ID `hyperlink`, package `com.judamar.hyperlink` (ERS D-04).
- All user-facing text lives in `src/main/resources/assets/hyperlink/lang/es_es.json`, Spanish (RNF-011). Logs may be English.
- Route name: non-empty after trim, at most 64 chars (CA-001.3, CA-001.4).
- A segment belongs to exactly one dimension (`overworld`, `nether`, `end`); a closed route has at least one segment, every segment has at least 2 points (RN-001); consecutive segments never share a dimension (RN-002).
- Route `version` starts at 1 and is an integer ≥ 1 (RN-004).
- Max 10,000 points per route (RNF-009 CA-009.2).
- JSON files carry `schemaVersion` (current: `1`); a newer schema is rejected and the file is never modified (RNF-010, CA-010.2).
- Files are written atomically; a corrupt file is logged and skipped without losing other routes (RNF-008, CA-005.2).
- Decisions made by this plan (the spec is silent), all marked as assumptions: coordinates `x`,`z` ∈ [-30,000,000, 30,000,000] and `y` ∈ [-64, 319]; one file per route named `<route-id>.json`.

## Review Focus

1. Hand-edited or imported JSON with coordinates that overflow `int` (e.g. `4294967396`, which wraps to `100` under a naive `getAsInt()`) must be rejected, not silently wrapped. → Task 3.
2. Route names differing only by case or surrounding spaces (`"Vacasetas-Storage"` vs `" vacasetas-storage "`) are the same name. → Tasks 2 and 4.
3. Zero-byte, truncated, BOM-prefixed files, a stray `.tmp` left by a crash, and a copied file (`copy of x.json`) must not break loading of the other routes or duplicate a route. → Tasks 3 and 4.
4. A file or import with a newer `schemaVersion`, an unknown dimension string, or a missing field must be rejected with a Spanish message key and leave disk untouched. → Tasks 3 and 4.
5. A server with a different protocol version, or without the mod, or a malformed handshake reply must put the client in local mode, never throw. → Task 5.

---

## File Structure

```
build.gradle, gradle.properties, settings.gradle, .gitignore, .github/workflows/build.yml
src/main/resources/fabric.mod.json
src/main/resources/assets/hyperlink/lang/es_es.json
src/main/java/com/judamar/hyperlink/
  HyperlinkMod.java                 ModInitializer (both sides) -> HyperlinkServer.init()
  common/model/  Dimension, Point, Segment, Route, Errors, InvalidRouteException
  common/storage/ RouteJson, RouteStore
  common/net/    Protocol, ClientMode, Handshake
  server/        HyperlinkServer (events, store lifecycle, handshake reply)
  client/        HyperlinkClient (ClientModInitializer, join hook)
  client/state/  ClientState (current ClientMode)
src/test/java/com/judamar/hyperlink/ ...Test.java, TestRoutes.java (fixtures)
src/test/resources/vacasetas-storage.json                         (spec example, no id)
src/test/resources/demo-route/00000000-0000-0000-0000-0000000000a1.json  (stored form, with id)
```

---

### Task 1: Project scaffold, jar and CI (T-003, T-005)

**Files:**
- Create: `build.gradle`, `gradle.properties`, `settings.gradle`, `.gitignore`, `.github/workflows/build.yml`, `src/main/resources/fabric.mod.json`, `src/main/resources/assets/hyperlink/lang/es_es.json` (`{}` for now), `src/main/java/com/judamar/hyperlink/HyperlinkMod.java`, `src/main/java/com/judamar/hyperlink/client/HyperlinkClient.java`
- Test: `src/test/java/com/judamar/hyperlink/FabricModJsonTest.java`

**Interfaces:**
- Produces: `HyperlinkMod implements ModInitializer` with `public static final String MOD_ID = "hyperlink"` and `public static final Logger LOGGER` (slf4j). `HyperlinkClient implements ClientModInitializer` (empty `onInitializeClient()` for now). Gradle `test` task runs JUnit 5.

- [ ] **Step 1: Install the toolchain and init the repo**

JDK 17 and Gradle are not installed on this machine (`java: command not found`). Run: `sudo pacman -S jdk17-openjdk gradle`, then `archlinux-java set java-17-openjdk` (or export `JAVA_HOME`). Then in the project root: `git init -b main`.
Expected: `java -version` prints `17.x`; `git status` works.

- [ ] **Step 2: Write the build files**

`gradle.properties` values: `minecraft_version=1.19.4`, `yarn_mappings=1.19.4+build.2`, `loader_version=0.19.5`, `fabric_version=0.87.2+1.19.4`, `mod_version=0.1.0`, `maven_group=com.judamar`, `archives_base_name=hyperlink`. `build.gradle`: plugin `fabric-loom` version `1.10.5`; `sourceCompatibility`/`targetCompatibility`/`options.release` = 17; `modImplementation` Fabric API; `testImplementation 'org.junit.jupiter:junit-jupiter:5.10.2'`, `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'`; `test { useJUnitPlatform() }`; `processResources` expands `${version}` in `fabric.mod.json`. Generate the wrapper with the Gradle `8.14.6`: `gradle wrapper --gradle-version 8.14.6` (Gradle 9 is untested with Loom 1.10). `.gitignore`: `build/`, `.gradle/`, `run/`, `.idea/`, `*.iml`. `build.yml`: on push/PR, `actions/setup-java` Temurin 17, `./gradlew build`.

- [ ] **Step 3: Write the failing test**

`FabricModJsonTest` loads `/fabric.mod.json` from the classpath with Gson and asserts:

```java
assertEquals("hyperlink", json.get("id").getAsString());
assertEquals("*", json.get("environment").getAsString());
assertEquals("com.judamar.hyperlink.HyperlinkMod",
    json.getAsJsonObject("entrypoints").getAsJsonArray("main").get(0).getAsString());
assertEquals("com.judamar.hyperlink.client.HyperlinkClient",
    json.getAsJsonObject("entrypoints").getAsJsonArray("client").get(0).getAsString());
assertEquals(">=0.19.5", json.getAsJsonObject("depends").get("fabricloader").getAsString());
assertEquals("~1.19.4", json.getAsJsonObject("depends").get("minecraft").getAsString());
assertEquals(">=17", json.getAsJsonObject("depends").get("java").getAsString());
assertTrue(json.getAsJsonObject("depends").has("fabric-api"));
```

- [ ] **Step 4: Run it to verify it fails**

Run: `./gradlew test --tests '*FabricModJsonTest'`
Expected: FAIL (resource `/fabric.mod.json` is null / NPE).

- [ ] **Step 5: Create `fabric.mod.json`, `HyperlinkMod`, `HyperlinkClient`**

`fabric.mod.json` with the values asserted above, `"version": "${version}"`, `"license"`, a one-line Spanish `description`. `HyperlinkMod.onInitialize()` logs `Hyperlink loaded`.

- [ ] **Step 6: Run the test and a full build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL; `build/libs/hyperlink-0.1.0.jar` exists.

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "feat: fabric project scaffold, single jar, CI"
```

---

### Task 2: Domain model and validations (T-006)

**Files:**
- Create: `common/model/{Dimension,Point,Segment,Route,Errors,InvalidRouteException}.java`
- Modify: `src/main/resources/assets/hyperlink/lang/es_es.json`
- Test: `RouteTest.java`, `LangKeysTest.java`, fixture `TestRoutes.java`

**Interfaces:**
- Produces (all in `com.judamar.hyperlink.common.model`, no Minecraft imports):
  - `enum Dimension { OVERWORLD("overworld"), NETHER("nether"), END("end"); String id(); static Optional<Dimension> fromId(String id) }`
  - `record Point(int x, int y, int z)` — compact constructor throws `InvalidRouteException(Errors.POINT_OUT_OF_RANGE)` outside the assumed ranges.
  - `record Segment(Dimension dimension, List<Point> points)` — `points` copied with `List.copyOf`.
  - `record Route(UUID id, String name, UUID authorUuid, Status status, int version, Instant createdAt, Instant updatedAt, List<Segment> segments)`; `enum Status { DRAFT, CLOSED }`; constants `MAX_NAME = 64`, `MAX_POINTS = 10_000`; `static String normalizeName(String raw)` (trims, throws `NAME_EMPTY` / `NAME_TOO_LONG`); compact constructor normalizes the name and enforces every rule in Global Constraints (closed-only rules: ≥1 segment, ≥2 points per segment; always: consecutive dimensions differ, total points ≤ `MAX_POINTS`, `version` ≥ 1). `static final UUID NO_AUTHOR = new UUID(0, 0)`.
  - `final class Errors` with `public static final String` keys, value pattern `"hyperlink.error.<snake_name>"`: `NAME_EMPTY, NAME_TOO_LONG, NAME_TAKEN, POINT_OUT_OF_RANGE, POINT_MALFORMED, SEGMENT_TOO_SHORT, SEGMENT_SAME_DIMENSION, ROUTE_EMPTY, TOO_MANY_POINTS, VERSION_INVALID, DIMENSION_UNKNOWN, JSON_MALFORMED, JSON_MISSING_FIELD, SCHEMA_NEWER`.
  - `class InvalidRouteException extends RuntimeException { InvalidRouteException(String key); String key() }`
  - Test fixture `TestRoutes.vacasetasStorage()`: closed route "Vacasetas-Storage", version 3, the three segments of the ERS §10 JSON example (overworld `[100,64,200],[120,64,240]`; nether `[15,70,30],[40,70,50]`; end `[0,70,0],[30,70,10]`).

- [ ] **Step 1: Write the failing tests**

`RouteTest` (each rejection asserts `assertThrows(InvalidRouteException.class, …).key()` equals the named key):
- `name_is_trimmed`: `"  Vacasetas-Storage  "` → `name()` is `"Vacasetas-Storage"`.
- `blank_name_rejected`: `""` and `"   "` → `NAME_EMPTY`.
- `name_length_boundary`: 64 chars OK, 65 → `NAME_TOO_LONG`.
- `point_range_boundaries`: `new Point(30_000_000, 319, -30_000_000)` OK; `(30_000_001,64,0)`, `(0,320,0)`, `(0,-65,0)` → `POINT_OUT_OF_RANGE`.
- `closed_route_needs_a_segment`: CLOSED, empty list → `ROUTE_EMPTY`.
- `closed_segment_needs_two_points`: CLOSED, one segment with 1 point → `SEGMENT_TOO_SHORT`.
- `draft_allows_empty_and_short_segments`: DRAFT with zero segments and with a 1-point segment constructs.
- `consecutive_same_dimension_rejected`: overworld, overworld (DRAFT and CLOSED) → `SEGMENT_SAME_DIMENSION`; overworld, nether, overworld is allowed.
- `point_cap`: 10,000 points total OK, 10,001 → `TOO_MANY_POINTS`.
- `version_must_be_positive`: 0 → `VERSION_INVALID`.
- `fixture_is_valid`: `TestRoutes.vacasetasStorage()` constructs (guards the fixture).

`LangKeysTest`: reflect over `Errors`' `public static final String` fields; assert each value is a key present in `/assets/hyperlink/lang/es_es.json` with a non-blank string (this covers keys added by later tasks automatically).

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteTest' --tests '*LangKeysTest'`
Expected: FAIL (compilation errors: classes undefined).

- [ ] **Step 3: Implement the model per the Interfaces block**

Records with validation in compact constructors; reassign `name` there after `normalizeName`. Define all `Errors` keys now (including the JSON/store ones used in Tasks 3–4) and add a Spanish sentence for each to `es_es.json`.

- [ ] **Step 4: Run the tests**

Run: `./gradlew test`
Expected: PASS, all tests green.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: route model with validation and Spanish error keys"
```

---

### Task 3: Versioned JSON serialization (T-007)

**Files:**
- Create: `common/storage/RouteJson.java`
- Test: `RouteJsonTest.java`; resource `src/test/resources/vacasetas-storage.json` (the ERS §10 example verbatim: `schemaVersion 1`, `route.name`, `route.version 3`, three segments with `dimension` ids and `[x,y,z]` point arrays; no `id`)

**Interfaces:**
- Consumes: Task 2 model and `Errors`.
- Produces: `final class RouteJson` with `static final int SCHEMA_VERSION = 1`; `static String toJson(Route route)`; `static Route fromJson(String json)` (throws only `InvalidRouteException`).
  File shape: the ERS example, plus optional fields inside `route`: `id`, `authorUuid`, `status` (`"draft"|"closed"`), `createdAt`, `updatedAt` (ISO-8601). `toJson` always writes all of them; `fromJson` defaults missing ones to: random id, `Route.NO_AUTHOR`, `CLOSED`, `Instant.now()` for both timestamps, and `version` defaults to 1 only if absent. The same format serves storage and export/import (RF-029/030).

- [ ] **Step 1: Write the failing tests**

- `reads_spec_example`: fixture parses; name `"Vacasetas-Storage"`, version 3, status CLOSED, dims `[OVERWORLD, NETHER, END]`, first point `(100,64,200)`, `id()` non-null.
- `roundtrip_preserves_route`: `assertEquals(r, RouteJson.fromJson(RouteJson.toJson(r)))` for `TestRoutes.vacasetasStorage()` and for a DRAFT with an empty segment.
- `newer_schema_rejected`: `schemaVersion: 2` → `SCHEMA_NEWER`.
- `malformed_input_rejected`: `""`, `"{"`, `"[]"`, `"null"` → `JSON_MALFORMED`.
- `missing_fields_rejected`: no `route`; no `route.name`; no `route.segments`; no `schemaVersion` → `JSON_MISSING_FIELD`.
- `unknown_dimension_rejected`: `"dimension":"the_nether"` → `DIMENSION_UNKNOWN`.
- `malformed_points_rejected`: `[1,2]`, `[1,2,3,4]`, `[1.5,2,3]`, `["a",2,3]`, `[1,2,null]` → `POINT_MALFORMED`.
- `overflowing_coordinates_rejected`: `[3000000000,64,0]` and `[4294967396,64,0]` → `POINT_OUT_OF_RANGE` (Review Focus 1; the second wraps to 100 under `getAsInt`).
- `bom_prefix_tolerated`: `"﻿" + json` parses.
- `unknown_fields_ignored`: extra top-level and `route` fields do not fail.
- `model_rules_propagate`: a closed route whose segment has one point → `SEGMENT_TOO_SHORT`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteJsonTest'`
Expected: FAIL (`RouteJson` undefined).

- [ ] **Step 3: Implement `RouteJson`**

Gson tree API (`JsonParser`), not reflection, so every failure maps to an `Errors` key. Strip a leading `﻿`. Catch `JsonParseException`/`IllegalStateException`/`ClassCastException` → `JSON_MALFORMED`. Read each coordinate by parsing the raw number text with `new BigDecimal(text)` and requiring it integral (`toBigIntegerExact`) and within `long` range before the `Point` range check — never `JsonElement.getAsInt()`, which wraps silently. Check `schemaVersion` before reading `route`.

- [ ] **Step 4: Run the tests**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: versioned route JSON read/write with strict validation"
```

---

### Task 4: Per-world store with atomic writes (T-008, T-010)

**Files:**
- Create: `common/storage/RouteStore.java`, resource `src/test/resources/demo-route/00000000-0000-0000-0000-0000000000a1.json` (a stored-form route: same shape as `toJson` output, `id` = `00000000-0000-0000-0000-0000000000a1`, name `"Demo Vacasetas-Storage"`, the three example segments, status closed)
- Test: `RouteStoreTest.java` (uses `@TempDir`)

**Interfaces:**
- Consumes: Task 2 model, Task 3 `RouteJson`.
- Produces: `final class RouteStore` (not thread-safe; used from the server thread):
  - `RouteStore(Path dir)` — does not touch disk.
  - `record LoadResult(int loaded, List<String> errors)`; `LoadResult load()` — reads every `*.json` in `dir` (ignores `*.tmp` and other files; missing dir = empty, no error); a file is accepted only if its stem equals its route's id; errors are strings `"<file>: <reason>"` and are also logged at WARN; bad files are never modified or deleted; a second route with an already-seen name (case-insensitive, trimmed) is skipped with an error.
  - `Collection<Route> all()`, `Optional<Route> get(UUID id)`, `Optional<Route> findByName(String name)` (case-insensitive, trimmed).
  - `void save(Route route) throws IOException` — throws `InvalidRouteException(NAME_TAKEN)` if another id has that name; writes `<id>.json.tmp` in `dir` (creating `dir` if absent), then `Files.move(tmp, target, ATOMIC_MOVE, REPLACE_EXISTING)`; updates the in-memory map only after the move succeeds.
  - `void delete(UUID id) throws IOException`.

- [ ] **Step 1: Write the failing tests**

- `save_then_reload_in_new_store`: save fixture; `new RouteStore(dir).load()` → `loaded == 1`, `get(id)` equals the route.
- `stray_tmp_does_not_replace_good_file`: save route; write garbage `{"sch` to `<id>.json.tmp`; reload → `loaded == 1`, errors empty, route unchanged.
- `corrupt_files_skipped_others_load`: one valid file, one zero-byte `.json`, one truncated `.json` → `loaded == 1`, `errors.size() == 2`, both bad files still exist with unchanged bytes.
- `newer_schema_file_untouched`: file with `schemaVersion: 2` → error mentions the file, bytes identical after load.
- `missing_directory_is_empty`: non-existent dir → `loaded == 0`, no exception; after `save`, dir exists.
- `names_unique_case_insensitive_and_trimmed`: save `"Vacasetas-Storage"`; saving a different id named `" vacasetas-storage "` → `NAME_TAKEN`; re-saving the same id (update) is OK; failed save writes no file.
- `delete_removes_file_and_entry`.
- `stores_in_different_dirs_are_isolated` (CA-008.3).
- `copied_file_is_rejected`: copy a valid `<id>.json` to `copy of <id>.json` → `loaded == 1`, one error, no duplicate in `all()`.
- `hand_edited_duplicate_name_skipped`: two valid files (different ids) with the same name → `loaded == 1`, one error.
- `loads_demo_route_resource`: copy the demo resource into a temp dir → `loaded == 1`, name `"Demo Vacasetas-Storage"`.
- `save_failure_leaves_memory_unchanged`: make `dir` a regular file so the write fails → `save` throws `IOException`, `all()` empty.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteStoreTest'`
Expected: FAIL (`RouteStore` undefined).

- [ ] **Step 3: Implement `RouteStore`**

Backed by a `LinkedHashMap<UUID, Route>`. Read files as UTF-8 via `RouteJson.fromJson`, catching `InvalidRouteException` and `IOException` per file. Write with UTF-8 and `Files.writeString`. If `ATOMIC_MOVE` is unsupported (`AtomicMoveNotSupportedException`), let it propagate — don't fall back to a non-atomic move. Logger: slf4j.

- [ ] **Step 4: Run the tests**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: atomic per-world route store"
```

---

### Task 5: Network skeleton, handshake and wiring (T-009)

**Files:**
- Create: `common/net/{Protocol,ClientMode,Handshake}.java`, `server/HyperlinkServer.java`, `client/state/ClientState.java`
- Modify: `HyperlinkMod.java` (call `HyperlinkServer.init()`), `client/HyperlinkClient.java`
- Test: `HandshakeTest.java`

**Interfaces:**
- Consumes: Task 4 `RouteStore`.
- Produces:
  - `Protocol`: `static final int VERSION = 1`; `static final Identifier HANDSHAKE = new Identifier("hyperlink", "handshake")`. One channel, both directions: the client sends an empty packet as a hello; the server replies with `writeVarInt(VERSION)`.
  - `enum ClientMode { PENDING, SYNCED, LOCAL_NO_SERVER_MOD, LOCAL_INCOMPATIBLE }`
  - `Handshake.decide(int clientVersion, OptionalInt serverVersion): ClientMode` — empty → `LOCAL_NO_SERVER_MOD`; equal → `SYNCED`; otherwise `LOCAL_INCOMPATIBLE`. Never returns `PENDING`.
  - `ClientState`: `static volatile ClientMode mode = PENDING`.
  - `HyperlinkServer.init()`: on `ServerLifecycleEvents.SERVER_STARTING` create `RouteStore` at `server.getSavePath(WorldSavePath.ROOT).resolve("hyperlink").resolve("routes")`, call `load()`, log `Hyperlink: {} route(s) loaded from {}` (WARN each load error); clear it on `SERVER_STOPPED`; register a `ServerPlayNetworking` global receiver for `HANDSHAKE` that replies with the version and ignores the request body. `static Optional<RouteStore> store()`.
  - `HyperlinkClient`: on `ClientPlayConnectionEvents.JOIN`, if `ClientPlayNetworking.canSend(HANDSHAKE)` send the empty hello, else set `LOCAL_NO_SERVER_MOD`; a `ClientPlayNetworking` receiver reads the varint inside try/catch (any exception → `OptionalInt.empty()` treated as incompatible: `LOCAL_INCOMPATIBLE`) and sets `ClientState.mode = decide(...)`; on `DISCONNECT` reset to `PENDING`. Log `Hyperlink: client mode = {}` whenever the mode changes.

- [ ] **Step 1: Write the failing test**

`HandshakeTest`:
- `same_version_is_synced`: `decide(1, OptionalInt.of(1)) == SYNCED`.
- `no_reply_is_local_without_server_mod`: `decide(1, OptionalInt.empty()) == LOCAL_NO_SERVER_MOD`.
- `older_and_newer_server_are_incompatible`: `decide(2, of(1))` and `decide(1, of(2))` == `LOCAL_INCOMPATIBLE`.
- `never_pending`: for versions 0, 1, 2, `Integer.MAX_VALUE` vs. present/empty, result != `PENDING`.

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew test --tests '*HandshakeTest'`
Expected: FAIL (classes undefined).

- [ ] **Step 3: Implement `Protocol`, `ClientMode`, `Handshake`**

- [ ] **Step 4: Run the test**

Run: `./gradlew test --tests '*HandshakeTest'`
Expected: PASS.

- [ ] **Step 5: Implement the wiring** (`HyperlinkServer`, `ClientState`, `HyperlinkClient`, `HyperlinkMod` as in Interfaces)

Leave a `// ponytail:` comment where `PENDING` can last forever if the server never replies: timeout/retry is T-040 (F6).

- [ ] **Step 6: Build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL, all tests green. The wiring itself is verified live in Task 6.

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "feat: version handshake and server-side route store lifecycle"
```

---

### Task 6: Test environments and H1 verification (T-004, H1)

**Files:**
- Create: `README.md` (how to run each environment and the exact expected log lines below)

**Interfaces:** none (verification only). Needs Xaero's World Map 1.39.12 and Minimap 25.2.10 (Fabric 1.19.4) jars downloaded by the user into a scratch folder; they are not committed.

- [ ] **Step 1: Dedicated server loads the stored route**

Run `./gradlew runServer` once, set `eula=true` in `run/eula.txt`, stop. Copy `src/test/resources/demo-route/00000000-0000-0000-0000-0000000000a1.json` to `run/world/hyperlink/routes/`. Run `./gradlew runServer` again.
Expected in `run/logs/latest.log`: `Hyperlink loaded` and `Hyperlink: 1 route(s) loaded from …/world/hyperlink/routes`. No `ClassNotFoundException`, no `Environment`/`client` class errors (RNF-003 CA-003.1). Run `grep -iE "exception|error" run/logs/latest.log` and confirm nothing from `hyperlink`. Stop the server (`stop`); the JSON file is still there byte-identical.

- [ ] **Step 2: Single player loads the same route and negotiates SYNCED**

Create a singleplayer world with `./gradlew runClient`, quit, copy the demo file into `run/saves/<world>/hyperlink/routes/`, open the world.
Expected in the client log: `Hyperlink: 1 route(s) loaded from …/saves/<world>/hyperlink/routes` and `Hyperlink: client mode = SYNCED`. Open the world to LAN; same log, no errors (RNF-014, CA-014.1).

- [ ] **Step 3: Dedicated server with the mod → SYNCED; without the mod → LOCAL_NO_SERVER_MOD**

With the Step 1 server running, join `localhost` from `runClient`. Expected: `client mode = SYNCED`. Then stop the server, install a plain Fabric 1.19.4 server (loader 0.19.5, Fabric API 0.87.2+1.19.4, no Hyperlink jar) in a separate folder, start it, join. Expected: `client mode = LOCAL_NO_SERVER_MOD` and the client does not crash.

- [ ] **Step 4: Client with Xaero's boots**

Copy the two Xaero's jars into `run/mods/`, start `runClient`, load a world. Expected: game reaches the title screen and the world; Hyperlink adds no warnings. Also boot once with only Hyperlink + Fabric API (no Xaero's).

- [ ] **Step 5: Write the README, tag H1**

README: prerequisites (JDK 17), `./gradlew build|test|runServer|runClient`, where routes are stored (`<world>/hyperlink/routes/<id>.json`), the log lines from Steps 1–3.

```bash
git add -A && git commit -m "docs: README with test environments and H1 checks" && git tag h1
```

---

## Self-review

- **Spec coverage (F1 scope):** T-003 → Task 1; T-004 → Task 6; T-005 → Task 1; T-006 → Task 2 (RN-001, RN-002, RN-004; RN-003 draft visibility and RN-009 are F2/F3 behavior, not model rules); T-007 → Task 3; T-008 → Task 4; T-009 → Task 5; T-010 → tests inside Tasks 2–5. RNF-002/003 → Tasks 1, 6; RNF-008 → Task 4; RNF-010 → Task 3; RNF-011 → `LangKeysTest`; RNF-014 persistence in world folder → Tasks 5, 6. Not in F1 by design: client-side local-mode store location (T-040), RNF-009 packet limits beyond the 10,000-point cap (T-039).
- **Type consistency:** `Errors` keys defined in Task 2 are the ones asserted in Tasks 3–4; `RouteStore.LoadResult`, `Route.NO_AUTHOR`, `Handshake.decide`, `Protocol.HANDSHAKE` are used with the same names throughout.
- **Resolved during execution:** Loom 1.19.3 (first guess) cannot run on Java 17; Loom 1.10.5 can. Other versions checked against the Fabric Maven/meta endpoints on 2026-10-24 (Loader 0.19.5, Fabric API 0.87.2+1.19.4, Yarn 1.19.4+build.2).
