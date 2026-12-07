<p align="center">
  <img src="docs/assets/banner.svg" alt="Cyber Castle — First-Person Tank Action RPG" width="100%">
</p>

<h1 align="center">Cyber Castle</h1>

<p align="center">
  Fight from the gunner’s seat. Recover battlefield salvage, refit your tank in a 3D Garage, and take on coordinated enemy squads and multi-phase bosses.
</p>

<p align="center">
  <img src="docs/assets/release-badges.svg" alt="Java 21 · jMonkeyEngine 3.7 · Maven · 66 JUnit tests passing · macOS verified · Windows and Linux packages built">
</p>

<p align="center"><a href="https://github.com/ParsaEfte/CyberCastle/releases/tag/v1.0.0"><strong>Official release · v1.0.0</strong></a></p>

## Download

Every v1.0.0 package includes Java 21. Choose the package that matches your computer and use an OpenGL 3.2-capable graphics driver.

| Platform | Download | How to install |
| --- | --- | --- |
| Windows x64 | [EXE installer](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/CyberCastle-1.0.0-Windows-x64.exe) | Run the installer and open Cyber Castle from the Start Menu. |
| macOS Apple Silicon | [ARM64 DMG](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/CyberCastle-1.0.0-macOS-arm64.dmg) | Open the DMG and drag Cyber Castle into Applications. |
| macOS Intel | [x64 DMG](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/CyberCastle-1.0.0-macOS-x64.dmg) | Open the DMG and drag Cyber Castle into Applications. |
| Linux x64 | [AppImage](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/CyberCastle-1.0.0-Linux-x64.AppImage) · [DEB](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/CyberCastle-1.0.0-Linux-x64.deb) | Make the AppImage executable or open the DEB with your package manager. |

The macOS DMGs are unnotarized. See the installation guide for Gatekeeper, Windows SmartScreen, and Linux FUSE guidance.

