# Items and loot

Cyber Castle loads the built-in catalog from `src/main/resources/Items/catalog.json`. To test balance changes without rebuilding, launch with `-Dcybercastle.items.catalog=/path/to/catalog.json`. An invalid override logs the validation error and falls back to the built-in catalog.

## Catalog

| Field | Purpose |
| --- | --- |
| `capacity` | Starting cargo capacity from 8 to 48. The default is 24. |
| `items` | Item definitions keyed at runtime by their stable IDs. |
| `colors` | RGB hex colors for all five rarities. The UI and loot beacons share this palette. |
| `starting` | Item IDs and quantities for a new profile. Every stack must fit in the starting inventory. |
| `hotbar` | Up to five starting consumable or ammunition IDs. |
| `pickupDistance` | Tank-to-loot reach in metres. The camera must also see the item. |
| `lootRadarRange` | Base horizontal loot detection radius in metres. Radar modules and temporary scans multiply it. |
| `despawnSeconds` | Gameplay seconds before an uncollected drop disappears. Zero keeps drops for the battle. |
| `limits` | Minimum and maximum effective values for each tank stat. |
| `loot` | Weighted `wreck`, `field`, and `crate` tables. |

## Item definition

Each item has an `id`, `name`, `description`, `category`, `rarity`, `maxStack`, and `icon`. Use lowercase hyphenated IDs and keep them stable after release. The icon is a short procedural glyph label. An optional `worldModel` may reference an existing resource under `Models/`. Items without a model use procedural packs or crates. The optional integer `value` is reserved for a future economy.

| Category | Typical behavior |
| --- | --- |
| AMMUNITION | Select with the hotbar or **Use**. Each cannon shot spends one round. |
| REPAIR | Heal immediately or restore hull over time. |
| ARMOR | Install damage reduction in the Armor slot. |
| SHIELD | Install a rechargeable capacitor or consume a temporary shield. |
| ENGINE | Install an engine or tracks to improve movement. |
| WEAPON | Install a cannon, loader, or turret module. |
| RADAR | Install a range module for enemy and loot detection. |
| CONSUMABLE | Apply a timed boost, faster reload, or radar scan. |
| MATERIAL | Collect Scrap Metal, Electronic Components, and Energy Cells for future crafting. |

Rarities are `COMMON`, `UNCOMMON`, `RARE`, `EPIC`, and `LEGENDARY`. Rarity drives presentation. The definition and loot weights determine its gameplay value and availability.

Equipment uses `slot` and `modifiers`. Equipment stacks contain one item. Slots are `ARMOR`, `ENGINE`, `TRACKS`, `CANNON`, `LOADER`, `TURRET`, `RADAR`, and `SHIELD`. Modifier keys are `ARMOR`, `SPEED`, `STEERING`, `DAMAGE`, `RELOAD`, `TRAVERSE`, `RADAR`, `SHIELD`, `HEAT_CAPACITY`, `COOLING`, `BATTERY`, and `REGEN`. Starting multipliers are 1, with armor and shield capacity starting at 0. Add equipment and active effect modifiers, then clamp the totals using `limits`. A `RELOAD` modifier of −0.22 yields a 0.78× duration before other effects. Armor reduces hull damage by the configured fraction, after applying penetration. Shields absorb the resulting damage before it reaches hull.

A round has `damage`, `armorPiercing` from 0 to 1, and `splash` in metres. High-explosive damage falls off with distance and checks static cover between the impact and each target. The cannon falls back to unlimited, slightly weaker reserve plasma when the selected stack empties. A failed ammo save also uses reserve plasma and keeps the selected round.

An effect has `type`, `amount`, `duration`, and `cooldown`. Supported types are `HEAL`, `REPAIR_OVER_TIME`, `SHIELD`, `BOOST`, `RELOAD`, and `SCAN`. Healing and emergency repair require hull damage. Each type has a shared cooldown and rejects overlapping activations of the same type. Different types may coexist. Timers use gameplay time and stop while either overlay is open. To add a new effect family, extend `EffectType`, implement its activation and expiry in `ItemEffects`, wire the stat or vital consumer, and add tests for pause, stacking, and expiration.

## Authored and procedural drops

Each loot table entry contains `id`, integer `weight`, `min`, and `max`. The table rolls one weighted item and an inclusive quantity. Enemies roll the wreck table once per destruction. Battlefield `loot` locations roll the field table, and every arena has a supply crate by its approach. Packs use terrain height and clear-footprint checks and can search nearby open ground when blocked. An arena can hold 128 drops. Dropped packs are level geometry with no tank or bullet collision.

## Inventory and persistence

**Transfer** moves, merges, or swaps stacks. **Split** moves half of a stack into the next free slot. **Drop** places the selected stack on valid ground. Sorting and category filtering work with true slot indices. Gear replacement swaps the old module into the selected cargo location. Unequipping needs a free cargo slot. A pickup transfers only the units that fit and leaves the rest in the world.

The default save is `~/.cyber-castle/inventory.json`. `-Dcybercastle.inventory.path=/path/to/inventory.json` selects a different profile. Version 2 stores cargo, equipment, hotbar, ammunition selection, and Garage state. Version 1 inventory saves migrate with the default Assault setup. New loot and loadout edits are provisional until victory. Victory commits the loadout, and later pickups in the same battle save immediately. Defeat or abandonment restores the committed loadout minus spent supplies. Ammo, consumables, and voluntary drops debit committed quantities of the same item before provisional quantities. Gear dropped after unequipping is also debited from the committed profile. This prevents a dropped item returning through rollback. Loot objects and temporary effects expire with the battle. Unknown IDs are skipped with a notice. A corrupted save is copied aside when possible.

## Development tools

Launch with `-Dcybercastle.dev=true` to enable the inventory diagnostics and use an in-memory profile by default. **F6** spawns the item specified by `-Dcybercastle.dev.item=energy-shield`, **F7** fills cargo, **F8** clears carried cargo, **F9** logs 1,000 seeded wreck rolls, and **F10** fills the local area with loot for performance work. The development HUD shows active loot and effective stats. Test modules and effects with the same inventory controls used during normal play.

Crafting, vendors, and upgrade purchases remain future work. [Garage](GARAGE_GUIDE.md) · [Weapon creation](WEAPON_CREATION_GUIDE.md)

## Encounter loot

Enemy and elite definitions select a table from the item catalog. Difficulty can add a second roll for a defeated enemy. Boss and Survival completion each request one guaranteed reward crate from their configured table. The usual capacity, pickup, and victory transaction rules apply. See [encounter creation](ENCOUNTER_CREATION_GUIDE.md).
