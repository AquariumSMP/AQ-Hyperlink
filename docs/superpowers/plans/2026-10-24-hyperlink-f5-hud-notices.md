# Hyperlink F5 — HUD Notices Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** While a route is active, the HUD tells the player when they reach the end of a segment (and where the next one starts) and when they reach the destination (milestone H5).

**Architecture:** What decides a notice (`ArrivalTracker`), how long it shows (`NoticeBoard`), and the settings (`HyperlinkConfig`) are Minecraft-free classes with plain JUnit tests. A thin client class (`HudNotices`) feeds the tracker once per client tick from the player's position and dimension and draws the notice with Fabric's `HudRenderCallback`. Nothing goes over the network: it reads the active route from the client `Catalog` (F3).

**Tech Stack:** Same as F1–F4. New: Fabric `ClientTickEvents` and `HudRenderCallback` (already in Fabric API 0.87.2), Gson for the config file.

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/ERS_AquariumSMP_Hyperlink_v0.2.docx` (RF-021, RF-022, RN-006, P-12) and `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (phase F5 = T-030 to T-035, milestone H5). Builds on tag `h4`.

**Scope:** Plan 5 of 6. T-030 to T-032 are Tasks 1 and 2, T-035 is Task 3. **Dropped by the user: T-033 (RF-031, a line in the world) and T-034 (RF-032, particles).** Nothing in the mod will draw in the world or spawn particles; if that changes, each gets its own plan.

## Global Constraints

