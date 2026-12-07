package org.example.core;

import com.jme3.app.state.ScreenshotAppState;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.system.AppSettings;
import org.example.entities.Tank3D;
import org.example.game.LootManager;
import org.example.game.TankCombatManager;
import org.example.gunner.TurretAim;
import org.example.items.Inventory;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.items.ItemDefinition;
import org.example.map.MapManager;
import org.example.ui.InventoryView;
import org.example.ui.MenuManager;

import java.nio.file.Files;
import java.nio.file.Path;

public final class InventoryGraphicalSmoke extends Main3DApp {
    private static final String[] MAPS = {"cyber-castle", "desert-outpost", "abandoned-city",
            "forest-valley", "frozen-fortress", "industrial-complex"};
    private static final float STEP = 1f / 60;
    private static final Path OUTPUT = Path.of("target", "phase4-screenshots");
    private static Path save;

    private int frame;
    private int arena;
    private TankCombatManager combat;
    private InventoryService items;
    private LootManager loot;
    private MenuManager menu;
    private InventoryView view;
    private ScreenshotAppState screenshot;
    private Vector3f frozenPosition;
    private Vector3f frozenAim;
    private int initialDrops;
    private int initialRevision;
    private boolean repaired;
    private boolean landedShot;
    private int wonAt;

