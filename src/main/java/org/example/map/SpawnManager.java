package org.example.map;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;

public final class SpawnManager {

    public record Placement(Vector3f position, float yaw) {}

    private final MapDefinition definition;
    private final TerrainManager terrain;

    SpawnManager(MapDefinition definition, TerrainManager terrain) {
        this.definition = definition;
        this.terrain = terrain;
    }

    public int capacity() {
        return definition.spawns().size();
    }

    public Placement get(int index) {
        MapDefinition.Spawn spawn = definition.spawns().get(index);
        float height = terrain == null ? 0f : terrain.heightAt(spawn.x(), spawn.z());
        return new Placement(new Vector3f(spawn.x(), height, spawn.z()), spawn.yawDegrees() * FastMath.DEG_TO_RAD);
    }
}
