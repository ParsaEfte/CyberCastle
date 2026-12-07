# Creating a battlefield

Copy a JSON definition in `src/main/resources/Maps/`, assign a unique lowercase ID such as `coastal-yard`, name the file `coastal-yard.json`, and add its ID to `index.json`. The index order is the menu order. `cyber-castle` identifies the retained GLB maze.

## Schema version 1

| Field | Format |
| --- | --- |
| `version` | `1` |
| `id`, `name`, `description` | Display strings of 1–100 characters. IDs start with a lowercase ASCII letter and use lowercase letters, digits, or hyphens. |
| `size` | Outdoor width and depth in metres, 48–256 and divisible by 4, centered on X/Z zero. |
| `terrain` | `color` and either `relief`, `wavelength`, `phase` for procedural ridges or a `heightmap` array of rows. |
| `environment` | `sky`, `sunlight`, `ambient`, and `fogDistance`. Use zero to disable fog. Optional `fogDensity` ranges from 0.05 to 2 and defaults to 0.58. |
| `spawns` | Four entries containing `role`, `x`, `z`, `yaw`. Put `player` first and three `enemy` entries after it. |
| `props` | Optional entries containing `kind`, `x`, `z`, `width`, `depth`, `height`, `color`. Kinds are `building`, `bunker`, `rock`, `tree`, `container`, and `pipe`. |
| `roads` | Optional rectangles with `x`, `z`, `width`, and `depth`. Roads tint the terrain and follow its height. |
| `markers` | Optional entries containing `kind`, `name`, `x`, `z`. Kinds are `landmark`, `loot`, and `objective`. These record positions for later UI and gameplay consumers. |

Colors use three numeric RGB channels. Use 0–1 for surfaces and sky, and up to 1.5 for brighter lighting. Positions use metres. Yaw is measured in degrees, with 0 facing −Z, 90 facing −X, 180 facing +Z, and −90 facing +X. The engine calculates spawn Y from the terrain.

Procedural settings allow relief of 0–8 m, wavelength of 8–70 m, and phase of −20 to 20. Heightmaps have 2–33 rows and 2–33 columns, with each elevation from −8 to 8 m. Rows run from −Z to +Z and columns from −X to +X. See `forest-valley.json` for an authored grid. The sampled mesh must stay within a 32% grade.

## Placement and verification

- Give spawn positions at least 5 m of separation and 3 m of free movement in the facing direction. Keep their 1.4 m movement clearance clear of props and boundaries.
- Keep connected routes at least 4–5 m wide. The loader checks four-way connectivity on a 2 m grid between all spawns and markers.
- Use prop footprints to place cover. Trees collide at the trunk and have decorative canopies.
- Run `mvn test`. For an additional map, update the expected built-in map list in `MapSystemTest`.
- Start a four-tank match. Drive the main routes and around props, check bullets against cover and terrain, then return to selection and load a second arena.
