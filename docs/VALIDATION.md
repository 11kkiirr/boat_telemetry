# Validation

Release **0.1.1** validated on December 19, 2026 with Minecraft 26.3, Fabric Loader **0.19.3**, Fabric API **0.165.2+26.3**, JDK 25 and Gradle 9.6.0. The initial 0.1.0 release was validated with Fabric API 0.170.0+26.3.

The 0.1.1 compatibility fix lowers both the build dependency and packaged Fabric API minimum to 0.165.2. A clean build, all 32 unit tests, the physical boat run, and the renderer/widget smoke test passed with that version. The loader minimum remains 0.19.3, matching Fabric API's declared requirement.

## Automated checks

- **32 JUnit tests passed:** finite directional gate geometry, high-speed and multiple-gate crossings, split interpolation, circuit continuity, invalidation, session records, composite optimal time, spatial delta and opposite hairpin lanes, replay interpolation, turn statistics, collision events, persistence, revisions, CSV export, damaged file handling, and best-lap retention beyond 100 recent recordings.
- **Fabric client game test passed:** created an isolated single-player world, built a blue-ice straight, spawned and mounted a boat, drove it using simulated forward input, and asserted that crossing a start, sector and finish produced a completed, recorded lap.
- **Renderer/widget smoke test passed:** opened training, analysis, editor and settings screens; rendered a compact 640×480 window; saved screenshots; verified that the editor creates a draft.
- **Release build passed:** the regular jar contains the client entrypoint and English resources, without the test mod or JUnit classes.

Commands:

```sh
./gradlew build
JAVA_TOOL_OPTIONS=-Dorg.lwjgl.opengl.contextAPI=native ./gradlew runClientGameTest
```

`JAVA_HOME` pointed to the local JDK 25. The test machine required the native OpenGL context option above: default SDL OpenGL initialization failed and its Vulkan fallback reported `VK_ERROR_DEVICE_LOST` before tests started. With the native context option, the world, physical boat run, UI checks and screenshot capture completed successfully. This option is a test-environment setting, not a requirement baked into the mod.

## Scope

The end-to-end boat test covers a straight sprint in single-player. Circuit transitions and comparative timing are covered by the pure timing tests. The screenshot analysis fixture is synthetic and is used to exercise graphs and controls, not to validate Minecraft physics.

Multiplayer latency/corrections, extended real-world training sessions, third-party rendering mods, other operating systems and future loader releases were not exercised. The declared loader range permits versions newer than 0.19.3; it does not claim they have all been tested.

Selected screenshots are checked in under `docs/screenshots/`. Complete generated screenshots and test reports live under `build/` and are excluded from Git.
