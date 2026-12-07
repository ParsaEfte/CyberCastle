package org.example.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TacticalNavigationTest {

    @Test
    void playerUpAndNorthUpCanBeInvertedAtDifferentScales() {
        Vector2f result = new Vector2f();
        for (float scale : new float[]{0.75f, 3.5f, 7f}) {
            MapProjection map = new MapProjection(-9f, 31f, scale, FastMath.HALF_PI, 200);
            map.project(-14f, 31f, result);
            assertEquals(100, result.x, 0.001f);
            assertEquals(100 + scale * 5, result.y, 0.001f);
            map.unproject(result.x, result.y, result);
            assertEquals(-14f, result.x, 0.0001f);
            assertEquals(31f, result.y, 0.0001f);
        }
        MapProjection north = new MapProjection(0, 0, 2, 0, 200);
        assertEquals(new Vector2f(120, 110), north.project(10, -5, result));
        assertFalse(north.visible(new Vector2f(5, 5), 10));
        assertTrue(north.visible(new Vector2f(13, 13), 10));
    }

    @Test
    void detectsRangeAndLegacyBounds() {
        assertTrue(RadarSystem.inRange(Vector3f.ZERO, new Vector3f(6, 90, 8), 10));
        assertFalse(RadarSystem.inRange(Vector3f.ZERO, new Vector3f(6, 0, 8), 9.99f));
        var maze = MapProjection.bounds(new MapLoader().load("cyber-castle"));
        assertTrue(maze.contains(-36, -36));
        assertFalse(maze.contains(32, 0));
        var outdoor = MapProjection.bounds(new MapLoader().load("desert-outpost"));
        assertEquals(116, outdoor.size());
        assertFalse(outdoor.contains(60, 0));
    }

    @Test
    void validatesTerrainAndCoverBeforeChangingWaypointAcrossAllArenas() {
        Node root = new Node();
        MapManager manager = new MapManager(new DesktopAssetManager(true), root,
                new ViewPort("Map tests", new Camera(640, 480)));
        WaypointManager waypoints = new WaypointManager();
        try {
            for (MapDefinition definition : new MapRegistry().definitions()) {
                var map = manager.activate(definition);
                Vector3f position = map.spawn().get(0).position();
                assertTrue(waypoints.place(map, position.x, position.z), definition.id());
                assertEquals(position.y, waypoints.position().y, 0.001f);
                assertFalse(waypoints.place(map, Float.NaN, 0));
                assertFalse(waypoints.place(map, 500, 500));
                if (!definition.props().isEmpty()) {
                    var obstacle = definition.props().getFirst().footprint();
                    assertFalse(waypoints.place(map, obstacle.x(), obstacle.z()));
                }
                assertEquals(position, waypoints.position());
                waypoints.clear();
                assertNull(waypoints.position());
            }
        } finally {
            manager.clear();
        }
    }
}
