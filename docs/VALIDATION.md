# Validation

Release **0.2.1** validated on December 20, 2026 with Minecraft 26.3, Fabric Loader **0.19.3**, Fabric API **0.165.2+26.3**, JDK 25 and Gradle 9.6.0. The initial 0.1.0 release was validated with Fabric API 0.170.0+26.3.

The compatibility baseline introduced in 0.1.1 is preserved: both the build dependency and packaged Fabric API minimum remain 0.165.2. The loader minimum remains 0.19.3, matching Fabric API's declared requirement.

## Automated checks

- **49 JUnit tests passed:** finite directional gate geometry, high-speed and multiple-gate crossings, split interpolation, circuit continuity, invalidation, session records, composite optimal time, spatial delta and opposite hairpin lanes, replay interpolation, turn statistics, collision events, persistence, revisions, CSV export, damaged file handling, best-lap retention beyond 100 recent recordings, HUD activation/reset, whole-lap sector references, joined curvature-colored ribbon geometry, backwards crossings (including plane turnaround, finite bounds, circuit finish, unvisited sectors, record preservation and same-frame restart prevention), and Ukrainian/English translation key and format parity.
- **Fabric client game test passed:** created an isolated single-player world, explicitly loaded the route chunks, built a blue-ice straight, spawned and mounted a boat, drove it using simulated forward input, and asserted that crossing a start, sector and finish produced a completed, recorded lap.
- **Renderer/widget smoke test passed:** opened training, analysis, editor, settings, and expanded map/speed screens; zoomed the map; rendered a compact 640×480 window; saved screenshots; verified that the editor creates a draft.
- **World rendering checks passed:** editor drafts submitted gate gizmos, gameplay submitted none, and the cached racing ribbon submitted visible strips. Screenshots were visually inspected for native gate frames, the ribbon, smooth charts and the centered HUD.
- **Chart cache check passed:** playing a replay for 20 client ticks did not increase the raster build counter. No asynchronous raster/upload errors occurred. Static surfaces are cached and cursor overlays remain independent; this is a cache regression check, not a claim about absolute FPS on every GPU.
- **Ukrainian client checks passed:** switched the real client language through a resource reload; asserted translated tabs, speed units and reverse-crossing diagnostics; injected a backwards start crossing through the client timing adapter and verified HUD/flash reset with no saved invalid lap; exercised Ukrainian editor, analysis, expanded map/speed, settings and Guide at 640×480; verified English restoration. All 179 translation keys and their formatting arguments match the English resource. Paragraph spacing follows wrapped text height, long buttons wrap, and tab labels fit their available width. Screenshot capture waits for the language reload overlay to close.
- **Release build passed:** the regular jar contains the client entrypoint and English/Ukrainian resources, without the test mod or JUnit classes.

Commands:

```sh
./gradlew build
JAVA_TOOL_OPTIONS=-Dorg.lwjgl.opengl.contextAPI=native ./gradlew runClientGameTest
```

`JAVA_HOME` pointed to the local JDK 25. The test machine required the native OpenGL context option above: default SDL OpenGL initialization failed and its Vulkan fallback reported `VK_ERROR_DEVICE_LOST` before tests started. With the native context option, the world, physical boat run, UI checks and screenshot capture completed successfully. This option is a test-environment setting, not a requirement baked into the mod.

## Scope

The end-to-end boat test covers a straight sprint in single-player. The test client uses a four-chunk render distance; this does not change the mod or the player’s normal settings. Circuit transitions and comparative timing are covered by the pure timing tests. The screenshot analysis fixture is synthetic and is used to exercise graphs and controls, not to validate Minecraft physics.

Multiplayer latency/corrections, extended real-world training sessions, third-party rendering mods, other operating systems and future loader releases were not exercised. The declared loader range permits versions newer than 0.19.3; it does not claim they have all been tested.

Selected screenshots are checked in under `docs/screenshots/`. Complete generated screenshots and test reports live under `build/` and are excluded from Git.
