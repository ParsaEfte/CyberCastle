package org.example.ai;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;

public final class Perception {
    private Vector3f lastKnown;
    private float expires;
    private boolean visible;

    public static boolean canSee(Vector3f eye, Vector3f forward, Vector3f point, float radius, float degrees) {
        Vector3f delta = point.subtract(eye);
        float squared = delta.lengthSquared();
        float horizontal = (float) Math.hypot(delta.x, delta.z);
        return squared <= radius * radius && (horizontal < 0.001f
                || (forward.x * delta.x + forward.z * delta.z) / horizontal
                >= FastMath.cos(degrees * FastMath.DEG_TO_RAD * 0.5f));
    }

    public void observe(Vector3f point, float now, float memory) {
        visible = true;
        lastKnown = point.clone();
        expires = now + memory;
    }

    public void loseSight() { visible = false; }

    public void alert(Vector3f point, float now, float memory) {
        if (visible || now + memory <= expires) return;
        lastKnown = point.clone();
        expires = now + memory;
    }

    public Vector3f position(float now) {
        return lastKnown == null || (!visible && now >= expires) ? null : lastKnown.clone();
    }
    public boolean visible() { return visible; }
}