- F1–F4 constraints hold (client-only code under `client/`, Spanish texts in `es_es.json`, the active route lives in `ClientState.catalog()`, errors never crash the client).
- Notices only for the **active** route and only for segments of the **player's current dimension** (RN-006, CA-021.2).
- Defaults from the ERS (P-12): arrival radius **5 blocks**, a notice shows for **10 seconds**. Both configurable in `<game dir>/config/hyperlink.json` (T-030 asks for a configurable radius): `arrivalRadius` clamped to 1–64 and `noticeSeconds` clamped to 1–60. A missing file is created with the defaults; an unreadable or invalid file means defaults plus one WARN.
- Distance is the 3D distance from the player's position to the segment's last point (assumption; points are recorded at the player's feet).
- A segment-end notice fires when the player **enters** the radius, not while they stand inside; it fires again only after they left the radius (or changed dimension) and came back (CA-021.3). The destination notice fires once per activation (CA-022.2): deactivating, activating another route or running `activar` again resets it.
- At most one notice on screen; a newer one replaces it. If several would fire in one tick, the one furthest along the route wins.
- Texts (assumption, the client approves them at H5):
  - segment end: `Fin del tramo %s. Entra al portal: el siguiente tramo empieza en %s (%s, %s, %s).` with the dimension as `el Overworld` / `el Nether` / `el End`;
  - destination: `¡Has llegado a tu destino! Ruta «%s» completada.`

## Review Focus

1. Teleporting onto an end point, or entering the world already inside the radius: one notice, not one per tick, and the 10 seconds count from that moment. → Tasks 1 and 2.
2. Same coordinates in another dimension (Nether and Overworld coordinates overlap), and a dimension change while inside a radius: no notice for segments of the other dimension, and coming back inside re-arms. → Task 1.
3. Route deactivated, deleted by an admin, edited, or activated again while a notice is up or while the player stands in a radius: the stale notice goes away, reactivation re-arms the destination, an edited version does not re-fire by itself. → Tasks 1 and 2.
4. Config file missing, empty, not JSON, wrong types, negative radius, `0` seconds, huge numbers: defaults or clamped values and one WARN, never an exception. → Task 1.
5. `client.player` or `client.world` null (loading, dying), hidden HUD (F1), a small window or a large GUI scale: no exception, no notice drawn over a hidden HUD, long text wraps inside the screen. → Task 2.

---

## File Structure

```
src/main/java/com/judamar/hyperlink/
  common/notice/  Notice, ArrivalTracker, NoticeBoard
  common/config/  HyperlinkConfig
  common/model/   Msg (+ keys)
  client/hud/     HudNotices (tick feed + draw)
  client/         HyperlinkClient (+ wiring)
src/test/java/com/judamar/hyperlink/
  common/notice/ArrivalTrackerTest, common/notice/NoticeBoardTest,
  common/config/HyperlinkConfigTest
```

---

### Task 1: Settings, arrival tracker and notice board (T-030, T-032, RF-021, RF-022)

**Files:**
- Create: `common/config/HyperlinkConfig.java`, `common/notice/Notice.java`, `common/notice/ArrivalTracker.java`, `common/notice/NoticeBoard.java`, tests `common/config/HyperlinkConfigTest.java`, `common/notice/ArrivalTrackerTest.java`, `common/notice/NoticeBoardTest.java`
- Modify: `common/model/Msg.java`, `lang/es_es.json`

**Interfaces:**
- Consumes: `Route`, `Segment`, `Point`, `Dimension`.
- Produces:
  - `record HyperlinkConfig(double arrivalRadius, int noticeSeconds)`; `static HyperlinkConfig DEFAULTS = new HyperlinkConfig(5.0, 10)`; `static HyperlinkConfig parse(String json, Consumer<String> warn)` — never throws: a non-object, a missing key, a wrong type, `NaN`/infinite values fall back to the default for that key and call `warn` once per problem; values are clamped to 1–64 and 1–60; `static HyperlinkConfig load(Path file, Consumer<String> warn)` — creates the file with the defaults (pretty JSON) when missing, reads it otherwise, `IOException` means defaults and a warning.
  - `record Notice(Kind kind, String routeName, int segment, Dimension nextDimension, Point next)` with `enum Kind { SEGMENT_END, DESTINATION }` (`segment` is 1-based; for `DESTINATION` the last three are `0`/`null`).
  - `ArrivalTracker(double radius)`:
    - `Optional<Notice> update(Route active, Dimension dim, double x, double y, double z)` — call once per tick; `active` and `dim` may be `null` (nothing active / unknown dimension) and then the state resets;
    - `void reset()`.
  - `NoticeBoard(long durationMillis, long fadeMillis)`: `void show(Notice n, long nowMillis)`, `Optional<Notice> current(long nowMillis)` (empty after the duration), `float alpha(long nowMillis)` (1.0 until the last `fadeMillis`, then linearly to 0, 0 when none), `void clear()`.
  - `Msg` keys `NOTICE_SEGMENT_END`, `NOTICE_DESTINATION`, `DIM_OVERWORLD`, `DIM_NETHER`, `DIM_END`, and `static String Msg.dimension(Dimension)` returning the matching `DIM_*` key.

- [ ] **Step 1: Write the failing tests.**
  - `HyperlinkConfigTest`: `parse` of `{"arrivalRadius":8,"noticeSeconds":20}` gives those values; `{}` gives `DEFAULTS` with no warning; `"{ not json"`, `"[]"`, `""` give `DEFAULTS` with one warning; `{"arrivalRadius":-3}` clamps to 1 and warns, `{"arrivalRadius":1e9}` clamps to 64, `{"noticeSeconds":0}` clamps to 1, `{"noticeSeconds":"ten"}` falls back to the defaults with a warning; `load` of a missing path creates the file and a second `load` of it returns `DEFAULTS`; `load` of a directory path returns `DEFAULTS` with a warning.
  - `ArrivalTrackerTest` (the vacasetas route: OW end `(120,64,240)`, Nether end `(40,70,50)`, End end `(30,70,10)`, next starts `(15,70,30)` Nether and `(0,70,0)` End; radius 5):
    - `entering_the_first_segment_end_fires_with_the_next_point` — at `(118,64,240)` in the Overworld: `SEGMENT_END`, `segment 1`, `nextDimension NETHER`, `next (15,70,30)` (CA-021.1);
    - `standing_inside_does_not_fire_again` — ten more updates at the same spot return empty;
    - `leaving_and_coming_back_fires_again` — move to `(140,64,240)` then back: fires (CA-021.3);
    - `other_dimension_never_fires` — at `(120,64,240)` in the Nether: empty (CA-021.2); then in the Overworld at the same spot: fires (the other dimension re-armed it);
    - `radius_is_3d_and_inclusive` — 5 blocks away exactly fires, 5.01 does not, 4 blocks to the side but 20 blocks up does not;
    - `last_segment_end_is_the_destination_once` — at `(30,70,10)` in the End: `DESTINATION` with the route name (CA-022.1); leaving and returning: empty (CA-022.2);
    - `reset_rearms_the_destination` — after `reset()` or an `update(null, …)` the destination fires again;
    - `other_route_resets` — updating with a route of another id re-arms everything;
    - `edited_version_does_not_refire` — same id, version+1, still standing inside: empty;
    - `furthest_along_wins_when_two_fire_in_one_tick` — a route whose segment 1 ends within 2 blocks of the end of segment 2 (same dimension impossible, so use a 3-segment route OW, NE, OW whose segment 1 end and segment 3 end are 3 blocks apart in the Overworld): the `DESTINATION` is returned;
    - `starting_inside_the_radius_fires_once` — first `update` already inside returns the notice, the second returns empty (Review Focus 1);
    - `single_segment_route_goes_straight_to_destination`.
  - `NoticeBoardTest`: `show` then `current` within the duration returns it, at exactly the duration it is empty; a newer `show` replaces the older and restarts the time; `alpha` is `1.0` before the fade, `0.5` halfway through it, `0` after; `clear` empties it.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*HyperlinkConfigTest' --tests '*ArrivalTrackerTest' --tests '*NoticeBoardTest'`
Expected: FAIL (compilation: classes missing).

- [ ] **Step 3: Implement.** `ArrivalTracker` keeps `UUID routeId`, a `boolean[] inside` (per segment) and `boolean destinationDone`; for each segment in `dim` it computes `inside_i`, fires on `inside_i && !wasInside_i` (segment ends) or `inside_i && !destinationDone` (last segment), and sets `wasInside_i = inside_i`; segments of other dimensions are stored as outside. Texts in `es_es.json` as in Global Constraints. `HyperlinkConfig.parse` reads with Gson's `JsonParser` inside a try/catch.

- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew build`
Expected: PASS (all earlier tests too, `LangKeysTest` covers the new keys).

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: arrival tracker, notice board and settings for the HUD notices"
```

---

### Task 2: HUD notice on screen (T-031, RF-021, RF-022)

**Files:**
- Create: `client/hud/HudNotices.java`
- Modify: `client/HyperlinkClient.java`

**Interfaces:**
- Consumes: Task 1, `ClientState.catalog().active()`, `Dimension.fromWorldId`, `Msg`.
- Produces: `HudNotices.register()` called from `HyperlinkClient.onInitializeClient()`; `static void HudNotices.reset()` (clears the tracker and the board) called from the `ACTIVE` receiver and from the join and disconnect hooks. It registers:
  - `ClientTickEvents.END_CLIENT_TICK`: returns at once when `client.player` or `client.world` is null (and resets), maps `client.world.getRegistryKey().getValue().toString()` through `Dimension.fromWorldId` (empty means `null`), calls `tracker.update(active.orElse(null), dim, player.getX(), player.getY(), player.getZ())`, and `board.show(notice, System.currentTimeMillis())` when one comes back. The tracker and board are built from `HyperlinkConfig.load(FabricLoader.getInstance().getConfigDir().resolve("hyperlink.json"), LOGGER::warn)` once at registration.
  - `HudRenderCallback.EVENT`: nothing when `board.current(now)` is empty or `client.options.hudHidden`; otherwise builds the `Text` (`Text.translatable(Msg.NOTICE_SEGMENT_END, segment, Text.translatable(Msg.dimension(dim)), x, y, z)` or `NOTICE_DESTINATION`), wraps it with `textRenderer.wrapLines(text, Math.min(width - 40, 360))`, and draws the lines centred at one quarter of the screen height, white with the board's alpha over a translucent dark box (`fill`), skipping the draw when the alpha makes the text colour alpha ≤ 3.

- [ ] **Step 1: Implement** as above. No unit test: the logic is Task 1's; the wiring is checked in Task 3.

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Boot check.** `./gradlew runServer` and `./gradlew runClient --args="--server localhost --port 25565"`: the client boots with no error; `run/config/hyperlink.json` exists with the defaults.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat: HUD notices at the end of a segment and at the destination"
```

---

### Task 3: Real-game verification, README and H5 (T-035)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Full test run.** `./gradlew clean build`. Expected: BUILD SUCCESSFUL; report the test count.
- [ ] **Step 2: Notices on the demo route.** Server in `run-server/` and a client as in F4. `/hyperlink activar "Demo Vacasetas-Storage"`. `/tp @s 120 64 240`: the segment-end notice appears (text with the Nether point `15, 70, 30`) and disappears by itself after about 10 seconds while standing still. Walk 10 blocks away and back: it appears again. `/execute in minecraft:the_nether run tp @s 40 70 50`: notice for segment 2 pointing at the End `0, 70, 0`. `/execute in minecraft:the_end run tp @s 30 70 10`: the destination notice; leave and return: nothing. In the Nether stand at `120 64 240` (an Overworld segment end): nothing (CA-021.2).
- [ ] **Step 3: Re-arming.** `/hyperlink desactivar` then `/hyperlink activar "Demo Vacasetas-Storage"` at the End point: the destination notice appears again. Deactivate while a notice is showing: it disappears. Press F1 with a notice showing: nothing is drawn.
- [ ] **Step 4: Settings.** Set `arrivalRadius` to `2` and `noticeSeconds` to `3` in `run/config/hyperlink.json`, restart the client: 3 blocks away no longer triggers and the notice lasts 3 seconds. Put `{ broken` in the file: the client boots with one WARN and the defaults.
- [ ] **Step 5: README and tag.** Document the notices and the config file. Commit, ask the user for the H5 sign-off on the texts and the radius, then:

```bash
git add README.md
git commit -m "docs: F5 notices and settings"
git tag -a h5 -m "H5: HUD notices at segment ends and destination"
```

---

## Self-review

- **Spec coverage:** RF-021 → Tasks 1 and 2 (CA-021.1 radius and coordinates, CA-021.2 other dimension, CA-021.3 10 s and re-arm); RF-022 → Tasks 1 and 2 (CA-022.1, CA-022.2). RF-031 and RF-032 are dropped by the user. The H5 criterion ("CA of RF-021 and RF-022 pass on a real route") is Task 3 steps 2 and 3, on the demo route.
- **Types:** `Notice` and `ArrivalTracker` from Task 1 are what `HudNotices` uses in Task 2; `HyperlinkConfig` feeds both.
- **Proportion:** three small pure classes with tests and one thin client class; the HUD draw is the only untested code.
