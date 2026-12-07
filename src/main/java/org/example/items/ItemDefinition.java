package org.example.items;

import java.util.Map;

public record ItemDefinition(String id, String name, String description, Category category, Rarity rarity,
                             int maxStack, String icon, String worldModel, Slot slot, Map<Stat, Float> modifiers,
                             Effect effect, Round round, int value) {
    public ItemDefinition {
        modifiers = modifiers == null ? Map.of() : Map.copyOf(modifiers);
    }

    public enum Category { AMMUNITION, REPAIR, ARMOR, SHIELD, ENGINE, WEAPON, RADAR, CONSUMABLE, MATERIAL }
    public enum Rarity { COMMON, UNCOMMON, RARE, EPIC, LEGENDARY }
    public enum Slot { ARMOR, ENGINE, TRACKS, CANNON, LOADER, TURRET, RADAR, SHIELD }
    public enum Stat { ARMOR, SPEED, STEERING, DAMAGE, RELOAD, TRAVERSE, RADAR, SHIELD, HEAT_CAPACITY, COOLING, BATTERY, REGEN }
    public enum EffectType { HEAL, REPAIR_OVER_TIME, SHIELD, BOOST, RELOAD, SCAN, EXPLOSIVE, ENERGY }
    public record Effect(EffectType type, float amount, float duration, float cooldown) {}
    public record Round(float damage, float armorPiercing, float splash) {}

    public boolean hotbarCompatible() { return effect != null || round != null; }
}
