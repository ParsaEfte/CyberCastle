package org.example.core;

import com.jme3.app.SimpleApplication;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.math.FastMath;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import com.jme3.math.Vector3f;
import com.jme3.system.AppSettings;
import org.example.audio.SoundManager;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.game.EncounterRun;
import org.example.ai.EnemyRegistry;
import org.example.ui.EncounterHud;
import org.example.ui.NavigationDebug;
import org.example.game.LootManager;
import org.example.arsenal.GarageLoadouts;
import org.example.arsenal.TankRegistry;
import org.example.arsenal.WeaponRegistry;
import org.example.items.ItemDefinition.EffectType;
import org.example.ui.TankGarage;
import org.example.items.Inventory;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.items.ItemRegistry;
import org.example.items.TankStats;
import org.example.ui.InventoryHud;
import org.example.ui.InventoryView;

import java.nio.file.Path;
import java.util.Random;
import org.example.gunner.AimResolver;
import org.example.gunner.BattleSettings;
import org.example.gunner.FirstPersonCamera;
import org.example.gunner.TurretAim;
import org.example.map.MapDefinition;
import org.example.map.MapManager;
import org.example.map.MapRegistry;
import org.example.map.RadarSystem;
import org.example.map.WaypointManager;
import org.example.ui.BattleMaps;
import org.example.ui.HUDTracker;
import org.example.ui.MenuManager;
import org.example.util.GameLogger;

public class Main3DApp extends SimpleApplication implements ActionListener, RawInputListener {

    public enum GameState {
        MENU,
        GARAGE,
        PLAYING
    }

    private GameState currentState = GameState.MENU;

    private MapManager mapManager;
    private GarageLoadouts loadouts;
    private TankGarage garage;
    private EnemyRegistry enemies;
    private EncounterHud encounterHud;
    private NavigationDebug navigationDebug;
    private MapManager.ActiveMap activeMap;
    private SoundManager soundManager;
    private MenuManager menuManager;
    private HUDTracker hudTracker;
    private TankCombatManager combatManager;
    private BattleMaps battleMaps;
    private BattleSettings battleSettings;
    private TurretAim turret;
    private FirstPersonCamera gunnerCamera;
    private final AimResolver aimResolver = new AimResolver();
    private AimResolver.Solution sight;
    private final RadarSystem radar = new RadarSystem();
    private final WaypointManager waypoints = new WaypointManager();
    private final BattleInput battleInput = new BattleInput();
    private float aimTimer;
    private int damageSequence;
    private enum Overlay { NONE, MAP, INVENTORY }
    private Overlay overlay = Overlay.NONE;
    private boolean rightDown;
    private boolean restoreOptics;
    private boolean discardMouseMotion;
    private boolean victoryHandled;
    private float victoryRetry;
    private boolean defeatHandled;
    private InventoryService inventory;
    private LootManager loot;
    private InventoryView inventoryView;
    private InventoryHud inventoryHud;
    private boolean developer;
    private String pickupKey;
    private long appliedInventoryRevision;
    private long appliedEffectRevision;
    private TankStats effectiveStats = TankStats.BASE;
    private static final String[] HOTBAR = {"Hotbar1", "Hotbar2", "Hotbar3", "Hotbar4", "Hotbar5"};
    private static final String[] DEV_BINDINGS = {"DevSpawn", "DevFill", "DevClear", "DevRoll", "DevStress", "DevNavigation"};

    private static final String[] BATTLE_BINDINGS = {
            "Back", "Forward", "Backward", "Left", "Right", "PanNorth", "PanSouth", "PanWest", "PanEast",
            "Shoot", "MouseClick", "ToggleMute", "Tactical", "Optical", "Recenter", "Inventory", "Pickup", "WeaponSwitch", "Ability"
    };

