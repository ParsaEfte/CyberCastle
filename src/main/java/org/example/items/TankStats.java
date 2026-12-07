package org.example.items;

import org.example.arsenal.TankDefinition;

import static org.example.items.ItemDefinition.*;

public record TankStats(float armor, float speed, float steering, float damage, float reload,
                        float traverse, float radar, float shield, float heatCapacity, float cooling, float battery, float regen) {
    public TankStats(float armor, float speed, float steering, float damage, float reload,
                     float traverse, float radar, float shield) {
        this(armor, speed, steering, damage, reload, traverse, radar, shield, 1, 1, 1, 1);
    }

    public record Effective(float hull, float armor, float speed, float reverse, float steering, float damage,
                            float reload, float traverse, float radar, float shield) {}

    public Effective forChassis(TankDefinition.Base base) {
        return new Effective(base.hull(), armor, base.speed() * speed, base.reverse() * speed,
                base.steering() * steering, base.damage() * damage, base.reload() * reload,
                base.traverse() * traverse, base.radar() * radar, shield);
    }

    public static final TankStats BASE = new TankStats(0, 1, 1, 1, 1, 1, 1, 0);

    public static TankStats calculate(ItemRegistry registry, Loadout loadout, ItemEffects effects,
                                      ItemDefinition candidate) {
        return calculate(registry, loadout, effects, candidate, TankDefinition.LEGACY.base());
    }

    public static TankStats calculate(ItemRegistry registry, Loadout loadout, ItemEffects effects,
                                      ItemDefinition candidate, TankDefinition.Base base) {
        float[] values = {base.armor(), 1, 1, 1, 1, 1, 1, 0, 1, 1, 1, 1};
        for (Slot slot : Slot.values()) {
            ItemDefinition item = candidate != null && candidate.slot() == slot
                    ? candidate : registry.get(loadout.equipment(slot));
            if (item != null) item.modifiers().forEach((stat, amount) -> values[stat.ordinal()] += amount);
        }
        values[Stat.SPEED.ordinal()] += effects.amount(EffectType.BOOST);
        values[Stat.RELOAD.ordinal()] -= effects.amount(EffectType.RELOAD);
        values[Stat.RADAR.ordinal()] += effects.amount(EffectType.SCAN);
        for (Stat stat : Stat.values()) {
            var limit = registry.catalog().limits().get(stat);
            values[stat.ordinal()] = Math.clamp(values[stat.ordinal()], limit.minimum(), limit.maximum());
        }
        return new TankStats(values[0], values[1], values[2], values[3], values[4], values[5], values[6], values[7], values[8], values[9], values[10], values[11]);
    }
}
