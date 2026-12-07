package org.example.arsenal;

import org.example.items.InventoryService;
import org.example.items.ItemDefinition.Slot;

import java.util.EnumMap;
import java.util.List;

import static org.example.arsenal.GarageProfile.*;

public final class GarageLoadouts {
    private final TankRegistry tanks;
    private final WeaponRegistry weapons;
    private final InventoryService items;

    public GarageLoadouts(TankRegistry tanks, WeaponRegistry weapons, InventoryService items) {
        this.tanks = tanks;
        this.weapons = weapons;
        this.items = items;
    }

    public List<TankDefinition> tanks() { return tanks.all().stream().filter(tank -> profile().tanks().contains(tank.id())).toList(); }
    public GarageProfile profile() { return items.loadout().garage(); }
    public Setup active() { return resolve(profile().active(), profile()); }
    public TankDefinition tank() { return tanks.selected(active().tank()); }
    public TankRegistry.UpgradePreview upgrade() { return tanks.upgrade(); }
    public WeaponDefinition weapon(String id) { return weapons.get(id); }

    public List<WeaponDefinition> compatible(TankDefinition tank, GarageProfile profile) {
        return weapons.all().stream().filter(weapon -> tank.weapons().contains(weapon.category())
                && profile.weapons().contains(weapon.id())).toList();
    }

    public Setup resolve(Setup desired, GarageProfile profile) {
        TankDefinition tank = profile.tanks().contains(desired.tank()) ? tanks.selected(desired.tank()) : tanks.selected("assault");
        List<WeaponDefinition> compatible = compatible(tank, profile);
        if (compatible.size() < 2) {
            GarageProfile defaults = GarageProfile.defaults();
            return defaults.active();
        }
        String primary = valid(desired.primary(), compatible) ? desired.primary() : compatible.getFirst().id();
        String secondary = valid(desired.secondary(), compatible) && !desired.secondary().equals(primary)
                ? desired.secondary() : compatible.stream().filter(weapon -> !weapon.id().equals(primary)).findFirst().orElseThrow().id();
        return new Setup(tank.id(), primary, secondary, desired.paint(), desired.turret(), desired.barrel());
    }

    private static boolean valid(String id, List<WeaponDefinition> choices) {
        return choices.stream().anyMatch(weapon -> weapon.id().equals(id));
    }

    public boolean selectTank(TankDefinition next) {
        if (!profile().tanks().contains(next.id())) return false;
        Setup old = active();
        String[] guns = switch (next.chassis()) {
            case SCOUT -> new String[]{"autocannon", "standard-cannon"};
            case ASSAULT -> new String[]{"standard-cannon", "autocannon"};
            case TITAN -> new String[]{"heavy-cannon", "emp-launcher"};
            case ARTILLERY -> new String[]{"rocket-launcher", "heavy-cannon"};
            case PHANTOM -> new String[]{"plasma-cannon", "laser-cannon"};
        };
        return configure(new Setup(next.id(), guns[0], guns[1], old.paint(), old.turret(), old.barrel()));
    }

    public boolean configure(Setup requested) {
        return items.configureGarage(working -> {
            var next = resolve(requested, working.garage());
            var allowed = new EnumMap<Slot, String>(Slot.class);
            allowed.putAll(working.equippedItems());
            allowed.keySet().retainAll(tanks.selected(next.tank()).equipment());
            if (!working.applyEquipment(allowed, items.registry())) return false;
            working.garage(working.garage().select(next));
            return true;
        });
    }

    public boolean equip(Slot slot, String item) {
        if (!tank().equipment().contains(slot)) return false;
        return items.configureGarage(working -> {
            var next = new EnumMap<Slot, String>(Slot.class);
            next.putAll(working.equippedItems());
            if (item == null) next.remove(slot);
            else next.put(slot, item);
            return working.applyEquipment(next, items.registry());
        });
    }

    public boolean cycleAmmo() {
        return items.configureGarage(working -> {
            List<String> options = new java.util.ArrayList<>();
            options.add("");
            items.registry().items().stream().filter(item -> item.round() != null
                    && working.inventory().count(item.id()) > 0).forEach(item -> options.add(item.id()));
            String next = options.get((options.indexOf(working.ammunition() == null ? "" : working.ammunition()) + 1)
                    % options.size());
            var preset = working.capture();
            working.applyBindings(preset.hotbar(), next, items.registry());
            return true;
        });
    }

    public boolean savePreset(int index) {
        if (index < 0 || index > 2) return false;
        return items.configureGarage(working -> {
            working.garage(working.garage().select(active()));
            working.garage(working.garage().capture(index, working.capture()));
            return true;
        });
    }

    public boolean loadPreset(int index) {
        if (index < 0 || index > 2) return false;
        return items.configureGarage(working -> {
            var preset = working.garage().presets().get(key(active().tank(), index));
            if (preset == null) return false;
            Setup next = resolve(preset.setup(), working.garage());
            if (!tanks.selected(next.tank()).equipment().containsAll(preset.equipment().keySet())
                    || !working.applyEquipment(preset.equipment(), items.registry())) return false;
            working.applyBindings(preset.hotbar(), preset.ammunition(), items.registry());
            working.garage(working.garage().select(next));
            return true;
        });
    }
}
