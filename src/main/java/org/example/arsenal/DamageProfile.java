package org.example.arsenal;

import org.example.items.ItemDefinition.Round;

public record DamageProfile(float damage, float penetration, float splash, boolean energy,
                            float critical, float empDuration, float empSlow, float closeDamage) {

    public static DamageProfile legacy(Round round) {
        return new DamageProfile(round.damage(), round.armorPiercing(), round.splash(), false, 1, 0, 0, 1);
    }

    public static DamageProfile shot(WeaponDefinition weapon, Round round, float tankDamage, float explosive, float overdrive) {
        boolean energy = weapon.energy() > 0;
        float radius = Math.max(weapon.splash(), round.splash());
        if (explosive > 0) radius = Math.min(8, Math.max(radius, 2.4f) + explosive);
        return new DamageProfile(weapon.damage() * round.damage() * tankDamage
                * (1 + explosive + (energy ? overdrive : 0)), Math.max(round.armorPiercing(), weapon.penetration()),
                radius, energy, weapon.critical(), weapon.empDuration(), weapon.empSlow(), weapon.closeDamage());
    }

    public record Hit(float damage, float armor, float penetration) {}

    /** Facing is the cosine between the target hull's forward axis and the direction toward the attacker. */
    public Hit direct(float facing, float distance, float armor, float energyResistance) {
        float surface = facing >= 0.55f ? 1.24f : facing <= -0.55f ? 0.64f : 1;
        float criticalScale = facing <= -0.72f ? critical : 1f;
        float rangeScale = closeDamage + (1f - closeDamage) * Math.clamp(distance / 10f, 0, 1);
        return new Hit(damage * criticalScale * rangeScale * (energy ? 1f - energyResistance : 1f),
                Math.clamp(armor * surface, 0, 0.75f), penetration);
    }

    public Hit area(float distance, float armor, float energyResistance) {
        if (splash <= 0 || distance >= splash) return new Hit(0, armor, 0);
        return new Hit(damage * 0.8f * (1 - distance / splash)
                * (energy ? 1f - energyResistance : 1f), armor, 0);
    }
}
