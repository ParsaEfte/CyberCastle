package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture2D;
import org.example.entities.Tank3D;
import org.example.gunner.BattleSettings;
import org.example.gunner.TurretAim;
import org.example.map.MapDefinition;
import org.example.map.MapManager;
import org.example.map.MapProjection;
import org.example.map.WaypointManager;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

public final class BattleMaps {

    private final BattleUi ui;
    private final Node gui;
    private final BattleSettings settings;
    private final WaypointManager waypoints;
    private final Vector2f point = new Vector2f();
    private MapManager.ActiveMap map;
    private MapProjection.Bounds bounds;
    private Texture2D texture;
    private List<MapDefinition.Marker> extraMarkers = List.of();
    private Canvas mini;
    private Canvas tactical;
    private Node overlay;
    private BitmapText message;
    private float centerX;
    private float centerZ;
    private float zoom;
    private int width;
    private int height;
    private boolean open;
    private boolean combatVisible = true;
    private Tank3D boss;

    public BattleMaps(AssetManager assets, Node gui, BattleSettings settings, WaypointManager waypoints) {
        ui = new BattleUi(assets);
        this.gui = gui;
        this.settings = settings;
        this.waypoints = waypoints;
    }

    public void begin(MapManager.ActiveMap battlefield, Camera camera) {
        clear();
        map = battlefield;
        bounds = MapProjection.bounds(map.definition());
        texture = new BattlefieldTexture(map, bounds).texture();
        centerX = bounds.centerX();
        centerZ = bounds.centerZ();
        zoom = 1;
        resize(camera);
    }

    public void clear() {
        detach();
        waypoints.clear();
        map = null;
        texture = null;
        extraMarkers = List.of();
        open = false;
        boss = null;
    }

    /** Replaces runtime points of interest while retaining the battlefield's authored markers. */
    public void setMarkers(List<MapDefinition.Marker> markers) {
        if (map == null || extraMarkers.equals(markers)) return;
        extraMarkers = List.copyOf(markers);
        mini.refreshMarkers();
        tactical.refreshMarkers();
    }

    private void detach() {
        if (mini != null) mini.node.removeFromParent();
        if (overlay != null) overlay.removeFromParent();
        mini = tactical = null;
        overlay = null;
    }

    private void resize(Camera camera) {
        if (mini != null && width == camera.getWidth() && height == camera.getHeight()) return;
        width = camera.getWidth();
        height = camera.getHeight();
        detach();
        float miniSide = Math.clamp(Math.min(width, height) * 0.28f, 96, 235);
        mini = new Canvas("Minimap", miniSide, width - miniSide - 22, height - miniSide - 38);
        BitmapText title = ui.label(14, BattleUi.CYAN);
        title.setText(settings.playerUp() ? "RADAR / PLAYER UP" : "RADAR / NORTH UP");
        title.setLocalTranslation(0, miniSide + 17, 4);
        mini.node.attachChild(title);
        gui.attachChild(mini.node);

        overlay = new Node("Tactical map");
        overlay.setLocalTranslation(0, 0, 20);
        overlay.attachChild(ui.quad("Tactical background", width, height, 0, 0, 0, new ColorRGBA(0.035f, 0.068f, 0.10f, 1f)));
        float side = Math.max(100, Math.min(height - 155f, width - 58f));
        tactical = new Canvas("Battlefield layout", side, (width - side) / 2f, (height - side) / 2f - 4f);
        overlay.attachChild(tactical.node);
        tactical.node.setLocalTranslation(tactical.x, tactical.y, 1);

        BitmapText heading = ui.label(Math.min(25, width / 24f), BattleUi.WHITE);
        heading.setText("TACTICAL MAP  /  " + map.definition().name().toUpperCase(java.util.Locale.ROOT));
        heading.setLocalTranslation((width - heading.getLineWidth()) / 2f, height - 19, 5);
        overlay.attachChild(heading);
        BitmapText lootLegend = ui.label(13, BattleUi.GREEN);
        lootLegend.setText("[+]  DETECTED LOOT");
        lootLegend.setLocalTranslation(tactical.x + tactical.side - lootLegend.getLineWidth(),
                tactical.y + tactical.side + 20, 5);
        overlay.attachChild(lootLegend);
        BitmapText instructions = ui.label(Math.min(15, width / 52f), BattleUi.CYAN);
        instructions.setText("WASD / ARROWS  PAN     WHEEL  ZOOM     LEFT  MARK     RIGHT  CLEAR     M / ESC  RETURN");
        instructions.setLocalTranslation((width - instructions.getLineWidth()) / 2f, 48, 5);
        overlay.attachChild(instructions);
        message = ui.label(14, BattleUi.AMBER);
        overlay.attachChild(message);
        gui.attachChild(overlay);
        setOpen(open);
    }

