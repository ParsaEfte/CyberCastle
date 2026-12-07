package org.example.map;

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;

public record MapProjection(float worldX, float worldZ, float pixelsPerMeter, float yaw, float side) {

    public record Bounds(float centerX, float centerZ, float size) {
        public boolean contains(float x, float z) {
            return Math.abs(x - centerX) <= size / 2f && Math.abs(z - centerZ) <= size / 2f;
        }
    }

    public Vector2f project(float x, float z, Vector2f result) {
        float east = x - worldX;
        float north = worldZ - z;
        float sine = FastMath.sin(yaw);
        float cosine = FastMath.cos(yaw);
        float center = side / 2f;
        return result.set(center + (east * cosine + north * sine) * pixelsPerMeter,
                center + (north * cosine - east * sine) * pixelsPerMeter);
    }

    public Vector2f unproject(float screenX, float screenY, Vector2f result) {
        float x = (screenX - side / 2f) / pixelsPerMeter;
        float y = (screenY - side / 2f) / pixelsPerMeter;
        float sine = FastMath.sin(yaw);
        float cosine = FastMath.cos(yaw);
        return result.set(worldX + x * cosine - y * sine, worldZ - (y * cosine + x * sine));
    }

    public boolean visible(Vector2f point, float padding) {
        return point.x >= padding && point.y >= padding
                && point.x <= side - padding && point.y <= side - padding;
    }

    public static Bounds bounds(MapDefinition definition) {
        if (!definition.legacy()) return new Bounds(0, 0, definition.size());
        var first = MazeBuilder.getTileWorldPos(0, 0);
        var last = MazeBuilder.getTileWorldPos(10, 10);
        return new Bounds((first.x + last.x) / 2, (first.z + last.z) / 2, last.x - first.x + MazeBuilder.TILE_SIZE);
    }
}
