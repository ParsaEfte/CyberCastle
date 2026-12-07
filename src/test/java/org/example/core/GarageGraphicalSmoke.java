package org.example.core;

import com.jme3.app.state.ScreenshotAppState;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.system.AppSettings;
import org.example.arsenal.GarageLoadouts;
import org.example.arsenal.WeaponDefinition;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.map.MapManager;
import org.example.ui.MenuManager;
import org.example.ui.TankGarage;

import java.nio.file.Files;
import java.nio.file.Path;

public final class GarageGraphicalSmoke extends Main3DApp {
    private static final float STEP = 1f / 30;
    private static final Path OUTPUT = Path.of("target", "phase5-screenshots");
    private static final String[] CHASSIS = {"scout", "assault", "titan", "artillery", "phantom", "assault"};
    private static final int[] TANK_BUTTONS = {0, 1, 2, 3, 4, 1};
    private static Path save;

    private int scenario;
    private int frame;
    private int wonFrame;
    private int fired;
    private int lastFire;
    private float oldZoom;
    private float oldYaw;
    private float frozenAbility;
    private float normalFov;
    private Vector3f start;
    private TankCombatManager combat;
    private MenuManager menu;
    private GarageLoadouts setups;
    private TankGarage garage;
    private InventoryService items;
    private ScreenshotAppState screenshot;

