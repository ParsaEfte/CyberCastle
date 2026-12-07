# Tank Garage

Open **Tank Garage** from the main menu. The garage renders a hangar, a service pad, and an isolated 3D tank preview. Drag the middle of the screen to rotate the model and use the mouse wheel to zoom. **Esc** returns to the main menu. Hangar shadows can be disabled with `-Dcybercastle.garage.shadows=false`.

- Select a chassis on the left. It receives two practical default weapons. Click either weapon field to cycle compatible owned weapons and inspect its stats.
- Select an equipment slot and use **Cycle Owned** to compare eligible items in cargo or already installed. Use **Equip** to apply that module, or select the empty option to unequip. Gear moves back to cargo when replaced. If cargo cannot hold the displaced gear, the change is refused and the current setup is retained.
- Choose paint, turret, and barrel styles. Paint presets add differently arranged accent panels. Turret and barrel styles change the 3D model, and the barrel tip remains the true firing origin. Cosmetic settings do not grant stat bonuses.
- Cycle between three preset positions per chassis. **Save Preset** captures the setup, equipment references, selected ammunition, and hotbar. **Apply Preset** uses the items currently owned. An empty preset or unavailable module leaves the current configuration in place.
- **Preview** shows the effect of the sample upgrade package. It does not purchase or install anything.

In battle, press **Q** to switch guns and **F** to activate the chassis ability. The ability is on **C** when pickup is configured to use **F**. Existing optics, hotbar, pickup, inventory, and tactical controls remain available.

Garage changes save immediately to gameplay save version 2. A Phase 4 profile opens with its cargo, equipment, ammo, and hotbar intact and the default Assault configuration. It is first written in the new format after a successful save. Malformed Garage data can recover to default Garage settings while retaining the inventory. Presets store references, and the only copies of modules are the real items in cargo or on the active tank.

The Garage owns its camera pose, preview, lights and shadow processor. It removes the battlefield while open and detaches its scene and UI on exit. The shared input listener routes Garage inputs without starting combat, physics, or enemy AI inside the hangar.