    public static void main(String[] args) {
        Main3DApp app = new Main3DApp();
        AppSettings settings = new AppSettings(true);
        settings.setTitle("Cyber Castle " + ReleaseInfo.VERSION);
        settings.setResolution(1280, 720);
        settings.setSamples(4);
        settings.setVSync(true);
        if (ReleaseVerification.startupRequested()) settings.setAudioRenderer(null);

        app.setSettings(settings);
        app.setShowSettings(false);
        app.start();
    }

    @Override
    public void simpleInitApp() {

        GameLogger.info("Engine", "Graphics & Audio subsystems loaded successfully.");

        flyCam.setEnabled(false);
        inputManager.setCursorVisible(true);
        battleSettings = BattleSettings.load();
        turret = new TurretAim(battleSettings);
        gunnerCamera = new FirstPersonCamera(battleSettings);
        FirstPersonCamera.applyFrustum(cam, battleSettings.fov());

        soundManager = new SoundManager(assetManager, rootNode, getAudioRenderer() != null);
        MapRegistry maps = new MapRegistry();
        mapManager = new MapManager(assetManager, rootNode, viewPort);
        activeMap = mapManager.activate(maps.definitions().getFirst());

        combatManager = new TankCombatManager(assetManager, rootNode, soundManager);
        hudTracker = new HUDTracker(assetManager, guiNode);
        battleMaps = new BattleMaps(assetManager, guiNode, battleSettings, waypoints);
        developer = Boolean.getBoolean("cybercastle.dev");
        pickupKey = System.getProperty("cybercastle.loot.key", "E").toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("E", "F", "G").contains(pickupKey)) pickupKey = "E";
        ItemRegistry registry = ItemRegistry.load();
        String saveOverride = System.getProperty("cybercastle.inventory.path");
        Path save = saveOverride != null ? Path.of(saveOverride) : developer || Boolean.getBoolean("cybercastle.inventory.memory")
                ? null : UserData.file("inventory.json");
        inventory = new InventoryService(registry, new InventoryStore(save));
        WeaponRegistry weapons = WeaponRegistry.load(registry);
        TankRegistry tanks = TankRegistry.load(weapons);
        loadouts = new GarageLoadouts(tanks, weapons, inventory);
        var mapIds = maps.definitions().stream().map(MapDefinition::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        enemies = EnemyRegistry.load(tanks, weapons, registry, mapIds);
        encounterHud = new EncounterHud(assetManager, guiNode);
        if (developer) navigationDebug = new NavigationDebug(assetManager, rootNode);
        garage = new TankGarage(assetManager, rootNode, guiNode, cam, viewPort, loadouts, inventory, this::closeGarage);
        loot = new LootManager(assetManager, rootNode, registry, new Random());
        combatManager.onEncounterReward((table, point) -> {
            boolean placed = loot.spawnReward(table, point);
            if (placed) inventory.notify("Encounter reward cache available", null);
            else inventory.notify("Move to clear ground to deploy the reward cache", null);
            return placed;
        });
        inventoryView = new InventoryView(assetManager, guiNode, inventory, this::dropSelected);
        inventoryHud = new InventoryHud(assetManager, guiNode);
        setDisplayFps(false);
        setDisplayStatView(false);

        setupKeyBindings();

        menuManager = new MenuManager(assetManager, guiNode, settings, soundManager,
                maps.definitions(), this::startGame, this::stop, this::openGarage, enemies,
                () -> inventory.loadout().encounters().difficulty(), inventory::difficulty);
        menuManager.showMainMenu();
        setMenuCameraView();
    }

