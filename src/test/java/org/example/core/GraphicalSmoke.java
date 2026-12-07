package org.example.core;

import com.jme3.app.state.ScreenshotAppState;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import com.jme3.system.AppSettings;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.gunner.AimResolver;
import org.example.gunner.TurretAim;
import org.example.map.MapDefinition;
import org.example.map.MapManager;
import org.example.map.MapProjection;
import org.example.map.WaypointManager;
import org.example.ui.BattleMaps;
import org.example.ui.MenuManager;

import java.nio.file.Files;
import java.nio.file.Path;

public final class GraphicalSmoke extends Main3DApp {

    private static final String[] MAPS = {"cyber-castle", "desert-outpost", "abandoned-city",
            "forest-valley", "frozen-fortress", "industrial-complex"};
    private final AimResolver rays = new AimResolver();
    private int frame;
    private int arena;
    private MenuManager menu;
    private TankCombatManager combat;
    private ScreenshotAppState screenshot;
    private Vector3f spawn;
    private Vector3f paused;
    private Vector3f pausedDirection;
    private float fovBefore;

    public static void main(String[] args) {
        try {
            Files.createDirectories(Path.of("target", "phase3-screenshots"));
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        System.setProperty("cybercastle.inventory.memory", "true");
        GraphicalSmoke game = new GraphicalSmoke();
        AppSettings config = new AppSettings(true);
        config.setTitle("Cyber Castle Phase 3 smoke");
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
        menu = field("menuManager", MenuManager.class);
        combat = field("combatManager", TankCombatManager.class);
        screenshot = new ScreenshotAppState(System.getProperty("user.dir") + "/target/phase3-screenshots/");
        screenshot.setIsNumbered(false);
        getStateManager().attach(screenshot);
    }

    @Override public void simpleUpdate(float tpf) {
        super.simpleUpdate(tpf);
        switch (frame++) {
            case 4 -> startScenario(tpf);
            case 5 -> {
                verifyMuzzleAndCover();
                onAction("Forward", true, tpf);
            }
            case 23 -> {
                require(spawn.distance(combat.getLocalPlayerTank().getPosition()) > 0.1f, "Tank did not move");
                capture("normal-minimap");
                fovBefore = cam.getFrustumTop() / cam.getFrustumNear();
                onMouseMotionEvent(new MouseMotionEvent(0, 0, -160, 45, 0, 0));
            }
            case 54 -> {
                Tank3D tank = combat.getLocalPlayerTank();
                require(tank.getForwardVector().dot(cam.getDirection()) < 0.94f, "Turret did not aim independently");
                require(cam.getDirection().y > 0.09f && tank.getMuzzlePosition().y > tank.getCannonPivot().y,
                        "Camera and barrel failed to elevate");
                require(cam.getLocation().y > tank.getPosition().y + 0.5f, "Camera lost terrain-relative position");
                onAction("Optical", true, tpf);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, 0, 1, 1));
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, 0, 2, 1));
            }
            case 75 -> {
                require(cam.getFrustumTop() / cam.getFrustumNear() < fovBefore * 0.48f, "Zoom did not change optics");
                capture("optics-4x");
            }
            case 77 -> {
                paused = combat.getLocalPlayerTank().getPosition().clone();
                pausedDirection = cam.getDirection().clone();
                onAction("Tactical", true, tpf);
                onAction("Shoot", true, tpf);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 300, 200, 0, 0));
            }
            case 83 -> {
                require(paused.equals(combat.getLocalPlayerTank().getPosition()), "Movement continued in tactical map");
                require(pausedDirection.equals(cam.getDirection()), "Camera moved in tactical map");
                require(combat.reloadProgress() == 1f, "Tactical fire reached game simulation");
                markSpawn();
            }
            case 84 -> capture("tactical-waypoint");
            case 86 -> {
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, 0, 1, 1));
                onAction("PanEast", true, tpf);
            }
            case 95 -> {
                onAction("PanEast", false, tpf);
                onAction("Optical", true, tpf);
                require(field("waypoints", WaypointManager.class).position() == null, "Waypoint was not removed");
                onAction("Back", true, tpf);
            }
            case 100 -> {
                require(paused.equals(combat.getLocalPlayerTank().getPosition()), "Old drive input resumed");
                onAction("Backward", true, tpf);
            }
            case 118 -> {
                require(paused.distance(combat.getLocalPlayerTank().getPosition()) > 0.1f, "New drive input was ignored");
                markAgain(tpf);
            }
            case 132 -> capture("waypoint-hud");
            case 140 -> {
                onAction("Back", true, tpf);
                require(combat.getAllTanks().isEmpty(), "Battle combatants remained");
                require(guiNode.getChild("Minimap") == null && guiNode.getChild("Tactical map") == null,
                        "Map GUI remained on return");
                require(field("waypoints", WaypointManager.class).position() == null, "Waypoint leaked across battles");
                System.out.println("SMOKE PASS " + MAPS[arena]);
                arena++;
                frame = 0;
                if (arena == MAPS.length) {
                    System.out.println("All six Phase 3 graphical scenarios passed");
                    stop();
                }
            }
        }
    }

    private void startScenario(float tpf) {
        if (arena == 0) click(640, 350);
        click(490 + (arena % 2) * 295, 430 - (arena / 2) * 62);
        click(810, 360);
        require(map().definition().id().equals(MAPS[arena]), "Wrong arena");
        require(guiNode.getChildren().stream().filter(child -> "Gunner HUD".equals(child.getName())).count() == 1,
                "Duplicate gunner HUD");
        require(guiNode.getChildren().stream().filter(child -> "Minimap".equals(child.getName())).count() == 1,
                "Duplicate minimap");
        spawn = combat.getLocalPlayerTank().getPosition().clone();
        var director = combat.director();
        require(director.debugAgents().size() == 3 && combat.pendingWaveEnemies() == 0,
                "Four-tank Battle did not spawn all opponents");
        for (var enemy : director.debugAgents()) {
            var grid = director.navigation().grid(enemy.tank().definition().chassis()
                    == org.example.arsenal.TankDefinition.Chassis.TITAN);
            int playerCell = grid.cellNear(spawn, 4, 0, false);
            int enemyCell = grid.cellNear(enemy.tank().getPosition(), 2, 0, true);
            require(enemyCell >= 0 && grid.component(enemyCell) == grid.component(playerCell),
                    "Enemy spawned off the player's drivable region");
        }
        BattleMaps battleMaps = field("battleMaps", BattleMaps.class);
        battleMaps.setMarkers(java.util.List.of(new MapDefinition.Marker(MapDefinition.MarkerKind.LOOT,
                "Smoke marker", spawn.x, spawn.z)));
        require(((Node) guiNode.getChild("Minimap")).getChild("LOOT Smoke marker") != null,
                "Runtime marker was not added");
        battleMaps.setMarkers(java.util.List.of());
        require(((Node) guiNode.getChild("Minimap")).getChild("LOOT Smoke marker") == null,
                "Runtime marker was not removed");
        onAction("Shoot", true, tpf);
    }

    private void verifyMuzzleAndCover() {
        Tank3D tank = combat.getLocalPlayerTank();
        var effects = (Node) rootNode.getChild("Combatants and effects");
        var bullet = effects.getChild("Bullet");
        require(bullet != null && bullet.getLocalTranslation().distance(tank.getMuzzlePosition()) < 0.001f,
                "Shot was missing or did not originate from the muzzle");
        Vector3f pivot = tank.getCannonPivot();
        Vector3f muzzle = tank.getMuzzlePosition();
        Node cover = new Node("Smoke barrel cover");
        Geometry wall = new Geometry("Low wall", new Box(0.13f, 0.12f, 0.13f));
        wall.setLocalTranslation(pivot.interpolateLocal(muzzle, 0.65f));
        cover.attachChild(wall);
        cover.updateGeometricState();
        require(rays.blockedBarrel(cover, tank.getCannonPivot(), muzzle), "Barrel cover was missed");
        require(!Float.isFinite(rays.distance(cover, cam.getLocation(), cam.getDirection(), 30)),
                "Artificial low wall obscured camera sight");
        Node mini = (Node) guiNode.getChild("Minimap");
        Vector3f marker = mini.getChild("Player hull").getLocalTranslation();
        float half = Math.clamp(Math.min(cam.getWidth(), cam.getHeight()) * 0.28f, 96, 235) / 2f;
        require(new Vector2f(marker.x, marker.y).distance(new Vector2f(half, half)) < 0.001f,
                "Player minimap marker is off center");
    }

    private void markSpawn() {
        float side = cam.getHeight() - 155f;
        float centerX = cam.getWidth() / 2f;
        float centerY = cam.getHeight() / 2f - 4f;
        MapProjection.Bounds bounds = MapProjection.bounds(map().definition());
        MapProjection projection = new MapProjection(bounds.centerX(), bounds.centerZ(), side * 0.96f / bounds.size(), 0, side);
        Vector2f screen = projection.project(spawn.x, spawn.z, new Vector2f());
        BattleMaps maps = field("battleMaps", BattleMaps.class);
        require(maps.mark(centerX - side / 2f + screen.x, centerY - side / 2f + screen.y),
                "Valid map click did not place a waypoint");
        Vector3f placed = field("waypoints", WaypointManager.class).position();
        require(placed.distance(spawn) < 0.001f, "Map click converted to the wrong world coordinates");
        maps.updateWaypointStatus(combat.getLocalPlayerTank().getPosition());
    }

    private void markAgain(float tpf) {
        // The tactical camera retains its pan and zoom. This second waypoint is placed through the shared validator.
        require(field("waypoints", WaypointManager.class).place(map(), spawn.x, spawn.z), "Waypoint state could not be reused");
        onAction("Backward", false, tpf);
    }

    private MapManager.ActiveMap map() { return field("activeMap", MapManager.ActiveMap.class); }

    private void capture(String label) {
        screenshot.setFileName(MAPS[arena] + "-" + label);
        screenshot.takeScreenshot();
    }

    private void click(float x, float y) {
        require(menu.handleClick(new Vector2f(x, y)), "Menu hit-test failed");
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

    private void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(MAPS[arena] + ": " + detail);
    }
}