    public static void main(String[] args) {
        try {
            Files.createDirectories(OUTPUT);
            save = Files.createTempDirectory(OUTPUT, "profile-").resolve("inventory.json").toAbsolutePath();
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        System.setProperty("cybercastle.inventory.path", save.toString());
        InventoryGraphicalSmoke game = new InventoryGraphicalSmoke();
        AppSettings config = new AppSettings(true);
        config.setTitle("Cyber Castle Phase 4 smoke");
        config.setResolution(1280, 720);
        config.setSamples(4);
        config.setVSync(true);
        game.setSettings(config);
        game.setShowSettings(false);
        game.setPauseOnLostFocus(false);
        game.start();
    }

    @Override public void simpleInitApp() {
        super.simpleInitApp();
        combat = field("combatManager", TankCombatManager.class);
        items = field("inventory", InventoryService.class);
        loot = field("loot", LootManager.class);
        menu = field("menuManager", MenuManager.class);
        view = field("inventoryView", InventoryView.class);
        screenshot = new ScreenshotAppState(OUTPUT.toAbsolutePath() + "/");
        screenshot.setIsNumbered(false);
        getStateManager().attach(screenshot);
    }

    @Override public void simpleUpdate(float tpf) {
        super.simpleUpdate(STEP);
        frame++;
        if (arena == MAPS.length) runCombat();
        else smoke();
    }

    private void smoke() {
        switch (frame) {
            case 4 -> startArena(arena, false);
            case 5 -> onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, -43, 0, 0));
            case 16 -> {
                require(loot.count() > 0 && loot.prompt() != null, "No visible supply prompt");
                if (arena == 1) capture("loot-interaction");
            }
            case 20 -> {
                onAction("Tactical", true, STEP);
                initialDrops = loot.count();
            }
            case 22 -> {
                Node tactical = (Node) guiNode.getChild("Tactical map");
                require(tactical.getChild("LOOT Supply crate") != null, "Loot marker missing on tactical map");
                if (arena == 1) capture("tactical-loot");
            }
            case 25 -> onAction("Tactical", true, STEP);
            case 29 -> {
                onAction("Pickup", true, STEP);
                require(loot.count() == initialDrops - 1, "Supply was not picked up");
                require(((Node) guiNode.getChild("Minimap")).getChild("LOOT Supply crate") == null,
                        "Minimap kept a collected crate marker");
            }
            case 33 -> {
                frozenPosition = player().getPosition().clone();
                frozenAim = cam.getDirection().clone();
                initialRevision = (int) items.revision();
                onAction("Inventory", true, STEP);
                onAction("Shoot", true, STEP);
                onAction("Forward", true, STEP);
                onAction("Hotbar2", true, STEP);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 300, 240, 2, 2));
            }
            case 37 -> {
                require(frozenPosition.equals(player().getPosition()) && frozenAim.equals(cam.getDirection())
                        && items.revision() == initialRevision && combat.reloadProgress() == 1f, "Overlay leaked battle input");
                choose("loader");
            }
            case 39 -> {
                if (arena == 1) capture("inventory-item-details");
            }
            case 42 -> clickInventory(419, 76);
            case 44 -> {
                require("loader".equals(items.loadout().equipment(ItemDefinition.Slot.LOADER)), "Loader equip failed");
                choose("repair-small");
            }
            case 47 -> clickInventory(191, 76);
            case 48 -> require(stackCount("repair-small") >= 2, "Inventory split did not create a second stack");
            case 50 -> clickInventory(724, 49);
            case 51 -> require("repair-small".equals(items.loadout().hotbar(1)), "Hotbar assignment failed");
            case 53 -> {
                if (arena == 1) capture("equipment-and-hotbar");
            }
            case 56 -> onAction("Inventory", true, STEP);
            case 59 -> {
                require(player().getPosition().equals(frozenPosition), "Drive input resumed without a fresh press");
                require(player().stats().reload() < 0.8f, "Equipment did not reach actual tank stats");
                onAction("Hotbar1", true, STEP); // Full hull should preserve the kit.
                require(items.loadout().inventory().count("repair-small") >= 3, "Full hull consumed a repair kit");
                if (items.loadout().inventory().count("energy-shield") == 0) {
                    items.pickup(items.registry().get("energy-shield"), 1);
                }
                require(items.assign(1, "energy-shield"), "Shield assignment failed");
                onAction("Hotbar2", true, STEP);
                require(player().vitals().shield() >= 2, "Shield hotbar activation failed");
                onAction("Backward", true, STEP);
            }
            case 69 -> {
                require(player().getPosition().distance(frozenPosition) > 0.1f, "Fresh input did not restore movement");
                onAction("Backward", false, STEP);
                if (arena == 1) capture("combat-hotbar-shield");
                initialDrops = loot.count();
                combat.getAllTanks().get(1).takeDamage(10, 0);
            }
            case 72 -> require(loot.count() > initialDrops, "Wreck did not drop loot");
            case 75 -> {
                var field = map();
                Vector3f near = player().getPosition().add(player().getForwardVector().mult(1.45f));
                require(loot.spawn(new Inventory.Stack("advanced-scanner", 1), near, false), "No clear full-case drop");
                items.pickup(items.registry().get("armor-plate"), 48);
                require(items.loadout().inventory().occupied() == items.loadout().inventory().capacity(), "Inventory did not fill");
                initialDrops = loot.count();
                require(field == map(), "Battlefield changed unexpectedly");
            }
            case 78 -> {
                onAction("Pickup", true, STEP);
                require(loot.count() == initialDrops && items.notice().contains("Inventory full"), "Full pickup removed loot");
            }
            case 83 -> {
                onAction("Back", true, STEP);
                require(loot.count() == 0 && loot.markers().isEmpty() && combat.getAllTanks().isEmpty(), "Battle cleanup failed");
                require(guiNode.getChild("Inventory overlay") == null, "Inventory overlay survived cleanup");
                require(items.loadout().equipment(ItemDefinition.Slot.LOADER) == null, "Uncommitted equipment survived abandonment");
                System.out.println("INVENTORY SMOKE PASS " + MAPS[arena]);
                arena++;
                frame = 0;
            }
        }
    }

    private void runCombat() {
        if (frame == 4) {
            startArena(1, true);
            // Stage a short-range duel on the open center lane. AI and both cannon paths remain active.
            Tank3D enemy = combat.getAllTanks().get(1);
            Vector3f position = player().getPosition().add(0, 0, -8);
            position.y = map().terrain().heightAt(position.x, position.z);
            enemy.getTankNode().setLocalTranslation(position);
            enemy.setInitialYaw(FastMath.PI);
            onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, -42, 0, 0));
        }
        if (frame == 21) {
            int before = loot.count();
            onAction("Pickup", true, STEP);
            require(loot.count() == before - 1, "Full session did not collect supply");
            loot.spawn(new Inventory.Stack("scrap", 3), player().getPosition().add(0, 0, -1.6f), false);
        }
        if (frame == 26) {
            onAction("Pickup", true, STEP);
            require(items.loadout().inventory().count("scrap") == 3, "Full session did not collect salvage");
            onAction("Inventory", true, STEP);
            choose("loader");
        }
        if (frame == 27) clickInventory(423, 76);
        if (frame == 30) {
            onAction("Inventory", true, STEP);
            onAction("Hotbar5", true, STEP);
        }
        if (frame < 32) return;
        Tank3D player = player();
        Tank3D enemy = combat.getAllTanks().get(1);
        require(player.isAlive(), "Player was destroyed during scripted duel");
        if (!repaired && player.vitals().hurt()) {
            int kits = items.loadout().inventory().count("repair-small");
            onAction("Hotbar1", true, STEP);
            repaired = items.loadout().inventory().count("repair-small") == kits - 1;
            require(repaired && player.getHealth() > 2f, "Combat repair did not restore hull");
        }
        if (enemy.isAlive()) {
            if (repaired) {
                aimAt(enemy);
                if (frame % 95 == 0) onAction("Shoot", true, STEP);
                landedShot |= combat.hitConfirmed();
            }
        } else if (wonAt == 0) {
            wonAt = frame;
            require(repaired && landedShot && player.stats().reload() < 0.8f, "Duel did not exercise repair, hits and loader");
            var restored = new InventoryStore(save).load(items.registry());
            require(restored.warning().isEmpty() && restored.loadout().inventory().count("scrap") == 3
                    && "loader".equals(restored.loadout().equipment(ItemDefinition.Slot.LOADER)), "Victory items did not reload");
        } else if (frame == wonAt + 8) {
            capture("combat-victory");
        } else if (frame == wonAt + 14) {
            onAction("Back", true, STEP);
            require(loot.count() == 0, "Victory return left loot in the scene");
            System.out.println("FULL DUEL PASS: collected supply and salvage, equipped loader, repaired AI damage, won with cannon, restored save");
            stop();
        }
        require(frame < 1200, "Scripted duel timed out");
    }

    private void aimAt(Tank3D enemy) {
        Vector3f desired = enemy.getPosition().add(0, 0.48f, 0).subtractLocal(cam.getLocation()).normalizeLocal();
        TurretAim turret = field("turret", TurretAim.class);
        float yawDelta = TurretAim.normalize(TurretAim.bearing(desired) - turret.yaw());
        float pitchDelta = FastMath.asin(desired.y) - turret.pitch();
        int dx = Math.round(-yawDelta * FastMath.RAD_TO_DEG / 0.18f * 0.38f);
        int dy = Math.round(pitchDelta * FastMath.RAD_TO_DEG / 0.18f * 0.38f);
        onMouseMotionEvent(new MouseMotionEvent(0, 0, dx, dy, 0, 0));
    }

    private void startArena(int index, boolean duel) {
        if (arena == 0) require(menu.handleClick(new Vector2f(640, 350)), "Could not open map select");
        require(menu.handleClick(new Vector2f(490 + (index % 2) * 295, 430 - (index / 2) * 62)), "Could not select arena");
        require(menu.handleClick(new Vector2f(duel ? 470 : 810, 360)), "Could not select tank count");
        require(map().definition().id().equals(MAPS[index]), "Wrong arena loaded");
    }

    private int stackCount(String id) {
        var bag = items.loadout().inventory();
        int stacks = 0;
        for (int i = 0; i < bag.capacity(); i++) if (bag.get(i) != null && id.equals(bag.get(i).id())) stacks++;
        return stacks;
    }

    private void choose(String id) {
        var bag = items.loadout().inventory();
        for (int i = 0; i < 24; i++) {
            if (bag.get(i) != null && id.equals(bag.get(i).id())) {
                clickInventory(62 + i % 6 * 91, 489 - i / 6 * 63);
                return;
            }
        }
        throw new IllegalStateException("Inventory item absent: " + id);
    }

    private void clickInventory(float x, float y) {
        float scale = Math.min(cam.getWidth() / 1120f, cam.getHeight() / 650f);
        require(view.click(x * scale + (cam.getWidth() - 1120 * scale) / 2,
                y * scale + (cam.getHeight() - 650 * scale) / 2, false), "Inventory hit test failed");
    }

    private MapManager.ActiveMap map() { return field("activeMap", MapManager.ActiveMap.class); }
    private Tank3D player() { return combat.getLocalPlayerTank(); }

    private void capture(String label) {
        screenshot.setFileName(label);
        screenshot.takeScreenshot();
    }

    private <T> T field(String key, Class<T> type) {
        try {
            var field = Main3DApp.class.getDeclaredField(key);
            field.setAccessible(true);
            return type.cast(field.get(this));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void require(boolean valid, String detail) {
        if (!valid) throw new IllegalStateException((arena < MAPS.length ? MAPS[arena] : "full duel")
                + " frame " + frame + ": " + detail);
    }
}
