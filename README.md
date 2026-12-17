<p align="center"><img src="docs/img/logo.png" width="160" alt="Hyperlink"></p>

# Hyperlink

Fabric mod for Minecraft 1.20.1: travel routes between dimensions (Overworld → Nether → End) for AquariumSMP.
One jar for client and server. Requires Java 17, Fabric Loader 0.19.5 and Fabric API 0.92.13+1.20.1.

## Install and use

1. Put `hyperlink-<version>.jar` in the `mods/` folder of the **server and of every player**: the route list, the map
   drawing and the notices are client-side, so a server-only install shows nothing to the players. Everyone also needs
   Fabric Loader 0.19.5 and Fabric API 0.92.13+1.20.1 on Minecraft 1.20.1 with Java 17.
2. Xaero's is optional. For the routes on the maps use exactly **World Map 1.39.12** and **Minimap 25.2.10**; with any
   other version the mod logs one warning and simply doesn't draw.
3. In game, `/hyperlink` opens the route list; the full command table is below. Anyone can create, edit and delete
   routes. Settings for the arrival notices are in `config/hyperlink.json` on each client.
4. Each successful command is written to the server log as `Hyperlink: <player> ran "<command>"`.

**Backup:** routes are plain files in `<world>/hyperlink/routes/` (one JSON per route). With the server stopped, copy that
folder to back it up and copy it back to restore. `/hyperlink exportar` also writes a route to `hyperlink/export/`.

**Not covered:** a dedicated server without the mod (the commands live in the server, so there is nothing to type);
particles and lines drawn in the world (dropped on purpose); the maps with other Xaero's versions.

## Build and test

```
./gradlew build      # compiles, runs the unit tests, writes build/libs/hyperlink-<version>.jar
./gradlew test
./gradlew runServer  # dev dedicated server in run-server/ (set eula=true in run-server/eula.txt on first start)
./gradlew runClient  # dev client; add --args="--server localhost --port 25565" to join a server on launch
```

The dev server has its own folder because a client and a server in the same one rewrite each other's
`.fabric/processedMods`, which makes Xaero's crash the client at start.

The build needs a JDK 17 running Gradle: Loom 1.10.5 is the newest Loom that runs on Java 17.

## Commands (milestones H2 and H3)

The server commands can be run by any player; they work on dedicated servers and in single player / LAN. Names are a proposal (ERS P-15).
Segment and point numbers start at 1. Put a route name in quotes if it has spaces. The console cannot run them
(no position).

| Command | What it does |
|---|---|
| `/hyperlink nueva <nombre>` | Starts a draft with an empty segment in your current dimension. One draft per player. |
| `/hyperlink punto` | Adds your block position to the current segment. Rejects another dimension (close the segment first) and a repeat of the last point. |
| `/hyperlink tramo` | Closes the current segment (needs 2 points) and opens the next one in your current dimension, which must differ. |
| `/hyperlink deshacer` | Removes the last point, or the empty trailing segment. |
| `/hyperlink terminar` | Publishes the draft as a closed route. |
| `/hyperlink cancelar [confirmar]` | Discards your draft. |
| `/hyperlink punto editar <ruta> <tramo> <n> [<x> <y> <z>]` | Moves a point to your position (same dimension as the segment) or to the typed coordinates. |
| `/hyperlink punto borrar <ruta> <tramo> <n>` | Deletes a point (a closed segment keeps at least 2). |
| `/hyperlink punto insertar <ruta> <tramo> <n>` | Inserts your position so it becomes point `n`. |
| `/hyperlink tramo borrar <ruta> <tramo>` | Deletes a segment (neighbours must not end up in the same dimension). |
| `/hyperlink renombrar <ruta> <nuevo>` | Renames a route. |
| `/hyperlink borrar <ruta> [confirmar]` | Deletes a route. |
| `/hyperlink listar [<texto>] [<pagina>]` | Lists closed routes (10 per page), optionally filtered by a piece of the name (any case). |
| `/hyperlink exportar <ruta>` | Writes `<world>/hyperlink/export/<name>.json`. |
| `/hyperlink importar <archivo> [<nuevo nombre>]` | Creates a new route from `<world>/hyperlink/import/<archivo>`. Only name and segments are read; the id is always new. A taken name is rejected unless you give another one. Files over 8 MiB are refused. |
| `/hyperlink` | Opens the route screen: search box, list, Activar / Desactivar. |
| `/hyperlink activar <ruta>` | Makes a closed route your active one (one at a time; not saved between sessions). |
| `/hyperlink desactivar` | Clears your active route. |

Activation lives on your client only (nobody else sees it). The server relays `activar`, `desactivar` and the bare
`/hyperlink` to your client, which keeps the routes the server sends when you join and whenever one changes (drafts are
never sent). Every `/hyperlink` command is a server command on purpose: client commands with the same root would hide
the server's subcommands, because Fabric only forwards a command to the server when its root is unknown to the client.
On a server without the mod nothing is listed.

Editing a closed route raises its `version` by 1; building a draft does not. Drafts are saved on every change and
are only visible to their author.

