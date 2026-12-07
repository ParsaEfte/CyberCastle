package org.example.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.collision.CollisionResults;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;
import org.example.entities.Tank3D;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MapSystemTest {

    @Test
    void allSixMapsHaveDistinctIdsAndFourSpawns() {
        List<MapDefinition> maps = new MapRegistry().definitions();
        assertEquals(List.of("cyber-castle", "desert-outpost", "abandoned-city", "forest-valley",
                        "frozen-fortress", "industrial-complex"),
                maps.stream().map(MapDefinition::id).toList());
        for (MapDefinition map : maps) {
            assertEquals(4, map.spawns().size(), map.id());
            assertEquals(MapDefinition.Role.PLAYER, map.spawns().getFirst().role(), map.id());
            assertEquals(3, map.spawns().stream().filter(s -> s.role() == MapDefinition.Role.ENEMY).count(), map.id());
        }
    }

    @Test
    void rejectsNonNumericFieldsAndUnsupportedSchemaVersions() throws IOException {
        String desert = definition("desert-outpost");
        assertThrows(IllegalArgumentException.class, () -> parse(desert.replace("\"size\": 116", "\"size\": \"116\"")));
        assertThrows(IllegalArgumentException.class, () -> parse(desert.replace("\"version\": 1", "\"version\": 2")));
    }

    @Test
    void rejectsLenientSyntaxAndTrailingData() throws IOException {
        String desert = definition("desert-outpost");
        assertThrows(IllegalArgumentException.class, () -> parse(desert.replace("\"size\"", "'size'")));
        assertThrows(IllegalArgumentException.class, () -> parse(desert + "\n{}"));
    }

    @Test
    void rejectsSpawnOnCoverAndSteepOrRaggedHeightmap() throws IOException {
        String desert = definition("desert-outpost");
        assertThrows(IllegalArgumentException.class, () -> parse(
                desert.replace("\"x\": 0, \"z\": 47", "\"x\": -19, \"z\": -20")));
        String forest = definition("forest-valley");
        assertThrows(IllegalArgumentException.class, () -> parse(forest.replace("[3, 1, -1, 1, 3]", "[3, 1]")));
        assertThrows(IllegalArgumentException.class, () -> parse(
                desert.replace("\"relief\": 2.5", "\"relief\": 8").replace("\"wavelength\": 15", "\"wavelength\": 8")));
    }

    @Test
    void detectsDisconnectedSpawnsEvenWhenTheirImmediateClearanceIsValid() {
        MapDefinition map = new MapLoader().load("abandoned-city");
        MapDefinition.Prop partition = new MapDefinition.Prop(MapDefinition.Kind.BUNKER,
                new MapDefinition.Area(0, 0, 88, 2), 3, new MapDefinition.Rgb(1, 1, 1));
        NavigationManager navigation = new NavigationManager(new MapDefinition(map.id(), map.name(),
                map.description(), false, map.size(), map.terrain(), map.environment(),
                map.spawns(), List.of(partition), List.of(), List.of()));
        List<MapDefinition.Spawn> spawns = List.of(map.spawns().get(0), map.spawns().get(1));
        assertThrows(IllegalArgumentException.class, () -> navigation.validateConnections(spawns, List.of()));
    }

    @Test
    void sweptFootprintBlocksThinCoverAndArenaEdges() {
        MapDefinition map = new MapLoader().load("industrial-complex");
        NavigationManager navigation = new NavigationManager(map);
        assertTrue(navigation.canMove(0, 39, 0, -39));
        assertFalse(navigation.canMove(-28, 12, -38, 12), "pipe must stop movement across it");
        assertFalse(navigation.canMove(0, 39, 0, 46), "tank footprint must stay inside boundary");
    }

    @Test
    void loadsEverySceneAndDisposesPreviousWorldLightsAndFog() {
        DesktopAssetManager assets = new DesktopAssetManager(true);
        Node root = new Node("test root");
        ViewPort view = new ViewPort("test viewport", new Camera(640, 480));
        MapManager manager = new MapManager(assets, root, view);
        MapManager.ActiveMap previous = null;
        for (MapDefinition map : new MapRegistry().definitions()) {
            MapManager.ActiveMap active = manager.activate(map);
            root.updateGeometricState();
            assertEquals(1, root.getQuantity(), map.id());
            assertEquals(2, root.getLocalLightList().size(), map.id());
            assertEquals(map.environment().fogDistance() > 0 ? 1 : 0, view.getProcessors().size(), map.id());
            if (previous != null) assertNull(previous.scene().getParent());
            if (!map.legacy()) {
                for (int i = 0; i < active.spawn().capacity(); i++) {
                    Vector3f pos = active.spawn().get(i).position();
                    assertGroundHit(active, pos.x, pos.z, pos.y);
                }
                float x = 1.59f;
                float z = 2.81f;
                assertGroundHit(active, x, z, active.terrain().heightAt(x, z));
            }
            previous = active;
        }
        manager.clear();
        assertEquals(0, root.getQuantity());
        assertEquals(0, root.getLocalLightList().size());
        assertTrue(view.getProcessors().isEmpty());
    }

    @Test
    void movingTankFollowsTerrainAndStopsAtWorldBoundary() {
        DesktopAssetManager assets = new DesktopAssetManager(true);
        Node root = new Node("test root");
        MapManager manager = new MapManager(assets, root, new ViewPort("test", new Camera(640, 480)));
        MapManager.ActiveMap active = manager.activate(new MapLoader().load("forest-valley"));
        SpawnManager.Placement spawn = active.spawn().get(0);
        Tank3D tank = new Tank3D("test", spawn.position(), ColorRGBA.White, assets, root);
        tank.setInitialYaw(spawn.yaw());
        tank.setMovingForward(true);
        for (int i = 0; i < 40; i++) tank.update(0.5f, active, null);
        assertTrue(tank.getPosition().z < -40f);
        assertTrue(tank.getPosition().z > -48f);
        assertEquals(active.terrain().heightAt(tank.getPosition().x, tank.getPosition().z),
                tank.getPosition().y, 0.0001f);
        manager.clear();
    }

    private static void assertGroundHit(MapManager.ActiveMap map, float x, float z, float y) {
        CollisionResults hits = new CollisionResults();
        map.collision().collideWith(new Ray(new Vector3f(x, 30, z), new Vector3f(0, -1, 0)), hits);
        assertTrue(hits.size() > 0, map.definition().id());
        assertEquals(y, hits.getClosestCollision().getContactPoint().y, 0.001f, map.definition().id());
    }

    private static String definition(String id) throws IOException {
        try (var input = MapSystemTest.class.getResourceAsStream("/Maps/" + id + ".json")) {
            assertNotNull(input);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static MapDefinition parse(String json) {
        return new MapLoader().parse(new StringReader(json));
    }
}
