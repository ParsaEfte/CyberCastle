# Architecture

## Original repository baseline

| Area | Existing implementation |
| --- | --- |
| Runtime and build | Java 21, Maven, jMonkeyEngine 3.7.0-stable, LWJGL 3 desktop backend, GLB and post-processing modules. Maven Shade assembles the runnable JAR. Launch4j, jpackage, and Ant assemble distributions. |
| Scene graph | `Launcher` starts `Main3DApp`. The app owns the world and GUI roots. `MazeBuilder` assembles an 11×11 grid from separate GLB floor, ceiling, and wall models. |
| Physics and movement | Kinematic arcade controls use X/Z translation and yaw. Three forward or reverse rays check legacy maze walls before movement. The previous baseline held tanks at a fixed Y. |
| Camera and turret | The gameplay camera rides just above the hull and follows its heading. Tank geometry uses procedural tracks, hull, turret, and barrel. The turret and cannon share hull aim. |
| Combat | `TankCombatManager` owns combatants, shot cooldowns, AI, projectiles, and effects. `Tank3D` handles health, a short damage-immunity window, and wrecks. `Bullet3D` advances straight plasma shots and `Explosion3D` animates sprite frames. |
| AI | Existing working-tree `TankAIController` patrols, pursues, engages, recovers from obstacles, and uses wall rays for sight and steering. The new map collision node feeds the same AI interface. |
| Assets and sound | `Models/` contains the maze GLBs and colormap. `Textures/Explosion/` contains nine frames. `sounds/` contains two WAV effects. `SoundManager` plays those effects and handles mute. |
| UI | `MenuManager` uses screen-space quads and bitmap text. `HUDTracker` shows the nearest enemy, range, direction, and battle outcomes. |
| Lifecycle and baseline costs | The baseline clears gameplay collections on restart. Projectile and explosion spatials could survive that clear. Maze tile rendering, per-frame AI ray queries and HUD formatting, and per-shot geometry and material creation are candidates for profiling. |

## Phase 1 and 2 runtime

```text
Launcher → Main3DApp
             ├─ MenuManager → MapRegistry → MapLoader → Maps/*.json
             ├─ MapManager → active map scene and static collision node
             │                ├─ TerrainManager and NavigationManager
             │                ├─ SpawnManager
             │                └─ EnvironmentManager → lights and viewport fog
             └─ TankCombatManager → Tank3D, TankAIController, Bullet3D, Explosion3D
```

- **Definitions and validation.** `MapRegistry` loads ordered, versioned classpath JSON. `MapLoader` validates numeric bounds, spawn roles and separation, prop bounds, terrain grade, and connectivity between spawns and markers. Definitions use immutable records and lists. Gson is declared directly at the version already used by the GLB backend.
- **Rendering and physics.** Outdoor maps have a 2 m terrain mesh generated from a height grid or procedural ridges. Tank grounding interpolates the same triangles that bullets and sight rays hit. Static obstacles and arena boundaries use simple boxes, and a swept X/Z footprint prevents outdoor tanks tunneling through props during long frames. Maze movement still uses the original wall rays. Tree canopies and facade accents are visual geometry.
- **Navigation.** A startup flood fill checks routes on a 2 m grid against the swept footprint. It validates placement and clearance at map load. Runtime AI continues to use its existing local obstacle avoidance.
- **Ownership and cleanup.** `MapManager` owns one active scene. `EnvironmentManager` owns its lights and fog processor, and replaces both on a map switch. `TankCombatManager` owns a separate combat scene subtree and detaches its children and resets shot timing on exit or restart. Gameplay and menu changes go through jME's update and input callbacks. Returning to selection leaves the current arena behind the menu.
- **Combat ordering.** Projectile collision tests the swept travel segment and resolves the nearest obstacle or tank, with cover winning ties. The first-person camera and arcade chassis steering remain in use.

## Performance and extension points

Terrain is a single static mesh per outdoor arena. Prop materials are shared by color. Map validation runs at startup. Scene creation happens during selection on the application thread, with current outdoor map sizes capped at 256 m square. Phase 3 adds a repeatable frame-time benchmark.

Next work should profile terrain and AI raycasts, GLB maze draw calls, effect allocations, HUD text updates, and allocation during map switching. Use AppStates when gameplay lifecycles grow beyond the current managers. The map schema provides terrain, marker positions, and mode-independent spawn coordinates.

## Phase 3 runtime

