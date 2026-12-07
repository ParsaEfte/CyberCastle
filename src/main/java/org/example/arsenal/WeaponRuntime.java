package org.example.arsenal;

public final class WeaponRuntime {
    public enum Readiness { READY, RELOADING, OVERHEATED, LOW_ENERGY, SWITCHING }

    private static final float SWITCH_DELAY = 0.13f;
    private static final class State {
        final WeaponDefinition weapon;
        float remaining;
        float cycle = 1;
        float heat;
        boolean overheated;

        State(WeaponDefinition weapon) { this.weapon = weapon; }

        void update(float seconds, float heatCapacity, float cooling) {
            remaining = Math.max(0, remaining - seconds);
            heat = Math.max(0, heat - weapon.cooling() * cooling * seconds);
            if (heat >= weapon.heatCapacity() * heatCapacity) overheated = true;
            if (heat <= weapon.heatCapacity() * heatCapacity * weapon.recovery()) overheated = false;
        }
    }

    private final State[] slots;
    private final float baseCapacity;
    private float capacity;
    private float heatMultiplier = 1;
    private final float regeneration;
    private float energy;
    private int selected;
    private float switching;

    public WeaponRuntime(WeaponDefinition primary, WeaponDefinition secondary, TankDefinition.Base tank) {
        if (primary == null || secondary == null || primary.id().equals(secondary.id())) {
            throw new IllegalArgumentException("Two distinct weapons required");
        }
        slots = new State[]{new State(primary), new State(secondary)};
        baseCapacity = capacity = energy = tank.battery();
        regeneration = tank.regen();
    }

    public void update(float seconds, float energyBoost) {
        update(seconds, energyBoost, org.example.items.TankStats.BASE);
    }

    public void update(float seconds, float energyBoost, org.example.items.TankStats stats) {
        heatMultiplier = stats.heatCapacity();
        capacity = baseCapacity * stats.battery();
        for (State state : slots) state.update(seconds, heatMultiplier, stats.cooling());
        switching = Math.max(0, switching - seconds);
        energy = Math.min(capacity, energy + regeneration * stats.regen() * (1f + energyBoost) * seconds);
    }

    public void switchWeapon() {
        selected = 1 - selected;
        switching = SWITCH_DELAY;
    }

    public Readiness readiness() {
        State state = slots[selected];
        if (switching > 0) return Readiness.SWITCHING;
        if (state.overheated) return Readiness.OVERHEATED;
        if (state.remaining > 0) return Readiness.RELOADING;
        return energy < state.weapon.energy() ? Readiness.LOW_ENERGY : Readiness.READY;
    }

    public boolean fire(float reloadSeconds) {
        if (readiness() != Readiness.READY) return false;
        State state = slots[selected];
        state.remaining = state.cycle = Math.clamp(reloadSeconds, 0.08f, 10f);
        state.heat = Math.min(state.weapon.heatCapacity() * heatMultiplier, state.heat + state.weapon.heat());
        if (state.heat >= state.weapon.heatCapacity() * heatMultiplier) state.overheated = true;
        energy -= state.weapon.energy();
        return true;
    }

    public WeaponDefinition current() { return slots[selected].weapon; }
    public WeaponDefinition alternate() { return slots[1 - selected].weapon; }
    public float heat() { return Math.min(1, slots[selected].heat / (current().heatCapacity() * heatMultiplier)); }
    public float energy() { return energy; }
    public float capacity() { return capacity; }
    public float reload() { return readiness() == Readiness.SWITCHING ? 0f : 1f - slots[selected].remaining / slots[selected].cycle; }
}
