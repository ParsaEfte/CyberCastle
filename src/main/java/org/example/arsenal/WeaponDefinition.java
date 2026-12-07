package org.example.arsenal;

import java.util.Set;

public record WeaponDefinition(String id, String name, String description, Category category, Mode mode,
                               float damage, float reload, float speed, float lifetime, float range,
                               Set<String> ammo, int consumption, float energy, float heat, float heatCapacity,
                               float cooling, float recovery, float recoil, float splash, float penetration,
                               float critical, float empDuration, float empSlow, float closeDamage,
                               String color, String audio, boolean trail) {
    public WeaponDefinition { ammo = Set.copyOf(ammo); }

    public enum Category { BALLISTIC, ENERGY, EXPLOSIVE, DISRUPTOR }
    public enum Mode { PROJECTILE, BEAM }

    public static final WeaponDefinition STANDARD = new WeaponDefinition("standard-cannon", "Standard Cannon",
            "Standard shells and a reserve plasma charge.", Category.BALLISTIC, Mode.PROJECTILE, 1, 1, 32, 4, 128,
            Set.of("standard", "ap", "he"), 1, 0, 0, 100, 0, 0.45f, 0.12f, 0, 0, 1, 0, 0, 1,
            "#FFD91A", "shoot", false);
}