    public void setOpen(boolean value) {
        open = value;
        if (overlay != null) {
            BattleUi.visible(overlay, open);
            BattleUi.visible(mini.node, !open && combatVisible && settings.minimapVisible());
        }
    }

    public void setBoss(Tank3D boss) { this.boss = boss; }

    public void setCombatVisible(boolean visible) {
        combatVisible = visible;
        setOpen(open);
    }

    public void update(Camera camera, Tank3D tank, float turretYaw, List<Tank3D> contacts) {
        resize(camera);
        Vector3f pos = tank.getPosition();
        Vector3f marker = waypoints.position();
        if (open) {
            tactical.render(new MapProjection(centerX, centerZ, tactical.side * 0.96f * zoom / bounds.size(), 0, tactical.side),
                    tank, turretYaw, contacts, marker);
        } else if (settings.minimapVisible()) {
            mini.render(new MapProjection(pos.x, pos.z, mini.side * settings.minimapZoom() / (2 * settings.radarRange()),
                    settings.playerUp() ? tank.getHullYaw() : 0, mini.side), tank, turretYaw, contacts, marker);
        }
    }

    public void zoom(int step) {
        if (open) zoom = Math.clamp(zoom * (step > 0 ? 1.25f : 0.8f), 1f, 5f);
        if (zoom == 1f) { centerX = bounds.centerX(); centerZ = bounds.centerZ(); }
    }

    public void pan(float east, float north, float seconds) {
        if (!open || zoom == 1f) return;
        float max = bounds.size() * (1f - 1f / zoom) / 2f;
        float speed = bounds.size() * 0.55f / zoom * seconds;
        centerX = Math.clamp(centerX + east * speed, bounds.centerX() - max, bounds.centerX() + max);
        centerZ = Math.clamp(centerZ - north * speed, bounds.centerZ() - max, bounds.centerZ() + max);
    }

    public boolean mark(float x, float y) {
        if (!open || tactical == null || tactical.projection == null) return false;
        point.set(x - tactical.x, y - tactical.y);
        if (!tactical.projection.visible(point, 0)) return false;
        tactical.projection.unproject(point.x, point.y, point);
        boolean valid = waypoints.place(map, point.x, point.y);
        setMessage(valid ? "WAYPOINT SET" : "SELECT CLEAR GROUND INSIDE THE BOUNDARY");
        return valid;
    }

    public void clearWaypoint() {
        waypoints.clear();
        setMessage("WAYPOINT CLEARED");
    }

    public void updateWaypointStatus(Vector3f origin) {
        Vector3f point = waypoints.position();
        if (point == null) return;
        Vector3f offset = point.subtract(origin);
        setMessage(String.format(java.util.Locale.ROOT, "WAYPOINT  %03d° %s   /   %.0f m",
                HUDTracker.heading(TurretAim.bearing(offset)),
                HUDTracker.cardinal(TurretAim.bearing(offset)), Math.hypot(offset.x, offset.z)));
    }

    private void setMessage(String value) {
        message.setText(value);
        message.setLocalTranslation((width - message.getLineWidth()) / 2f, 26, 5);
    }

    private final class Canvas {
        final Node node;
        final float side;
        final float x;
        final float y;
        final Geometry surface;
        final FloatBuffer uv;
        final Geometry hull;
        final Geometry turret;
        final Geometry waypoint;
        final List<Geometry> enemy = new ArrayList<>();
        final List<Geometry> fixed = new ArrayList<>();
        final List<Vector2f> locations = new ArrayList<>();
        final Quaternion rotation = new Quaternion();
        MapProjection projection;

        Canvas(String name, float side, float x, float y) {
            this.side = side;
            this.x = x;
            this.y = y;
            node = new Node(name);
            node.setLocalTranslation(x, y, 4);
            node.attachChild(ui.quad("Frame", side + 4, side + 4, -2, -2, 0, BattleUi.CYAN));
            surface = new Geometry("Map chart", new Quad(side, side));
            surface.setMaterial(ui.material(ColorRGBA.White));
            surface.getMaterial().setTexture("ColorMap", texture);
            surface.setLocalTranslation(0, 0, 1);
            uv = (FloatBuffer) surface.getMesh().getBuffer(VertexBuffer.Type.TexCoord).getData();
            node.attachChild(surface);

            hull = marker("Player hull", 9, BattleUi.CYAN, true);
            turret = marker("Player turret", 11, BattleUi.WHITE, false);
            waypoint = marker("Waypoint", 7, BattleUi.AMBER, false);
            for (int i = 0; i < map.spawn().capacity() - 1; i++) enemy.add(marker("Radar contact", 5, BattleUi.RED, false));
            refreshMarkers();
        }

