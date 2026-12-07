package org.example.ai.navigation;

import com.jme3.math.Triangle;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import org.example.map.MapManager;
import org.example.map.MapProjection;

public final class ArenaNavigation {
    private static final float PIXEL = 0.25f;
    private final org.example.map.NavigationManager ground;
    private final org.example.map.TerrainManager terrain;
    private final MapProjection.Bounds bounds;
    private final NavigationGrid standard;
    private NavigationGrid heavy;
    private final MazeRaster maze;
    private double generationMillis;

    public ArenaNavigation(MapManager.ActiveMap map) {
        long start = System.nanoTime();
        ground = map.navigation();
        terrain = map.terrain();
        bounds = MapProjection.bounds(map.definition());
        maze = ground == null ? new MazeRaster(map.collision()) : null;
        standard = build(false);
        generationMillis = (System.nanoTime() - start) / 1e6;
    }

    public NavigationGrid grid(boolean wide) {
        if (!wide) return standard;
        if (heavy == null) {
            long start = System.nanoTime();
            heavy = build(true);
            generationMillis += (System.nanoTime() - start) / 1e6;
        }
        return heavy;
    }

    private NavigationGrid build(boolean wide) {
        float minX = bounds.centerX() - bounds.size() / 2;
        float minZ = bounds.centerZ() - bounds.size() / 2;
        if (maze != null) {
            return new NavigationGrid(minX, minZ, bounds.size(), 0.75f, (x, z) -> maze.clear(x, z, wide),
                    (x, z, nx, nz) -> maze.line(x, z, nx, nz, wide), (x, z) -> 0, 0.33f);
        }
        float clearance = wide ? 1.52f : 1.4f;
        return new NavigationGrid(minX, minZ, bounds.size(), 2f,
                (x, z) -> ground.canMove(x, z, x, z, clearance),
                (x, z, nx, nz) -> ground.canMove(x, z, nx, nz, clearance),
                terrain::heightAt, wide ? 0.30f : 0.33f);
    }

    public double generationMillis() { return generationMillis; }

    private final class MazeRaster {
        private final int side = Math.round(bounds.size() / PIXEL) + 1;
        private final float minX = bounds.centerX() - bounds.size() / 2;
        private final float minZ = bounds.centerZ() - bounds.size() / 2;
        private final boolean[] raw = new boolean[side * side];
        private final boolean[] standardMask;
        private final boolean[] heavyMask;

        MazeRaster(com.jme3.scene.Node collision) {
            collision.depthFirstTraversal(spatial -> {
                if (spatial instanceof Geometry geometry) section(geometry);
            });
            standardMask = expanded(0.88f);
            heavyMask = expanded(1.02f);
        }

        private boolean[] expanded(float radius) {
            boolean[] mask = new boolean[raw.length];
            int pixels = (int) Math.ceil(radius / PIXEL);
            for (int cell = 0; cell < mask.length; cell++) {
                if (!raw[cell]) continue;
                int x = cell % side;
                int z = cell / side;
                for (int i = -pixels; i <= pixels; i++) for (int j = -pixels; j <= pixels; j++) {
                    if (Math.hypot(i * PIXEL, j * PIXEL) <= radius && x + i >= 0 && x + i < side
                            && z + j >= 0 && z + j < side) mask[x + i + (z + j) * side] = true;
                }
            }
            return mask;
        }

        private void section(Geometry geometry) {
            Triangle triangle = new Triangle();
            Vector3f[] points = {new Vector3f(), new Vector3f(), new Vector3f()};
            for (int i = 0; i < geometry.getMesh().getTriangleCount(); i++) {
                geometry.getMesh().getTriangle(i, triangle);
                geometry.localToWorld(triangle.get1(), points[0]);
                geometry.localToWorld(triangle.get2(), points[1]);
                geometry.localToWorld(triangle.get3(), points[2]);
                slice(points, 0.53f);
                slice(points, 0.74f);
            }
        }

        private void slice(Vector3f[] points, float height) {
            float x = 0;
            float z = 0;
            boolean found = false;
            for (int i = 0; i < 3; i++) {
                Vector3f a = points[i];
                Vector3f b = points[(i + 1) % 3];
                if ((a.y < height) == (b.y < height)) continue;
                float t = (height - a.y) / (b.y - a.y);
                float nextX = a.x + (b.x - a.x) * t;
                float nextZ = a.z + (b.z - a.z) * t;
                if (found) {
                    int n = Math.max(1, (int) Math.ceil(Math.hypot(nextX - x, nextZ - z) / (PIXEL / 2)));
                    for (int j = 0; j <= n; j++) {
                        int px = pixel(x + (nextX - x) * j / n, minX);
                        int pz = pixel(z + (nextZ - z) * j / n, minZ);
                        if (px >= 0 && pz >= 0 && px < side && pz < side) raw[px + pz * side] = true;
                    }
                    return;
                }
                x = nextX;
                z = nextZ;
                found = true;
            }
        }

        private int pixel(float value, float min) { return Math.round((value - min) / PIXEL); }

        boolean clear(float x, float z, boolean wide) {
            int px = pixel(x, minX);
            int pz = pixel(z, minZ);
            return px > 3 && pz > 3 && px < side - 4 && pz < side - 4
                    && !(wide ? heavyMask : standardMask)[px + pz * side];
        }

        boolean line(float x, float z, float nx, float nz, boolean wide) {
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(nx - x, nz - z) / PIXEL));
            for (int i = 0; i <= steps; i++) {
                if (!clear(x + (nx - x) * i / steps, z + (nz - z) * i / steps, wide)) return false;
            }
            return true;
        }
    }
}