    private void startGame(MapDefinition definition, int playerCount, EncounterRun.Selection selection) {
        activeMap = mapManager.activate(definition);
        var setup = loadouts.active();
        var chassis = loadouts.tank();
        int stress = developer ? Integer.getInteger("cybercastle.ai.stress", 0) : 0;
        combatManager.initCombatants(playerCount, activeMap, chassis, setup,
                loadouts.weapon(setup.primary()), loadouts.weapon(setup.secondary()), enemies, selection, stress);
        battleMaps.begin(activeMap, cam);
        radar.clear();
        battleInput.transition(false);
        currentState = GameState.PLAYING;
        inputManager.setCursorVisible(false);
        hudTracker.begin(definition.name());
        hudTracker.setVisible(true);

        Tank3D tank = combatManager.getLocalPlayerTank();
        turret.configure(chassis.base());
        turret.reset(tank.getHullYaw());
        inventory.begin();
        inventory.compatibleSlots(chassis.equipment());
        appliedInventoryRevision = appliedEffectRevision = -1;
        applyStats(tank);
        loot.begin(activeMap, tank);
        loot.refreshMarkers(tank);
        battleMaps.setMarkers(loot.markers());
        overlay = Overlay.NONE;
        restoreOptics = rightDown = discardMouseMotion = victoryHandled = defeatHandled = false;
        victoryRetry = 0;
        inventoryHud.visible(true);
        encounterHud.visible(true);
        tank.setGunAim(turret.yaw(), turret.pitch());
        tank.setBarrelVisible(battleSettings.showBarrel());
        gunnerCamera.reset();
        gunnerCamera.update(0, cam, tank, turret, activeMap);
        sight = null;
        aimTimer = 0;
        damageSequence = 0;
    }

    private void openGarage() {
        currentState = GameState.GARAGE;
        menuManager.clearMenu();
        mapManager.clear();
        radar.clear();
        FirstPersonCamera.applyFrustum(cam, 49f);
        garage.enter();
    }

    private void closeGarage() {
        garage.leave();
        activeMap = mapManager.activate(activeMap.definition());
        currentState = GameState.MENU;
        menuManager.showMainMenu();
        setMenuCameraView();
    }

    private void setMenuCameraView() {
        hudTracker.setVisible(false);
        FirstPersonCamera.applyFrustum(cam, battleSettings.fov());
        cam.setLocation(new Vector3f(0, 18f, 22f));
        cam.lookAt(Vector3f.ZERO, Vector3f.UNIT_Y);
    }

    private void returnToMenu() {
        currentState = GameState.MENU;
        battleInput.transition(false);
        inventory.survivalProgress(combatManager.encounter().cleared());
        inventory.end(combatManager.getLocalPlayerTank().vitals());
        encounterHud.visible(false);
        if (navigationDebug != null) navigationDebug.clear();
        inventoryView.hide();
        inventoryHud.visible(false);
        loot.clear();
        combatManager.clearBattle();
        battleMaps.clear();
        overlay = Overlay.NONE;
        radar.clear();
        inputManager.setCursorVisible(true);
        setMenuCameraView();
        menuManager.showBattlefieldSelection();
    }

