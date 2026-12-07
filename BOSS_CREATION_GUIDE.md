# Boss definitions

The `bosses` array in `src/main/resources/Encounters/enemies.json` binds a stable `id` and `label` to an `arena`, an existing `enemy` profile, base `hull`, and a `reward` loot table.

Each phase has a descending hull `threshold` starting at 1, plus `label`, `windup`, `period`, `special`, `weapon`, and `color`. The phase color is used for the transition flash and HUD bar. Optional `reinforcement` refers to an existing enemy ID. Transitions only advance, even if an ally restores hull. Specials require a visible target in range and alignment and use ordinary rockets, EMP, plasma, or laser collision. Breaking sight or moving into cover during the warning can avoid the attack.

| Boss | Arena | Mechanics |
| --- | --- | --- |
| Iron Behemoth | Industrial Complex | Heavy cannon, defensive shield windows, telegraphed explosive shockwave |
| Frost Sentinel | Frozen Fortress | Shield windows and slowing EMP shots |
| Cyber Overlord | Cyber Castle | Plasma and laser overdrive, plus limited reinforcements on phase transitions |

Run the scripted encounter test after editing health thresholds, weapons, spawns, or loot. The script starts from a prepared loadout and plays through live combat.
