# Cyber Castle development roadmap

Phases 1–6 form the current playable development release. Feature development is paused. This document records completed work and verification results.

| Phase | Delivery | Status |
| --- | --- | --- |
| 1. Stabilization | Establish Java 21 baseline, document ownership, fix battle cleanup, swept projectile collision, and defeat feedback | Implemented |
| 2. Battlefields | Retain Cyber Castle, add five JSON-driven arenas, first-person movement on heightfields, static collisions, validated spawns, map selection and switching | Implemented with the limitations below |
| 3. Gunner view and maps | Add independent aiming and elevation, coherent muzzle and reticle alignment, configurable optics and motion, HUD, radar and tactical map | Implemented |
| 4. Inventory and loot | Add item registry, stacks, loot interaction and drops, inventory UI, hotbar, and equipment slots | Implemented |
| 5. Garage and combat | Five chassis, seven weapons, advanced combat, 3D Garage, ownership-checked presets and upgrade previews | Implemented |
| 6. AI and navigation | Add terrain-aware A*, perception and memory, eight enemy archetypes, coordinated Survival waves, and three Boss Challenges | Implemented |

## Phase 2 boundaries

The new maps use static cover, terrain-painted roads, fixed lighting and fog, and location records for future map and mission systems. Bridge decks, traversable tunnels, destructibility, hazards, skyboxes, weather, and day/night cycles are outside the current release. Phase 2 used reactive driving with hull-aligned guns. Player guns have independent elevation and traverse. Tanks share the world collision geometry and can currently overlap other tanks.

## Verification

- Phase 1 compiled from a clean Maven build on JDK 21 with the existing working-tree edits. The original build reached the main menu on macOS. The baseline had no automated tests.
- Phase 2 added 10 JUnit checks covering JSON validation, spawn connectivity, grounding, scene and fog cleanup, and shot ordering. A scripted graphical smoke test on macOS selected each arena, entered a four-tank match, drove and fired, then returned to selection. That smoke test covered short gameplay scenarios. The full Maven packaging pipeline passed in an isolated copy. Full matches and frame-rate benchmarking remain future verification work.
- Phase 3 passed 20 JUnit tests, including the 10 baseline tests. On macOS, the graphical runner exercised muzzle placement and clearance, driving, independent aim and elevation, 4x optics, minimap placement, tactical pause, waypoint placement and removal, resumed input, and cleanup across all six arenas.

### Phase 3 frame-time comparison

The same benchmark measured 1,800 frames after warm-up on an Apple M4 with four tanks on Desert Outpost, 1280 × 720, 4× window MSAA requested, audio disabled, and VSync off.

| Build | Mean render-loop rate | Median frame | 95th-percentile frame |
| --- | ---: | ---: | ---: |
| Phase 2 | 1,543 FPS | 0.45 ms | 0.79 ms |
| Phase 3 | 1,577 FPS | 0.46 ms | 0.73 ms |

These are short desktop render-loop measurements with uncapped submission. They characterize the measured scenario and do not establish display FPS or frame timing during longer fights. The radar runs five range sweeps per second, the sight preview runs up to 30 times per second, and shot attempts refresh sight immediately. The minimap and tactical view use one chart texture with reusable marker geometry.

### Phase 4 verification

The Java 21 test suite passed 38 tests, including the 20 Phase 3 baseline tests. Maven packaging passed in an isolated copy. The macOS runners passed six gunner regression scenarios and six inventory scenarios. The inventory runner also won a staged Desert Outpost duel using normal projectiles and AI fire, collected salvage, equipped a loader, repaired AI damage, and loaded the victory save.

The render-loop benchmark used the same Apple M4, Desert Outpost, four tanks, 1280 × 720, requested 4× window MSAA, disabled audio and VSync, and 1,800 measured frames after warm-up.

| Build and scenario | Mean FPS | Median frame | P95 frame | P99 frame | Sampled peak Java heap | Active loot |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Phase 3 | 1,809 | 0.46 ms | 0.76 ms | 2.80 ms | 93.2 MiB | 0 |
| Phase 4, regular | 1,815 | 0.49 ms | 0.73 ms | 2.36 ms | 95.6 MiB | 2 |
| Phase 4, loot stress | 1,140 | 0.74 ms | 2.49 ms | 3.04 ms | 98.5 MiB | 128 |

These sample uncapped render-loop timing and periodically sampled Java heap use. The regular scenario leaves the inventory closed and uses in-memory persistence. It measures the world and combat HUD, while the stress scenario also enables the development HUD. Longer-match balance, repeated save I/O under play, and subsystem profiling remain future verification work.

### Phase 5 verification

The suite passed 50 JUnit tests. Twelve cover Arsenal validation, chassis transformations, independent weapon runtimes, ammunition, shield and damage behavior, timed abilities, Garage ownership and cleanup, and Phase 4 migration. The macOS Garage runner exercised all five classes and seven weapons across six arenas. It won two staged Desert Outpost matches through ordinary combat with a Titan and Heavy Cannon, and a Phantom and Laser Cannon. Its isolated migration fixture opened a version 1 profile and reloaded the version 2 result.

