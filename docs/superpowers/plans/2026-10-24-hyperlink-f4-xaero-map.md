# Hyperlink F4 — Route Drawing on Xaero's Maps Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The player's active route is drawn as a line with start and end markers on Xaero's World Map (and, best effort, on the Minimap), following zoom and panning, showing only the segments of the dimension the map displays; without a supported Xaero's the mod keeps working and draws nothing (milestone H4).

**Architecture:** One Mixin into Xaero's `GuiMap.render`, applied only when Xaero's World Map is exactly 1.39.12, with no compile-time dependency on Xaero's (its jars are not on any Maven repo and are "All Rights Reserved"): the mixin targets the class by name and calls a bridge that reads Xaero's private fields by reflection. Geometry (which segments, line quads) is Minecraft-free and unit-tested; only the final GL draw is not. Everything Xaero-specific lives in `com.judamar.hyperlink.client.xaero` (RNF-012).

**Tech Stack:** Same as F1–F3. New: Sponge Mixin (bundled with Fabric Loader) with an `IMixinConfigPlugin`, reflection, `BufferBuilder`/`Tessellator` for the draw.

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/ERS_AquariumSMP_Hyperlink_v0.2.docx` (RF-018, RF-019, RF-020, RN-006, RNF-004, RNF-005, RNF-006, RNF-012, decision D-01) and `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (phase F4 = T-023 to T-029, milestone H4). Builds on tag `h3`.

**Scope:** Plan 4 of 6. T-023 (the spike) is done as part of writing this plan, see "Spike result". T-024 to T-029 are Tasks 1 to 6. Out of scope: HUD notices (F5), in-world line and particles (F5), a Minimap drawing that would need a second hard-to-verify mixin if Task 4's check says it does not fit (RF-019 is "Should").

## Spike result (T-023, decision D-01)

User decision: **Mixin**, compatible with zoom and the rest of the map behaviour. Findings from `XaerosWorldMap_1.39.12_Fabric_1.19.4.jar` (Minimap 25.2.10 looked at only for Task 4):

- The map screen is `xaero.map.gui.GuiMap`; its draw method is Screen's `render(MatrixStack, int, int, float)`, intermediary name `method_25394` (dev runtime name `render`; Loader remaps mod jars in dev).
- Private fields on `GuiMap`: `double cameraX`, `double cameraZ` (block coordinates at the screen centre), `double scale` (zoom), `MapProcessor mapProcessor`. They keep their names in dev and production because they are Xaero's own.
- Inside `render`, just before the map elements (waypoints, player trackers) are drawn, Xaero calls `matrices.scale(scale, scale, 1)` and then `WorldMap.mapElementRenderHandler.render(...)`. **There is exactly one call to `MapElementRenderHandler.render` in `GuiMap.render`: that is the injection point** (`@At(value="INVOKE", target="Lxaero/map/element/MapElementRenderHandler;render", shift=BEFORE)`, no descriptor, so Minecraft mapping names do not matter).
- At that point the matrix maps **block offset from the camera** to screen: Xaero draws the player arrow with `drawArrowOnMap(matrices, buf, playerX - cameraX, playerZ - cameraZ, yaw, size)`. So a vertex at `(x - cameraX, z - cameraZ)` lands on the right pixel at any zoom and pan, and zoom needs no maths of our own. `+z` is down on screen.
- The dimension the map is showing (which can differ from the player's, the map has a dimension switch) is `mapProcessor.getMapWorld().getCurrentDimensionId()` (a `RegistryKey<World>`). Drawing the segments of the dimension *shown* satisfies RF-020 in the default case (the map shows the player's dimension) and stays correct when the player switches the map's dimension. This refines RF-020 (assumption).
- World Map's `xaero.map.element` renderers are an internal per-marker icon system, not a polyline API, and not a documented extension point; a polyline of up to 10,000 points would be 10,000 icon elements. Rejected.
- Failure modes handled by design: `@Inject require = 0` and `"required": false` in the mixin config (a moved method disables the feature instead of crashing), a config plugin that applies the mixin only for the exact Xaero's version (RNF-004), and a try/catch in the bridge that disables drawing after the first exception (CA-005.2).

## Minimap spike result (Task 4, done 2026-10-24): not implemented in F4

