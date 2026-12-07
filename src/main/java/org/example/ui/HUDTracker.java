package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.gunner.AimResolver;
import org.example.gunner.FirstPersonCamera;
import org.example.gunner.TurretAim;

import java.util.Locale;

public final class HUDTracker {

    private static final String[] CARDINALS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private final BattleUi ui;
    private final Node root = new Node("Gunner HUD");
    private final Node info = new Node("Battle status");
    private final Node weapon = new Node("Cannon status");
    private final Node compass = new Node("Compass");
    private final Node reticle = new Node("Reticle");
    private final Node scope = new Node("Scope overlay");
    private final Node hit = new Node("Hit confirmation");
    private final Geometry[] arms = new Geometry[4];
    private final Geometry reload;
    private final Geometry direction;
    private final Geometry damage;
    private final Geometry navigationPanel;
    private final BitmapText arena;
    private final BitmapText health;
    private final BitmapText heading;
    private final BitmapText range;
    private final BitmapText ammo;
    private final BitmapText navigation;
    private final BitmapText result;
    private final Quaternion rotation = new Quaternion();
    private int width;
    private int height;
    private float textTimer;
    private String battlefield = "";

    public HUDTracker(AssetManager assets, Node gui) {
        ui = new BattleUi(assets);
        root.attachChild(info);
        root.attachChild(compass);
        root.attachChild(weapon);
        root.attachChild(reticle);
        root.attachChild(scope);
        root.attachChild(hit);

        info.attachChild(ui.quad("Status panel", 222, 56, 0, 0, 0, BattleUi.INK));
        arena = label(info, 14, 11, 48, BattleUi.CYAN);
        health = label(info, 16, 11, 26, BattleUi.WHITE);

        compass.attachChild(ui.quad("Heading panel", 156, 31, -78, -31, 0, BattleUi.INK));
        heading = label(compass, 17, 0, -5, BattleUi.CYAN);
        navigationPanel = ui.quad("Waypoint panel", 191, 24, -95.5f, -64, 0, BattleUi.INK);
        compass.attachChild(navigationPanel);
        navigation = label(compass, 15, 0, -38, BattleUi.AMBER);
        direction = ui.quad("Waypoint heading", 2, 12, 0, 0, 4, BattleUi.AMBER);
        compass.attachChild(direction);

        weapon.attachChild(ui.quad("Weapon panel", 222, 57, 0, 0, 0, BattleUi.INK));
        ammo = label(weapon, 13, 11, 48, BattleUi.WHITE);
        reload = ui.quad("Reload progress", 200, 3, 11, 10, 2, BattleUi.CYAN);
        weapon.attachChild(reload);
        result = label(root, 28, 0, 0, BattleUi.WHITE);

        for (int i = 0; i < arms.length; i++) {
            boolean horizontal = i < 2;
            arms[i] = ui.quad("Reticle tick", horizontal ? 10 : 2, horizontal ? 2 : 10,
                    0, 0, 2, BattleUi.WHITE);
            reticle.attachChild(arms[i]);
        }
        reticle.attachChild(ui.quad("Reticle center", 2, 2, -1, -1, 2, BattleUi.WHITE));
        reticle.attachChild(ui.quad("Range panel", 113, 19, 14, -38, 1, BattleUi.INK));
        range = label(reticle, 14, 19, -20, BattleUi.WHITE);
        for (int i = 0; i < 4; i++) {
            Geometry mark = ui.quad("Hit tick", 7, 2, 0, 0, 3, BattleUi.GREEN);
            float angle = FastMath.QUARTER_PI + i * FastMath.HALF_PI;
            mark.setLocalTranslation(FastMath.cos(angle) * 17, FastMath.sin(angle) * 17, 3);
            mark.setLocalRotation(new Quaternion().fromAngleAxis(angle, Vector3f.UNIT_Z));
            hit.attachChild(mark);
        }
        damage = ui.quad("Incoming damage", 12, 5, 0, 0, 5, BattleUi.RED);
        root.attachChild(damage);
        gui.attachChild(root);
        setVisible(false);
    }

    private BitmapText label(Node parent, float size, float x, float y, com.jme3.math.ColorRGBA color) {
        BitmapText label = ui.label(size, color);
        label.setLocalTranslation(x, y, 3);
        parent.attachChild(label);
        return label;
    }

    public void begin(String name) {
        battlefield = name.toUpperCase(Locale.ROOT);
        textTimer = 0;
    }

    public void setVisible(boolean visible) {
        BattleUi.visible(root, visible);
    }

