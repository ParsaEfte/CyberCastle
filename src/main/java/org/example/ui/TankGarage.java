package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Cylinder;
import com.jme3.shadow.DirectionalLightShadowRenderer;
import org.example.arsenal.GarageLoadouts;
import org.example.arsenal.TankDefinition;
import org.example.arsenal.WeaponDefinition;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.ItemDefinition;
import org.example.items.TankStats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.example.arsenal.GarageProfile.*;

public final class TankGarage {
    private static final float WIDTH = 1200;
    private static final float HEIGHT = 680;
    private static final ColorRGBA BUTTON = new ColorRGBA(0.10f, 0.20f, 0.26f, 0.96f);
    private static final ColorRGBA ACTIVE = new ColorRGBA(0.18f, 0.35f, 0.39f, 1);

    private record Button(float x, float y, float w, float h, Runnable action) {
        boolean contains(float px, float py) { return px >= x && px <= x + w && py >= y && py <= y + h; }
    }

    private final AssetManager assets;
    private final Node world;
    private final Node gui;
    private final Camera camera;
    private final ViewPort view;
    private final BattleUi ui;
    private final GarageLoadouts loadouts;
    private final InventoryService items;
    private final Runnable exit;
    private final Node hangar = new Node("Garage hangar");
    private final Node display = new Node("Garage turntable preview");
    private final Node controls = new Node("Tank Garage UI");
    private final List<Button> buttons = new ArrayList<>();
    private DirectionalLightShadowRenderer shadows;
    private AmbientLight ambient;
    private DirectionalLight key;
    private Tank3D preview;
    private float scale;
    private float offsetX;
    private float offsetY;
    private float yaw;
    private float targetYaw;
    private float distance;
    private float targetDistance;
    private boolean open;
    private boolean dragging;
    private boolean compareUpgrade;
    private boolean compareSecondary;
    private int width;
    private int height;
    private int preset;
    private ItemDefinition.Slot selectedSlot = ItemDefinition.Slot.ARMOR;
    private String inspected;
    private String message = "";

    public TankGarage(AssetManager assets, Node world, Node gui, Camera camera, ViewPort view,
                      GarageLoadouts loadouts, InventoryService items, Runnable exit) {
        this.assets = assets;
        this.world = world;
        this.gui = gui;
        this.camera = camera;
        this.view = view;
        this.ui = new BattleUi(assets);
        this.loadouts = loadouts;
        this.items = items;
        this.exit = exit;
    }

    public void enter() {
        if (open) return;
        open = true;
        yaw = targetYaw = 0.65f;
        distance = 6.1f;
        targetDistance = 4.7f;
        preset = 0;
        message = "";
        inspected = items.loadout().equipment(selectedSlot);
        buildHangar();
        world.attachChild(hangar);
        gui.attachChild(controls);
        view.setBackgroundColor(new ColorRGBA(0.045f, 0.07f, 0.095f, 1));
        rebuildPreview();
        rebuildUi();
    }

    public void leave() {
        if (!open) return;
        open = dragging = false;
        if (shadows != null) {
            view.removeProcessor(shadows);
            shadows = null;
        }
        hangar.removeLight(ambient);
        hangar.removeLight(key);
        hangar.removeFromParent();
        hangar.detachAllChildren();
        display.detachAllChildren();
        controls.removeFromParent();
        controls.detachAllChildren();
        buttons.clear();
        preview = null;
    }