> **Update:** RF-019 was implemented afterwards (commit `40dae1c`) by hooking `MinimapElementOverMapRendererHandler.render` with `@ModifyArgs` and reading its `ps`/`pc`/`zoom`/`halfViewW`/`halfViewH`/`circle` fields, with our own clipping (`RouteLines.minimapQuads`). Verified live by the user. The analysis below is the original one.

`MinimapRenderer.renderMinimap` and `MinimapFBORenderer` (Minimap 25.2.10) were read the same way. Two candidate anchors exist and neither is as clean as the World Map one:

- `MinimapElementOverMapRendererHandler.render` in `renderMinimap` (one call). The matrix there is only "centre of the minimap, un-scaled by the GUI factor"; zoom (`zoom * guiScale / 2` passed to `prepareRender`) and the rotation (`getRenderAngle`) are applied inside the handler, and these elements are drawn over the map **outside** the minimap's circle or square clipping, so a route line would have to be clipped by our own code for both shapes.
- `MinimapElementMapRendererHandler.render` in `MinimapFBORenderer.renderChunksToFBO` (one call). It is inside the clipped, rotated pipeline, but the pipeline is several framebuffers (terrain, scaling, rotation) with anti-aliasing and size changes, and `MinimapSafeModeRenderer` is a second renderer with a different code path for GPUs without FBO support.

Getting rotation on/off, both shapes, every zoom and both renderers right needs a visual try-and-see loop for each path, which is out of proportion for a "Should" requirement (RF-019). **RF-019 is deferred**; the World Map (RF-018, "Must") is delivered. Suggested path for a later iteration: hook the FBO anchor, verify the frame with the player's own arrow, skip safe mode (log that it is unsupported).

## Global Constraints

- F1–F3 constraints hold (Java 17, one jar, client-only code under `client/`, Spanish texts, per-player active route in `ClientState.catalog()`).
- Xaero's World Map exactly `1.39.12`, Minimap exactly `25.2.10` (RNF-004). A different version, or none, means: mixin not applied, one WARN log with the detected and expected versions (nothing logged when the mod is absent), every other Hyperlink feature unchanged (RNF-005).
- No `compileOnly`/`modCompileOnly` dependency on Xaero's, no Xaero's class referenced from code that loads without the mixin; Xaero's objects are reached only by reflection inside the bridge (RNF-012).
- Only segments whose dimension equals the displayed map dimension are drawn (RN-006, RF-020). A route revisiting a dimension draws every segment in it.
- Coordinates are subtracted from the camera in `double` before casting to `float` (routes reach ±30,000,000).
- Line thickness is constant on screen (2 framebuffer pixels), start marker green, end marker red, line colour ARGB `0xFF19C3E6` (assumption; the client approves the look at H4).
- The draw restores the GL state it changes (blend, shader, cull) and never throws into Xaero's render path.
- No per-frame allocation in the draw path once the geometry for (route id, version, dimension) is cached.

## Review Focus

1. A route near ±30,000,000 with the camera far away, and a camera exactly on a point: no jitter, `NaN` or missing segments (double subtraction), off-screen routes cost almost nothing. → Tasks 2 and 5.
2. Zoom at both extremes, a tiny or huge window, and `scale` of `0` or `NaN`: nothing drawn instead of an exception or a full-screen smear. → Task 3.
3. Xaero's absent, another version, or a moved target method: no crash, one WARN (or none if absent), route management and screen unaffected; an exception while drawing turns drawing off once with one ERROR. → Tasks 1 and 3.
4. Active route deleted, edited, deactivated, or the map's dimension switched while the map is open: the next frame matches the catalog. → Tasks 2 and 3.
5. GL state leaks: Xaero's icons, the player arrow, and waypoints must look identical to before after our draw. → Task 3 (live check).

---

## File Structure

```
src/main/java/com/judamar/hyperlink/
  common/geom/        Polyline, RouteLines (segments of a dimension -> polylines; quads; markers), LineCache
  client/xaero/       XaeroCompat (versions + verdict), XaeroMixinPlugin, XaeroWorldMap (bridge), XaeroMinimap (bridge, Task 4)
  client/xaero/mixin/ GuiMapMixin, MinimapMixin (Task 4)
src/main/resources/hyperlink.xaero.mixins.json
src/main/resources/fabric.mod.json                (+ mixins entry, client only)
src/test/java/com/judamar/hyperlink/
  client/xaero/XaeroCompatTest, common/geom/RouteLinesTest, common/geom/LineCacheTest, common/geom/RouteLinesBenchTest
```