- `Tank3D` owns the hull, yaw pivot, elevation pivot, and muzzle. `TurretAim` applies frame-rate-independent servo limits to world aim, then the tank converts the yaw to hull-relative rotation. `FirstPersonCamera` follows the actual gun angles, damps terrain-relative height, and checks static geometry near the eye.
- `AimResolver` shares the static world geometry used by projectile flight. It resolves the nearest point beneath the camera reticle, with limited muzzle convergence and pitch constraints. Barrel clearance prevents a projectile spawning beyond nearby cover. AI keeps hull-aligned firing. `TankCombatManager` owns reload and hit feedback timers, and both those timers and damage immunity use simulation time.
- `BattleMaps` projects one chart into a square minimap and a panning tactical viewport. Outdoor charts shade terrain and draw authored obstacles and roads. The maze chart slices its real GLB collision meshes at tank height. The charts use one texture per battle, updated marker geometry, and no extra 3D viewport.
- `MapProjection` provides reversible X/Z mapping. `RadarSystem` refreshes range detection five times per second and removes destroyed contacts immediately. `WaypointManager` validates placement and supplies a terrain-relative world coordinate. Authored landmarks, objectives and loot positions share the map marker layer. Gameplay systems may publish runtime points of interest through `BattleMaps.setMarkers`.
- `Main3DApp` routes input according to menu, combat, or tactical context. `BattleInput` clears held keys and queued shots at transitions. Tactical mode releases the cursor and freezes the simulation while permitting map input. Exiting a battle detaches both map nodes and clears contacts and the waypoint. The app registers its listeners once and removes them on shutdown.
- The marker layer, ground validation, and lower-center HUD space are shared with inventory and loot.

## Phase 4 runtime

- `ItemRegistry` validates the JSON catalog using the existing Gson parser. `Inventory` is a fixed-slot model, `Loadout` owns equipment and hotbar references, and `InventoryService` applies item transactions without depending on jME.
- `TankStats` derives bounded values from the base, equipped modules, and timed effects. `TankVitals` owns fractional hull and shield state. `Tank3D`, the gunner servo, radar, and cannon consume effective stats at their existing update points. The active reload keeps its original duration. A shot checks barrel clearance before debiting ammunition.
- `LootManager` owns a battle-scoped scene node. It validates placement using the waypoint ground query, publishes periodic radar markers, and applies partial pickup only after a successful insert. The search validates distance, camera direction, and static line of sight. Loot geometry shares meshes and rarity materials.
- The inventory and tactical map are exclusive overlays routed through the app's existing listener, with the same paused simulation and input reset. The inventory rebuilds on data, hover, or layout changes. The five HUD cells read item IDs and quantities from the live loadout.
- `InventoryStore` replaces a versioned save through a temporary file. Working and committed loadouts are separate. A cost is applied to any matching committed stock before provisional stock. If a durable write fails, the transaction restores the working state. Victory commits provisional items, and all later successful changes save immediately.
- The Garage shares item IDs, equipment slots, stat previews, and ammo profiles with field inventory and battle loadouts.

## Phase 5 runtime

- `TankRegistry` and `WeaponRegistry` validate the bundled chassis and armament JSON against the item registry. `Tank3D` instantiates one rig with class-specific proportions and attachments. Gunner settings, the gun model and muzzle transforms are shared by all chassis. Enemies retain their current reactive driver and default gun.
- `TankStats` adds eligible item and effect modifiers with configured caps, then resolves them against the active chassis. `WeaponRuntime` manages two independent reload and temperature states plus a shared battery. Equipment changes capacity and cooling without refilling energy. `DamageProfile` computes armor region, criticals, mitigation and falloff. Projectile, beam and splash paths share the existing world collision node.
- The Garage has its own scene and GUI roots and owns its shadow processor. Opening it releases the active battlefield scene. Preview tanks use the live model rig with no AI, bullet simulation or movement controller.
- `GarageLoadouts` applies equipment requests on a trial inventory, returning displaced gear once and validating ownership before committing. Version 2 saves Garage state alongside inventory through the existing atomic replacement. Battle costs and provisional rewards still flow through the same inventory transaction service.
- Procedural loot bodies and beacons batch by material and 20 m world region when a drop is added or removed. The logical loot nodes, placement checks, and pickup selection are unchanged. Custom authored loot models keep independent spatials.

## Phase 6 runtime

`TankCombatManager` owns the arena navigation cache and the battle-scoped `EnemyDirector`. Enemy agents use `Tank3D` steering, gun transforms, `WeaponRuntime`, projectile collision, and temporary effects. Destroyed agents leave the director's active set and path queue. Wreck loot keeps its table until the battle is cleared. `EncounterRun` governs wave readiness and completion. The existing inventory transaction publishes victory salvage, while optional version 2 encounter fields record difficulty, best Survival wave, and defeated bosses. See [AI architecture](AI_ARCHITECTURE.md) for update ownership, scheduling, and lifecycle.
