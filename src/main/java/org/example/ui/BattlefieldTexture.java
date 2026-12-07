package org.example.ui;

import com.jme3.math.Triangle;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import org.example.map.MapDefinition;
import org.example.map.MapManager;
import org.example.map.MapProjection;

final class BattlefieldTexture {

    private static final int SIZE = 256;
    private static final int OUTSIDE = 0x101c25;
    private static final int BOUNDARY = 0x669392;
    private static final int WALL = 0x90a7a9;
    private final int[] pixels = new int[SIZE * SIZE];
    private final MapProjection.Bounds bounds;

    BattlefieldTexture(MapManager.ActiveMap map, MapProjection.Bounds bounds) {
        this.bounds = bounds;
        if (map.definition().legacy()) {
            java.util.Arrays.fill(pixels, 0x263e49);
            map.collision().depthFirstTraversal(spatial -> {
                if (spatial instanceof Geometry geometry) drawSection(geometry);
            });
        } else {
            drawTerrain(map);
            for (MapDefinition.Prop prop : map.definition().props()) {
                var rect = prop.footprint();
                int color = switch (prop.kind()) {
                    case TREE -> 0x438161;
                    case ROCK -> 0x738a89;
                    default -> WALL;
                };
                rectangle(pixelX(rect.x() - rect.width() / 2), pixelY(rect.z() + rect.depth() / 2),
                        pixelX(rect.x() + rect.width() / 2), pixelY(rect.z() - rect.depth() / 2), color);
            }
        }
        for (int i = 1; i < SIZE - 1; i++) {
            put(i, 1, BOUNDARY);
            put(i, SIZE - 2, BOUNDARY);
            put(1, i, BOUNDARY);
            put(SIZE - 2, i, BOUNDARY);
        }
        for (int i = 0; i < SIZE; i++) {
            put(i, 0, OUTSIDE);
            put(i, SIZE - 1, OUTSIDE);
            put(0, i, OUTSIDE);
            put(SIZE - 1, i, OUTSIDE);
        }
    }

    Texture2D texture() {
        var bytes = BufferUtils.createByteBuffer(pixels.length * 3);
        for (int color : pixels) {
            bytes.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color);
        }
        bytes.flip();
        Texture2D texture = new Texture2D(new Image(Image.Format.RGB8, SIZE, SIZE, bytes, ColorSpace.sRGB));
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
        return texture;
    }

    private void drawTerrain(MapManager.ActiveMap map) {
        var roads = map.definition().roads();
        for (int row = 0; row < SIZE; row++) {
            float z = bounds.centerZ() + (0.5f - row / (SIZE - 1f)) * bounds.size();
            for (int col = 0; col < SIZE; col++) {
                float x = bounds.centerX() + (col / (SIZE - 1f) - 0.5f) * bounds.size();
                float y = map.terrain().heightAt(x, z);
                int grade = Math.clamp(Math.round(y * 3f) + 22, 0, 48);
                int base = 0x192a34 + grade * 0x010101;
                for (MapDefinition.Area road : roads) {
                    if (road.contains(x, z, 0)) {
                        base = 0x3c5056 + grade * 0x010101;
                        break;
                    }
                }
                put(col, row, base);
            }
        }
    }

    private void drawSection(Geometry geometry) {
        Triangle triangle = new Triangle();
        Vector3f[] points = {new Vector3f(), new Vector3f(), new Vector3f()};
        for (int i = 0; i < geometry.getMesh().getTriangleCount(); i++) {
            geometry.getMesh().getTriangle(i, triangle);
            geometry.localToWorld(triangle.get1(), points[0]);
            geometry.localToWorld(triangle.get2(), points[1]);
            geometry.localToWorld(triangle.get3(), points[2]);
            int firstX = 0;
            int firstY = 0;
            int count = 0;
            for (int edge = 0; edge < 3; edge++) {
                Vector3f a = points[edge];
                Vector3f b = points[(edge + 1) % 3];
                if ((a.y < 0.63f) == (b.y < 0.63f)) continue;
                float t = (0.63f - a.y) / (b.y - a.y);
                int x = pixelX(a.x + (b.x - a.x) * t);
                int y = pixelY(a.z + (b.z - a.z) * t);
                if (count++ == 0) {
                    firstX = x;
                    firstY = y;
                } else {
                    int steps = Math.max(1, Math.max(Math.abs(x - firstX), Math.abs(y - firstY)));
                    for (int j = 0; j <= steps; j++) {
                        int px = firstX + (x - firstX) * j / steps;
                        int py = firstY + (y - firstY) * j / steps;
                        rectangle(px, py, px + 1, py + 1, WALL);
                    }
                }
            }
        }
    }

    private int pixelX(float x) { return Math.round((0.5f + (x - bounds.centerX()) / bounds.size()) * (SIZE - 1)); }
    private int pixelY(float z) { return Math.round((0.5f - (z - bounds.centerZ()) / bounds.size()) * (SIZE - 1)); }

    private void rectangle(int x0, int y0, int x1, int y1, int color) {
        for (int y = Math.max(0, y0); y <= Math.min(SIZE - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(SIZE - 1, x1); x++) put(x, y, color);
        }
    }

    private void put(int x, int y, int color) { pixels[y * SIZE + x] = color; }
}