---

### Task 1: Version gate and mixin plumbing (T-024, RNF-004, RNF-005, RNF-012)

**Files:**
- Create: `client/xaero/XaeroCompat.java`, `client/xaero/XaeroMixinPlugin.java`, `src/main/resources/hyperlink.xaero.mixins.json`, test `client/xaero/XaeroCompatTest.java`
- Modify: `src/main/resources/fabric.mod.json`

**Interfaces:**
- Produces:
  - `XaeroCompat.WORLD_MAP_ID = "xaeroworldmap"`, `WORLD_MAP_VERSION = "1.39.12"`, `MINIMAP_ID = "xaerominimap"`, `MINIMAP_VERSION = "25.2.10"`.
  - `enum XaeroCompat.Verdict { ABSENT, SUPPORTED, UNSUPPORTED }`.
  - `static Verdict XaeroCompat.verdict(Optional<String> installedVersion, String expected)` — empty is `ABSENT`; equal strings `SUPPORTED`; anything else `UNSUPPORTED` (no semver ranges: the ERS says exact).
  - `static String XaeroCompat.warning(String modName, String installed, String expected)` — `"Hyperlink: Xaero's World Map 1.40.0 found, expected 1.39.12; route drawing on that map is disabled"`.
  - `XaeroMixinPlugin implements IMixinConfigPlugin`: `shouldApplyMixin(target, mixin)` returns true only when the mod that owns that mixin (`GuiMapMixin` → World Map, `MinimapMixin` → Minimap) is `SUPPORTED`, reading the version from `FabricLoader.getInstance().getModContainer(id)`; logs `warning(...)` once per mod in `onLoad` when `UNSUPPORTED`.
  - Mixin config `hyperlink.xaero.mixins.json`: `"required": false`, `"package": "com.judamar.hyperlink.client.xaero.mixin"`, `"plugin": "com.judamar.hyperlink.client.xaero.XaeroMixinPlugin"`, `"compatibilityLevel": "JAVA_17"`, `"client": ["GuiMapMixin"]`, `"injectors": {"defaultRequire": 0}`. Registered in `fabric.mod.json` as `"mixins": [{"config": "hyperlink.xaero.mixins.json", "environment": "client"}]`.

- [ ] **Step 1: Write the failing test** `XaeroCompatTest`: `verdict(Optional.empty(), "1.39.12")` is `ABSENT`; `Optional.of("1.39.12")` is `SUPPORTED`; `"1.39.11"`, `"1.40.0"`, `"1.39.12-beta"`, `""` are `UNSUPPORTED`; `warning("Xaero's World Map", "1.40.0", "1.39.12")` equals the sentence above exactly.

- [ ] **Step 2: Run to verify it fails**

Run: `./gradlew test --tests '*XaeroCompatTest'`
Expected: FAIL (class missing).

- [ ] **Step 3: Implement** `XaeroCompat`, `XaeroMixinPlugin` (the other `IMixinConfigPlugin` methods return their no-op defaults), the config and the `fabric.mod.json` entry. Add an empty `GuiMapMixin` placeholder only if the config needs the class to exist; otherwise leave `"client": []` until Task 3.

- [ ] **Step 4: Run to verify it passes, then boot both ways**

