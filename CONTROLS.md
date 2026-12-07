# Controls

| Input | Battle | Tactical map and menus |
| --- | --- | --- |
| W / S | Drive forward or reverse | Pan north or south when zoomed |
| A / D | Steer the hull | Pan west or east when zoomed |
| Arrow keys | | Pan when zoomed |
| Mouse | Traverse turret and elevate cannon | Move cursor |
| Space | Fire cannon | |
| Left mouse | Fire cannon | Place a waypoint on clear ground or select a menu button |
| Right mouse | Hold for optical sight | Clear waypoint |
| Mouse wheel | Change magnification while using optics | Zoom |
| R | Recenter turret and cannon to the hull | |
| M | Open the tactical map and pause combat | Close tactical map |
| N | Toggle sound | Toggle sound |
| Q | Switch between primary and secondary weapons | |
| F | Activate the chassis ability | |
| E | Collect the highlighted pack or supply crate | |
| Tab | Open field inventory and pause combat | Close inventory, or switch from the tactical map |
| 1–5 | Use the assigned item or select an ammunition type | |
| Esc | End the battle and return to battlefield selection | Close tactical map, go back one menu, or exit from the main menu |

Select **Start Battle → battlefield → tank count**. The count includes your tank. Drive again with a fresh key press after closing the tactical map.

## Gunner and radar settings

Create `battle.properties` in the [player data directory](docs/INSTALL.md#player-data) to override gameplay defaults. Launch with `-Dcybercastle.settings=/path/to/battle.properties` to use another file. Changes apply on the next launch. Values outside the supported ranges use defaults.

| Property | Default | Accepted values |
| --- | --- | --- |
| `mouse.sensitivity` | `0.18` | 0.025–1 degrees per pixel |
| `mouse.invertY` | `false` | true or false |
| `camera.fov` | `68` | 45–100 degrees vertically |
| `camera.shake` | `0.5` | 0–1 for damage shake |
| `camera.barrelVisible` | `true` | true or false for the normal view |
| `turret.degreesPerSecond` | `310` | 35–720 |
| `cannon.degreesPerSecond` | `200` | 25–480 |
| `cannon.minElevation` | `-17` | −35 to −2 degrees |
| `cannon.maxElevation` | `35` | 5–65 degrees |
| `optics.sensitivity` | `0.8` | 0.15–1, divided by magnification while aiming |
| `zoom.low`, `zoom.medium`, `zoom.high` | `1`, `2`, `4` | Three increasing levels, in ranges 1–2, 1.1–4, and 2–8 respectively |
| `minimap.visible` | `true` | true or false |
| `minimap.playerUp` | `false` | false for north-up, true for hull-up |
| `minimap.zoom` | `1` | 0.45–4 |
| `radar.range` | `42` | 8–160 metres horizontally |
| `map.debugSpawns` | `false` | true to display spawn markers |

The center reticle follows actual turret and barrel motion. Wider ticks indicate traversal or reload. Green indicates a tank under the sight, and amber indicates cover between the barrel and the sighted point. A green four-tick flash confirms damage. The cannon fires the selected ammunition, with unlimited reserve plasma available when the selected stack runs out. The amber waypoint mark also appears on the map and heading strip.

## Inventory and loot

Click a cargo slot to select an item or hover to inspect it. Use **Equip**, **Use**, **Split**, **Drop**, or **Transfer** from the action row. Click a compatible module and use **Equip** to replace the current one. Click an equipped slot and choose **Unequip** to return it to cargo. With **Transfer** active, click the destination slot. Select a usable item and click a hotbar cell to assign it. Right-click a hotbar cell to clear it.

**M** switches from inventory to the tactical map. **Tab** switches back to the inventory. Press either overlay's own key or **Esc** to close it. Drive again with a fresh key press after closing an overlay. Aiming resumes if the optics button was held before opening the overlay and remains held.

Launch with `-Dcybercastle.loot.key=F` or `-Dcybercastle.loot.key=G` to change the pickup key. `-Dcybercastle.loot.autoAmmo=true` enables automatic pickup of nearby ammunition with line of sight. `-Dcybercastle.loot.showAll=true` reveals all active loot markers. [Item catalog and persistence](ITEM_CREATION_GUIDE.md)

## Tank Garage and combat systems

Open **Tank Garage** from the main menu. Drag the center of the preview to rotate and scroll to zoom. The left panel selects the chassis, and the right panel compares and equips owned modules. The bottom panel configures both weapons, paint, turret, barrel, and three preset positions per chassis. **Esc** returns to the main menu.

**Q** switches guns. **F** activates your chassis ability, or **C** if pickup uses **F**. The HUD shows the alternate gun, ability status, and relevant heat or energy values. Select ballistic ammunition using the hotbar. A weapon falls back to reserve plasma if the chosen shell is empty or incompatible. Energy weapons use the battery. Heat, energy, and abilities pause with inventory and the tactical map.

## Encounters and AI

- Choose **Start Battle**, **Survival**, or **Boss Challenge** from the main menu. Click **Difficulty** to cycle Easy, Normal, Hard, and Nightmare.
- Survival runs three waves with a timer between them. Boss Challenges show current phase, hull strength, and telegraphed attacks. The audio toggle also mutes enemy alerts, shields, and encounter cues.
- Use **E** on the victory supply crate to collect rewards. This works after the final enemy falls.
- With `-Dcybercastle.dev=true`, **F11** toggles the navigation overlay during combat. Add `-Dcybercastle.ai.stress=8`, `16`, or `32` before launch to request a larger standard battle for profiling.
- If the victory crate awaits a clear spawn, move onto clear ground before leaving the battlefield.
