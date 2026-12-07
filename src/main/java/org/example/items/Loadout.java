package org.example.items;

import java.util.EnumMap;
import java.util.Map;
import java.util.List;
import org.example.arsenal.GarageProfile;
import org.example.game.EncounterRecord;

import static org.example.items.ItemDefinition.*;

public final class Loadout {
    private final Inventory inventory;
    private final EnumMap<Slot, String> equipment = new EnumMap<>(Slot.class);
    private final String[] hotbar = new String[5];
    private String ammunition;
    private GarageProfile garage = GarageProfile.defaults();
    private EncounterRecord encounters = EncounterRecord.defaults();

    public Loadout(int capacity) { inventory = new Inventory(capacity); }
    private Loadout(Inventory inventory) { this.inventory = inventory; }

    public Inventory inventory() { return inventory; }
    public String equipment(Slot slot) { return equipment.get(slot); }
    public String hotbar(int index) { return hotbar[index]; }
    public String ammunition() { return ammunition; }

    boolean equip(int index, ItemDefinition item, Slot slot) {
        Inventory.Stack stack = inventory.get(index);
        if (stack == null || item.slot() != slot || !stack.id().equals(item.id()) || stack.quantity() != 1) return false;
        String old = equipment.put(slot, item.id());
        inventory.put(index, old == null ? null : new Inventory.Stack(old, 1));
        return true;
    }

    boolean unequip(Slot slot, ItemRegistry registry) {
        String id = equipment.get(slot);
        if (id == null || inventory.insert(registry.get(id), 1) != 1) return false;
        equipment.remove(slot);
        return true;
    }

    void restoreEquipment(Slot slot, String id) { equipment.put(slot, id); }
    void assign(int index, String id) { hotbar[index] = id; }
    void select(String id) { ammunition = id; }

    public EncounterRecord encounters() { return encounters; }
    public void encounters(EncounterRecord records) { encounters = records; }

    public GarageProfile garage() { return garage; }
    public void garage(GarageProfile configuration) { garage = configuration; }
    public Map<Slot, String> equippedItems() { return Map.copyOf(equipment); }

    public GarageProfile.Preset capture() {
        return new GarageProfile.Preset(garage.active(), equipment,
                java.util.Arrays.stream(hotbar).map(id -> id == null ? "" : id).toList(),
                ammunition == null ? "" : ammunition);
    }

    public boolean applyEquipment(Map<Slot, String> requested, ItemRegistry registry) {
        Inventory trial = inventory.copy();
        for (var entry : requested.entrySet()) {
            var item = registry.get(entry.getValue());
            if (item == null || item.slot() != entry.getKey()) return false;
            if (!entry.getValue().equals(equipment.get(entry.getKey())) && !trial.remove(item.id(), 1)) return false;
        }
        for (var entry : equipment.entrySet()) {
            if (!entry.getValue().equals(requested.get(entry.getKey()))
                    && trial.insert(registry.get(entry.getValue()), 1) != 1) return false;
        }
        for (int i = 0; i < trial.capacity(); i++) inventory.put(i, trial.get(i));
        equipment.clear();
        equipment.putAll(requested);
        return true;
    }

    public void applyBindings(List<String> bindings, String ammunition, ItemRegistry registry) {
        for (int i = 0; i < hotbar.length; i++) {
            var item = registry.get(bindings.get(i));
            assign(i, item != null && item.hotbarCompatible() ? item.id() : null);
        }
        var item = registry.get(ammunition);
        select(item != null && item.round() != null ? item.id() : null);
    }

    boolean debit(String id, int quantity) {
        int fromSlots = Math.min(quantity, inventory.count(id));
        if (fromSlots > 0) inventory.remove(id, fromSlots);
        if (fromSlots == quantity) return fromSlots > 0;
        for (Slot slot : Slot.values()) {
            if (id.equals(equipment.get(slot))) {
                equipment.remove(slot);
                return true;
            }
        }
        return fromSlots > 0;
    }

    public Loadout copy() {
        Loadout copy = new Loadout(inventory.copy());
        copy.equipment.putAll(equipment);
        System.arraycopy(hotbar, 0, copy.hotbar, 0, hotbar.length);
        copy.ammunition = ammunition;
        copy.garage = garage;
        copy.encounters = encounters;
        return copy;
    }
}
