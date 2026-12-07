package org.example.ai;

import com.jme3.math.Vector3f;

final class StuckRecovery {
    private final Vector3f anchor = new Vector3f();
    private float elapsed;
    private boolean tracking;

    boolean update(float seconds, boolean driving, Vector3f position) {
        if (!driving) {
            tracking = false;
            elapsed = 0;
            return false;
        }
        if (!tracking) {
            anchor.set(position);
            tracking = true;
        }
        elapsed += seconds;
        if (elapsed < 0.9f) return false;
        boolean stuck = anchor.distanceSquared(position) < 0.23f;
        anchor.set(position);
        elapsed = 0;
        return stuck;
    }
}
