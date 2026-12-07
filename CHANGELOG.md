# Changelog

## Unreleased

### 1.0.0

- Build native desktop installers with bundled Java 21 and the Cyber Castle icon.
- Store saves, settings, and logs in the operating system’s per-user directory. Copy legacy saves without replacing newer profiles.
- Verify native packages and record SHA-256 checksums in GitHub Actions.

### Phase 6

The Phase 6 development release includes Java 21 launchers, verified macOS startup, original SVG branding, and a gameplay screenshot gallery. Feature development is paused.

- Validated connected enemy starts on all six battlefields. Cyber Castle uses a connected start in standard battles, Survival, and Boss Challenge.
- Added terrain checks along navigation edges, safe corner following, nearby alert expiry, encounter audio cues, and explicit cleanup of retired AI directors.

- Added local enemy AI with terrain-aware pathfinding, cover checks, limited perception memory, squad alerts, eight archetypes, and six elite modifiers.
- Added three-wave Survival and Iron Behemoth, Frost Sentinel, and Cyber Overlord challenges. Timed attacks use the existing weapons and collision rules.
- Added four difficulty profiles, encounter HUD and radar feedback, gameplay loot rewards, and compatible version 2 encounter records.
- Added navigation diagnostics, AI stress options, deterministic JUnit coverage, and a scripted encounter runner.

### Phase 5

- Added five chassis, seven modular weapons, a secondary weapon slot, and five timed class abilities.
- Added hull-facing armor, rear criticals, energy resistance, cover-aware laser and explosive attacks, EMP disruption, heat, and battery management.
- Added the interactive 3D Tank Garage, three presets per class, equipment comparison, and persistent camouflage and gun styling.
- Added version 2 gameplay saves with Phase 4 migration, ownership-checked preset application, and a stat-only upgrade preview.
- Added projectile visuals, ability feedback, and regional batching for procedural loot bodies and beacons.

### Phase 4

- Added 23 JSON-defined items, stackable cargo, eight functional module slots, and five hotbar assignments.
- Added first-person loot from wrecks, field caches and crates, with partial pickup and live minimap and tactical markers.
- Added standard, high-explosive and armor-piercing ammo, reserve plasma, healing, shield and timed support effects.
- Added inventory pause behavior, equipment comparison, status feedback, and versioned victory-based persistence with immediate supply debits.
- Added economy, round, and loot regression tests, an inventory smoke runner, and render-loop performance measurements including loot stress.

### Phase 3

- Added mouse-driven turret traverse, cannon elevation, stabilised first-person optics with adjustable zoom, recoil and impact feedback.
- Aligned projectiles from the moving barrel to the sighted point, with a barrel-clearance check and nearest-hit cover protection.
- Added a gunner HUD, radar and tactical map, waypoint navigation, and file-based controls and display settings.
- Reserved lower-center HUD space for the inventory hotbar. Added automated gunner and navigation tests, a graphical runner, and a frame-time benchmark.

### Phase 2

- Added Desert Outpost, Abandoned City, Forest Valley, Frozen Fortress, and Industrial Complex alongside Cyber Castle.
- Added a versioned JSON map registry, authored or procedural terrain, static cover and boundaries, spawn validation, and connectivity checks.
- Added battlefield selection before tank count and **Esc** to return to selection from an active battle.
- Added arena-specific lighting and fog, and cleanup when replacing map scenes.
- Added JUnit tests for map loading, validation, terrain and collision, switching, and projectile hit ordering.

### Phase 1

- Verified the original Java 21 Maven build and macOS menu startup.
- Fixed restart cleanup for tanks, projectiles, explosions, and the player shot cooldown.
- Resolved projectile hits by distance so cover can prevent damage to a tank behind it.
- Added defeat feedback to the HUD.
- Made audio initialization tolerate a disabled renderer or missing effects.