    public void update(float seconds, Camera camera, TankCombatManager combat, TurretAim aim,
                       FirstPersonCamera optics, AimResolver.Solution sight, Vector3f waypoint) {
        layout(camera);
        Tank3D tank = combat.getLocalPlayerTank();
        float fraction = combat.reloadProgress();
        reload.setLocalScale(Math.max(0.001f, fraction), 1, 1);
        BattleUi.visible(scope, optics.optical() && tank.isAlive());
        BattleUi.visible(reticle, tank.isAlive());
        BattleUi.visible(hit, combat.hitConfirmed() && tank.isAlive());
        BattleUi.visible(damage, combat.damageVisible());
        if (combat.damageVisible()) {
            float angle = TurretAim.normalize(combat.damageBearing() - aim.yaw());
            float radius = Math.min(width, height) * 0.18f;
            damage.setLocalTranslation(width / 2f - FastMath.sin(angle) * radius - 6,
                    height / 2f + FastMath.cos(angle) * radius, 5);
            damage.setLocalRotation(rotation.fromAngleAxis(angle, Vector3f.UNIT_Z));
        }

        float gap = (optics.optical() ? 5 : 8) + (1f - fraction) * 9 + (aim.traversing() ? 5 : 0);
        arms[0].setLocalTranslation(-gap - 10, -1, 2);
        arms[1].setLocalTranslation(gap, -1, 2);
        arms[2].setLocalTranslation(-1, gap, 2);
        arms[3].setLocalTranslation(-1, -gap - 10, 2);
        var color = sight != null && sight.obstructed() ? BattleUi.AMBER
                : sight != null && sight.target() ? BattleUi.GREEN : BattleUi.WHITE;
        for (Geometry arm : arms) arm.getMaterial().setColor("Color", color);

        textTimer -= seconds;
        if (textTimer > 0) return;
        textTimer = 0.10f;
        int remaining = 0;
        for (Tank3D other : combat.getAllTanks()) {
            if (other != tank && other.isAlive()) remaining++;
        }
        arena.setText(battlefield);
        health.setText(String.format(Locale.ROOT, "HULL  %.1f / %.1f   HOSTILES  %d", tank.getHealth(), tank.vitals().maximum(), remaining));
        var guns = combat.weapons();
        String readiness = switch (guns.readiness()) {
            case READY -> "READY";
            case RELOADING -> "RELOAD";
            case OVERHEATED -> "OVERHEATED";
            case LOW_ENERGY -> "RECHARGE";
            case SWITCHING -> "SWITCHING";
        };
        ammo.setText(guns.current().name().toUpperCase(Locale.ROOT) + "  /  " + readiness);
        ammo.setColor(guns.readiness() == org.example.arsenal.WeaponRuntime.Readiness.OVERHEATED
                ? BattleUi.AMBER : BattleUi.WHITE);
        centered(result, !tank.isAlive() ? "TANK DESTROYED" : combat.encounter().completed() ? "BATTLEFIELD SECURED" : "",
                width / 2f, height * 0.79f);
        result.setColor(tank.isAlive() ? BattleUi.GREEN : BattleUi.RED);
        centered(heading, String.format(Locale.ROOT, "%s  %03d", cardinal(aim.yaw()), heading(aim.yaw())), 0, -5);
        String distance = sight != null && sight.distance() < sight.limit()
                ? Math.round(sight.distance()) + " m" : ">" + Math.round(sight == null ? AimResolver.MAX_RANGE : sight.limit()) + " m";
        range.setText((optics.optical() ? String.format(Locale.ROOT, "%.2fx  ", optics.zoom()).replace("00x", "x").replace(".x", "x") : "") + distance + (sight != null && sight.obstructed() ? "  COVER" : ""));

        BattleUi.visible(direction, waypoint != null);
        BattleUi.visible(navigationPanel, waypoint != null);
        if (waypoint == null) {
            navigation.setText("");
        } else {
            Vector3f offset = waypoint.subtract(tank.getPosition());
            float bearing = TurretAim.bearing(offset);
            float relative = TurretAim.normalize(bearing - aim.yaw());
            centered(navigation, String.format(Locale.ROOT, "WAYPOINT   %.0f m   %s",
                    Math.hypot(offset.x, offset.z), cardinal(bearing)), 0, -41);
            direction.setLocalTranslation(Math.clamp(-relative * 55, -78f, 78f), -33, 4);
            direction.setLocalRotation(rotation.fromAngleAxis(relative, Vector3f.UNIT_Z));
        }
    }

    private void layout(Camera camera) {
        if (width == camera.getWidth() && height == camera.getHeight()) return;
        width = camera.getWidth();
        height = camera.getHeight();
        info.setLocalTranslation(22, height - 79, 1);
        weapon.setLocalTranslation(22, 32, 1);
        compass.setLocalTranslation(width / 2f, height - 22, 1);
        reticle.setLocalTranslation(width / 2f, height / 2f, 2);
        hit.setLocalTranslation(width / 2f, height / 2f, 2);
        scope.detachAllChildren();
        scope.setLocalTranslation(width / 2f, height / 2f, 1);
        float extent = Math.min(width, height) * 0.37f;
        for (int sx : new int[]{-1, 1}) {
            for (int sy : new int[]{-1, 1}) {
                float cornerX = sx * extent;
                float cornerY = sy * extent;
                scope.attachChild(ui.quad("Scope horizontal", 40, 2, cornerX - (sx > 0 ? 40 : 0),
                        cornerY, 1, BattleUi.CYAN));
                scope.attachChild(ui.quad("Scope vertical", 2, 37, cornerX, cornerY - (sy > 0 ? 37 : 0),
                        1, BattleUi.CYAN));
            }
        }
        float scale = Math.clamp(Math.min(width / 850f, height / 550f), 0.55f, 1f);
        info.setLocalScale(scale);
        weapon.setLocalScale(scale);
        compass.setLocalScale(scale);
    }

    private static void centered(BitmapText label, String value, float x, float y) {
        label.setText(value);
        label.setLocalTranslation(x - label.getLineWidth() / 2f, y, 3);
    }

    static int heading(float yaw) {
        return Math.floorMod(Math.round(-yaw * FastMath.RAD_TO_DEG), 360);
    }

    static String cardinal(float yaw) {
        return CARDINALS[((heading(yaw) + 22) / 45) % CARDINALS.length];
    }
}