    private void buildHangar() {
        ambient = new AmbientLight(new ColorRGBA(0.46f, 0.51f, 0.59f, 1));
        hangar.addLight(ambient);
        key = new DirectionalLight(new Vector3f(-0.65f, -1, 0.4f).normalizeLocal(),
                new ColorRGBA(1.05f, 1.08f, 1.15f, 1));
        hangar.addLight(key);
        if (Boolean.parseBoolean(System.getProperty("cybercastle.garage.shadows", "true"))) {
            shadows = new DirectionalLightShadowRenderer(assets, 1024, 2);
            shadows.setLight(key);
            shadows.setShadowIntensity(0.38f);
            view.addProcessor(shadows);
        }
        Material floor = lit(new ColorRGBA(0.15f, 0.21f, 0.24f, 1));
        Material steel = lit(new ColorRGBA(0.21f, 0.29f, 0.33f, 1));
        Material light = ui.material(new ColorRGBA(0.27f, 0.78f, 0.81f, 1));
        Material stripe = lit(new ColorRGBA(0.71f, 0.47f, 0.21f, 1));
        box("Hangar floor", 9, 0.14f, 9, 0, -0.46f, 0, floor);
        box("Rear wall", 9, 3, 0.24f, 0, 2.45f, -5.2f, steel);
        box("Hangar side wall", 0.23f, 3, 7, -6.2f, 2.45f, 0, steel);
        box("Bay door", 2.8f, 2.4f, 0.2f, 0, 2, -4.92f, floor);
        for (int i = -2; i <= 2; i++) {
            box("Hangar rib", 0.09f, 2.45f, 0.15f, i * 2.7f, 2.1f, -4.79f, steel);
            box("Service lamp", 0.026f, 1.02f, 0.05f, i * 2.7f, 2.5f, -4.58f, light);
        }
        Geometry platform = new Geometry("Service pad", new Cylinder(2, 48, 1.75f, 0.31f, true));
        platform.setMaterial(steel);
        platform.setLocalRotation(new com.jme3.math.Quaternion().fromAngleAxis(FastMath.HALF_PI, Vector3f.UNIT_X));
        platform.setLocalTranslation(0, -0.16f, 0);
        platform.setShadowMode(RenderQueue.ShadowMode.Receive);
        hangar.attachChild(platform);
        for (int sign : new int[]{-1, 1}) {
            box("Safety stripe", 2.25f, 0.018f, 0.08f, 0, -0.30f, sign * 2.16f, stripe);
            box("Service pad light", 0.08f, 0.08f, 0.31f, sign * 1.53f, -0.09f, 0, light);
        }
        hangar.attachChild(display);
    }

    private void box(String name, float w, float h, float l, float x, float y, float z, Material material) {
        Geometry geometry = new Geometry(name, new Box(w, h, l));
        geometry.setMaterial(material);
        geometry.setLocalTranslation(x, y, z);
        geometry.setShadowMode(RenderQueue.ShadowMode.Receive);
        hangar.attachChild(geometry);
    }

    private Material lit(ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Light/Lighting.j3md");
        material.setBoolean("UseMaterialColors", true);
        material.setColor("Ambient", color.mult(0.7f));
        material.setColor("Diffuse", color);
        material.setColor("Specular", new ColorRGBA(0.56f, 0.59f, 0.63f, 1));
        material.setFloat("Shininess", 24);
        return material;
    }

    private void rebuildPreview() {
        display.detachAllChildren();
        Setup setup = loadouts.active();
        preview = new Tank3D(loadouts.tank().name(), new Vector3f(0, 0.02f, 0),
                TankCombatManager.color(setup.paint().hex()), assets, display, loadouts.tank(), setup.turret(), setup.barrel());
        preview.applyCamouflage(setup.paint());
        preview.setWeaponShape(loadouts.weapon(compareSecondary ? setup.secondary() : setup.primary()));
        preview.getTankNode().setShadowMode(RenderQueue.ShadowMode.Cast);
    }

    public void update(float seconds) {
        if (!open) return;
        if (width != camera.getWidth() || height != camera.getHeight()) rebuildUi();
        float smooth = 1f - (float) Math.exp(-8f * seconds);
        yaw = TurretAim.normalize(yaw + TurretAim.normalize(targetYaw - yaw) * smooth);
        distance += (targetDistance - distance) * smooth;
        if (preview != null) preview.setInitialYaw(yaw);
        camera.setLocation(new Vector3f(3.1f * distance / 4.7f, 1.92f * distance / 4.7f, 3.55f * distance / 4.7f));
        camera.lookAt(new Vector3f(0, 0.48f, 0), Vector3f.UNIT_Y);
    }

