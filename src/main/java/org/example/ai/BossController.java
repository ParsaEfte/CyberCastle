package org.example.ai;

import org.example.ai.EnemyRegistry.Boss;
import org.example.ai.EnemyRegistry.Phase;

public final class BossController {
    private final Boss boss;
    private int phase;
    private float cooldown;
    private float windup;
    private boolean released;
    private boolean pending;

    public BossController(Boss boss) {
        this.boss = boss;
        cooldown = boss.phases().getFirst().period() * 0.65f;
    }

    public boolean health(float fraction) {
        int before = phase;
        while (phase + 1 < boss.phases().size() && fraction <= boss.phases().get(phase + 1).threshold()) {
            phase++;
        }
        if (before == phase) return false;
        pending = true;
        windup = 0;
        cooldown = Math.max(1.4f, current().period() * 0.45f);
        return true;
    }

    public void update(float seconds, boolean canSee, float difficulty) {
        released = false;
        if (windup > 0) {
            windup = Math.max(0, windup - seconds);
            if (windup == 0) {
                released = canSee;
                cooldown = current().period() * difficulty;
            }
        } else {
            cooldown = Math.max(0, cooldown - seconds);
            if (cooldown == 0 && canSee) windup = current().windup();
        }
    }

    public String reinforcement() {
        if (!pending) return null;
        pending = false;
        return current().reinforcement();
    }

    public int phase() { return phase; }
    public Phase current() { return boss.phases().get(phase); }
    public boolean windingUp() { return windup > 0; }
    public boolean released() { return released; }
    public boolean exposed() { return phase == 1 || cooldown > current().period() * 0.62f; }
}
