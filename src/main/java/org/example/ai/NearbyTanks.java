package org.example.ai;

import com.jme3.math.Vector3f;
import org.example.entities.Tank3D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NearbyTanks {
    private static final int SIZE = 6;
    private final Map<Long, List<Tank3D>> cells = new HashMap<>();
    private final List<Tank3D> result = new ArrayList<>();

    void update(List<Tank3D> tanks) {
        for (List<Tank3D> bucket : cells.values()) bucket.clear();
        for (Tank3D tank : tanks) if (tank.isAlive()) {
            Vector3f p = tank.getPosition();
            cells.computeIfAbsent(key(cell(p.x), cell(p.z)), unused -> new ArrayList<>()).add(tank);
        }
    }

    List<Tank3D> query(Vector3f point, float radius) {
        result.clear();
        for (int z = cell(point.z - radius); z <= cell(point.z + radius); z++) {
            for (int x = cell(point.x - radius); x <= cell(point.x + radius); x++) {
                List<Tank3D> bucket = cells.get(key(x, z));
                if (bucket != null) result.addAll(bucket);
            }
        }
        return result;
    }

    void clear() {
        cells.clear();
        result.clear();
    }

    private static int cell(float value) { return (int) Math.floor(value / SIZE); }
    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }
}