    public void zoom(int step) {
        if (open && step != 0) targetDistance = Math.clamp(targetDistance - step * 0.42f, 2.9f, 6.8f);
    }

    public void drag(int dx) {
        if (dragging) targetYaw = TurretAim.normalize(targetYaw + dx * 0.012f);
    }

    public void pointer(float screenX, float screenY, boolean pressed) {
        dragging = false;
        if (!open || !pressed) return;
        float x = (screenX - offsetX) / scale;
        float y = (screenY - offsetY) / scale;
        for (Button button : buttons) {
            if (button.contains(x, y)) {
                button.action().run();
                return;
            }
        }
        dragging = x >= 246 && x <= 840 && y >= 189 && y <= 590;
    }

    public boolean opened() { return open; }
    public float rotation() { return yaw; }
    public float zoomDistance() { return distance; }

    private void rebuildUi() {
        controls.detachAllChildren();
        buttons.clear();
        width = camera.getWidth();
        height = camera.getHeight();
        scale = Math.min(width / WIDTH, height / HEIGHT);
        offsetX = (width - WIDTH * scale) / 2f;
        offsetY = (height - HEIGHT * scale) / 2f;
        controls.setLocalScale(scale);
        controls.setLocalTranslation(offsetX, offsetY, 20);
        TankDefinition tank = loadouts.tank();
        Setup setup = loadouts.active();

        panel(18, 599, 1164, 62, BattleUi.INK);
        label("TANK GARAGE", 26, 34, 647, BattleUi.WHITE);
        label("HANGAR 01  /  ARMAMENT AND CONFIGURATION", 13, 35, 620, BattleUi.CYAN);
        button("ESC  BACK", 1042, 617, 122, 29, false, exit);

        panel(18, 193, 221, 388, BattleUi.INK);
        label("CHASSIS", 15, 32, 566, BattleUi.CYAN);
        int row = 0;
        for (TankDefinition option : loadouts.tanks()) {
            int y = 505 - row++ * 55;
            button(option.name().toUpperCase(Locale.ROOT), 32, y, 190, 43, option.id().equals(tank.id()), () -> {
                updateSelection(loadouts.selectTank(option), "Chassis selected", "Clear cargo space for incompatible modules");
                inspected = items.loadout().equipment(selectedSlot);
                rebuildUi();
            });
        }
        label("DRAG TO ORBIT  /  WHEEL TO ZOOM", 13, 396, 568, BattleUi.CYAN);
        label(tank.name().toUpperCase(Locale.ROOT), 20, 473, 224, BattleUi.WHITE);
        label(tank.description(), 12, 340, 199, BattleUi.WHITE);

        panel(854, 193, 328, 388, BattleUi.INK);
        label(compareUpgrade ? "UPGRADE PREVIEW" : "EFFECTIVE STATS", 15, 867, 565, BattleUi.CYAN);
        button("PREVIEW", 1093, 542, 73, 24, compareUpgrade, () -> {
            compareUpgrade = !compareUpgrade;
            rebuildUi();
        });
        drawStats(tank);
        label("MODULES  /  SELECT TO COMPARE", 13, 867, 435, BattleUi.CYAN);
        int slotRow = 0;
        for (ItemDefinition.Slot slot : ItemDefinition.Slot.values()) {
            int x = 866 + slotRow % 2 * 152;
            int y = 394 - slotRow++ / 2 * 34;
            String name = items.loadout().equipment(slot);
            button(slot.name() + (name == null ? "  -" : "  +"), x, y, 145, 30, selectedSlot == slot, () -> {
                selectedSlot = slot;
                inspected = items.loadout().equipment(slot);
                rebuildUi();
            });
        }
        ItemDefinition candidate = items.registry().get(inspected);
        label(candidate == null ? "No module selected" : candidate.name(), 14, 867, 284, BattleUi.WHITE);
        button("CYCLE OWNED", 866, 237, 142, 28, false, () -> { cycleModule(); rebuildUi(); });
        button(candidate == null ? "UNEQUIP" : "EQUIP", 1015, 237, 150, 28, false,
                () -> updateSelection(loadouts.equip(selectedSlot, inspected), "Equipment updated", "Module incompatible or cargo full"));
        label(tank.equipment().contains(selectedSlot) ? "Owned cargo and equipped modules" : "Slot unavailable on this chassis",
                12, 867, 221, BattleUi.CYAN);

        panel(18, 24, 1164, 151, BattleUi.INK);
        label("ARMAMENT", 13, 33, 158, BattleUi.CYAN);
        button("PRIMARY  " + loadouts.weapon(setup.primary()).name(), 32, 106, 291, 35, !compareSecondary, () -> cycleWeapon(false));
        button("SECONDARY  " + loadouts.weapon(setup.secondary()).name(), 329, 106, 304, 35, compareSecondary, () -> cycleWeapon(true));
        WeaponDefinition inspectedWeapon = loadouts.weapon(compareSecondary ? setup.secondary() : setup.primary());
        label(String.format(Locale.ROOT, "%s  DMG %.2fx  RANGE %.0f m  ENERGY %.0f  HEAT %.0f",
                inspectedWeapon.category(), inspectedWeapon.damage(), inspectedWeapon.range(), inspectedWeapon.energy(), inspectedWeapon.heat()), 12, 34, 94, BattleUi.WHITE);
        label(tank.ability().name() + "  /  " + tank.ability().description(), 12, 34, 72, BattleUi.AMBER);
        label(message, 13, 34, 47, BattleUi.WHITE);
        button("PAINT  " + setup.paint(), 655, 106, 172, 35, false, () -> changeAppearance(0));
        button("TURRET  " + (setup.turret() + 1), 833, 106, 145, 35, false, () -> changeAppearance(1));
        button("BARREL  " + (setup.barrel() + 1), 984, 106, 162, 35, false, () -> changeAppearance(2));
        String ammoId = items.loadout().ammunition();
        var ammo = items.registry().get(ammoId);
        button("AMMO  " + (ammo == null ? "RESERVE" : ammo.name()), 655, 26, 310, 24, false, () ->
                updateSelection(loadouts.cycleAmmo(), "Ammunition selected", "Ammunition could not be saved"));
        button("PRESET " + (preset + 1), 655, 55, 172, 35, false, () -> {
            preset = (preset + 1) % 3;
            rebuildUi();
        });
        button("SAVE PRESET", 833, 55, 145, 35, false,
                () -> updateSelection(loadouts.savePreset(preset), "Preset saved", "Preset could not be saved"));
        button("APPLY PRESET", 984, 55, 162, 35, false,
                () -> updateSelection(loadouts.loadPreset(preset), "Preset applied", "Preset empty or modules unavailable. Current setup retained."));
    }

