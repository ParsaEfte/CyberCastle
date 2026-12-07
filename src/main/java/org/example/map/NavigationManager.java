package org.example.map;

import java.util.ArrayDeque;
import java.util.List;

public final class NavigationManager {

    private static final float CLEARANCE = 1.4f;
    private static final int GRID_STEP = 2;
    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 1, -1};

    private final int halfSize;
    private final List<MapDefinition.Area> obstacles;

    public NavigationManager(MapDefinition map) {
        halfSize = map.size() / 2;
        obstacles = map.props().stream().map(MapDefinition.Prop::footprint).toList();
    }

    public boolean canMove(float x, float z, float nextX, float nextZ) {
        return canMove(x, z, nextX, nextZ, CLEARANCE);
    }

    public boolean canMove(float x, float z, float nextX, float nextZ, float clearance) {
        float limit = halfSize - clearance;
        if (Math.abs(x) > limit || Math.abs(z) > limit
                || Math.abs(nextX) > limit || Math.abs(nextZ) > limit) return false;

        // Separating-axis test between a swept line and the expanded prop footprint.
        float dx = (nextX - x) / 2f;
        float dz = (nextZ - z) / 2f;
        float middleX = x + dx;
        float middleZ = z + dz;
        for (MapDefinition.Area area : obstacles) {
            float px = middleX - area.x();
            float pz = middleZ - area.z();
            float rx = area.width() / 2f + clearance;
            float rz = area.depth() / 2f + clearance;
            if (Math.abs(px) <= rx + Math.abs(dx)
                    && Math.abs(pz) <= rz + Math.abs(dz)
                    && Math.abs(px * dz - pz * dx) <= rx * Math.abs(dz) + rz * Math.abs(dx)) {
                return false;
            }
        }
        return true;
    }

    void validateConnections(List<MapDefinition.Spawn> spawns, List<MapDefinition.Marker> markers) {
        int side = halfSize * 2 / GRID_STEP + 1;
        boolean[] visited = new boolean[side * side];
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        MapDefinition.Spawn start = spawns.getFirst();
        connectNearby(start.x(), start.z(), side, index -> {
            visited[index] = true;
            pending.add(index);
            return false;
        });
        while (!pending.isEmpty()) {
            int index = pending.remove();
            int x = index % side;
            int z = index / side;
            for (int direction = 0; direction < DX.length; direction++) {
                int nextX = x + DX[direction];
                int nextZ = z + DZ[direction];
                if (nextX < 0 || nextZ < 0 || nextX >= side || nextZ >= side) continue;
                int next = nextX + nextZ * side;
                if (!visited[next] && canMove(world(x), world(z), world(nextX), world(nextZ))) {
                    visited[next] = true;
                    pending.add(next);
                }
            }
        }
        for (MapDefinition.Spawn spawn : spawns) {
            double yaw = Math.toRadians(spawn.yawDegrees());
            float aheadX = spawn.x() - 3f * (float) Math.sin(yaw);
            float aheadZ = spawn.z() - 3f * (float) Math.cos(yaw);
            if (!canMove(spawn.x(), spawn.z(), aheadX, aheadZ)
                    || !connectNearby(spawn.x(), spawn.z(), side, index -> visited[index])) {
                throw new IllegalArgumentException("Blocked or disconnected spawn at " + spawn.x() + ", " + spawn.z());
            }
        }
        for (MapDefinition.Marker marker : markers) {
            if (!connectNearby(marker.x(), marker.z(), side, index -> visited[index])) {
                throw new IllegalArgumentException("Blocked or disconnected marker: " + marker.name());
            }
        }
    }

    private boolean connectNearby(float x, float z, int side, java.util.function.IntPredicate accept) {
        int centerX = Math.round((x + halfSize) / GRID_STEP);
        int centerZ = Math.round((z + halfSize) / GRID_STEP);
        for (int nz = Math.max(0, centerZ - 1); nz <= Math.min(side - 1, centerZ + 1); nz++) {
            for (int nx = Math.max(0, centerX - 1); nx <= Math.min(side - 1, centerX + 1); nx++) {
                if (canMove(x, z, world(nx), world(nz)) && accept.test(nx + nz * side)) return true;
            }
        }
        return false;
    }

    private int world(int cell) {
        return cell * GRID_STEP - halfSize;
    }
}