    public static void main(String[] args) {
        try {
            Files.createDirectories(OUTPUT);
            save = Files.createTempDirectory(OUTPUT, "profile-").resolve("inventory.json").toAbsolutePath();
            Files.writeString(save, """
                    {"version":1,"capacity":24,"slots":[{"id":"standard","quantity":30},
                    {"id":"ap","quantity":12},{"id":"he","quantity":8},{"id":"repair-small","quantity":4},
                    {"id":"loader","quantity":1},{"id":"armor-plate","quantity":1}],
                    "equipment":{},"hotbar":["repair-small","","standard","he","ap"],"ammo":"standard"}
                    """);
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        System.setProperty("cybercastle.inventory.path", save.toString());
        GarageGraphicalSmoke game = new GarageGraphicalSmoke();
        AppSettings config = new AppSettings(true);
        config.setTitle("Cyber Castle Phase 5 smoke");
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
        garage = field("garage", TankGarage.class);
        menu = field("menuManager", MenuManager.class);
        setups = field("loadouts", GarageLoadouts.class);
        items = field("inventory", InventoryService.class);
        require(items.loadout().inventory().count("standard") == 30, "v1 inventory did not load");
        screenshot = new ScreenshotAppState(OUTPUT.toAbsolutePath() + "/");
        screenshot.setIsNumbered(false);
        getStateManager().attach(screenshot);
    }

    @Override public void simpleUpdate(float actualTpf) {
        super.simpleUpdate(STEP);
        frame++;
        if (scenario < 6) smoke();
        else duel();
    }

    private void smoke() {
        switch (frame) {
            case 4 -> {
                if (scenario > 0) onAction("Back", true, STEP);
                openGarage(TANK_BUTTONS[scenario]);
            }
            case 8 -> {
                oldZoom = garage.zoomDistance();
                oldYaw = garage.rotation();
                pressGarage(510, 420, true);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 100, 0, 1, 1));
                pressGarage(510, 420, false);
            }
            case 17 -> {
                require(Math.abs(oldYaw - garage.rotation()) > 0.4f, "3D preview did not rotate");
                require(garage.zoomDistance() < oldZoom, "3D preview did not zoom");
                if (scenario == 0) capture("garage-tank-selection");
            }
            case 20 -> {
                if (scenario == 0) {
                    pressGarage(901, 408, true);
                    pressGarage(921, 249, true);
                }
            }
            case 23 -> { if (scenario == 0) capture("garage-equipment-comparison"); }
            case 25 -> {
                if (scenario == 0) {
                    pressGarage(913, 73, true);
                    pressGarage(710, 123, true);
                    pressGarage(910, 123, true);
                    pressGarage(1044, 123, true);
                }
            }
            case 33 -> { if (scenario == 0) capture("garage-customization"); }
            case 35 -> {
                if (scenario == 0) {
                    pressGarage(1040, 73, true);
                    require(setups.active().turret() == 0, "Saved preset did not restore cosmetic configuration");
                }
                if (scenario == 4) pressGarage(480, 123, true);
            }
            case 40 -> { if (scenario == 4) capture("garage-weapons"); }
            case 42 -> enterArena(scenario, false);
            case 44 -> {
                require(combat.getLocalPlayerTank().definition().id().equals(CHASSIS[scenario]), "Wrong class in battle");
                require(combat.getLocalPlayerTank().getMuzzlePosition().distance(combat.getLocalPlayerTank().getCannonPivot()) > 0.95f,
                        "Missing barrel-tip muzzle");
                normalFov = cam.getFrustumTop() / cam.getFrustumNear();
                start = combat.getLocalPlayerTank().getPosition().clone();
                onAction("Shoot", true, STEP);
            }
            case 45 -> {
                require(combat.reloadProgress() < 1f, "Primary did not fire");
                onAction("Forward", true, STEP);
                onAction("Ability", true, STEP);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, -135, 44, 0, 0));
            }
            case 49 -> {
                if (scenario == 4) {
                    var effects = (Node) rootNode.getChild("Combatants and effects");
                    require(effects.getChild("Projectile visuals") != null, "Plasma visual was not attached");
                    capture("plasma-projectile");
                }
            }
            case 57 -> {
                require(combat.getLocalPlayerTank().getPosition().distance(start) > 0.10f, "Hull movement failed");
                require(cam.getDirection().y > 0.08 && cam.getDirection().dot(combat.getLocalPlayerTank().getForwardVector()) < 0.96f,
                        "Independent gunner aim failed");
                require(abilityTime() > 0, "Ability unavailable");
                onAction("Forward", false, STEP);
                onAction("Optical", true, STEP);
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, 0, 2, 1));
                onMouseMotionEvent(new MouseMotionEvent(0, 0, 0, 0, 3, 1));
            }
            case 68 -> {
                require(cam.getFrustumTop() / cam.getFrustumNear() < normalFov * 0.5f, "Optics did not narrow");
                capture("combat-" + CHASSIS[scenario] + (scenario == 5 ? "-industrial" : ""));
            }
            case 69 -> {
                onAction("Optical", false, STEP);
                onAction("WeaponSwitch", true, STEP);
                frozenAbility = abilityTime();
                onAction("Tactical", true, STEP);
            }
            case 77 -> {
                require(Math.abs(abilityTime() - frozenAbility) < 0.0001f, "Ability timer ran in tactical overlay");
                onAction("Tactical", true, STEP);
            }
            case 89 -> onAction("Shoot", true, STEP);
            case 91 -> require(combat.reloadProgress() < 1f, "Secondary did not fire");
            case 286 -> {
                require(abilityTime() == 0, "Ability did not expire");
                onAction("Back", true, STEP);
                require(combat.getAllTanks().isEmpty(), "Battle actors leaked");
                System.out.printf("GARAGE SMOKE PASS %s on %s%n", CHASSIS[scenario], scenario);
                scenario++;
                frame = 0;
            }
        }
    }

    private void duel() {
        if (frame == 4) {
            onAction("Back", true, STEP);
            openGarage(scenario == 6 ? 2 : 4);
        }
        if (frame == 11) enterArena(1, true);
        if (frame == 12) {
            Tank3D player = combat.getLocalPlayerTank();
            Tank3D enemy = combat.getAllTanks().get(1);
            // Stage a duel on clear terrain and let the normal cannon, health and AI paths resolve both tanks.
            Vector3f position = player.getPosition().add(0, 0, -10.6f);
            position.y = map().terrain().heightAt(position.x, position.z);
            enemy.getTankNode().setLocalTranslation(position);
            enemy.setInitialYaw(FastMath.PI);
            if (scenario == 7) onAction("WeaponSwitch", true, STEP);
            else onAction("Hotbar5", true, STEP);
        }
        if (frame == 19) onAction("Ability", true, STEP);
        if (frame < 22) return;
        Tank3D player = combat.getLocalPlayerTank();
        Tank3D enemy = combat.getAllTanks().get(1);
        require(player.isAlive(), "Player was destroyed before winning");
        if (scenario == 7 && fired == 1 && frame == lastFire + 2) {
            var effects = (Node) rootNode.getChild("Combatants and effects");
            require(effects.getChild("Laser beam") != null, "Laser visual was not rendered");
            capture("laser-beam");
        }
        if (enemy.isAlive()) {
            aimAt(enemy);
            if (frame > 31 && frame - lastFire >= 46) {
                lastFire = frame;
                int next = fired + 1;
                onAction("Shoot", true, STEP);
                fired = next;
            }
        } else if (wonFrame == 0) {
            wonFrame = frame;
            require(fired >= 2 && combat.hitConfirmed(), "Duel required normal cannon hits");
            var reloaded = new InventoryStore(save).load(items.registry());
            String chassis = scenario == 6 ? "titan" : "phantom";
            require(reloaded.loadout().garage().active().tank().equals(chassis), "Completed duel chassis did not reload");
            require(reloaded.warning().isBlank(), "Migration or persistence warning");
            System.out.printf("FULL DUEL PASS %s / %s / %d trigger pulls%n", chassis,
                    combat.weapons().current().name(), fired);
        } else if (frame == wonFrame + 2) {
            capture(scenario == 6 ? "titan-victory" : "phantom-victory");
        } else if (frame == wonFrame + 12) {
            onAction("Back", true, STEP);
            frame = fired = wonFrame = lastFire = 0;
            if (++scenario == 8) stop();
        }
        require(frame < 630, "Scripted duel timed out");
    }

    private void aimAt(Tank3D target) {
        Vector3f direction = target.getPosition().add(0, 0.48f, 0).subtractLocal(cam.getLocation()).normalizeLocal();
        TurretAim turret = field("turret", TurretAim.class);
        float yawDelta = TurretAim.normalize(TurretAim.bearing(direction) - turret.yaw());
        float pitchDelta = FastMath.asin(direction.y) - turret.pitch();
        int dx = Math.round(-yawDelta * FastMath.RAD_TO_DEG / 0.18f * 0.38f);
        int dy = Math.round(pitchDelta * FastMath.RAD_TO_DEG / 0.18f * 0.38f);
        onMouseMotionEvent(new MouseMotionEvent(0, 0, dx, dy, 0, 0));
    }

    private float abilityTime() {
        return items.effects().remaining(combat.getLocalPlayerTank().definition().ability().effect().type());
    }

    private void openGarage(int index) {
        require(menu.handleClick(new Vector2f(640, 275)), "Garage button unavailable");
        require(garage.opened() && rootNode.getChild("Garage hangar") != null && map().scene().getParent() == null,
                "Garage and battlefield were not isolated");
        pressGarage(111, 523 - index * 55, true);
    }

    private void enterArena(int index, boolean duel) {
        onAction("Back", true, STEP);
        require(!garage.opened() && rootNode.getChild("Garage hangar") == null && guiNode.getChild("Tank Garage UI") == null,
                "Garage leaked on close");
        require(menu.handleClick(new Vector2f(640, 350)), "Could not open map selection");
        require(menu.handleClick(new Vector2f(490 + (index % 2) * 295, 430 - (index / 2) * 62)),
                "Could not select arena");
        require(menu.handleClick(new Vector2f(duel ? 470 : 810, 360)), "Could not enter arena");
    }

    private void pressGarage(float x, float y, boolean pressed) {
        float s = Math.min(cam.getWidth() / 1200f, cam.getHeight() / 680f);
        garage.pointer(x * s + (cam.getWidth() - 1200 * s) / 2, y * s + (cam.getHeight() - 680 * s) / 2, pressed);
    }

    private MapManager.ActiveMap map() { return field("activeMap", MapManager.ActiveMap.class); }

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
        if (!valid) throw new IllegalStateException("Scenario " + scenario + " frame " + frame + ": " + detail);
    }
}