    private void drawStats(TankDefinition tank) {
        ItemDefinition candidate = items.registry().get(inspected);
        TankStats current = items.stats(tank.base());
        TankStats stats = candidate == null || !tank.equipment().contains(candidate.slot())
                ? current : items.preview(candidate, tank.base());
        var effective = stats.forChassis(tank.base());
        var bonus = loadouts.upgrade();
        WeaponDefinition weapon = loadouts.weapon(compareSecondary ? loadouts.active().secondary() : loadouts.active().primary());
        float factor = compareUpgrade ? 1f : 0f;
        label(String.format(Locale.ROOT, "HULL %.1f   ARMOR %.0f%%   DRIVE %.1f m/s",
                effective.hull() + factor * bonus.hull(), (effective.armor() + factor * bonus.armor()) * 100,
                effective.speed() * (1 + factor * bonus.speed())), 13, 868, 527, BattleUi.WHITE);
        label(String.format(Locale.ROOT, "DAMAGE %.2f   RELOAD %.2fs   TURRET %.0f°/s",
                effective.damage() * weapon.damage() * (1 + factor * bonus.damage()),
                effective.reload() * weapon.reload() * (1 + factor * bonus.reload()),
                effective.traverse() * (1 + factor * bonus.traverse())), 13, 868, 503, BattleUi.WHITE);
        label(String.format(Locale.ROOT, "RADAR %.0f m   BATTERY %.0f   HEAT %.0f",
                effective.radar() * (1 + factor * bonus.radar()), tank.base().battery() * stats.battery() + factor * bonus.battery(),
                weapon.heat() > 0 ? weapon.heatCapacity() * stats.heatCapacity() + factor * bonus.heat() : 0), 13, 868, 480, BattleUi.WHITE);
        label(compareUpgrade ? String.format(Locale.ROOT, "Cooling %.0f/s. Preview only.", weapon.cooling() * stats.cooling() + factor * bonus.cooling())
                : candidate != null && !stats.equals(current)
                        ? String.format(Locale.ROOT, "Current armor %.0f%% / drive %.1f / reload %.2fs",
                                current.armor() * 100, current.speed() * tank.base().speed(),
                                current.reload() * tank.base().reload() * weapon.reload())
                        : "Stats include equipped modules", 11, 868, 461, BattleUi.CYAN);
    }

