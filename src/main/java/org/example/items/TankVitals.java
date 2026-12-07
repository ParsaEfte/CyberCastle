package org.example.items;

public final class TankVitals {
    public static final float MAX_HULL = 3;
    private final float maximum;
    private float hull;
    private float shield;
    private float capacity;
    private float temporaryShield;
    private float shieldDelay;

    public TankVitals() { this(MAX_HULL); }

    public TankVitals(float maximum) {
        if (!Float.isFinite(maximum) || maximum <= 0) throw new IllegalArgumentException("Invalid hull");
        this.maximum = maximum;
        hull = maximum;
    }

    public float maximum() { return maximum; }
    public float hull() { return hull; }
    public float shield() { return shield + temporaryShield; }
    public boolean hurt() { return hull > 0 && hull < maximum - 0.0001f; }

    public void heal(float amount) {
        if (hull > 0 && amount > 0) hull = Math.min(hull + amount, maximum);
    }

    public void temporaryShield(float amount) { temporaryShield = Math.max(0, amount); }

    public void update(float seconds, float newCapacity) {
        capacity = newCapacity;
        shield = Math.min(shield, capacity);
        shieldDelay = Math.max(0, shieldDelay - seconds);
        if (shieldDelay == 0) shield = Math.min(capacity, shield + seconds * 0.25f);
    }

    public float damage(float amount, float armor, float penetration) {
        if (!Float.isFinite(amount) || !Float.isFinite(armor) || !Float.isFinite(penetration) || amount <= 0) return 0;
        amount *= 1f - Math.clamp(armor, 0f, 0.95f) * (1f - Math.clamp(penetration, 0f, 1f));
        float tempAbsorption = Math.min(temporaryShield, amount);
        temporaryShield -= tempAbsorption;
        amount -= tempAbsorption;
        float absorbed = Math.min(shield, amount);
        shield -= absorbed;
        shieldDelay = 4;
        float old = hull;
        hull = Math.max(0, hull - (amount - absorbed));
        return old - hull;
    }
}
