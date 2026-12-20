# Boat Telemetry

A client-side ice boat training mod for **Minecraft 26.3 / Fabric**. Build a course, chase your session best, and inspect your driving after the finish.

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

Copy `boat-telemetry-0.2.1.jar` and Fabric API into the Minecraft instance's `mods` directory. Use the regular mod jar, not the `-sources.jar`. No server mod is required. Boat movement and blocks are unchanged.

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

The editor lets you revisit, replace and remove any gate. Drafts survive closing the dashboard, but are not saved across game restarts. Saving an edited track increments its revision; recordings from previous layouts remain on disk and do not compete with the new layout. Courses are bound to the world/server and dimension where they were created.

## Training

The race HUD stays hidden until you cross the start. A compact panel centered above the hotbar shows only elapsed time and live delta. A sector or finish delta fills the same panel for one second, then the normal view returns. Improvements play a soft chime; slower sectors are silent. Hide the HUD or disable the chime in **Settings**. Aborting hides the panel until the next start crossing.

- **Lap delta:** compares your current position with the best complete lap from this session, inside the current sector. Negative green values mean faster; positive red values mean slower. A first lap establishes the reference.
- **Sector results:** compare each sector's own duration with the corresponding sector on the **session best complete lap**, frozen as the reference when the attempt starts. A fast individual sector on a slower lap does not change that comparison. The first lap establishes the reference. Finishing displays the total lap delta in the same panel.
- **Optimal time:** sums the session's best individual sectors, even when they came from different laps.
- **Circuit continuity:** finishing immediately starts the next lap at the same interpolated crossing time. Sprints re-arm the start after finishing.
- **Racing line:** a joined ribbon shows the session best trajectory, falling back to the archived best until a session reference exists. Its color shifts from mint on straights through amber to coral on sharp bends, using the recorded path's geometric curvature. The optional purple ghost is an outlined marker at the session best's position at your elapsed time. World guides use native gizmos rather than particles.
- **New session:** clears session timing records while preserving saved recordings. Rejoining or changing world/dimension also starts a new session.

Timing starts only while you are the boat's controlling passenger. Leaving the boat, death, changing boats/worlds, missed or out-of-order forward sector crossings, crossing any course gate backwards, a long capture gap, or a large position correction invalidates an active attempt. **R** aborts and re-arms timing; it does not move you or your boat. The track editor suspends race capture. A backwards crossing shows a brief cancellation message, discards the active attempt and re-arms the start; it never saves an invalid lap or changes existing records. Direction checks use the gate’s finite width and height, so returning outside a gate does not cancel the attempt. Reversing away after touching a gate plane also counts as a backwards crossing.

Single-player pause freezes capture time. Multiplayer menus do not pause the world or timer. Timing uses a monotonic clock with interpolated gate crossings between client ticks; normal telemetry sampling is approximately 20 Hz. Millisecond display precision does not imply millisecond measurement accuracy.

## Telemetry and analysis

Every valid completed lap is recorded automatically. **Analysis** includes:

- Recorded lap history and a separate archived best reference.
- A top-down trajectory map: the selected lap is colored from slower red to faster green, and the archived best is cyan.
- Overlaid speed graphs with sector boundaries and a movable replay cursor. Hover the graph to inspect a position in time; use playback to follow both paths.
- **Expand charts** opens a larger inspection view with separate **Map** and **Speed** tabs. Scroll over the map to zoom around the cursor, drag to pan, and use **Reset map** to fit the course again. The larger speed graph shares the map's replay cursor.
- Average speed, maximum speed, distance, collision events, overall corner speed, and per-sector differences.
- Detected turns with entry, minimum and exit speeds. Previous/next turn controls move the replay cursor to a turn.
- Instantaneous speed, heading rate, drift angle, movement controls and collision status at the cursor.
- Lap-time consistency: population standard deviation over the latest ten available laps for the selected track revision.
- CSV export for spreadsheets and external analysis.

The analysis reference is the **archived best complete lap**. It is independent of the training HUD's **session best**. Replay and speed overlays align by each lap's normalized time, not by equal distance or equal position.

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

## Local data

Data is stored in the Minecraft instance directory:

```text
boat-telemetry/
  settings.json
  tracks.json
  bests/<track-uuid>-r<revision>.json
  laps/<timestamp>-<lap-uuid>.json
  exports/<lap-uuid>.csv
```

The viewer loads the latest **100 recordings across all tracks**, plus the archived best for the selected track revision. A separate `bests/` directory preserves each layout's fastest lap even after it leaves the recent history. Older files remain on disk. Each lap is limited to 30 minutes / 36,000 samples. Aborted attempts are discarded. There is no automatic disk pruning.

Writes run on a dedicated thread and replace files atomically where supported. Errors appear in the dashboard status and game log. A damaged settings or track library is preserved and blocks further library saves until it is restored and the game restarted. Damaged individual lap files are skipped without hiding healthy recordings. Back up this directory to preserve your courses and history.

CSV columns are `time_s`, `x_m`, `y_m`, `z_m`, `speed_mps`, `speed_kmh`, `yaw_deg`, `drift_deg`, `yaw_rate_deg_s`, `left`, `right`, `forward`, `backward`, `collision`, and `sector`. Decimal formatting always uses a period. JSON recordings include track ID/revision, timestamp, cumulative splits and the complete sampled trajectory.

## Build and verify

Install JDK 25 and set `JAVA_HOME` to it:

```sh
./gradlew build
```

The installable jar is written to `build/libs/boat-telemetry-0.2.1.jar`. On Windows use `gradlew.bat`. The checked-in wrapper downloads Gradle 9.6.0. Dependencies and toolchain versions are pinned in `gradle.properties` and `build.gradle`.

```sh
./gradlew test                 # Timing, geometry, telemetry, persistence and export tests
./gradlew runClient            # Development client
./gradlew runClientGameTest    # Renderer/editor/analysis smoke test; requires a display and GPU
```

Client game tests use a separate mod/source set and an isolated world under `build/run/clientGameTest`. Their generated recordings and screenshots are excluded from Git. They are not bundled in the release jar.

See [validation results](docs/VALIDATION.md) for the tested environment and scope.

## Measurement limits

This is a personal training tool. Gate order cannot prove you followed the track between gates; place additional gates near shortcuts and ambiguous intersections. Live spatial delta uses local trajectory matching and can be ambiguous on overlapping paths; it is hidden more than 12 blocks from the reference. Network corrections and stalls affect client observations. Small teleports cannot always be distinguished from legitimate movement. Results are not server-verified leaderboard evidence.

World guides use native, depth-tested gizmos and respect nearby geometry. Only editor drafts show gate frames. The racing ribbon is spatially culled to nearby sections and capped at 1,200 visible strips to bound rendering cost on dense or overlapping recordings. The ghost is an outlined marker, not a simulated or colliding boat entity. No personal recordings are transmitted by the mod.

Licensed under MIT. Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.