    private void cycleModule() {
        List<String> options = new ArrayList<>();
        options.add(null);
        for (ItemDefinition option : items.registry().items()) {
            if (option.slot() == selectedSlot && (items.loadout().inventory().count(option.id()) > 0
                    || option.id().equals(items.loadout().equipment(selectedSlot)))) options.add(option.id());
        }
        inspected = options.get((options.indexOf(inspected) + 1) % options.size());
    }

    private void cycleWeapon(boolean secondary) {
        Setup setup = loadouts.active();
        var choices = loadouts.compatible(loadouts.tank(), loadouts.profile()).stream()
                .filter(weapon -> !weapon.id().equals(secondary ? setup.primary() : setup.secondary())).toList();
        String current = secondary ? setup.secondary() : setup.primary();
        int index = choices.indexOf(loadouts.weapon(current));
        String next = choices.get((index + 1) % choices.size()).id();
        compareSecondary = secondary;
        Setup replacement = new Setup(setup.tank(), secondary ? setup.primary() : next,
                secondary ? next : setup.secondary(), setup.paint(), setup.turret(), setup.barrel());
        updateSelection(loadouts.configure(replacement), "Weapon configured", "Weapon setup could not be saved");
    }

    private void changeAppearance(int category) {
        Setup setup = loadouts.active();
        Paint paint = category == 0 ? Paint.values()[(setup.paint().ordinal() + 1) % Paint.values().length] : setup.paint();
        int turret = category == 1 ? (setup.turret() + 1) % 3 : setup.turret();
        int barrel = category == 2 ? (setup.barrel() + 1) % 3 : setup.barrel();
        updateSelection(loadouts.configure(new Setup(setup.tank(), setup.primary(), setup.secondary(), paint, turret, barrel)),
                "Appearance saved", "Appearance could not be saved");
    }

    private void updateSelection(boolean success, String yes, String no) {
        message = success ? yes : no;
        if (success) rebuildPreview();
        rebuildUi();
    }

    private void panel(float x, float y, float w, float h, ColorRGBA color) {
        controls.attachChild(ui.quad("Garage panel", w, h, x, y, 0, color));
    }

    private void label(String value, float size, float x, float y, ColorRGBA color) {
        BitmapText text = ui.label(size, color);
        text.setText(value);
        text.setLocalTranslation(x, y, 3);
        controls.attachChild(text);
    }

    private void button(String text, float x, float y, float w, float h, boolean active, Runnable action) {
        var face = ui.quad("Garage button " + text, w, h, x, y, 2, active ? ACTIVE : BUTTON);
        controls.attachChild(face);
        label(text, 13, x + 7, y + h * 0.5f + 6, active ? BattleUi.AMBER : BattleUi.WHITE);
        buttons.add(new Button(x, y, w, h, action));
    }
}
