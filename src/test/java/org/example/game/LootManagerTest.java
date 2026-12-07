package org.example.game;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import org.example.entities.Tank3D;
import org.example.items.Inventory;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.items.ItemRegistry;
import org.example.map.MapLoader;
import org.example.map.MapManager;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class LootManagerTest {
    @Test
    void fullAndPartialPickupsPreserveWorldObjectsAndMarkerLifecycle() {
        Fixture field = new Fixture();
        var service = field.service;
        service.pickup(field.registry.get("standard"), 17); // 35 / 36
        service.pickup(field.registry.get("loader"), 48); // Fill every remaining slot
        assertTrue(field.loot.spawn(new Inventory.Stack("standard", 3), field.forward, false));
        field.loot.refreshMarkers(field.player);
        int before = field.loot.count();
        int markers = field.loot.markers().size();
        assertTrue(field.loot.interact(field.player, field.camera, service));
        assertEquals(36, service.loadout().inventory().count("standard"));
        assertEquals(before, field.loot.count());
        assertEquals(markers, field.loot.markers().size());
        assertEquals(2, field.loot.prompt().quantity());
        assertFalse(field.loot.interact(field.player, field.camera, service));
        assertEquals(before, field.loot.count());
        int ammoIndex = 0;
        var bag = service.loadout().inventory();
        while (bag.get(ammoIndex) == null || !bag.get(ammoIndex).id().equals("standard")) ammoIndex++;
        assertNotNull(service.drop(ammoIndex, 4));
        assertTrue(field.loot.interact(field.player, field.camera, service));
        assertEquals(before - 1, field.loot.count());
        assertEquals(markers - 1, field.loot.markers().size());
        field.loot.clear();
        assertTrue(field.loot.markers().isEmpty());
        assertEquals(0, ((Node) field.root.getChild("World loot")).getQuantity());
    }

    @Test
    void cannotCollectThroughCover() {
        Fixture field = new Fixture();
        assertTrue(field.loot.spawn(new Inventory.Stack("scrap", 3), field.forward, false));
        Geometry wall = new Geometry("cover", new Box(1f, 2f, 0.12f));
        wall.setLocalTranslation(field.player.getPosition().add(0, 1, -0.5f));
        field.map.ballistics().attachChild(wall);
        field.root.updateGeometricState();
        assertFalse(field.loot.interact(field.player, field.camera, field.service));
        assertEquals(0, field.service.loadout().inventory().count("scrap"));
    }

    private static final class Fixture {
        final Node root = new Node("test");
        final Camera camera = new Camera(640, 480);
        final ItemRegistry registry = ItemRegistry.load();
        final InventoryService service = new InventoryService(registry, new InventoryStore(null));
        final MapManager.ActiveMap map;
        final Tank3D player;
        final LootManager loot;
        final Vector3f forward;

        Fixture() {
            var assets = new DesktopAssetManager(true);
            MapManager manager = new MapManager(assets, root, new ViewPort("loot test", camera));
            map = manager.activate(new MapLoader().load("desert-outpost"));
            Vector3f position = map.spawn().get(0).position();
            player = new Tank3D("Player", position, ColorRGBA.Green, assets, root);
            loot = new LootManager(assets, root, registry, new Random(7));
            loot.begin(map, player);
            forward = position.add(0, 0, -1.5f);
            camera.setLocation(position.add(0, 0.9f, 0));
            camera.lookAtDirection(new Vector3f(0, -0.22f, -1), Vector3f.UNIT_Y);
            root.updateGeometricState();
        }
    }
}
