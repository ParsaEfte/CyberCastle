package org.example.items;

import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.Set;
import org.example.arsenal.WeaponDefinition;

import static org.example.items.ItemDefinition.*;

public final class InventoryService {
    public static final Round RESERVE = new Round(0.9f, 0, 0);
    private final ItemRegistry registry;
    private final InventoryStore store;
    private final ItemEffects effects = new ItemEffects();
    private Loadout durable;
    private Loadout working;
    private boolean secured;
    private boolean battleActive;
    private Set<Slot> compatibleSlots = java.util.EnumSet.allOf(Slot.class);
    private boolean defeated;
    private String abilityInUse;
    private EffectType abilityType;
    private long revision;
    private String notice;
    private String noticeItem;
    private float noticeTime;

    public InventoryService(ItemRegistry registry, InventoryStore store) {
        this.registry = registry;
        this.store = store;
        var loaded = store.load(registry);
        durable = loaded.loadout();
        working = durable.copy();
        notify(loaded.warning(), null);
    }

    public void begin() {
        battleActive = true;
        working = durable.copy();
        secured = defeated = false;
        abilityInUse = null;
        revision++;
    }

    public void defeat(TankVitals vitals) {
        effects.clear(vitals);
        defeated = true;
        working = durable.copy();
        revision++;
        notify("Unsecured salvage lost", null);
    }

    public void end(TankVitals vitals) {
        battleActive = false;
        if (vitals != null) effects.clear(vitals);
        noticeTime = 0;
        working = durable.copy();
        revision++;
    }

    public boolean secure() {
        if (secured || defeated) return secured;
        if (!save(working.copy())) return false;
        secured = true;
        notify("Battle won. Salvage secured.", null);
        return true;
    }

    public boolean difficulty(String id) {
        return configureGarage(profile -> {
            profile.encounters(profile.encounters().difficulty(id));
            return true;
        });
    }

    public void encounterVictory(String boss, int cleared) {
        var record = working.encounters().survival(cleared);
        working.encounters(boss == null || boss.isBlank() ? record : record.boss(boss));
    }

    public void survivalProgress(int cleared) {
        if (cleared <= durable.encounters().bestSurvival()) return;
        Loadout next = durable.copy();
        next.encounters(next.encounters().survival(cleared));
        if (save(next)) working.encounters(working.encounters().survival(cleared));
    }

    public void compatibleSlots(Set<Slot> slots) { compatibleSlots = Set.copyOf(slots); }

    public boolean configureGarage(Predicate<Loadout> edit) {
        if (battleActive) return false;
        Loadout next = durable.copy();
        if (!edit.test(next) || !save(next)) return false;
        working = durable.copy();
        revision++;
        return true;
    }

    public ItemRegistry registry() { return registry; }
    public Loadout loadout() { return working; }
    public ItemEffects effects() { return effects; }
    public long revision() { return revision; }

    public TankStats stats(org.example.arsenal.TankDefinition.Base base) {
        return TankStats.calculate(registry, working, effects, null, base);
    }
    public TankStats preview(ItemDefinition candidate, org.example.arsenal.TankDefinition.Base base) {
        return TankStats.calculate(registry, working, effects, candidate, base);
    }
    public TankStats stats() { return TankStats.calculate(registry, working, effects, null); }
    public TankStats preview(ItemDefinition candidate) { return TankStats.calculate(registry, working, effects, candidate); }

    public int pickup(ItemDefinition item, int quantity) {
        int[] taken = {0};
        if (!change(() -> (taken[0] = working.inventory().insert(item, quantity)) > 0, null, 0)) {
            if (taken[0] == 0 && !defeated) notify("Inventory full", null);
            return 0;
        }
        notify("Picked up " + taken[0] + " × " + item.name()
                + (taken[0] < quantity ? "  /  Inventory full" : ""), item.id());
        return taken[0];
    }

    public boolean equip(int index, Slot slot) {
        var stack = working.inventory().get(index);
        return compatibleSlots.contains(slot) && stack != null && change(() -> working.equip(index, registry.get(stack.id()), slot), null, 0);
    }

