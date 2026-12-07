package org.example.map;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;

import java.util.List;

public final class TerrainManager {

    private static final int STEP = 2;
    private static final float MAX_GRADE = 0.32f;
    private final MapDefinition map;
    private final float half;
    private final int side;
    private final float[] heights;

    public TerrainManager(MapDefinition map) {
        this.map = map;
        half = map.size() / 2f;
        side = map.size() / STEP + 1;
        heights = new float[side * side];
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) heights[index(x, z)] = sourceHeight(x, z);
        }
    }

    public float heightAt(float x, float z) {
        float gx = Math.clamp((x + half) / STEP, 0, side - 1);
        float gz = Math.clamp((z + half) / STEP, 0, side - 1);
        int cellX = Math.min((int) gx, side - 2);
        int cellZ = Math.min((int) gz, side - 2);
        float u = gx - cellX;
        float v = gz - cellZ;
        float ne = heights[index(cellX + 1, cellZ)];
        float sw = heights[index(cellX, cellZ + 1)];
        if (u + v <= 1f) {
            float nw = heights[index(cellX, cellZ)];
            return nw * (1f - u - v) + ne * u + sw * v;
        }
        float se = heights[index(cellX + 1, cellZ + 1)];
        return se * (u + v - 1f) + ne * (1f - v) + sw * (1f - u);
    }

    void validateSlopes() {
        for (int z = 0; z < side - 1; z++) {
            for (int x = 0; x < side - 1; x++) {
                float nw = heights[index(x, z)];
                float ne = heights[index(x + 1, z)];
                float sw = heights[index(x, z + 1)];
                float se = heights[index(x + 1, z + 1)];
                if (Math.hypot(ne - nw, sw - nw) > MAX_GRADE * STEP
                        || Math.hypot(se - sw, se - ne) > MAX_GRADE * STEP) {
                    throw new IllegalArgumentException("Terrain exceeds driveable grade near "
                            + (x * STEP - half) + ", " + (z * STEP - half));
                }
            }
        }
    }

    Geometry build(AssetManager assets) {
        float[] positions = new float[heights.length * 3];
        float[] normals = new float[positions.length];
        float[] colors = new float[heights.length * 4];
        int[] triangles = new int[(side - 1) * (side - 1) * 6];
        int triangle = 0;
        MapDefinition.Rgb color = map.terrain().color();
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int i = index(x, z);
                float wx = x * STEP - half;
                float wz = z * STEP - half;
                positions[3 * i] = wx;
                positions[3 * i + 1] = heights[i];
                positions[3 * i + 2] = wz;

                Vector3f normal = new Vector3f(heightAt(wx - STEP, wz) - heightAt(wx + STEP, wz),
                        STEP * 2f, heightAt(wx, wz - STEP) - heightAt(wx, wz + STEP)).normalizeLocal();
                normals[3 * i] = normal.x;
                normals[3 * i + 1] = normal.y;
                normals[3 * i + 2] = normal.z;

                float variation = 0.94f + 0.06f * (float) Math.cos(wx * 0.4f + wz * 0.28f);
                boolean road = map.roads().stream().anyMatch(area -> area.contains(wx, wz, 0));
                colors[4 * i] = (road ? 0.34f : color.red()) * variation;
                colors[4 * i + 1] = (road ? 0.32f : color.green()) * variation;
                colors[4 * i + 2] = (road ? 0.30f : color.blue()) * variation;
                colors[4 * i + 3] = 1;

                if (x + 1 < side && z + 1 < side) {
                    triangles[triangle++] = i;
                    triangles[triangle++] = i + side;
                    triangles[triangle++] = i + 1;
                    triangles[triangle++] = i + 1;
                    triangles[triangle++] = i + side;
                    triangles[triangle++] = i + side + 1;
                }
            }
        }
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, positions);
        mesh.setBuffer(VertexBuffer.Type.Normal, 3, normals);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, colors);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, triangles);
        mesh.updateBound();
        mesh.setStatic();

        Material surface = EnvironmentManager.solid(assets, new MapDefinition.Rgb(1, 1, 1));
        surface.setBoolean("UseVertexColor", true);
        Geometry geometry = new Geometry("Driveable terrain", mesh);
        geometry.setMaterial(surface);
        return geometry;
    }

    private float sourceHeight(int x, int z) {
        MapDefinition.Terrain terrain = map.terrain();
        List<List<Float>> image = terrain.heightmap();
        if (image.isEmpty()) {
            double u = (x * STEP - half) / terrain.wavelength() + terrain.phase();
            double v = (z * STEP - half) / terrain.wavelength();
            return terrain.relief() * (float) (0.65 * Math.sin(u + v * 0.48)
                    + 0.35 * Math.cos(v * 1.4 - u * 0.62));
        }
        float px = x * (image.getFirst().size() - 1f) / (side - 1);
        float pz = z * (image.size() - 1f) / (side - 1);
        int ix = Math.min((int) px, image.getFirst().size() - 2);
        int iz = Math.min((int) pz, image.size() - 2);
        float north = lerp(image.get(iz).get(ix), image.get(iz).get(ix + 1), px - ix);
        float south = lerp(image.get(iz + 1).get(ix), image.get(iz + 1).get(ix + 1), px - ix);
        return lerp(north, south, pz - iz);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private int index(int x, int z) {
        return x + z * side;
    }
}
