# Tank definitions

The bundled `src/main/resources/Arsenal/tanks.json` contains five playable chassis. The original tank is available as Assault and is the default for Phase 4 saves.

| Chassis | Hull | Drive speed | Armor | Radar | Ability |
| --- | ---: | ---: | ---: | ---: | --- |
| Scout | 2.6 | 10.4 m/s | 2% | 57 m | Turbo Boost |
| Assault | 3.0 | 8.0 m/s | 0% | 42 m | Rapid Reload |
| Titan | 4.5 | 6.3 m/s | 20% | 38 m | Defensive Shield |
| Artillery | 3.0 | 7.0 m/s | 5% | 49 m | Explosive Overdrive |
| Phantom | 3.2 | 9.5 m/s | 9% | 56 m | Energy Overdrive |

Each entry has a stable `id`, a display `name`, a `description`, a supported `class`, and the following sections.

| Section | Fields and units |
| --- | --- |
| `base` | `hull`, `armor` as a fraction, `speed` and `reverse` in m/s, `acceleration` in m/s², `steering` in rad/s, `traverse` in degrees/s, and `minPitch` and `maxPitch` in degrees |
| `base` continued | `damage` as a multiplier, `reload` in seconds before weapon multipliers, `radar` in metres, `battery` in energy units, `regen` in units/s, and `energyResistance` as a fraction |
| `equipment` | Allowed equipment slot IDs. Scout excludes the cannon module, and Artillery excludes tracks. |
| `weapons` | Allowed categories. At least two registered weapons must match. |
| `ability` | Unique `id`, `name`, `description`, effect `type`, `amount`, `duration` and `cooldown` in gameplay seconds |
| `visual` | `model` uses `procedural` in all shipped definitions. An optional existing `Models/` mesh is an additive cosmetic on the procedural rig. `width`, `length`, `height`, `turret`, and `barrel` adjust its dimensions. |

The five shapes have distinct proportions and procedural attachments. The collider retains the existing shared movement envelope, while the actual barrel tip follows the installed weapon and cosmetic variant. Gunner pitch uses the chassis limits and respects explicitly changed global clamp settings. The existing radar configuration scales the class range relative to the stock 42 m field. Base armor combines with equipment armor before clamping. Other equipment grants bounded multipliers over the chassis values.

Abilities use the same timed-effect system as inventory supplies. The two overdrive effects feed the weapon runtime. Explosive Overdrive increases damage and creates or expands a cover-aware burst. Energy Overdrive increases damage for energy weapons and accelerates battery regeneration. The same effect family shares a cooldown across consumable and class sources. Timers freeze in either combat overlay and reset on leaving the battle.

The catalog's `upgradePreview` contains a sample stat package for hull, armor, damage, reload, speed, traverse, radar, maximum weapon heat, cooling, and energy. The Garage shows the hypothetical totals. Upgrade purchase and installation are reserved for later work.

## Enemy chassis

Enemy archetypes reference an existing chassis ID and layer bounded hull, armor, and movement scaling on its base definition. They inherit the chassis muzzle, turret limits, energy profile, and ability definition. Set `chassisAbility` in the enemy profile to enable or disable activation. Navigation uses the wider footprint grid for Titan. See [enemy creation](ENEMY_CREATION_GUIDE.md).
