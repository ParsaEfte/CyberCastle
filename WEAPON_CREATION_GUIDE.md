# Weapon definitions

The seven bundled weapons are defined in `src/main/resources/Arsenal/weapons.json`.

| Weapon | Behavior | Supply |
| --- | --- | --- |
| Standard Cannon | General-purpose swept projectile | Standard, HE or AP shells |
| Rapid Autocannon | Rapid light hits with accumulating heat | Standard or HE shells |
| Heavy Cannon | Greater damage and recoil, with reduced damage close up | Standard or AP shells |
| Plasma Cannon | Bright traveling bolts and a tracer | Energy and heat |
| Laser Cannon | Instant beam with nearest-hit cover and a brief visible trace | Energy and heat |
| Rocket Launcher | Traced explosive projectile with cover-aware falloff | HE shells |
| EMP Launcher | Projectile that temporarily slows drive, steering, traverse, and radar | Energy and heat |

Each record has an `id`, `name`, `description`, `category`, and `mode`. Categories are `BALLISTIC`, `ENERGY`, `EXPLOSIVE`, and `DISRUPTOR`. Modes are `PROJECTILE` and `BEAM`.

| Fields | Meaning |
| --- | --- |
| `damage`, `reload` | Multipliers on class damage and reload duration. Equipment applies before these multipliers. |
| `speed`, `lifetime`, `range` | Projectile speed in m/s, lifetime in seconds and maximum range in metres. A beam sweeps its range in one combat update. |
| `ammo`, `consumption` | Compatible ammunition IDs and rounds spent per shot. Empty lists require zero shell consumption. |
| `energy` | Shared chassis battery spent per shot. |
| `heat`, `heatCapacity`, `cooling`, `recovery` | Heat per shot, ceiling, cooling per second, and normalized unlock threshold. |
| `recoil`, `splash`, `penetration`, `critical`, `closeDamage` | Recoil displacement, burst radius, armor penetration fraction, rear critical multiplier, and point-blank damage scale. Close-range damage rises to full by 10 m. |
| `empDuration`, `empSlow` | Direct-hit disruption in seconds and the fractional control reduction. Set both to zero to disable it. |
| `color`, `audio`, `trail` | RGB hex, bundled `shoot` sound or `silent`, and an optional procedural tracer. |

Primary and secondary slots keep separate reload and heat state, including cooling while holstered. The battery regenerates on gameplay time. A short switching delay prevents immediate double firing. The improved loader also increases cooling. The shield capacitor increases battery capacity. At the heat ceiling a weapon locks until it cools below the recovery fraction. A gun with insufficient energy waits for regeneration. Shell weapons fire weaker reserve plasma when the selected stack is missing or incompatible. An energy shot spends no shells.

Shots check the muzzle path before spending ammunition. Projectile and laser sweeps share the same nearest-hit resolver, with cover winning ties. Direct hits apply the target's hull-facing armor region, rear criticals, penetration, and energy resistance. Armor reduces incoming damage before shields absorb it, and hull takes the remainder. Splash falls off with distance and checks static geometry from impact to each nearby target. Direct-hit targets receive a single direct damage event. EMP expires on gameplay time and has no permanent modifier.

Weapon sound uses the existing shoot and impact assets. The garage can show all seven weapons across compatible chassis. The current inventory save grants the shipped catalog as starting weapon ownership, with no purchase flow.

## Enemy weapon use

Normal enemy loadouts validate both weapon categories against their chassis. The enemy profile can set an `attackInterval` in addition to the weapon's own reload. Boss phases can name a separate scripted weapon and still require range, alignment, visibility, ammunition or energy readiness, and muzzle clearance. Conventional enemy weapons use a renewable standard round profile. See [boss creation](BOSS_CREATION_GUIDE.md).
