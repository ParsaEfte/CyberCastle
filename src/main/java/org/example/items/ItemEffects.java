package org.example.items;

import java.util.EnumMap;
import static org.example.items.ItemDefinition.*;

public final class ItemEffects {
    private static final class Active {
        final Effect effect;
        float remaining;
        Active(Effect effect) {
            this.effect = effect;
            remaining = effect.duration();
        }
    }
    private final EnumMap<EffectType, Active> active = new EnumMap<>(EffectType.class);
    private final float[] cooldowns = new float[EffectType.values().length];
    private long revision;
    private final float[] durations = new float[cooldowns.length];

    public boolean canActivate(Effect effect, TankVitals vitals) {
        return vitals.hull() > 0 && cooldown(effect.type()) <= 0 && !active.containsKey(effect.type())
                && (effect.type() != EffectType.HEAL && effect.type() != EffectType.REPAIR_OVER_TIME || vitals.hurt());
    }

    public void activate(Effect effect, TankVitals vitals) {
        revision++;
        cooldowns[effect.type().ordinal()] = durations[effect.type().ordinal()] = effect.cooldown();
        if (effect.type() == EffectType.HEAL) vitals.heal(effect.amount());
        else active.put(effect.type(), new Active(effect));
        if (effect.type() == EffectType.SHIELD) vitals.temporaryShield(effect.amount());
    }

    public void update(float seconds, TankVitals vitals) {
        for (int i = 0; i < cooldowns.length; i++) cooldowns[i] = Math.max(0, cooldowns[i] - seconds);
        if (active.isEmpty()) return;
        var iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Active value = entry.getValue();
            float time = Math.min(value.remaining, seconds);
            if (entry.getKey() == EffectType.REPAIR_OVER_TIME) {
                vitals.heal(value.effect.amount() * time / value.effect.duration());
            }
            if (time == value.remaining) {
                if (entry.getKey() == EffectType.SHIELD) vitals.temporaryShield(0);
                iterator.remove();
                revision++;
            } else value.remaining -= time;
        }
    }

    public float amount(EffectType type) {
        Active value = active.get(type);
        return value == null ? 0 : value.effect.amount();
    }

    public float remaining(EffectType type) {
        Active value = active.get(type);
        return value == null ? 0 : value.remaining;
    }

    public float cooldown(EffectType type) { return cooldowns[type.ordinal()]; }
    public float progress(EffectType type) {
        float total = durations[type.ordinal()];
        return total == 0 ? 1f : 1f - cooldown(type) / total;
    }

    public long revision() { return revision; }

    public void clear(TankVitals vitals) {
        revision++;
        active.clear();
        java.util.Arrays.fill(cooldowns, 0);
        vitals.temporaryShield(0);
    }
}
