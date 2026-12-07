package org.example.map;

import com.jme3.math.Vector3f;
import org.example.entities.Tank3D;

import java.util.ArrayList;
import java.util.List;

public final class RadarSystem {

    private final List<Tank3D> detected = new ArrayList<>();
    private float refresh;

    public void update(float seconds, Tank3D player, List<Tank3D> tanks, float range) {
        refresh -= seconds;
        // Hide destroyed contacts immediately, even between radar sweeps.
        detected.removeIf(tank -> !tank.isAlive());
        if (refresh > 0) return;
        refresh = 0.2f;
        detected.clear();
        for (Tank3D tank : tanks) {
            if (tank != player && tank.isAlive() && inRange(player.getPosition(), tank.getPosition(), range)) {
                detected.add(tank);
            }
        }
    }

    public List<Tank3D> contacts() { return detected; }

    public static boolean inRange(Vector3f origin, Vector3f other, float range) {
        float dx = other.x - origin.x;
        float dz = other.z - origin.z;
        return range >= 0 && dx * dx + dz * dz <= range * range;
    }

    public void clear() {
        detected.clear();
        refresh = 0;
    }
}
