# Boat Telemetry

A client-side ice boat training mod for **Minecraft 26.3 / Fabric**. Build a course, chase your all-time record, and inspect your driving after the finish.

[![Build](https://github.com/11kkiirr/boat_telemetry/actions/workflows/build.yml/badge.svg)](https://github.com/11kkiirr/boat_telemetry/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/11kkiirr/boat_telemetry)](https://github.com/11kkiirr/boat_telemetry/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**[Download the latest release](https://github.com/11kkiirr/boat_telemetry/releases/latest)** · [Report a bug](https://github.com/11kkiirr/boat_telemetry/issues) · [Release notes](docs/releases/v0.3.1.md)

![Training dashboard](docs/screenshots/training-dashboard.png)

![Telemetry analysis](docs/screenshots/telemetry-analysis.png)

These screenshots come from the client game test. The dashboard and analysis use a synthetic demonstration lap; the [HUD screenshot](docs/screenshots/time-attack-hud.png) comes from a real boat run on blue ice.

More views: [expanded map](docs/screenshots/expanded-map.png), [expanded speed graph](docs/screenshots/expanded-speed-graph.png), [editor gizmos](docs/screenshots/editor-gizmos.png), and [racing ribbon](docs/screenshots/racing-ribbon.png).

## Install

Requirements:

| Component | Version |
| --- | --- |
| Minecraft | 26.3 |
| Java | 25 or newer |
| Fabric Loader | **0.19.3 or newer** |
| Fabric API | **0.165.2+26.3**, or a newer build for Minecraft 26.3 |

Copy `boat-telemetry-0.3.1.jar` and Fabric API into the Minecraft instance's `mods` directory. Use the regular mod jar, not the `-sources.jar`. No server mod is required. Boat movement and blocks are unchanged.

The loader requirement has an inclusive lower bound and no pinned latest version. The minimum follows Fabric API's declared requirement; Minecraft compatibility is deliberately restricted to 26.3.

## Language

English and Ukrainian are supported. Select **Ukrainian** in Minecraft’s **Options → Language** menu; the dashboard, editor, world labels, HUD units, key bindings and status messages follow the game language. Other languages fall back to English. Track names, saved data and CSV column names remain unchanged. See the [Ukrainian dashboard](docs/screenshots/ukrainian-training.png) and [compact editor](docs/screenshots/ukrainian-compact-editor.png).

## First course

1. Join your world or server and press **B**.
2. Open **Tracks → New track**. Choose a name, circuit or sprint, and gate dimensions.
3. Close the dashboard. Stand or sit in the boat at the center of the start line and **look in the driving direction**. Press **K** to place the start.
4. Travel around the course, pressing **K** at each sector boundary in driving order. A circuit needs at least one sector gate.
5. For a sprint, reopen the editor at the finish and select **Set finish here**. A circuit uses the start gate as its finish.
6. Save the track. Approach the start from behind the gate's arrow, driving a boat, and cross it forward to begin.

Gates are finite vertical planes. While editing, native gizmos show a translucent frame, a start/sector/finish label, and a direction arrow. Gates disappear when the draft is saved or discarded. Height is centered on the placement position. The default gate is 16 blocks wide and 8 blocks high. Width and height settings apply to newly placed or replaced gates.

The editor lets you revisit, replace and remove any gate. Drafts survive closing the dashboard, but are not saved across game restarts. Saving an edited track increments its revision; recordings from previous layouts remain on disk and do not compete with the new layout. The containing folder determines the world/server. Each course retains its dimension and revision, so a copied course works in the receiving world/server without changing its JSON.

## Training

The race HUD stays hidden until you cross the start. A compact panel centered above the hotbar shows only elapsed time and live delta. A sector or finish delta fills the same panel for one second, then the normal view returns. Improvements play a soft chime; slower sectors are silent. Hide the HUD or disable the chime in **Settings**. Aborting hides the panel until the next start crossing.

- **Lap delta:** compares your current position with the all-time record lap for this track revision, inside the current sector. Negative green values mean faster; positive red values mean slower. A first lap establishes the reference.
- **Sector results:** compare each sector's own duration with the corresponding sector on the **all-time record lap**, frozen as the reference when the attempt starts. A fast individual sector on a slower lap does not change that comparison. The first lap establishes the reference. Finishing displays the total lap delta in the same panel.
- **Circuit continuity:** finishing immediately starts the next lap at the same interpolated crossing time. Sprints re-arm the start after finishing.
- **Racing line:** a joined ribbon shows the all-time record trajectory. Its color shifts from mint on straights through amber to coral on sharp bends, using the recorded path's geometric curvature. The optional purple ghost is an outlined marker at the record lap's position at your elapsed time. World guides use native gizmos rather than particles.
- **Persistent records:** the best complete lap, last lap and recorded lap count are restored from this world/server’s folder. Reconnecting, restarting or reselecting a course preserves its record. Every attempt uses the record that existed at its start.
- **Reload files:** rereads the current world/server folder after you copy or edit course files. It cancels an active attempt and waits for pending writes before loading; saved records remain intact. Save or discard an open editor draft first.

Timing starts only while you are the boat's controlling passenger. Leaving the boat, death, changing boats/worlds, missed or out-of-order forward sector crossings, crossing any course gate backwards, a long capture gap, or a large position correction invalidates an active attempt. **R** aborts and re-arms timing; it does not move you or your boat. The track editor suspends race capture. A backwards crossing shows a brief cancellation message, discards the active attempt and re-arms the start; it never saves an invalid lap or changes existing records. Direction checks use the gate’s finite width and height, so returning outside a gate does not cancel the attempt. Reversing away after touching a gate plane also counts as a backwards crossing.

Single-player pause freezes capture time. Multiplayer menus do not pause the world or timer. Timing uses a monotonic clock with interpolated gate crossings between client ticks; normal telemetry sampling is approximately 20 Hz. Millisecond display precision does not imply millisecond measurement accuracy.

## Telemetry and analysis

Every valid completed lap is recorded automatically. **Analysis** includes:

- Recorded lap history and the all-time record reference.
- A top-down trajectory map: the selected lap is colored from slower red to faster green, and the all-time record is cyan.
- Overlaid speed graphs with sector boundaries and a movable replay cursor. Hover the graph to inspect a position in time; use playback to follow both paths.
- **Expand charts** opens a larger inspection view with separate **Map** and **Speed** tabs. Scroll over the map to zoom around the cursor, drag to pan, and use **Reset map** to fit the course again. The larger speed graph shares the map's replay cursor.
- Average speed, maximum speed, distance, collision events, overall corner speed, and per-sector differences.
- Detected turns with entry, minimum and exit speeds. Previous/next turn controls move the replay cursor to a turn.
- Instantaneous speed, heading rate, drift angle, movement controls and collision status at the cursor.
- Lap-time consistency: population standard deviation over the latest ten available laps for the selected track revision.
- CSV export for spreadsheets and external analysis.

The HUD, sector comparisons, racing ribbon, ghost and analysis all use the same **all-time record lap** for the selected track revision. Replay and speed overlays align by each lap's normalized time, not by equal distance or equal position.

Charts are antialiased at display resolution, with linear texture filtering. Static map and graph layers are rendered on a background thread and cached; playback, hover, and dashboard scrolling update overlays without rebuilding the curves. Resizing, selecting another recording, or changing the map view regenerates the affected surface. Chart textures are released when their screen closes.

Average speed is horizontal distance divided by elapsed time. Corner speed is time weighted for samples whose absolute boat heading rate is at least 15 degrees per second. Detected turns merge steering gaps up to 0.25 seconds and require at least 0.25 seconds of duration. Drift is the signed difference between horizontal velocity direction and boat heading; it is zeroed near rest. Collision events count transitions into horizontal collision, rather than every tick spent touching a wall.

## Controls

All bindings can be changed in **Options → Controls → Key Binds → Boat Telemetry**.

| Default | Action |
| --- | --- |
| B | Open training dashboard |
| R | Abort the lap and re-arm the start |
| H | Toggle training HUD |
| J | Toggle the best racing line |
| K | Place the draft's start or next sector gate |
| Escape | Close dashboard |
| Mouse wheel | Scroll dashboard content |

## Local data and sharing

Each world/server has a separate portable library. Personal display preferences stay in the instance's global `boat-telemetry/settings.json` and are not included in shared courses.

All course and lap libraries live under `.minecraft/boat-telemetry/saves/`. Single-player libraries use the world folder name:

```text
.minecraft/boat-telemetry/saves/worlds/<world>/
```

Multiplayer uses the server address:

```text
.minecraft/boat-telemetry/saves/servers/play.example.org/
.minecraft/boat-telemetry/saves/servers/play.example.org%3A25566/
```

The default port 25565 and hostname case are normalized. Non-default ports, IPv6 and unusual characters use filesystem-safe encoding compatible with Windows. Different server addresses/ports have separate libraries. **Settings → Open data folder** opens the active directory directly.

Each library contains:

```text
<world-or-server-library>/
  tracks/<track-uuid>.json
  laps/<track-uuid>-r<revision>/<timestamp>-<lap-uuid>.json
  bests/<track-uuid>-r<revision>.json
  exports/<lap-uuid>.csv
  .legacy-imported           # Created when importing 0.1.x/0.2.x data
  .storage-root-migrated     # Created when relocating 0.3.0 data
```

Course files use storage format 2 and contain no world name, server address or player-specific path. Their dimension remains part of the course because gate coordinates belong to that dimension. Lap files keep format 1 and refer to the course ID/revision.

To share courses, copy `tracks/` or individual course JSON files into the receiving library's `tracks/` directory under `boat-telemetry/saves/`. Keep their UUID filenames. Copy the entire world/server library directory to include lap history and records. Join the destination world/server and press **Reload files** on the Training tab to load copied data. Copying only courses gives the recipient a course without the donor's lap records; copying laps and bests includes those records.

The library indexes every valid recording in the background, so even an imported record older than the latest 100 laps becomes the correct reference. The viewer keeps the latest **100 recordings in this folder**, plus each layout's record and latest lap. Duplicate copies of a lap and its record cache are counted once. Each lap is limited to 30 minutes / 36,000 samples. Aborted attempts are discarded; there is no automatic disk pruning.

Writes run on dedicated threads and replace files atomically where supported. Each writer keeps its original directory, so pending writes cannot follow a server switch. Errors appear in the dashboard status and game log. Damaged course files and preferences are preserved and block their corresponding saves; damaged individual recordings are skipped. Unknown course formats are preserved rather than rewritten.

CSV columns are `time_s`, `x_m`, `y_m`, `z_m`, `speed_mps`, `speed_kmh`, `yaw_deg`, `drift_deg`, `yaw_rate_deg_s`, `left`, `right`, `forward`, `backward`, `collision`, and `sector`. Decimal formatting always uses a period.

## Automatic migration and backups

Version 0.3.1 automatically relocates 0.3.0 libraries from `<world-save>/boat-telemetry/` and `.minecraft/saves/servers/<address>/boat-telemetry/` into the corresponding folders under `.minecraft/boat-telemetry/saves/`. Before copying, it publishes a complete snapshot under `.minecraft/boat-telemetry/backups/before-0.3.1-<UTC timestamp>-<id>/`. This backup includes courses, lap history, record caches, exports and any legacy import receipt. Originals remain untouched; subsequent recordings are written only to the new location. A `.storage-root-migrated` receipt records the source and backup paths after a successful transfer. Existing destination files are preserved, and best-only archives are recovered even if a record cache already exists at the destination. A failed backup or copy prevents the replacement library from opening; **Reload files** retries safely.

On the first visit after upgrading from 0.1.x or 0.2.x, the mod automatically imports matching courses and all their recordings from the old global `.minecraft/boat-telemetry/` directory into the current world/server folder. Old per-file world bindings are removed. Existing destination courses and recordings are not overwritten; revisions stay separate and the fastest valid lap becomes the record.

**Before conversion**, the mod creates a complete versioned copy of the old courses, settings, laps, bests and exports:

```text
.minecraft/boat-telemetry/backups/before-0.3.0-<UTC timestamp>-<id>/
  backup.json
  settings.json
  tracks.json
  laps/...
  bests/...
  exports/...
```

`backup.json` records the source/target formats and file inventory. A backup is reused for other worlds only while the original inventory is unchanged and its files are still present. Changed source files produce another snapshot. Partial backups are never accepted, and a backup failure prevents conversion. The original global files remain untouched in addition to the backup.

A successful import writes a `.legacy-imported` receipt into the destination with the backup folder name and storage versions. Failed imports keep healthy files already copied, leave the source and damaged files intact, and retry on **Reload files** or the next visit. Migration is idempotent and does not duplicate lap counts. Older unknown formats are not guessed or silently overwritten.

## Build and verify

Install JDK 25 and set `JAVA_HOME` to it:

```sh
./gradlew build
```

The installable jar is written to `build/libs/boat-telemetry-0.3.1.jar`. On Windows use `gradlew.bat`. The checked-in wrapper downloads Gradle 9.6.0. Dependencies and toolchain versions are pinned in `gradle.properties` and `build.gradle`.

```sh
./gradlew test                 # Timing, geometry, telemetry, persistence and export tests
./gradlew runClient            # Development client
./gradlew runClientGameTest    # Renderer/editor/analysis smoke test; requires a display and GPU
```

Client game tests use a separate mod/source set and an isolated world under `build/run/clientGameTest`. Their generated recordings and screenshots are excluded from Git. They are not bundled in the release jar.

GitHub Actions builds and tests every push to `main` and every pull request. To publish a release, update `mod_version` and the installation instructions, add `docs/releases/v<version>.md`, and push a matching `v<version>` tag. The release workflow checks the version, builds and tests the mod, and publishes only the installable JAR. GitHub also provides source archives as ZIP and TAR.GZ. Client game tests require a display and GPU and are run separately.

See [validation results](docs/VALIDATION.md) for the tested environment and scope.

## Measurement limits

This is a personal training tool. Gate order cannot prove you followed the track between gates; place additional gates near shortcuts and ambiguous intersections. Live spatial delta uses local trajectory matching and can be ambiguous on overlapping paths; it is hidden more than 12 blocks from the reference. Network corrections and stalls affect client observations. Small teleports cannot always be distinguished from legitimate movement. Results are not server-verified leaderboard evidence.

World guides use native, depth-tested gizmos and respect nearby geometry. Only editor drafts show gate frames. The racing ribbon is spatially culled to nearby sections and capped at 1,200 visible strips to bound rendering cost on dense or overlapping recordings. The ghost is an outlined marker, not a simulated or colliding boat entity. No personal recordings are transmitted by the mod.

Licensed under MIT. Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.
