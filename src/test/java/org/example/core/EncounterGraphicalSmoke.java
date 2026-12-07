package org.example.core;

import com.jme3.app.state.ScreenshotAppState;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.system.AppSettings;
import org.example.ai.navigation.NavigationGrid;
import org.example.arsenal.GarageLoadouts;
import org.example.entities.Tank3D;
import org.example.game.EncounterRun;
import org.example.game.LootManager;
import org.example.game.TankCombatManager;
import org.example.gunner.AimResolver;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.ui.MenuManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class EncounterGraphicalSmoke extends Main3DApp {
    private static final float STEP = 1f / 30;
    private static final String[] NAMES = {"Survival", "Iron Behemoth", "Frost Sentinel", "Cyber Overlord"};
    private static final String[] IDS = {"", "iron-behemoth", "frost-sentinel", "cyber-overlord"};
    private static final String[] REWARDS = {"repair-large", "armor-reinforced", "shield-module", "advanced-scanner"};
    private static final Path OUTPUT = Path.of("target", "phase6-screenshots");
    private static Path save;

    private final AimResolver rays = new AimResolver();
    private TankCombatManager combat;
    private InventoryService items;
    private MenuManager menu;
    private LootManager loot;
    private ScreenshotAppState screen;
    private int scenario = Integer.getInteger("cybercastle.smoke.encounter", 0);
    private int frame;
    private int wonAt;
    private int shots;
    private int highestPhase;
    private int recovered;
    private int lastScreenshotWave;
    private int waveCaptureFrame;
    private int phaseCaptureFrame;
    private int beforeReward;
    private int burstAt;
    private Tank3D pursue;
    private List<Vector3f> course = List.of();
    private int leg;
    private Vector3f mark;
    private Vector3f check = new Vector3f();
    private int stuckFrames;
    private boolean debugOn;
    private boolean capturedWarning;
    private int warningCaptureFrame;
    private boolean capturedSquad;
    private boolean capturedElite;
    private boolean capturedArchetypes;
    private int eliteCaptureFrame;
    private final boolean stageElite = Boolean.getBoolean("cybercastle.smoke.elite");

    public static void main(String[] args) {
        try {
            Files.createDirectories(OUTPUT);
            save = Files.createTempDirectory(OUTPUT, "profile-").resolve("inventory.json").toAbsolutePath();
            Files.writeString(save, """
                    {"version":1,"capacity":24,"slots":[{"id":"standard","quantity":36},{"id":"ap","quantity":18},
                    {"id":"ap","quantity":18},{"id":"repair-small","quantity":8},{"id":"repair-large","quantity":5},
                    {"id":"armor-reinforced","quantity":1},{"id":"shield-module","quantity":1},{"id":"loader","quantity":1},
                    {"id":"cannon","quantity":1}],
                    "equipment":{},"hotbar":["repair-large","repair-small","standard","he","ap"],"ammo":"ap"}
                    """);
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        System.setProperty("cybercastle.inventory.path", save.toString());
        System.setProperty("cybercastle.dev", "true");
        System.setProperty("cybercastle.ai.seed", System.getProperty("cybercastle.ai.seed", "46021"));
        EncounterGraphicalSmoke app = new EncounterGraphicalSmoke();
        AppSettings config = new AppSettings(true);
        config.setTitle("Cyber Castle encounter verification");
        config.setResolution(1280, 720);
        config.setSamples(4);
        config.setVSync(false);
        config.setFrameRate(-1);
        app.setSettings(config);
        app.setShowSettings(false);
        app.setPauseOnLostFocus(false);
        app.start();
    }

    @Override public void simpleInitApp() {
        super.simpleInitApp();
        combat = field("combatManager", TankCombatManager.class);
        items = field("inventory", InventoryService.class);
        menu = field("menuManager", MenuManager.class);
        loot = field("loot", LootManager.class);
        var garage = field("loadouts", GarageLoadouts.class);
        var titan = garage.tanks().stream().filter(tank -> tank.id().equals("titan")).findFirst().orElseThrow();
        require(garage.selectTank(titan), "Could not select Titan from owned chassis");
        require(garage.equip(org.example.items.ItemDefinition.Slot.ARMOR, "armor-reinforced"), "Could not equip armor");
        require(garage.equip(org.example.items.ItemDefinition.Slot.LOADER, "loader"), "Could not equip loader");
        require(garage.equip(org.example.items.ItemDefinition.Slot.SHIELD, "shield-module"), "Could not equip shield");
        require(garage.equip(org.example.items.ItemDefinition.Slot.CANNON, "cannon"), "Could not equip cannon");
        String difficulty = stageElite ? "nightmare" : Boolean.getBoolean("cybercastle.smoke.easy") ? "easy" : "normal";
        require(items.difficulty(difficulty), "Could not select " + difficulty);
        screen = new ScreenshotAppState(OUTPUT.toAbsolutePath() + "/");
        screen.setIsNumbered(false);
        getStateManager().attach(screen);
    }

    @Override public void handleError(String message, Throwable cause) {
        System.err.println(message);
        if (cause != null) cause.printStackTrace(System.err);
        System.exit(1);
    }

    @Override public void simpleUpdate(float actualTpf) {
        super.simpleUpdate(STEP);
        frame++;
        if (capturedElite && frame == eliteCaptureFrame) capture("elite-encounter");
        if (stageElite && capturedElite && frame >= eliteCaptureFrame + 2) {
            System.out.println("ELITE SMOKE PASS Nightmare Survival");
            stop();
            return;
        }
        if (frame == 4) {
            if (scenario > 0 && System.getProperty("cybercastle.smoke.encounter") == null) onAction("Back", true, STEP);
            if (scenario == 0) {
                click(553, 402);
                click(775, 435);
            } else {
                click(720, 402);
                click(640, 425 - (scenario - 1) * 60);
            }
            require(combat.encounter() != null, "Menu did not start encounter");
            check.set(combat.getLocalPlayerTank().getPosition());
            return;
        }
        if (frame < 7) return;
        var encounter = combat.encounter();
        if (encounter == null) return;
        Tank3D player = combat.getLocalPlayerTank();
        require(player.isAlive(), "Player defeated after " + shots + " shots, phase " + highestPhase);
        if (encounter.completed()) {
            finish(player);
            return;
        }
        if (scenario == 0 && encounter.waves() > lastScreenshotWave) {
            lastScreenshotWave = encounter.waves();
            waveCaptureFrame = frame + 7;
        }
        if (scenario == 0 && frame == waveCaptureFrame) capture("survival-wave-" + lastScreenshotWave);
        if (scenario == 0 && frame == 105) {
            onAction("DevNavigation", true, STEP);
            debugOn = true;
        }
        if (scenario == 0 && frame == 134) capture("navigation-debug");
        if (scenario == 0 && frame == 160 && debugOn) {
            onAction("DevNavigation", true, STEP);
            debugOn = false;
        }
        if (scenario == 0 && !capturedArchetypes && encounter.waves() == 2 && frame == waveCaptureFrame + 10) {
            onAction("DevNavigation", true, STEP);
        }
        if (scenario == 0 && !capturedArchetypes && encounter.waves() == 2 && frame == waveCaptureFrame + 20) {
            capture("multiple-archetypes");
            capturedArchetypes = true;
        }
        if (scenario == 0 && encounter.waves() == 2 && frame == waveCaptureFrame + 21) {
            onAction("DevNavigation", true, STEP);
        }
        if (scenario > 0 && combat.director().boss() != null) {
            int phase = combat.director().boss().phase() + 1;
            if (phase > highestPhase) {
                highestPhase = phase;
                phaseCaptureFrame = frame + 7;
            }
            if (frame == phaseCaptureFrame) capture(IDS[scenario] + "-phase-" + phase);
            if (!capturedWarning && combat.director().boss().windingUp()) {
                capturedWarning = true;
                warningCaptureFrame = frame + 5;
                burstAt = frame + 9;
            }
            if (frame == warningCaptureFrame && combat.director().boss().windingUp()) capture(IDS[scenario] + "-telegraph");
        }
        if (player.getHealth() < 3.8f) onAction("Hotbar1", true, STEP);
        if (player.getHealth() < 2.6f) onAction("Hotbar2", true, STEP);
        if (player.getHealth() < 3.8f && combat.remainingEnemies() > 0) onAction("Ability", true, STEP);

        var target = combat.director().bossTank();
        if (target == null && stageElite) {
            target = combat.director().debugAgents().stream()
                    .filter(org.example.ai.EnemyAgent::elite).map(org.example.ai.EnemyAgent::tank).filter(Tank3D::isAlive)
                    .min(java.util.Comparator.comparingDouble(tank -> tank.getPosition().distanceSquared(player.getPosition())))
                    .orElse(null);
        }
        if (target == null) target = nearest(player);
        if (target != null) fight(player, target);
        else drive(null, false);
        require(frame < 10000, "Encounter timed out after " + shots + " shots, path requests " + combat.aiMetrics()
                + " player " + player.getPosition() + " target " + (target == null ? null : target.getPosition()));
    }

    private Tank3D nearest(Tank3D player) {
        Tank3D nearest = null;
        float range = Float.POSITIVE_INFINITY;
        for (Tank3D tank : combat.getAllTanks()) {
            if (tank == player || !tank.isAlive()) continue;
            float distance = tank.getPosition().distanceSquared(player.getPosition());
            if (range > distance) { nearest = tank; range = distance; }
        }
        return nearest;
    }

    private void fight(Tank3D player, Tank3D target) {
        Vector3f aim = target.getPosition().add(0, 0.48f, 0);
        Vector3f offset = aim.subtract(cam.getLocation());
        float distance = offset.length();
        Vector3f unit = offset.divideLocal(distance);
        var world = combatMap().ballistics();
        boolean visible = rays.distance(world, cam.getLocation(), unit, distance - 0.45f) >= distance - 0.45f;
        boolean pointed = aimAt(aim);
        if (scenario == 0 && visible && pointed && distance < 36) {
            var agents = combat.director().debugAgents();
            var agent = agents.stream().filter(enemy -> enemy.tank() == target).findFirst().orElseThrow();
            var sight = field("sight", AimResolver.Solution.class);
            if (agent.elite() && !capturedElite && sight != null && sight.contact() == target) {
                capturedElite = true;
                eliteCaptureFrame = frame + 5;
            } else if (agents.size() > 1 && !capturedSquad) {
                capturedSquad = true;
                capture("squad-encounter");
            }
        }
        boolean observingWarning = scenario > 0 && Boolean.getBoolean("cybercastle.smoke.telegraphs")
                && !capturedWarning && frame < 360;
        if (visible && distance < 38 && pointed && frame > burstAt && !observingWarning && !stageElite
                && combat.weapons().readiness() == org.example.arsenal.WeaponRuntime.Readiness.READY
                && !rays.blockedBarrel(world, player.getCannonPivot(), player.getMuzzlePosition())) {
            shots++;
            onAction("Shoot", true, STEP);
            burstAt = frame + 7;
        }
        if ((!visible || distance > 29) && frame % 12 == 0 || target != pursue) {
            pursue = target;
            var grid = combat.director().navigation().grid(false);
            Vector3f next = target.getPosition();
            if (mark == null || mark.distanceSquared(next) > 3.5f || leg >= course.size() || frame % 48 == 0) {
                course = grid.path(player.getPosition(), next, 2000);
                mark = next.clone();
                leg = 0;
            }
        }
        while (leg < course.size() && player.getPosition().distanceSquared(course.get(leg)) < (scenario == 3 ? 0.26f : 1.50f)) leg++;
        boolean moving = !visible || distance > 26;
        if (moving && frame % 16 == 0) {
            if (check.distanceSquared(player.getPosition()) < 0.32f) stuckFrames += 16;
            else stuckFrames = 0;
            check.set(player.getPosition());
        }
        if (stuckFrames > 48 && moving && leg < course.size()) {
            recovered++;
            stuckFrames = 0;
            burstAt = frame + 12;
        }
        if (moving && frame < burstAt && recovered > 0 && !visible) {
            onAction("Backward", true, STEP);
            onAction("Forward", false, STEP);
        } else {
            onAction("Backward", false, STEP);
            drive(moving ? leg < course.size() ? course.get(leg) : target.getPosition() : null, false);
        }
    }

    private void finish(Tank3D player) {
        if (wonAt == 0) {
            wonAt = frame;
            beforeReward = items.loadout().inventory().count(REWARDS[scenario]);
            require(shots > 0, "Win did not use live combat");
            drive(null, false);
            var recoveredSave = new InventoryStore(save).load(items.registry()).loadout();
            require(scenario == 0 ? recoveredSave.encounters().bestSurvival() >= 3
                    : recoveredSave.encounters().defeatedBosses().contains(IDS[scenario]), "Victory record absent");
        }
        if (frame == wonAt + 5) capture(scenario == 0 ? "survival-victory" : IDS[scenario] + "-victory");
        // Pick up the legitimate world reward through the same crosshair and E input as normal supplies.
        Vector3f reward = null;
        for (var marker : loot.markers()) {
            if (!marker.name().equals("Supply crate")) continue;
            Vector3f position = new Vector3f(marker.x(),
                    combatMap().terrain() == null ? 0 : combatMap().terrain().heightAt(marker.x(), marker.z()), marker.z());
            if (reward == null || position.distanceSquared(player.getPosition()) < reward.distanceSquared(player.getPosition())) reward = position;
        }
        if (reward != null) {
            aimAt(reward.add(0, 0.44f, 0));
            drive(reward, true);
            if (frame > wonAt + 5 && frame % 6 == 0) onAction("Pickup", true, STEP);
        } else {
            drive(null, false);
            var prompt = loot.prompt();
            if (prompt != null && prompt.item().id().equals(REWARDS[scenario])) onAction("Pickup", true, STEP);
        }
        if (items.loadout().inventory().count(REWARDS[scenario]) > beforeReward) {
            if (frame % 3 == 0) {
                capture(scenario == 0 ? "survival-reward" : IDS[scenario] + "-reward");
                return;
            }
            if (frame > wonAt + 15) {
                int recorded = highestPhase;
                var previousDirector = combat.director();
                onAction("Back", true, STEP);
                require(loot.count() == 0 && combat.getAllTanks().isEmpty() && combat.aiMetrics() == null, "Encounter leaked AI or loot");
                require(previousDirector.debugAgents().isEmpty() && previousDirector.metrics().pending() == 0,
                        "Retained director still contains agents or path requests");
                System.out.printf("ENCOUNTER VICTORY %s | shots %d | highest phase %d | reward %s%n",
                        NAMES[scenario], shots, recorded, REWARDS[scenario]);
                scenario++;
                frame = wonAt = shots = highestPhase = lastScreenshotWave = recovered = stuckFrames = burstAt = 0;
                waveCaptureFrame = phaseCaptureFrame = 0;
                capturedWarning = false;
                warningCaptureFrame = 0;
                pursue = null;
                course = List.of();
                mark = null;
                if (scenario == NAMES.length || System.getProperty("cybercastle.smoke.encounter") != null) stop();
                return;
            }
        }
        require(frame < wonAt + 630, "Could not collect victory reward " + REWARDS[scenario] + " at " + reward);
    }

    private boolean aimAt(Vector3f target) {
        Vector3f direction = target.subtract(cam.getLocation()).normalizeLocal();
        TurretAim turret = field("turret", TurretAim.class);
        float yawDelta = TurretAim.normalize(TurretAim.bearing(direction) - turret.yaw());
        float pitchDelta = FastMath.asin(direction.y) - turret.pitch();
        int dx = Math.round(-yawDelta * FastMath.RAD_TO_DEG / 0.18f * 0.31f);
        int dy = Math.round(pitchDelta * FastMath.RAD_TO_DEG / 0.18f * 0.31f);
        onMouseMotionEvent(new MouseMotionEvent(0, 0, dx, dy, 0, 0));
        return Math.abs(yawDelta) < 0.044f && Math.abs(pitchDelta) < 0.055f;
    }

    private void drive(Vector3f toward, boolean close) {
        Tank3D player = combat.getLocalPlayerTank();
        Vector3f desired = toward == null ? Vector3f.ZERO : toward.subtract(player.getPosition()).setY(0);
        float error = desired.lengthSquared() < 0.01f ? 0
                : TurretAim.normalize(TurretAim.bearing(desired) - player.getHullYaw());
        onAction("Left", error > 0.12f, STEP);
        onAction("Right", error < -0.12f, STEP);
        onAction("Forward", desired.lengthSquared() > (close ? 2.5f : 0.75f) && Math.abs(error) < 0.40f, STEP);
    }

    private org.example.map.MapManager.ActiveMap combatMap() { return field("activeMap", org.example.map.MapManager.ActiveMap.class); }

    private void click(float x, float y) {
        require(menu.handleClick(new Vector2f(x, y)), "Menu hit-test failed at " + x + ", " + y);
    }

    private void capture(String label) {
        screen.setFileName(label);
        screen.takeScreenshot();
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
        if (!valid) throw new IllegalStateException(NAMES[scenario] + " frame " + frame + ": " + detail);
    }
}