    public boolean unequip(Slot slot) {
        return change(() -> working.unequip(slot, registry), null, 0);
    }

    public boolean assign(int index, String id) {
        ItemDefinition item = registry.get(id);
        if (id != null && (item == null || !item.hotbarCompatible() || working.inventory().count(id) == 0)) return false;
        return change(() -> { working.assign(index, id); return true; }, null, 0);
    }

    public boolean useHotbar(int index, TankVitals vitals) { return use(working.hotbar(index), vitals); }

    public boolean use(String id, TankVitals vitals) {
        ItemDefinition item = registry.get(id);
        if (item == null || working.inventory().count(id) == 0 || !item.hotbarCompatible()) return false;
        if (item.round() != null) return change(() -> { working.select(id); return true; }, null, 0);
        if (!effects.canActivate(item.effect(), vitals)) {
            notify("Item unavailable: " + item.name(), id);
            return false;
        }
        if (!change(() -> working.inventory().remove(id, 1), id, 1)) return false;
        effects.activate(item.effect(), vitals);
        notify("Used " + item.name(), id);
        return true;
    }

    public boolean activate(org.example.arsenal.TankDefinition.Ability ability, TankVitals vitals) {
        if (!battleActive || defeated || !effects.canActivate(ability.effect(), vitals)) {
            notify(ability.name() + " unavailable", null);
            return false;
        }
        effects.activate(ability.effect(), vitals);
        abilityInUse = ability.id();
        abilityType = ability.effect().type();
        notify(ability.name() + " active", null);
        return true;
    }

    public float abilityRemaining(org.example.arsenal.TankDefinition.Ability ability) {
        return ability.id().equals(abilityInUse) ? effects.remaining(ability.effect().type()) : 0;
    }

    public Round fireRound() { return fireRound(WeaponDefinition.STANDARD); }

    public Round fireRound(WeaponDefinition weapon) {
        if (weapon.consumption() == 0) return new Round(1, 0, 0);
        String id = working.ammunition();
        int count = weapon.consumption();
        if (id == null || !weapon.ammo().contains(id) || working.inventory().count(id) < count) return RESERVE;
        return change(() -> working.inventory().remove(id, count), id, count) ? registry.get(id).round() : RESERVE;
    }

    public Inventory.Stack drop(int index, int quantity) {
        var stack = working.inventory().get(index);
        if (stack == null || !change(() -> working.inventory().remove(index, quantity), stack.id(), quantity)) return null;
        return new Inventory.Stack(stack.id(), quantity);
    }

    public boolean split(int index) { return change(() -> working.inventory().split(index, registry), null, 0); }
    public boolean transfer(int from, int to, int amount) {
        return change(() -> working.inventory().transfer(from, to, amount, registry), null, 0);
    }
    public void sort() { change(() -> { working.inventory().sort(registry); return true; }, null, 0); }

    public void update(float seconds, TankVitals vitals) {
        effects.update(seconds, vitals);
        if (abilityInUse != null && abilityType != null && effects.remaining(abilityType) <= 0) abilityInUse = null;
        noticeTime = Math.max(0, noticeTime - seconds);
    }

    public void notify(String message, String item) {
        notice = message;
        noticeItem = item;
        noticeTime = 3;
    }

    public String notice() { return noticeTime > 0 ? notice : ""; }
    public ItemDefinition noticeItem() { return registry.get(noticeItem); }

    private boolean change(BooleanSupplier mutation, String debitId, int quantity) {
        if (defeated) return false;
        Loadout before = (secured || debitId != null) ? working.copy() : null;
        if (!mutation.getAsBoolean()) return false;
        boolean saved = true;
        if (secured) saved = save(working.copy());
        else if (debitId != null) {
            Loadout next = durable.copy();
            if (next.debit(debitId, quantity)) saved = save(next);
        }
        if (!saved) working = before;
        else revision++;
        return saved;
    }

    private boolean save(Loadout next) {
        try {
            store.save(next);
            durable = next;
            return true;
        } catch (IOException error) {
            notify("Inventory save failed. Change not applied.", null);
            return false;
        }
    }
}