The matched desktop benchmark used Apple M4, 1280 × 720, requested 4× window MSAA, disabled audio and VSync, and 1,800 measured frames after warm-up. Combat runs used four tanks on Desert Outpost. The Garage ran separately with one Assault preview and a hangar.

| Build and scenario | Mean FPS | Median frame | P95 frame | P99 frame | Sampled peak Java heap | Active loot |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Phase 4 regular | 1,815 | 0.49 ms | 0.73 ms | 2.36 ms | 95.6 MiB | 2 |
| Phase 5 regular | 1,738 | 0.50 ms | 0.82 ms | 2.48 ms | 97.0 MiB | 2 |
| Phase 5 stress, unbatched | 1,125 | 0.75 ms | 2.56 ms | 3.17 ms | 97.3 MiB | 128 |
| Phase 5 stress, batched | 1,277 | 0.66 ms | 1.17 ms | 3.12 ms | 102.7 MiB | 128 |
| Phase 5 Garage | 1,313 | 0.63 ms | 1.49 ms | 3.05 ms | 66.3 MiB | 0 |

Batching reduced the measured stress render cost while increasing sampled heap use. These are short uncapped render-loop samples. Sustained frame pacing and ordinary match balance require longer playtesting.

### Phase 6 verification

The Phase 5 baseline log records 50 passing tests. The Phase 6 suite passed 64 tests on Java 21.0.9. Maven packaging in an isolated copy produced the macOS DMG, Windows launcher and JAR, and Linux JAR and launch script. The macOS gunner, inventory, and Garage runners passed across all six arenas. The gunner runner checked that three opponents spawned in the player's drivable region on each arena. The Normal encounter runner completed all three Survival waves and all three Boss Challenges, advanced every boss to phase 3, collected each reward through gameplay, reloaded the victory record, and verified battle cleanup. The run used an isolated, pre-equipped profile and scripted first-person controls. A separate staged Nightmare run captured an elite contact.

#### Apple M4 render-loop benchmark

The runs used 1280 × 720, requested 4× MSAA, disabled VSync and audio, and sampled 1,800 frames after warm-up. Desert Outpost uses the Phase 5 runner settings. The stress cases include the player in the tank count and show the number of AI agents active at sampling. CPU timings include AI updates and queued work. Path timings cover recorded requests through the final sample.

| Scene | AI | Loot | Mean FPS | Median / P95 / P99 frame (ms) | Peak heap (MiB) | Navigation (ms) | Paths | Mean / P95 path (ms) | Mean AI update (ms) |
| --- | ---: | ---: | ---: | --- | ---: | ---: | ---: | --- | ---: |
| Desert, 4 tanks | 3 | 2 | 1696 | 0.47 / 1.06 / 3.11 | 66.3 | 4.18 | 3 | 0.021 / 0.027 | 0.009 |
| Desert, 8 tanks | 7 | 2 | 1698 | 0.49 / 1.01 / 2.88 | 71.5 | 5.40 | 8 | 0.014 / 0.020 | 0.012 |
| Desert, 16 tanks | 15 | 2 | 1528 | 0.54 / 1.05 / 2.89 | 80.3 | 6.08 | 15 | 0.008 / 0.016 | 0.021 |
| Desert, 32 tanks | 31 | 2 | 1193 | 0.66 / 2.29 / 4.50 | 97.6 | 6.50 | 41 | 0.006 / 0.013 | 0.033 |
| Iron Behemoth | 1 | 2 | 1782 | 0.46 / 0.91 / 2.96 | 63.3 | 4.03 | 0 | — | 0.009 |
| Desert, 4 tanks and loot stress | 3 | 128 | 1314 | 0.65 / 1.30 / 2.86 | 73.6 | 4.62 | 3 | 0.029 / 0.046 | 0.009 |

The earlier Phase 5 samples recorded 1,738 mean FPS in regular combat and 1,277 with 128 batched drops. Every Phase 6 benchmark ended with an empty path queue. These short uncapped samples include frame-to-frame and run-to-run variance. The Iron Behemoth sample measured its opening state. Measurements used the build before the debug HUD backdrop and screenshot timing change.

A 120-second stability run used six 20-second Desert Outpost battles, each starting with 16 tanks. Every return to selection cleared combat scene children and left the retired director with zero active agents and queued paths. All cycles ended with an empty path queue and five root scene children during battle. End-of-cycle sampled heap was 83.9, 126.0, 16.9, 39.5, 61.0, and 49.0 MiB. Mean FPS by cycle was 1,675, 1,729, 1,702, 1,699, 1,761, and 1,535. The Java test run overlapped the final cycle. These samples cover repeated cleanup and heap churn over two minutes.

Manual balance, extended soak, and Windows and Linux runtime tests remain open. Cyber Castle encounters start on one connected lane in the original collision mesh. Narrow corridors can still cause temporary crowding. Boss shields use timed effects.