Run: `./gradlew build`, then `./gradlew runClient` once with `run/mods/` holding the Xaero's jars (expect: no WARN from Hyperlink) and once with the two Xaero's jars moved out of `run/mods/` (expect: no WARN and no error: Xaero's absent is silent). Put the jars back after.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: Xaero's version gate and mixin config plumbing"
```

---

### Task 2: Route geometry, dimension filter and cache (T-026 logic, RF-020, RN-006)

**Files:**
- Create: `common/geom/Polyline.java`, `common/geom/RouteLines.java`, `common/geom/LineCache.java`, tests `common/geom/RouteLinesTest.java`, `common/geom/LineCacheTest.java`

**Interfaces:**
- Consumes: `Route`, `Segment`, `Dimension`.
- Produces:
  - `record Polyline(int[] xs, int[] zs)` — one segment's points in order.
  - `List<Polyline> RouteLines.forDimension(Route route, Dimension dim)` — one polyline per segment whose dimension is `dim`, in route order; empty when none (CA-020.2).
  - `int RouteLines.lineQuads(Polyline line, double camX, double camZ, double halfWidth, float[] out, int at)` — for every consecutive pair of points writes one quad as 8 floats `(x0,z0,x1,z1,x2,z2,x3,z3)` of offsets from the camera (`double` subtraction, then cast), extended by `halfWidth` at both ends (square caps, so joins overlap without gaps); skips pairs whose two points are equal; returns the new `at`. `static int RouteLines.maxFloats(Polyline line)` = `8 * (points - 1)`.
  - `int RouteLines.markerQuad(int x, int z, double camX, double camZ, double halfSize, float[] out, int at)` — one axis-aligned square, 8 floats.
  - `LineCache`: `List<Polyline> get(Route route, Dimension dim)` returns the same list instance while `(route.id(), route.version(), dim)` is unchanged, recomputes otherwise; `void clear()`.

- [ ] **Step 1: Write the failing tests.**
  - `RouteLinesTest`: `forDimension_keepsOnlyMatchingSegments` — vacasetas route, `NETHER` gives exactly the nether points (CA-020.1); `forDimension_noSegmentsGivesEmpty` (CA-020.2); `forDimension_routeRevisitingADimension` — OW, NE, OW gives two OW polylines; `lineQuads_horizontalSegment` — `(0,0)-(10,0)`, `halfWidth 1`, camera `(0,0)`: the 4 corners are `{(-1,-1),(11,-1),(11,1),(-1,1)}` in any order; `lineQuads_diagonalIsPerpendicularToTheSegment` — `(0,0)-(10,10)`: the two long edges are at distance `halfWidth` from the axis; `lineQuads_subtractsCameraInDouble` — points at `x = 29_999_999` with camera `x = 29_999_990.5`: first corner x within `1e-3` of `8.5 - 1` (a float subtraction would be off by whole blocks); `lineQuads_skipsRepeatedPoints` — `(0,0),(0,0),(10,0)` gives one quad; `lineQuads_singlePointGivesNothing`; `maxFloats` matches the written count for a 5,000-point polyline; `markerQuad_isASquareAroundThePoint`.
  - `LineCacheTest`: `sameKeyReturnsSameInstance`; `newVersionRecomputes`; `otherDimensionRecomputes`; `clearForgets`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteLinesTest' --tests '*LineCacheTest'`
Expected: FAIL (compilation).

- [ ] **Step 3: Implement.** For a segment from `a` to `b` with direction `d = (b-a)/|b-a|` and normal `n = (-d.z, d.x)`, the corners are `a - d*h ± n*h` and `b + d*h ± n*h` (all in doubles, then relative to the camera, then cast to `float`).

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: route line geometry for a dimension, with cache"
```

---

### Task 3: Draw the active route on Xaero's World Map (T-025, RF-018, CA-005.2)

**Files:**
- Create: `client/xaero/XaeroWorldMap.java`, `client/xaero/mixin/GuiMapMixin.java`
- Modify: `src/main/resources/hyperlink.xaero.mixins.json` (list `GuiMapMixin`)

**Interfaces:**
- Consumes: `ClientState.catalog().active()`, `LineCache`, `RouteLines`, `Dimension.fromWorldId`.
- Produces:
  - `GuiMapMixin`: `@Mixin(targets = "xaero.map.gui.GuiMap")`, an abstract class with one `@Inject(method = {"method_25394", "render"}, remap = false, require = 0, at = @At(value = "INVOKE", target = "Lxaero/map/element/MapElementRenderHandler;render", shift = At.Shift.BEFORE))` handler `(MatrixStack matrices, int mouseX, int mouseY, float delta, CallbackInfo ci)` that calls `XaeroWorldMap.drawRoute(this, matrices)`. No `@Shadow`: Xaero's fields are read by the bridge (a missing `@Shadow` target would fail class loading).
  - `static void XaeroWorldMap.drawRoute(Object guiMap, MatrixStack matrices)`: returns at once when disabled or no active route; reads `cameraX`, `cameraZ`, `scale` and `mapProcessor.getMapWorld().getCurrentDimensionId()` through cached `Field`/`Method` handles (`getDeclaredField` + `setAccessible`); maps the dimension id with `Dimension.fromWorldId(key.getValue().toString())`; gets polylines from a `LineCache`; refuses to draw when `scale` is not finite and > 0; derives the pixel size of one local unit from `matrices.peek().getPositionMatrix().m00()` and sets `halfWidth = 1 / thatScale` (2 px wide line), `markerHalf = 3 / thatScale`; fills a reused `float[]`; draws with `RenderSystem.setShader(GameRenderer::getPositionColorProgram)`, `BufferBuilder` in `QUADS` / `POSITION_COLOR`, blending on, culling off, and restores the state it changed; start marker green and end marker red at the first and last point of each drawn polyline. Any `Throwable` is caught: log one ERROR `Hyperlink: Xaero's World Map drawing disabled: <message>` and set a `disabled` flag so it never runs again this session. Logs once at first successful draw: `Hyperlink: drawing the active route on Xaero's World Map`.

- [ ] **Step 1: Implement the bridge and the mixin** as above. There is no unit test for the GL draw; the geometry and gating it relies on are tested in Tasks 1 and 2.

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Boot check.** `./gradlew runServer` and `./gradlew runClient --args="--server localhost --port 25565"` (the server runs in `run-server/`). Expected in the client log: no mixin errors, and after opening the map (default key `M`) with an active route the single line `drawing the active route on Xaero's World Map`.

- [ ] **Step 4: Alignment check by eye.** Activate the demo route (`/hyperlink activar "Demo Vacasetas-Storage"`), teleport near its first point `(100, 64, 200)` (`/tp @s 100 64 200`), open the map: the line's start marker must sit exactly under the player's arrow; zoom in and out with the wheel and drag the map: the marker stays under the arrow's position for that coordinate, and the line keeps its 2 px width. Open the map in the Nether (`/execute in minecraft:the_nether run tp @s 15 70 30`): only the nether segment shows. Xaero's icons and arrow look as before (no tint, no missing textures).

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: draw the active route on Xaero's World Map through a mixin"
```

---

### Task 4: Minimap (T-027, RF-019, Should): deferred after its mini-spike

The spike in "Minimap spike result" above is Steps 1 and 2 of this task and concluded to keep the World Map only, as this task's own criteria say. Nothing to implement; `XaeroMixinPlugin` already maps `MinimapMixin` to the Minimap version check so a later iteration only adds the mixin and its bridge.

- [x] **Step 1: Mini-spike** (done, recorded above).
- [x] **Step 2: Decide** (World Map only; RF-019 deferred; to be reported to the user and in the README).
- [ ] **Step 3: Commit the recorded outcome**

```bash
git add -A
git commit -m "docs: record the Minimap spike outcome, RF-019 deferred"
```

---

### Task 5: Performance with long routes (T-028, RNF-006)

**Files:**
- Modify: `common/geom/RouteLines.java`, `client/xaero/XaeroWorldMap.java`
- Test: `common/geom/RouteLinesBenchTest.java`, `common/geom/RouteLinesTest.java`

**Interfaces:**
- Produces: `int RouteLines.lineQuads(Polyline line, double camX, double camZ, double halfWidth, double minX, double minZ, double maxX, double maxZ, float[] out, int at)` — an overload that skips every segment whose bounding box, grown by `halfWidth`, lies outside the rectangle `[minX, maxX] x [minZ, maxZ]` (offsets from the camera), and merges runs of points closer than `2 * halfWidth` (they would draw as one dot). The Task 2 overload stays and calls it with an infinite rectangle.

- [ ] **Step 1: Write the failing tests.**
  - `RouteLinesTest`: `cullsSegmentsOutsideTheRectangle` — a polyline crossing the rectangle yields only the quads that touch it; one entirely outside yields none; `keepsASegmentThatCrossesTheRectangleWithBothEndsOutside`; `mergesPointsCloserThanTheLineWidth` — 1,000 points 0.01 apart in a row at `halfWidth 1` write far fewer than 999 quads but still cover the whole extent (min and max x of the output equal the first and last point `∓ halfWidth`).
  - `RouteLinesBenchTest` (a smoke bench, not a proof): a 5,000-point polyline built from a zig-zag, 2,000 warm-up and 2,000 measured iterations of `lineQuads` with a reused buffer: print the mean in microseconds and assert it is under 1,000 µs (the CPU half of RNF-006's 1 ms; the GL half is measured live in Step 4); a 10,000-point polyline asserts under 2,000 µs.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*RouteLinesTest' --tests '*RouteLinesBenchTest'`
Expected: FAIL (overload missing).

- [ ] **Step 3: Implement the culling overload and use it from `XaeroWorldMap`** with the visible rectangle derived from the window's framebuffer size and `m00` (grow it by one screen on each side so a wrong guess cannot hide a visible segment).

- [ ] **Step 4: Measure in the game.** Add a `-Dhyperlink.xaero.profile=true` switch that logs the mean time of `drawRoute` every 600 frames. Import or create a 5,000-point route (`/hyperlink importar` of a generated file is enough), activate it, keep the map open for 60 s and note the log means; do the same with 10,000 points and watch that activating it does not freeze the game for more than 1 s (CA-006.2 asks for 20,000; the route model caps at 10,000 points, so the 10,000 case stands for it).

- [ ] **Step 5: Run everything and commit**

```bash
./gradlew build
git add -A
git commit -m "perf: cull and merge route segments before drawing, with a bench"
```

---

### Task 6: Verification, README and H4 (T-029)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Full test run.** `./gradlew clean build`. Expected: BUILD SUCCESSFUL; report the test count.
- [ ] **Step 2: Supported version.** Client with the two Xaero's jars: open the map with and without an active route, activate and deactivate while the map is open (the line appears and disappears), delete the active route from another console (it disappears), switch the map's dimension with Xaero's own button (the segments change to that dimension), walk through a portal with the map open (CA-020.3). No ERROR in the log.
- [ ] **Step 3: No Xaero's.** Move the Xaero's jars out of `run/mods/`; the client boots with no Hyperlink WARN or ERROR, `/hyperlink activar` works, the screen works.
- [ ] **Step 4: Unsupported version.** Temporarily change `WORLD_MAP_VERSION` in `XaeroCompat` to `"1.39.11"`, run the client: expect exactly one WARN naming `1.39.12` and `1.39.11`, the map opens and draws nothing, everything else works. Revert the constant.
- [ ] **Step 5: Forced failure.** Temporarily make `XaeroWorldMap.drawRoute` throw: expect one ERROR "drawing disabled", the map keeps working, no repeated errors. Revert.
- [ ] **Step 6: README and tag.** Document the supported Xaero's versions, what is drawn, and the Minimap outcome of Task 4. Commit, ask the user for the H4 sign-off on how the line looks (colour, width, markers), then:

```bash
git add README.md
git commit -m "docs: F4 Xaero's integration notes"
git tag -a h4 -m "H4: active route drawn on Xaero's maps"
```

---

## Self-review

- **Spec coverage:** RF-018 → Tasks 2, 3 (CA-018.1 alignment check; CA-018.2 in Task 1 and Task 6 step 4; CA-018.3 by the camera-relative maths and Task 3 step 4); RF-019 → Task 4 (explicit fallback if it does not fit); RF-020 → Task 2 (CA-020.1, CA-020.2) and Task 6 step 2 (CA-020.3); RNF-004 → Task 1; RNF-005 → Tasks 1, 3, 6; RNF-006 → Task 5 (CA-006.2's 20,000 is above the model's 10,000 cap, stated there); RNF-012 → the `client/xaero` package and the no-compile-dependency rule. H4 criteria (RF-018, RF-020, RNF-006 measured) are all covered.
- **Types:** `Polyline`, `RouteLines` and `LineCache` from Task 2 are what Tasks 3 to 5 call; `XaeroCompat` from Task 1 is used by the plugin only.
- **Proportion:** one Mixin, one bridge, pure geometry with tests; the only untested code is the GL draw, verified by eye against Xaero's own player arrow.
- **Risks to watch live:** the matrix really being block-offset-from-camera at the anchor (Task 3 step 4 is the check; if the line is offset, read the matrix state once more in `GuiMap.render` before changing the maths), and `require = 0` hiding a failed injection (the "drawing the active route" log line proves it applied).