[Official release and notes](https://github.com/ParsaEfte/CyberCastle/releases/tag/v1.0.0) · [Installation and system requirements](docs/INSTALL.md) · [SHA-256 checksums](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/SHA256SUMS.txt)

## About the game

Cyber Castle is a fully 3D first-person arcade tank action RPG built with Java 21 and jMonkeyEngine. Fast-paced combat combines hull positioning and independent gunnery with tactical navigation, battlefield salvage, and tank customization. Enemy tanks investigate your last known position, seek cover, and coordinate in squads.

## Features

| System | What’s playable |
| --- | --- |
| Combat | Five playable chassis and seven weapons, independent hull, turret, and cannon control, 1× / 2× / 4× optics, directional armor, heat, energy, and chassis abilities |
| Navigation | Six 3D battlefields, radar, minimap, interactive tactical map, and tactical waypoints |
| Garage and inventory | Interactive 3D Tank Garage, persistent loadouts and cosmetics, 24 inventory slots, 23 JSON-defined items, eight equipment slots, five-slot hotbar, world loot, and salvage |
| Enemy AI | Terrain-aware A* navigation, perception and memory, eight enemy archetypes, six elite modifiers, squad coordination, and four difficulty profiles |
| Encounters and saves | Standard Battle, three-wave Survival, three multi-phase bosses, and a version 2 save format with version 1 migration |

## Game modes

| Mode | Objective |
| --- | --- |
| Standard Battle | Pick a battlefield and tank count, then clear the free-for-all. |
| Survival | Defeat three waves with preparation time between attacks. |
| Boss Challenge | Pick a boss, adapt to its phase changes, and collect its victory reward. |

### Battlefields

| Arena | Terrain |
| --- | --- |
| Cyber Castle | Interior maze with narrow passages and sharp turns |
| Desert Outpost | Open sightlines broken by bunkers and structures |
| Abandoned City | Urban streets and building cover |
| Forest Valley | Wooded slopes and winding approaches |
| Frozen Fortress | Snow-covered approaches and fortifications |
| Industrial Complex | Containers, pipes, and industrial cover |

### Playable tanks

| Chassis | Role |
| --- | --- |
| Scout | Light, fast tank with Turbo Boost |
| Assault | General-purpose tank with Rapid Reload |
| Titan | Armored heavy tank with Defensive Shield |
| Artillery | Fire support with Explosive Overdrive |
| Phantom | Mobile energy platform with Energy Overdrive |

### Arsenal

Standard Cannon · Rapid Autocannon · Heavy Cannon · Plasma Cannon · Laser Cannon · Rocket Launcher · EMP Launcher

### Boss encounters

| Boss | Arena | Mechanics |
| --- | --- | --- |
| Iron Behemoth | Industrial Complex | Heavy cannon, defensive shield windows, and telegraphed explosive attacks |
| Frost Sentinel | Frozen Fortress | Shield recovery and slowing EMP shots |
| Cyber Overlord | Cyber Castle | Plasma and laser fire, energy overdrive, and phase-triggered reinforcements |

## Screenshot gallery

Captured in the game with the macOS graphical runners.

| First-person combat | Optical aiming |
| --- | --- |
| ![First-person tank combat with radar and weapon HUD](docs/screenshots/first-person-combat.png) | ![4× sight in Industrial Complex](docs/screenshots/optical-aiming.png) |

| Tactical map | Survival |
| --- | --- |
| ![Cyber Castle tactical map with a waypoint](docs/screenshots/tactical-map.png) | ![Survival wave counter and remaining hostiles](docs/screenshots/survival.png) |

| Inventory | Loot interaction |
| --- | --- |
| ![Field inventory with item details and equipment](docs/screenshots/inventory.png) | ![In-world loot and pickup prompt](docs/screenshots/loot-interaction.png) |

| 3D Tank Garage | Weapon customization |
| --- | --- |
| ![Chassis selection in the Tank Garage](docs/screenshots/tank-garage.png) | ![Primary and secondary weapon setup in the Garage](docs/screenshots/weapon-customization.png) |

| Iron Behemoth | Frost Sentinel | Cyber Overlord |
| --- | --- | --- |
| ![Iron Behemoth in Industrial Complex](docs/screenshots/iron-behemoth.png) | ![Frost Sentinel in Frozen Fortress](docs/screenshots/frost-sentinel.png) | ![Cyber Overlord in Cyber Castle](docs/screenshots/cyber-overlord.png) |

## Developer quick start

Install Git, JDK 21, and Maven. Set `JAVA_HOME` to JDK 21 and confirm it with `mvn -version`.

```sh
git clone https://github.com/ParsaEfte/CyberCastle.git
cd CyberCastle
mvn test
mvn package
```

On macOS, launch from a logged-in desktop with `java -XstartOnFirstThread -jar target/desktop-input/tank3d-1.0.0.jar`. On Windows and Linux, omit `-XstartOnFirstThread`. For native installers and reproduction instructions, see [Building and verifying the desktop release](docs/RELEASING.md).

## Controls

| Input | Action |
| --- | --- |
| W / S | Drive forward or reverse |
| A / D | Steer the hull |
| Mouse | Traverse the turret and elevate the cannon |
| Left click or Space | Fire the selected weapon |
| Hold right click and scroll | Aim through optics and cycle 1×, 2×, or 4× zoom |
| R | Recenter aim to the hull |
| Q / F | Switch weapon or activate chassis ability |
| E / 1–5 | Pick up highlighted loot or use the assigned hotbar item |
| Tab | Open or close field inventory and pause combat |
| M | Open or close the tactical map and pause combat |
| Click / right click on tactical map | Set or clear a waypoint |
| Scroll / WASD or arrows on tactical map | Zoom or pan |
| N | Toggle sound |
| Esc | Close an overlay, move back through menus, or leave battle |

See the [full controls reference](CONTROLS.md) for alternate pickup keys, Garage inputs, and developer shortcuts.

## Technology and architecture

The project uses **Java 21**, **jMonkeyEngine 3.7**, **Maven**, and **JUnit 5**. JSON catalogs define arenas, items, chassis, weapons, enemies, and encounters. Custom AI uses perception, state machines, squad alerts, and bounded A* requests over cached terrain-aware grids.

```mermaid
flowchart TD
    App["Application, scene, and input"] --> Tanks["Tanks, weapons, and Garage"]
    App --> Encounters["Encounter management"]
    Encounters --> AI["Enemy AI and navigation"]
    AI --> Tanks
    Tanks --> Combat["Combat and collision"]
    Combat --> Loot["Loot, inventory, and equipment"]
    Encounters --> Loot
    App --> HUD["HUD, radar, and tactical maps"]
    Encounters --> HUD
    Combat --> HUD
    Loot --> Save["Versioned profile and persistence"]
    Tanks --> Save
```

## Performance

Phase 6 was measured on an Apple M4 at 1280 × 720, with 4× MSAA requested, audio and VSync disabled, and 1,800 measured frames after warm-up. These short uncapped render-loop samples describe the measured desktop runs. Frame rates during play vary with the hardware and scene.

| Active tanks including player | Mean FPS | Mean AI update (ms) | Mean / P95 path request (ms) |
| ---: | ---: | ---: | ---: |
| 4 | 1,696 | 0.009 | 0.021 / 0.027 |
| 8 | 1,698 | 0.012 | 0.014 / 0.020 |
| 16 | 1,528 | 0.021 | 0.008 / 0.016 |
| 32 | 1,193 | 0.033 | 0.006 / 0.013 |

Navigation generation took 4.18–6.50 ms across these samples. Iron Behemoth’s opening averaged 1,782 FPS and 0.009 ms per AI update. A 120-second, six-cycle stability run cleared combat scene children, active agents, and queued paths after each battle. [Benchmark conditions, frame-time percentiles, and heap samples](ROADMAP.md#phase-6-verification)

## Testing

Java 21 passes **66 JUnit tests**, including all 64 Phase 6 tests and two profile migration tests. macOS graphical runners verified gunner controls, inventory, and Garage integration across all six arenas. The Normal encounter runner finished all three Survival waves and all three boss fights through scripted first-person controls, reached phase three on each boss, collected the victory rewards, and reloaded the victory records. A separate staged Nightmare run captured an elite contact.

To repeat the desktop checks on macOS:

```sh
mvn test-compile dependency:build-classpath "-Dmdep.outputFile=target/runtime-classpath"
for runner in GraphicalSmoke InventoryGraphicalSmoke GarageGraphicalSmoke EncounterGraphicalSmoke; do
  java -Djava.awt.headless=true -XstartOnFirstThread \
    -cp "target/test-classes:target/classes:$(cat target/runtime-classpath)" \
    "org.example.core.$runner"
done
```

## Documentation

| Area | Guides |
| --- | --- |
| Project | [Architecture](ARCHITECTURE.md) · [Controls](CONTROLS.md) · [Changelog](CHANGELOG.md) · [Roadmap and verification](ROADMAP.md) |
| Content | [Maps](MAP_CREATION_GUIDE.md) · [Items](ITEM_CREATION_GUIDE.md) · [Tanks](TANK_CREATION_GUIDE.md) · [Weapons](WEAPON_CREATION_GUIDE.md) · [Garage](GARAGE_GUIDE.md) |
| AI and encounters | [AI architecture](AI_ARCHITECTURE.md) · [Enemies](ENEMY_CREATION_GUIDE.md) · [Navigation](NAVIGATION_GUIDE.md) · [Bosses](BOSS_CREATION_GUIDE.md) · [Encounters](ENCOUNTER_CREATION_GUIDE.md) |
| Branding | [Logo](docs/assets/logo.svg) · [Banner](docs/assets/banner.svg) · [Icon](docs/assets/icon.svg) |

## Development status and limitations

Phases 1–6 are complete. Feature development is paused at this playable development release.

- Manual balance, longer-duration stability testing, and Windows and Linux runtime verification remain open.
- Narrow Cyber Castle corridors can cause temporary AI crowding.
- Boss shields use timed effects.

## License

This repository does not include a project license file.
