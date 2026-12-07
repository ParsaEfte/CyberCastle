package org.example.map;

import com.jme3.math.Vector3f;
import org.example.gunner.AimResolver;

public final class WaypointManager {

    private final AimResolver rays = new AimResolver();
    private Vector3f waypoint;

    public boolean place(MapManager.ActiveMap map, float x, float z) {
        Vector3f point = ground(map, x, z);
        if (point == null) return false;
        waypoint = point;
        return true;
    }

    public Vector3f ground(MapManager.ActiveMap map, float x, float z) {
        if (!Float.isFinite(x) || !Float.isFinite(z) || !MapProjection.bounds(map.definition()).contains(x, z)) return null;
        float y;
        if (map.navigation() != null) {
            if (!map.navigation().canMove(x, z, x, z)) return null;
            y = map.terrain().heightAt(x, z);
        } else {
            // Trace upward from below the floor as the maze ceiling is part of the render scene.
            float floor = rays.distance(map.ballistics(), new Vector3f(x, -1, z), Vector3f.UNIT_Y, 1.3f);
            if (!Float.isFinite(floor)) return null;
            y = 0;
            Vector3f center = new Vector3f(x, 0.62f, z);
            for (int step = 0; step < 8; step++) {
                float angle = step * com.jme3.math.FastMath.QUARTER_PI;
                Vector3f ray = new Vector3f((float) Math.cos(angle), 0, (float) Math.sin(angle));
                if (rays.distance(map.collision(), center, ray, 0.95f) <= 0.95f) return null;
            }
        }
        return new Vector3f(x, y, z);
    }

    public void clear() { waypoint = null; }
    public Vector3f position() { return waypoint == null ? null : waypoint.clone(); }
}
