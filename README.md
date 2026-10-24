# Hyperlink

Fabric mod for Minecraft 1.19.4: travel routes between dimensions (Overworld → Nether → End) for AquariumSMP.
One jar for client and server. Requires Java 17, Fabric Loader 0.19.5 and Fabric API 0.87.2+1.19.4.

## Build and test

```
./gradlew build      # compiles, runs the unit tests, writes build/libs/hyperlink-<version>.jar
./gradlew test
./gradlew runServer  # dev dedicated server in run/ (set eula=true in run/eula.txt on first start)
./gradlew runClient  # dev client; add --args="--server localhost --port 25565" to join a server on launch
```

The build needs a JDK 17 running Gradle: Loom 1.10.5 is the newest Loom that runs on Java 17.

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
`https://meta.fabricmc.net/v2/versions/loader/1.19.4/0.19.5/<installer>/server/jar`, put Fabric API in `mods/`.

Xaero's World Map 1.39.12 and Minimap 25.2.10 (Fabric 1.19.4) go in `run/mods/` for the compatibility checks.
