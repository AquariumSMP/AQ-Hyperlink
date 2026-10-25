# Hyperlink F6 — Sync robustness, audit, limits and delivery Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close the gaps left in synchronisation (RF-024/025, CA-023.2), add an audit trail (T-041), prove the size and speed limits (RNF-007, RNF-009), and deliver version 1.0.0 with user documentation (T-045, T-047).

**Architecture:** F3 already delivered the catalog sync (handshake, full catalog, one packet per change, catalog cleared on disconnect, so every connection starts from the server's truth). F6 adds only what is missing: the client ignores a route older than the one it holds, tells the player once when the server speaks another protocol, the server logs who ran which command, and tests pin the packet size and catalog speed. No new packets.

**Tech Stack:** Java 17, Fabric 0.87.2+1.19.4, JUnit 5. Same layout as F1–F5.

**Spec:** `/mnt/General/personal_projects/hyperlink-mod/Plan_de_Trabajo_AquariumSMP_Hyperlink_v0.2.docx` (phase F6) and `ERS_AquariumSMP_Hyperlink_v0.2.docx` (RF-024, RF-025, RNF-007, RNF-009, RNF-010, CA-023.2). Text extractions are not in the repo; the figures used are copied below.

## Decisions that change the work plan (user, 2026-10-24)

- **T-039, T-049, T-050 dropped.** Any player manages routes (memory `no-admin-required`), so there are no permissions to check, no "owner as administrator" and no admin/player test matrix.
- **T-040 (local mode) is met by single player.** The user tested the mod alone in single player (the integrated server has the mod, the commands live in its tree) and it works. A *dedicated* server **without** the mod is not supported: the commands are server-side, so there is nothing to type (ERS RNF-001 CA-001.1 is therefore not covered; report it, do not build `/hlocal`).
- **T-046 (training admins) dropped**: there are no admins. T-048 (two weeks of support) is not a code task.
- **No particles, no world lines** (memory `no-particles`).

## Global Constraints

- Java 17, one jar, client-only code under `client/`, Minecraft-free logic under `common/` with tests (F1–F5 constraints hold).
- `Protocol.VERSION` stays `1` (no packet changes).
- Route limits (already in the model): name ≤ 64 chars, ≤ 10,000 points per route, coordinates within ±30,000,000, `y` within `-64..319`; a packet's route JSON ≤ `Protocol.MAX_ROUTE_JSON` = 1,000,000 characters.
- Targets (ERS RNF-007, assumptions): a catalog of 200 routes reaches a client in under 5 s; a change reaches connected clients in under 2 s on a LAN.
- Player-visible texts in Spanish, with the key in `es_es.json` (`en_us.json` is a build-time copy; `LangKeysTest` checks every `Msg`/`Errors` constant exists).
- Commits end with the two attribution lines of the session.

## Review Focus

1. A route with 10,000 points at the extreme coordinates must fit in one packet (`MAX_ROUTE_JSON`); if it does not, the server would throw on its own thread while syncing. → Task 3.
2. A stale or duplicated route packet (lower or equal version) must not replace a newer copy, and a route that is deleted then recreated with the same name must still arrive. → Task 1.
3. A server with another protocol version: the player is told once, not on every packet, and routes from that server are not shown as synced. → Task 1.
4. A malformed, empty or oversized packet body must never break the handshake or crash a client. → Task 3.
5. A command that fails must not appear in the audit log as done; the console and command blocks (no player) never reach the service. → Task 2.

---

## File Structure

```
src/main/java/com/judamar/hyperlink/
  common/catalog/Catalog.java        (modify: ignore an older version)
  common/model/Msg.java              (modify: one key)
  client/HyperlinkClient.java        (modify: tell the player on incompatibility)
  server/HyperlinkCommands.java      (modify: audit line in run())
src/main/resources/assets/hyperlink/lang/es_es.json   (modify)
src/test/java/com/judamar/hyperlink/
  common/catalog/CatalogTest.java    (modify)
  common/storage/RouteJsonLimitsTest.java  (create)
README.md, gradle.properties        (modify)
```

---

### Task 1: Client sync robustness (T-037, T-038, RF-025, CA-023.2)

**Files:**
- Modify: `common/catalog/Catalog.java`, `common/model/Msg.java`, `client/HyperlinkClient.java`, `es_es.json`
- Test: `common/catalog/CatalogTest.java`

**Interfaces:**
- Consumes: `Catalog.put(Route)`, `Route.version()`, `ClientState.setMode(ClientMode)`, `ClientMode.LOCAL_INCOMPATIBLE`.
- Produces: `Catalog.put` keeps the held copy when the new one has a **lower** version (equal replaces: it is the same data and the call stays idempotent); `Msg.SYNC_INCOMPATIBLE = "hyperlink.msg.sync_incompatible"`.

- [ ] **Step 1: Write the failing tests** in `CatalogTest`:
  - `put_ignoresALowerVersionOfTheSameRoute` — put version 5, then the same id at version 3: `get(id).version()` is still 5 and `revision()` did not change.
  - `put_replacesWithEqualOrHigherVersion` — version 3 then 3 (different name) replaces and bumps `revision()`; then 5 replaces.
  - `put_aRecreatedRouteWithANewIdIsNotBlockedByTheOldVersion` — delete id A (v7), put a route with the same name and a new id at v1: it is present.
  - `put_activeRouteSeesTheNewerVersion` — activate, put a higher version: `active()` returns it (existing behaviour, pinned).

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew test --tests '*CatalogTest'`
Expected: FAIL on the lower-version test only.

- [ ] **Step 3: Implement** in `Catalog.put`: if a route with the same id is held and `route.version() < held.version()`, return without changes. One `if`.

- [ ] **Step 4: Tell the player on incompatibility.** Add `Msg.SYNC_INCOMPATIBLE` with the Spanish text «Hyperlink: este servidor usa otra versión del protocolo; las rutas del servidor no se sincronizan.» In `HyperlinkClient`'s handshake receiver, when the decided mode is `LOCAL_INCOMPATIBLE` (both the version mismatch and the unreadable-reply branch), `client.execute(...)` a one-time `client.player.sendMessage(Text.translatable(Msg.SYNC_INCOMPATIBLE).formatted(Formatting.RED))` and a `WARN` log with the server's version. The receiver runs once per connection, so "once" holds without extra state.

- [ ] **Step 5: Run everything and commit**

```bash
./gradlew build
git add -A
git commit -m "feat: ignore stale route versions and tell the player about an incompatible server"
```

---

### Task 2: Audit log (T-041)

**Files:**
- Modify: `server/HyperlinkCommands.java` (`run()`)

**Interfaces:**
- Consumes: `CommandContext.getInput()`, `ServerPlayerEntity.getName()`.
- Produces: one `INFO` line per **successful** command, `Hyperlink: <player> ran "<input>"`, written after `op.apply` returns and before the reply is sent. Failed commands (`InvalidRouteException`, `IOException`) and non-player sources log nothing there.

No unit test: the line sits in the Minecraft-bound adapter, whose branches (player required, service missing, error mapping) are already covered by the server checks of F2/F3; a pure function would only wrap `String.format`. Verified live in Step 2.

- [ ] **Step 1: Implement** the log line in `run()` right after `Text reply = op.apply(...)`.

- [ ] **Step 2: Verify in the dev server**: start `./gradlew runServer` (folder `run-server/`), run `/hyperlink nueva prueba`, then `/hyperlink nueva` with an empty name and a duplicate name. `run-server/logs/latest.log` shows one `ran` line for the first and none for the failures.

- [ ] **Step 3: Commit**

```bash
git add -A
git commit -m "feat: log each successful command with the player who ran it"
```

---

### Task 3: Limits and speed (T-043, RNF-007, RNF-009)

**Files:**
- Create: `common/storage/RouteJsonLimitsTest.java`
- Modify (only if a test fails): `common/storage/RouteJson.java` or `common/net/Protocol.java`

**Interfaces:**
- Consumes: `RouteJson.toJson(Route)`, `RouteJson.fromJson(String)`, `Protocol.MAX_ROUTE_JSON`, `Route.MAX_POINTS`, `Point.MAX_HORIZONTAL`, `Point.MIN_Y`/`MAX_Y`.
- Produces: tests only (and a raised `MAX_ROUTE_JSON` if the first one fails).

- [ ] **Step 1: Write the tests**
  - `worstCaseRouteFitsInOnePacket` — a closed route of 10,000 points at `(-30_000_000, -64, -30_000_000)` split into the segments the model allows, a 64-character name of non-ASCII characters (`é`) and the longest `version`: `RouteJson.toJson(route).length() <= Protocol.MAX_ROUTE_JSON`, and `fromJson(toJson(route))` equals the route.
  - `catalogOf200RoutesRoundTripsQuickly` — 200 routes of 100 points each: serialise and parse all of them in under 1,000 ms (the CPU part of RNF-007's 5 s; the network part is the live check in Task 4).
  - `rejectsEveryMalformedPacketWithoutOtherExceptions` — for `""`, `"{"`, `"[]"`, `"null"`, a 1,000,001-character string, a route with 10,001 points and one with `x = 30_000_001`: `fromJson` throws `InvalidRouteException` and nothing else.

- [ ] **Step 2: Run**

Run: `./gradlew test --tests '*RouteJsonLimitsTest'`
Expected: PASS. If `worstCaseRouteFitsInOnePacket` fails, raise `MAX_ROUTE_JSON` to the measured worst case rounded up to the next 100,000 and rerun (both `Protocol` and the `readString` calls use the constant); if `rejectsEvery…` fails, fix `RouteJson` so the stray exception becomes `InvalidRouteException`, then rerun. Say which case happened in the commit message.

- [ ] **Step 3: Commit**

```bash
git add -A
git commit -m "test: pin the packet size, catalog speed and malformed-input handling"
```

---

### Task 4: Documentation and delivery (T-045, T-047)

**Files:**
- Modify: `README.md`, `gradle.properties` (`mod_version=1.0.0`)

- [ ] **Step 1: README** gets, near the top, a short "Install and use" section: put the jar in `mods/` of the server **and** of each client (the server alone is not enough because the screen, map drawing and notices are client-side), the supported Minecraft/Fabric/Java and Xaero's versions, the command list in one table, the `config/hyperlink.json` settings, and where routes live (`<world>/hyperlink/routes/`, one JSON per route) with the **backup** instruction (copy that folder while the server is stopped; restoring it is copying back). A short "What is not covered" list: dedicated servers without the mod, particles and in-world lines (dropped by the user), Minimap with another Xaero version.

- [ ] **Step 2: Version and jar.** Set `mod_version=1.0.0`; `./gradlew clean build` and check `build/libs/hyperlink-1.0.0.jar` exists and `unzip -l` shows `fabric.mod.json`, `hyperlink.xaero.mixins.json` and the lang files.

- [ ] **Step 3: Live acceptance (user, T-042/T-044).** With the jar in a dedicated server and two clients (one with Xaero's, one without):
  1. Both join; player A creates and closes a route; player B sees it in `/hyperlink listar` within 2 s without reconnecting (CA-024.1).
  2. A edits a point of a route that B has active; B's map line and HUD notice use the new point (CA-024.3).
  3. A deletes the route B has active: B's line disappears and `activar` is cleared (CA-012.3).
  4. B leaves and rejoins: the catalog is the server's (RF-025).
  5. Stop and restart the server: all routes are still there (CA-008.1).
  6. A client without Xaero's runs every command and screen without errors in the log (RNF-005).
  7. Single player (already checked by the user) and "open to LAN" with a second client.

- [ ] **Step 4: Commit and tag after the user's sign-off**

```bash
git add -A
git commit -m "docs: install guide and 1.0.0"
git tag -a h6 -m "H6: Hyperlink 1.0.0"
```

The tag waits for the user's approval of Step 3 (milestone H6 is the client's acceptance).