    private void setupKeyBindings() {
        inputManager.deleteMapping(INPUT_MAPPING_EXIT);
        inputManager.addMapping("Back", new KeyTrigger(KeyInput.KEY_ESCAPE));
        inputManager.addMapping("Forward", new KeyTrigger(KeyInput.KEY_W));
        inputManager.addMapping("Backward", new KeyTrigger(KeyInput.KEY_S));
        inputManager.addMapping("Left", new KeyTrigger(KeyInput.KEY_A));
        inputManager.addMapping("Right", new KeyTrigger(KeyInput.KEY_D));
        inputManager.addMapping("PanNorth", new KeyTrigger(KeyInput.KEY_UP));
        inputManager.addMapping("PanSouth", new KeyTrigger(KeyInput.KEY_DOWN));
        inputManager.addMapping("PanWest", new KeyTrigger(KeyInput.KEY_LEFT));
        inputManager.addMapping("PanEast", new KeyTrigger(KeyInput.KEY_RIGHT));
        inputManager.addMapping("Shoot", new KeyTrigger(KeyInput.KEY_SPACE));
        inputManager.addMapping("MouseClick", new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
        inputManager.addMapping("Optical", new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
        inputManager.addMapping("ToggleMute", new KeyTrigger(KeyInput.KEY_N));
        inputManager.addMapping("Tactical", new KeyTrigger(KeyInput.KEY_M));
        inputManager.addMapping("Recenter", new KeyTrigger(KeyInput.KEY_R));
        inputManager.addMapping("Inventory", new KeyTrigger(KeyInput.KEY_TAB));
        inputManager.addMapping("WeaponSwitch", new KeyTrigger(KeyInput.KEY_Q));
        inputManager.addMapping("Ability", new KeyTrigger("F".equals(pickupKey) ? KeyInput.KEY_C : KeyInput.KEY_F));
        int pickup = switch (pickupKey) {
            case "F" -> KeyInput.KEY_F;
            case "G" -> KeyInput.KEY_G;
            default -> KeyInput.KEY_E;
        };
        inputManager.addMapping("Pickup", new KeyTrigger(pickup));
        int[] numberKeys = {KeyInput.KEY_1, KeyInput.KEY_2, KeyInput.KEY_3, KeyInput.KEY_4, KeyInput.KEY_5};
        for (int i = 0; i < HOTBAR.length; i++) inputManager.addMapping(HOTBAR[i], new KeyTrigger(numberKeys[i]));
        inputManager.addListener(this, HOTBAR);
        if (developer) {
            int[] devKeys = {KeyInput.KEY_F6, KeyInput.KEY_F7, KeyInput.KEY_F8, KeyInput.KEY_F9, KeyInput.KEY_F10, KeyInput.KEY_F11};
            for (int i = 0; i < DEV_BINDINGS.length; i++) inputManager.addMapping(DEV_BINDINGS[i], new KeyTrigger(devKeys[i]));
            inputManager.addListener(this, DEV_BINDINGS);
        }
        inputManager.addListener(this, BATTLE_BINDINGS);
        inputManager.addRawInputListener(this);
    }

    @Override
    public void onAction(String name, boolean pressed, float tpf) {
        if (name.equals("ToggleMute") && pressed) {
            soundManager.toggleMute();
            return;
        }
        if (currentState == GameState.GARAGE) {
            if (pressed && name.equals("Back")) closeGarage();
            else if (name.equals("MouseClick")) {
                var point = inputManager.getCursorPosition();
                garage.pointer(point.x, point.y, pressed);
            }
            return;
        }
        if (currentState == GameState.MENU) {
            if (pressed && name.equals("Back")) menuManager.back();
            if (pressed && name.equals("MouseClick")) menuManager.handleClick(inputManager.getCursorPosition());
            return;
        }

        if (name.equals("Optical")) rightDown = pressed;
        if (pressed && name.equals("Tactical")) {
            showOverlay(overlay == Overlay.MAP ? Overlay.NONE : Overlay.MAP);
            return;
        }
        if (pressed && name.equals("Inventory")) {
            if (combatManager.getLocalPlayerTank().isAlive()) {
                showOverlay(overlay == Overlay.INVENTORY ? Overlay.NONE : Overlay.INVENTORY);
            }
            return;
        }
        if (pressed && name.equals("Back")) {
            if (overlay != Overlay.NONE) showOverlay(Overlay.NONE);
            else returnToMenu();
            return;
        }
        if (overlay == Overlay.INVENTORY) {
            if (pressed && (name.equals("Optical") || name.equals("MouseClick"))) {
                var point = inputManager.getCursorPosition();
                inventoryView.click(point.x, point.y, name.equals("Optical"));
            }
            return;
        }

        int direction = switch (name) {
            case "Forward" -> 0;
            case "Backward" -> 1;
            case "Left" -> 2;
            case "Right" -> 3;
            case "PanNorth" -> 4;
            case "PanSouth" -> 5;
            case "PanWest" -> 6;
            case "PanEast" -> 7;
            default -> -1;
        };
        if (direction >= 0) {
            if (direction < 4 || overlay == Overlay.MAP) battleInput.move(direction, pressed);
            return;
        }

        if (overlay == Overlay.MAP) {
            if (pressed && name.equals("Optical")) battleMaps.clearWaypoint();
            if (pressed && name.equals("MouseClick")) {
                var point = inputManager.getCursorPosition();
                if (battleMaps.mark(point.x, point.y)) {
                    battleMaps.updateWaypointStatus(combatManager.getLocalPlayerTank().getPosition());
                }
            }
        } else {
            Tank3D tank = combatManager.getLocalPlayerTank();
            if (!tank.isAlive()) return;
            if (pressed) {
                for (int i = 0; i < HOTBAR.length; i++) {
                    if (name.equals(HOTBAR[i])) {
                        inventory.useHotbar(i, tank.vitals());
                        return;
                    }
                }
                if (developer && name.startsWith("Dev")) {
                    developerAction(name, tank);
                    return;
                }
            }
            switch (name) {
                case "Optical" -> gunnerCamera.setOptical(pressed);
                case "WeaponSwitch" -> {
                    if (pressed) {
                        combatManager.switchWeapon();
                        inventory.notify("Equipped " + combatManager.weapons().current().name(), null);
                    }
                }
                case "Ability" -> {
                    if (pressed && inventory.activate(tank.definition().ability(), tank.vitals())) {
                        combatManager.flash(tank.getMuzzlePosition().add(cam.getDirection().mult(0.35f)), "#6CE3E9", 0.25f);
                        soundManager.playShoot();
                    }
                }
                case "Shoot", "MouseClick" -> { if (pressed) battleInput.fire(); }
                case "Pickup" -> {
                    if (pressed) {
                        loot.interact(tank, cam, inventory);
                        battleMaps.setMarkers(loot.markers());
                    }
                }
                case "Recenter" -> { if (pressed) turret.recenter(tank.getHullYaw()); }
            }
        }
    }

    private void showOverlay(Overlay requested) {
        Tank3D tank = combatManager.getLocalPlayerTank();
        if (overlay == Overlay.NONE) restoreOptics = gunnerCamera.optical();
        overlay = requested;
        boolean paused = requested != Overlay.NONE;
        battleInput.transition(paused);
        tank.clearDriveInput();
        gunnerCamera.setOptical(!paused && restoreOptics && rightDown);
        discardMouseMotion = !paused;
        inputManager.setCursorVisible(paused);
        battleMaps.setOpen(requested == Overlay.MAP);
        battleMaps.setCombatVisible(!paused);
        if (requested == Overlay.INVENTORY) inventoryView.show(tank, cam);
        else inventoryView.hide();
        hudTracker.setVisible(!paused);
        inventoryHud.visible(!paused);
        encounterHud.visible(!paused);
        aimTimer = 0;
    }

    private boolean dropSelected(int index, int amount) {
        return loot.drop(combatManager.getLocalPlayerTank(), inventory, index, amount);
    }

    private void applyStats(Tank3D tank) {
        if (appliedInventoryRevision != inventory.revision() || appliedEffectRevision != inventory.effects().revision()) {
            effectiveStats = inventory.stats(tank.definition().base());
            tank.setStats(effectiveStats);
            appliedInventoryRevision = inventory.revision();
            appliedEffectRevision = inventory.effects().revision();
        }
    }

    private void developerAction(String action, Tank3D tank) {
        var registry = inventory.registry();
        switch (action) {
            case "DevNavigation" -> navigationDebug.toggle();
            case "DevSpawn" -> {
                var item = registry.get(System.getProperty("cybercastle.dev.item", "energy-shield"));
                if (item != null) loot.spawn(new Inventory.Stack(item.id(), 1),
                        tank.getPosition().add(tank.getForwardVector().mult(2.2f)), false);
            }
            case "DevFill" -> {
                while (inventory.loadout().inventory().occupied() < inventory.loadout().inventory().capacity()) {
                    if (inventory.pickup(registry.get("armor-plate"), 1) == 0) break;
                }
            }
            case "DevClear" -> {
                var carried = inventory.loadout().inventory();
                for (int i = 0; i < carried.capacity(); i++) {
                    var stack = carried.get(i);
                    if (stack != null) inventory.drop(i, stack.quantity());
                }
            }
            case "DevRoll" -> {
                var distribution = new java.util.TreeMap<String, Integer>();
                Random seeded = new Random(4);
                for (int i = 0; i < 1000; i++) distribution.merge(registry.roll("wreck", seeded).id(), 1, Integer::sum);
                GameLogger.info("Loot", "1,000 wreck rolls " + distribution);
            }
            case "DevStress" -> {
                Random seeded = new Random(24);
                for (int i = 0; i < 160; i++) {
                    Vector3f near = tank.getPosition().add(seeded.nextFloat(-24, 24), 0, seeded.nextFloat(-24, 24));
                    loot.spawn(registry.roll("wreck", seeded), near, false);
                }
            }
        }
    }

    @Override
    public void onMouseMotionEvent(MouseMotionEvent event) {
        int wheel = Integer.signum(event.getDeltaWheel());
        if (currentState == GameState.GARAGE) {
            garage.zoom(wheel);
            garage.drag(event.getDX());
            return;
        }
        if (currentState != GameState.PLAYING) return;
        if (overlay == Overlay.INVENTORY) {
            inventoryView.pointer(event.getX(), event.getY());
        } else if (overlay == Overlay.MAP) {
            if (wheel != 0) battleMaps.zoom(wheel);
        } else if (combatManager.getLocalPlayerTank().isAlive()) {
            if (wheel != 0) gunnerCamera.changeZoom(wheel);
            if (discardMouseMotion && (event.getDX() != 0 || event.getDY() != 0)) discardMouseMotion = false;
            else if (event.getDX() != 0 || event.getDY() != 0) {
                turret.addMouse(event.getDX(), event.getDY(), gunnerCamera.mouseScale());
            }
        }
    }

    @Override
    public void loseFocus() {
        super.loseFocus();
        if (currentState == GameState.PLAYING && isPauseOnLostFocus()) {
            battleInput.transition(battleInput.tactical());
            rightDown = false;
            restoreOptics = false;
            gunnerCamera.setOptical(false);
            combatManager.getLocalPlayerTank().clearDriveInput();
        }
    }

    @Override public void beginInput() {}
    @Override public void endInput() {}
    @Override public void onJoyAxisEvent(JoyAxisEvent event) {}
    @Override public void onJoyButtonEvent(JoyButtonEvent event) {}
    @Override public void onKeyEvent(KeyInputEvent event) {}
    @Override public void onMouseButtonEvent(MouseButtonEvent event) {}
    @Override public void onTouchEvent(TouchEvent event) {}

    @Override
    public void destroy() {
        if (inputManager != null && menuManager != null) {
            inputManager.removeListener(this);
            inputManager.removeRawInputListener(this);
            for (String binding : BATTLE_BINDINGS) inputManager.deleteMapping(binding);
            for (String binding : HOTBAR) inputManager.deleteMapping(binding);
            if (developer) for (String binding : DEV_BINDINGS) inputManager.deleteMapping(binding);
        }
        if (garage != null) garage.leave();
        if (inventoryView != null) inventoryView.hide();
        if (loot != null) loot.clear();
        if (battleMaps != null) battleMaps.clear();
        if (combatManager != null) combatManager.clearBattle();
        if (mapManager != null) mapManager.clear();
        super.destroy();
        ReleaseVerification.stopped();
    }

    @Override
    public void simpleUpdate(float tpf) {
        if (ReleaseVerification.frame()) {
            stop();
            return;
        }
        if (currentState == GameState.GARAGE) {
            garage.update(tpf);
            return;
        }
        if (currentState == GameState.MENU) {
            float angle = (System.currentTimeMillis() % 21000L) * FastMath.TWO_PI / 21000f;
            cam.setLocation(new Vector3f(FastMath.sin(angle) * 35f, 16f, FastMath.cos(angle) * 35f));
            cam.lookAt(Vector3f.ZERO, Vector3f.UNIT_Y);
            return;
        }

        Tank3D tank = combatManager.getLocalPlayerTank();
        if (overlay == Overlay.INVENTORY) {
            inventoryView.update(cam);
            return;
        }
        if (overlay == Overlay.MAP) {
            battleMaps.setMarkers(loot.markers());
            battleMaps.pan(axis(battleInput.held(3) || battleInput.held(7), battleInput.held(2) || battleInput.held(6)),
                    axis(battleInput.held(0) || battleInput.held(4), battleInput.held(1) || battleInput.held(5)), tpf);
            battleMaps.update(cam, tank, turret.yaw(), radar.contacts());
            return;
        }

        tank.setMovingForward(battleInput.held(0));
        tank.setMovingBackward(battleInput.held(1));
        tank.setRotatingLeft(battleInput.held(2));
        tank.setRotatingRight(battleInput.held(3));
        if (tank.isAlive()) inventory.update(tpf, tank.vitals());
        applyStats(tank);
        combatManager.update(tpf, activeMap, cam, inventory.effects().amount(EffectType.ENERGY));
        if (!tank.isAlive() && !defeatHandled) {
            defeatHandled = true;
            inventory.survivalProgress(combatManager.encounter().cleared());
            inventory.defeat(tank.vitals());
        }
        victoryRetry = Math.max(0, victoryRetry - tpf);
        if (tank.isAlive() && !victoryHandled && victoryRetry == 0 && combatManager.encounter().completed()) {
            var result = combatManager.encounter();
            inventory.encounterVictory(result.selection().boss(), result.cleared());
            victoryHandled = inventory.secure();
            victoryRetry = 1f;
        }
        radar.update(tpf, tank, combatManager.getAllTanks(), battleSettings.radarRange() * tank.effective().radar() / 42f * tank.controlMultiplier());
        boolean fire = battleInput.consumeFire();
        if (tank.isAlive()) {
            turret.update(tpf, tank.effective().traverse() / 310f * tank.controlMultiplier());
            tank.setGunAim(turret.yaw(), turret.pitch());
            tank.setBarrelVisible(battleSettings.showBarrel() && !gunnerCamera.optical());
            if (damageSequence != combatManager.damageSequence()) {
                damageSequence = combatManager.damageSequence();
                gunnerCamera.shake();
            }
            gunnerCamera.update(tpf, cam, tank, turret, activeMap);
            aimTimer -= tpf;
            if (fire || aimTimer <= 0) {
                sight = aimResolver.resolve(cam.getLocation(), cam.getDirection(), tank, turret,
                        activeMap.ballistics(), combatManager.getAllTanks(), combatManager.weapons().current().range());
                aimTimer = 1f / 30f;
            }
            // The camera follows the current servo angles, so a moving turret fires where the live reticle points.
            if (fire && combatManager.handleLocalShoot(sight.direction(), activeMap.ballistics(), inventory)) gunnerCamera.kick(combatManager.weapons().current().recoil());
        }
        loot.update(tpf, tank, combatManager.getAllTanks(), cam, inventory, combatManager::lootTable,
                combatManager.encounter().difficulty().bonusLoot());
        battleMaps.setBoss(combatManager.director().bossTank());
        battleMaps.setMarkers(loot.markers());
        battleMaps.update(cam, tank, turret.yaw(), radar.contacts());
        inventoryHud.update(tpf, cam, inventory, tank, loot, combatManager.weapons(), pickupKey, "F".equals(pickupKey) ? "C" : "F", developer);
        hudTracker.update(tpf, cam, combatManager, turret, gunnerCamera, sight, waypoints.position());
        if (navigationDebug != null) navigationDebug.update(tpf, tank, combatManager.director());
        encounterHud.update(tpf, cam, combatManager, sight, navigationDebug != null && navigationDebug.enabled());
    }

    private static float axis(boolean positive, boolean negative) {
        return (positive ? 1f : 0f) - (negative ? 1f : 0f);
    }
}
