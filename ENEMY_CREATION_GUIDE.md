# Enemy definitions

Edit `src/main/resources/Encounters/enemies.json`. IDs are stable and each profile names a real chassis and two distinct compatible weapons.

| Fields | Meaning |
| --- | --- |
| `id`, `label`, `chassis`, `primary`, `secondary` | Identity and equipment |
| `style`, `hull`, `armor`, `movement`, `damage` | Behavior policy and base multipliers |
| `radius`, `fov`, `perception`, `reaction`, `memory`, `decision` | Sight distance, cone in degrees, and intervals in seconds |
| `detectionCooldown`, `transitionScale` | Optional re-alert cooldown in seconds and state cooldown multiplier |
| `accuracy`, `preferred` | Aim error in degrees and preferred range |
| `attackInterval`, `chassisAbility` | Optional seconds between attack attempts and permission to activate the chassis ability |
| `supportRange`, `supportCooldown` | Nearby ally shield range and cadence |
| `loot`, `rating`, `color` | Item loot table, difficulty eligibility, and hex tint |

The shipped styles are Scout Drone recon, Assault Tank line combat, Heavy Guardian defense, Sniper Tank ranged telegraphs, Rocket Tank explosive pressure, Support Tank ally shielding, Phantom Hunter energy flanking, and Elite Commander squad support. Elite variants appear separately under `elites`. Each spawn can roll one variant, with bounded armor, shield, damage, reload, regeneration, or detection changes. Elites get a distinct tint, health display, and loot table.

Definition validation rejects duplicate IDs, unknown references, incompatible loadouts, and out-of-range values. Launch with `-Dcybercastle.encounters.path=/path/to/enemies.json` to try an external catalog. An unreadable or invalid override falls back to the bundled catalog with a warning. Run the enemy systems tests after editing.