        void refreshMarkers() {
            for (Geometry geometry : fixed) geometry.removeFromParent();
            locations.clear();
            fixed.clear();
            map.definition().markers().stream().filter(marker -> marker.kind() != MapDefinition.MarkerKind.LOOT)
                    .forEach(this::addLocation);
            extraMarkers.forEach(this::addLocation);
            if (settings.debugSpawns()) {
                for (MapDefinition.Spawn spawn : map.definition().spawns()) {
                    locations.add(new Vector2f(spawn.x(), spawn.z()));
                    fixed.add(marker("Debug spawn", 5, ColorRGBA.Magenta, false));
                }
            }
        }

        private void addLocation(MapDefinition.Marker location) {
            ColorRGBA color = switch (location.kind()) {
                case LOOT -> BattleUi.GREEN;
                case OBJECTIVE -> BattleUi.AMBER;
                case LANDMARK -> new ColorRGBA(0.59f, 0.68f, 0.73f, 1);
            };
            locations.add(new Vector2f(location.x(), location.z()));
            fixed.add(marker(location.kind() + " " + location.name(), location.kind() == MapDefinition.MarkerKind.LOOT ? 6 : 4, color, false));
        }

        private Geometry marker(String name, float size, ColorRGBA color, boolean arrow) {
            Mesh mesh = new Mesh();
            float[] positions = arrow ? new float[]{-size / 2, -size / 2, 0, size / 2, -size / 2, 0, 0, size, 0}
                    : new float[]{0, -size / 2, 0, size / 2, 0, 0, 0, size / 2, 0, -size / 2, 0, 0};
            if (name.startsWith("LOOT ")) positions = new float[]{
                    -size / 2, -size / 2, 0, size / 2, -size / 2, 0,
                    size / 2, size / 2, 0, -size / 2, size / 2, 0};
            if (name.equals("Player turret")) positions = new float[]{-1, 3, 0, 1, 3, 0, 1, size, 0, -1, size, 0};
            mesh.setBuffer(VertexBuffer.Type.Position, 3, positions);
            mesh.setBuffer(VertexBuffer.Type.Index, 3, arrow ? new short[]{0, 1, 2} : new short[]{0, 1, 2, 0, 2, 3});
            mesh.updateBound();
            Geometry geometry = new Geometry(name, mesh);
            geometry.setMaterial(ui.material(color));
            node.attachChild(geometry);
            return geometry;
        }

        void render(MapProjection next, Tank3D player, float aim, List<Tank3D> contacts, Vector3f mark) {
            if (!next.equals(projection)) {
                projection = next;
                uv.clear();
                writeUv(0, 0);
                writeUv(side, 0);
                writeUv(side, side);
                writeUv(0, side);
                uv.flip();
                surface.getMesh().getBuffer(VertexBuffer.Type.TexCoord).updateData(uv);
            }
            Vector3f position = player.getPosition();
            draw(hull, position.x, position.z, player.getHullYaw(), 4);
            draw(turret, position.x, position.z, aim, 5);
            while (enemy.size() < Math.min(31, contacts.size())) enemy.add(marker("Radar contact", 5, BattleUi.RED, false));
            for (int i = 0; i < enemy.size(); i++) {
                if (i < contacts.size()) {
                    Vector3f contact = contacts.get(i).getPosition();
                    boolean large = contacts.get(i) == boss;
                    enemy.get(i).getMaterial().setColor("Color", large ? BattleUi.AMBER : BattleUi.RED);
                    enemy.get(i).setLocalScale(large ? 1.65f : 1f);
                    draw(enemy.get(i), contact.x, contact.z, 0, 3);
                } else BattleUi.visible(enemy.get(i), false);
            }
            for (int i = 0; i < fixed.size(); i++) {
                Vector2f location = locations.get(i);
                draw(fixed.get(i), location.x, location.y, 0, 2);
            }
            if (mark != null) draw(waypoint, mark.x, mark.z, 0, 3);
            else BattleUi.visible(waypoint, false);
        }

        private void writeUv(float x, float y) {
            projection.unproject(x, y, point);
            uv.put(0.5f + (point.x - bounds.centerX()) / bounds.size());
            uv.put(0.5f - (point.y - bounds.centerZ()) / bounds.size());
        }

        private void draw(Geometry marker, float x, float z, float yaw, float depth) {
            projection.project(x, z, point);
            BattleUi.visible(marker, projection.visible(point, 12));
            marker.setLocalTranslation(point.x, point.y, depth);
            marker.setLocalRotation(rotation.fromAngleAxis(yaw - projection.yaw(), Vector3f.UNIT_Z));
        }
    }
}
