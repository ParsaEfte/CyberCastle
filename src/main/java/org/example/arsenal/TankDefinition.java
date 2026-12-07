package org.example.arsenal;

import org.example.items.ItemDefinition.Effect;
import org.example.items.ItemDefinition.EffectType;
import org.example.items.ItemDefinition.Slot;
import java.util.EnumSet;
import java.util.Set;

public record TankDefinition(String id, String name, String description, Chassis chassis, Base base,
                             Set<Slot> equipment, Set<WeaponDefinition.Category> weapons, Ability ability, Visual visual) {
    public TankDefinition {
        equipment = Set.copyOf(equipment);
        weapons = Set.copyOf(weapons);
    }

    public enum Chassis { SCOUT, ASSAULT, TITAN, ARTILLERY, PHANTOM }
    public record Base(float hull, float armor, float speed, float reverse, float acceleration, float steering,
                       float traverse, float minPitch, float maxPitch, float damage, float reload, float radar,
                       float battery, float regen, float energyResistance) {}
    public record Ability(String id, String name, String description, Effect effect) {}
    public record Visual(String model, float width, float length, float height, float turret, float barrel) {}

    public static final TankDefinition LEGACY = new TankDefinition("assault", "Assault", "Original chassis",
            Chassis.ASSAULT, new Base(3, 0, 8, 4.8f, 90, 2.4f, 310, -17, 35, 1, 0.35f, 42, 100, 19, 0),
            EnumSet.allOf(Slot.class), EnumSet.allOf(WeaponDefinition.Category.class),
            new Ability("rapid-reload", "Rapid Reload", "Accelerates reloads for six seconds.",
                    new Effect(EffectType.RELOAD, 0.34f, 6, 12)), new Visual("procedural", 1, 1, 1, 1, 1.1f));
}