## Xaero's World Map and Minimap (milestone H4)

The active route (`/hyperlink activar`) is drawn on the World Map as a 2 px line with a green start marker and a red
end marker on every segment, following zoom and panning. It draws the segments of the dimension the map is showing.

- Supported exactly: **World Map 1.39.12** and **Minimap 25.2.10**. Any other version, or none, leaves Xaero's
  untouched: one `WARN` names the detected and expected versions (nothing is logged if Xaero's is absent) and every
  other Hyperlink feature works the same.
- Log lines: `Hyperlink: Xaero's World Map hook active` at start-up when the mixin merged, and
  `Hyperlink: drawing the active route on Xaero's World Map` the first time a route is drawn.
- If drawing ever throws, one `ERROR` says so, drawing turns itself off for the session and the map keeps working.
- `-Dhyperlink.xaero.profile=true` (JVM argument) logs the average drawing cost per frame every 600 frames.
- **Minimap** (RF-019): the same line and markers, rotated and zoomed like the minimap's own waypoints and cut to its
  square or round shape. It hooks the call that draws the waypoints (`MinimapElementOverMapRendererHandler.render`),
  so it also works with "lock north" on or off. Log: `Hyperlink: Xaero's Minimap hook active`, and
  `Hyperlink: drawing the active route on Xaero's Minimap` the first time it draws.
- All Xaero's-specific code is in `com.judamar.hyperlink.client.xaero`; Xaero's is not a compile dependency (its classes
  are reached by name and reflection), so the build needs none of its jars.

## HUD notices (milestone H5)

With a route active (`/hyperlink activar`), the HUD announces:

- **End of a segment:** "Fin del tramo 1. Entra al portal: el siguiente tramo empieza en el Nether (15, 70, 30)." when you
  come within the arrival radius of the last point of a segment of the dimension you are in.
- **Destination:** "¡Has llegado a tu destino! Ruta «Nombre» completada." at the end of the last segment.

A segment-end notice fires when you *enter* the radius, not while you stay inside; it fires again after you leave the
radius (or the dimension) and come back. The destination fires once per activation. Deactivating, activating a route
(even the same one again) or leaving the world resets it.

Settings, in `config/hyperlink.json` of the game folder (created with these values on first start; a broken file means
the defaults and one warning in the log):

| Key | Default | Range |
|---|---|---|
| `arrivalRadius` | `5.0` blocks (3D distance) | 1 to 64 |
| `noticeSeconds` | `10` | 1 to 60 |

Particles and a line drawn in the world are not part of the mod.

## HUD minimap

The active route is also drawn in a corner of the screen, with or without Xaero's: a square that follows you, north up,
showing the segments of the dimension you are in (nothing is drawn if the route has none there). Change it from the
panel's **Minimapa** button, or by hand in `config/hyperlink-minimap.json`:

| Key | Default | Values |
|---|---|---|
| `enabled` | `true` | `true` / `false` |
| `corner` | `BOTTOM_RIGHT` | `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` |
| `size` | `96` | 48 to 256 (the buttons cycle 64, 96, 128, 160) |
| `zoom` | `0` | radius in blocks around you; `0` fits the whole route (buttons: 0, 32, 64, 128, 256) |
| `opacity` | `50` | background, 10 to 100 % |

The control "Mostrar/ocultar minimapa de la ruta" (unassigned) toggles it. It is hidden while the panel is open.

## Where routes live

`<world folder>/hyperlink/routes/<route-id>.json`, one file per route, written atomically (`.json.tmp` then move).
The same path is used by dedicated servers and by single player / LAN worlds. Unreadable files are skipped and
logged, never modified.

## Test environments (milestone H1)

Expected log lines:

| Environment | Line |
|---|---|
| any | `Hyperlink loaded` |
| world with routes | `Hyperlink: N route(s) loaded from <world>/hyperlink/routes` |
| client joins a server with the mod | `Hyperlink: client mode = SYNCED` |
| client joins a server without the mod | `Hyperlink: client mode = LOCAL_NO_SERVER_MOD` |
| client joins a server with another protocol version | `Hyperlink: client mode = LOCAL_INCOMPATIBLE` |

A sample stored route for manual checks: `src/test/resources/demo-route/00000000-0000-0000-0000-0000000000a1.json`
(copy it into `<world>/hyperlink/routes/`).

A plain Fabric server for the "without the mod" case: download the launcher from
`https://meta.fabricmc.net/v2/versions/loader/1.20.1/0.19.5/<installer>/server/jar`, put Fabric API in `mods/`.

Xaero's World Map 1.39.12 and Minimap 25.2.10 (Fabric 1.20) go in `run-1.20.1/mods/` for the compatibility checks.

## Releases and license

Every push and pull request runs `./gradlew build` on GitHub Actions. A push to `main` or to an `mc-*` branch (one per Minecraft version: `main` is 1.19.4, `mc-1.20.1` is 1.20.1) also publishes a GitHub release
with the jar when `mod_version` in `gradle.properties` has no release yet: bump it to ship. MIT license, see `LICENSE`.
