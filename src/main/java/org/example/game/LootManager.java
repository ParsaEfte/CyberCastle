package org.example.game;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import jme3tools.optimize.GeometryBatchFactory;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.HashMap;
import java.util.Map;
import com.jme3.scene.shape.Box;
import org.example.entities.Tank3D;
import org.example.gunner.AimResolver;
import org.example.items.Inventory;
import org.example.items.InventoryService;
import org.example.items.ItemDefinition;
import org.example.items.ItemRegistry;
import org.example.map.MapDefinition;
import org.example.map.MapManager;
import org.example.map.WaypointManager;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class LootManager {
    public record Prompt(ItemDefinition item, int quantity, boolean crate) {}

    private static final Box PACK = new Box(0.27f, 0.18f, 0.22f);
    private static final Box CRATE = new Box(0.48f, 0.25f, 0.32f);
    private static final Box BEACON = new Box(0.026f, 0.33f, 0.026f);
    private static final int MAX_DROPS = 128;

    private static final class Drop {
        final Vector3f ground;
        final Node node;
        final ItemDefinition item;
        final boolean crate;
        int quantity;
        float age;

        Drop(Vector3f ground, Node node, ItemDefinition item, int quantity, boolean crate) {
            this.ground = ground;
            this.node = node;
            this.item = item;
            this.quantity = quantity;
            this.crate = crate;
        }
    }

    private final Map<String, Spatial> models = new HashMap<>();
    private record Region(int x, int z, Material material) {}
    private final Node root = new Node("World loot");
    private final Node combined = new Node("Batched loot visuals");
    private final boolean batching = Boolean.parseBoolean(System.getProperty("cybercastle.loot.batch", "true"));
    private boolean visualsDirty;
    private final ItemRegistry registry;
    private final Random random;
    private final AimResolver rays = new AimResolver();
    private final WaypointManager placement = new WaypointManager();
    private final Set<Tank3D> processedWrecks = new HashSet<>();
    private final List<Drop> drops = new ArrayList<>();
    private final EnumMap<ItemDefinition.Rarity, Material> colors = new EnumMap<>(ItemDefinition.Rarity.class);
    private final Material crateMaterial;
    private final boolean allMarkers = Boolean.getBoolean("cybercastle.loot.showAll");
    private final boolean autoAmmo = Boolean.getBoolean("cybercastle.loot.autoAmmo");
    private MapManager.ActiveMap map;
    private List<MapDefinition.Marker> markers = List.of();
    private Drop targeted;
    private Prompt prompt;
    private float scan;
    private float sweepMarkers;

    public LootManager(AssetManager assets, Node world, ItemRegistry registry, Random random) {
        for (ItemDefinition item : registry.items()) {
            if (item.worldModel() == null || models.containsKey(item.worldModel())) continue;
            try {
                models.put(item.worldModel(), assets.loadModel(item.worldModel()));
            } catch (RuntimeException error) {
                org.example.util.GameLogger.info("Loot", "Using procedural pickup for " + item.id());
            }
        }
        this.registry = registry;
        this.random = random;
        world.attachChild(root);
        if (batching) world.attachChild(combined);
        crateMaterial = material(assets, new ColorRGBA(0.12f, 0.25f, 0.24f, 1));
        for (var rarity : ItemDefinition.Rarity.values()) colors.put(rarity, material(assets, color(registry, rarity)));
    }

    public void begin(MapManager.ActiveMap active, Tank3D player) {
        clear();
        map = active;
        for (MapDefinition.Marker marker : map.definition().markers()) {
            if (marker.kind() == MapDefinition.MarkerKind.LOOT) {
                spawn(registry.roll("field", random), new Vector3f(marker.x(), 0, marker.z()), false);
            }
        }
        // Every arena has a guaranteed supply crate by its player approach.
        Vector3f forward = player.getForwardVector();
        Vector3f approach = player.getPosition().add(forward.mult(2.7f));
        spawn(registry.roll("crate", random), approach, true);
    }

    public void clear() {
        root.detachAllChildren();
        combined.detachAllChildren();
        visualsDirty = false;
        drops.clear();
        processedWrecks.clear();
        markers = List.of();
        targeted = null;
        prompt = null;
        scan = sweepMarkers = 0;
        map = null;
    }

    public void update(float seconds, Tank3D player, List<Tank3D> tanks, Camera camera, InventoryService inventory) {
        update(seconds, player, tanks, camera, inventory, tank -> "wreck", 0f);
    }

    public void update(float seconds, Tank3D player, List<Tank3D> tanks, Camera camera, InventoryService inventory,
                       java.util.function.Function<Tank3D, String> tables, float bonusChance) {
        for (Tank3D tank : tanks) {
            if (tank != player && !tank.isAlive() && processedWrecks.add(tank)) {
                String table = tables.apply(tank);
                spawn(registry.roll(table, random), tank.getPosition(), false);
                if (bonusChance > 0 && random.nextFloat() < bonusChance) spawn(registry.roll(table, random), tank.getPosition(), false);
            }
        }
        float despawn = registry.catalog().despawnSeconds();
        var iterator = drops.iterator();
        while (iterator.hasNext()) {
            Drop drop = iterator.next();
            drop.age += seconds;
            if (despawn > 0 && drop.age >= despawn) {
                drop.node.removeFromParent();
                iterator.remove();
                visualsDirty = true;
                scan = sweepMarkers = 0;
            }
        }
        scan -= seconds;
        if (scan <= 0) {
            scan = 0.12f;
            targeted = player.isAlive() ? findTarget(player, camera, false) : null;
            if (autoAmmo && player.isAlive()) collect(findTarget(player, camera, true), inventory);
            prompt = targeted == null ? null : new Prompt(targeted.item, targeted.quantity, targeted.crate);
        }
        sweepMarkers -= seconds;
        if (sweepMarkers <= 0) refreshMarkers(player);
        if (batching && visualsDirty) rebuildBatches();
    }

    public void refreshMarkers(Tank3D player) {
        sweepMarkers = 0.2f;
        List<MapDefinition.Marker> detected = new ArrayList<>();
        float range = registry.catalog().lootRadarRange() * player.effective().radar() / 42f * player.controlMultiplier();
        for (Drop drop : drops) {
            if (allMarkers || range > 0 && org.example.map.RadarSystem.inRange(player.getPosition(), drop.ground, range)) {
                detected.add(new MapDefinition.Marker(MapDefinition.MarkerKind.LOOT,
                        drop.crate ? "Supply crate" : drop.item.name(), drop.ground.x, drop.ground.z));
            }
        }
        markers = List.copyOf(detected);
    }

    public boolean interact(Tank3D tank, Camera camera, InventoryService inventory) {
        if (!tank.isAlive()) return false;
        boolean picked = collect(findTarget(tank, camera, false), inventory);
        targeted = findTarget(tank, camera, false);
        prompt = targeted == null ? null : new Prompt(targeted.item, targeted.quantity, targeted.crate);
        refreshMarkers(tank);
        return picked;
    }

    private boolean collect(Drop drop, InventoryService inventory) {
        if (drop == null) return false;
        int accepted = inventory.pickup(drop.item, drop.quantity);
        if (accepted == 0) return false;
        drop.quantity -= accepted;
        if (drop.quantity == 0) {
            drops.remove(drop);
            drop.node.removeFromParent();
            visualsDirty = true;
            if (drop == targeted) targeted = null;
        }
        sweepMarkers = 0;
        return true;
    }

    private Drop findTarget(Tank3D player, Camera camera, boolean ammoOnly) {
        Drop best = null;
        float bestScore = Float.POSITIVE_INFINITY;
        float distanceLimit = registry.catalog().pickupDistance();
        float maxSq = distanceLimit * distanceLimit;
        for (Drop drop : drops) {
            if (ammoOnly && drop.item.round() == null || drop.ground.distanceSquared(player.getPosition()) > maxSq) continue;
            Vector3f offset = drop.ground.add(0, 0.45f, 0).subtractLocal(camera.getLocation());
            float distance = offset.length();
            if (distance < 0.001f || distance > distanceLimit + 0.3f) continue;
            offset.divideLocal(distance);
            float dot = offset.dot(camera.getDirection());
            if (!ammoOnly && dot < 0.63f) continue;
            float score = distance + (ammoOnly ? 0 : (1f - dot) * 5);
            if (score >= bestScore || rays.distance(map.ballistics(), camera.getLocation(), offset, distance) < distance) continue;
            best = drop;
            bestScore = score;
        }
        return best;
    }

    public boolean drop(Tank3D player, InventoryService inventory, int slot, int quantity) {
        if (drops.size() >= MAX_DROPS) return false;
        Vector3f ground = findGround(player.getPosition().add(player.getForwardVector().mult(2.1f)));
        if (ground == null) return false;
        Inventory.Stack stack = inventory.drop(slot, quantity);
        if (stack == null) return false;
        attach(ground, registry.get(stack.id()), stack.quantity(), false);
        refreshMarkers(player);
        return true;
    }

    public boolean spawnReward(String table, Vector3f near) {
        if (map == null || drops.size() > MAX_DROPS) return false;
        Vector3f ground = findGround(near);
        if (ground == null) return false;
        var stack = registry.roll(table, random);
        attach(ground, registry.get(stack.id()), stack.quantity(), true);
        return true;
    }

    public boolean spawn(Inventory.Stack stack, Vector3f near, boolean crate) {
        ItemDefinition item = registry.get(stack.id());
        if (map == null || item == null || drops.size() >= MAX_DROPS) return false;
        Vector3f ground = findGround(near);
        if (ground == null) return false;
        attach(ground, item, stack.quantity(), crate);
        return true;
    }

    private Vector3f findGround(Vector3f near) {
        for (int ring = 0; ring <= 4; ring++) {
            int steps = ring == 0 ? 1 : 8;
            for (int step = 0; step < steps; step++) {
                float angle = step * FastMath.QUARTER_PI;
                Vector3f point = placement.ground(map, near.x + ring * FastMath.cos(angle), near.z + ring * FastMath.sin(angle));
                if (point != null && free(point)) return point;
            }
        }
        return null;
    }

    private boolean free(Vector3f point) {
        for (Drop drop : drops) if (drop.ground.distanceSquared(point) < 0.64f) return false;
        return true;
    }

    private void attach(Vector3f ground, ItemDefinition item, int quantity, boolean crate) {
        Node node = new Node(crate ? "Supply crate" : item.name());
        Spatial template = models.get(item.worldModel());
        if (template != null && !crate) {
            var model = template.clone();
            model.setLocalTranslation(0, 0.20f, 0);
            node.attachChild(model);
        } else {
            Geometry body = new Geometry("Loot pack", crate ? CRATE : PACK);
            body.setMaterial(crate ? crateMaterial : colors.get(item.rarity()));
            body.setLocalTranslation(0, crate ? 0.25f : 0.18f, 0);
            node.attachChild(body);
        }
        Geometry beacon = new Geometry("Loot beacon", BEACON);
        beacon.setLocalTranslation(0, 0.76f, 0);
        beacon.setMaterial(colors.get(item.rarity()));
        node.attachChild(beacon);
        node.setLocalTranslation(ground);
        root.attachChild(node);
        drops.add(new Drop(ground, node, item, quantity, crate));
        if (batching) {
            Spatial body = node.getChild("Loot pack");
            if (body != null) body.setCullHint(Spatial.CullHint.Always);
            beacon.setCullHint(Spatial.CullHint.Always);
            visualsDirty = true;
        }
        scan = sweepMarkers = 0;
    }

    private void rebuildBatches() {
        visualsDirty = false;
        combined.detachAllChildren();
        Map<Region, List<Geometry>> groups = new HashMap<>();
        for (Drop drop : drops) {
            addToBatch(groups, drop, (Geometry) drop.node.getChild("Loot beacon"));
            addToBatch(groups, drop, (Geometry) drop.node.getChild("Loot pack"));
        }
        for (var entry : groups.entrySet()) {
            Mesh mesh = new Mesh();
            GeometryBatchFactory.mergeGeometries(entry.getValue(), mesh);
            mesh.setStatic();
            Geometry batch = new Geometry("Loot region", mesh);
            batch.setMaterial(entry.getKey().material());
            combined.attachChild(batch);
        }
    }

    private void addToBatch(Map<Region, List<Geometry>> groups, Drop drop, Geometry source) {
        if (source == null) return;
        Geometry component = source.clone(false);
        component.setLocalTranslation(drop.ground.add(source.getLocalTranslation()));
        component.updateGeometricState();
        var region = new Region((int) Math.floor(drop.ground.x / 20f), (int) Math.floor(drop.ground.z / 20f),
                source.getMaterial());
        groups.computeIfAbsent(region, key -> new ArrayList<>()).add(component);
    }

    private static Material material(AssetManager assets, ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        return material;
    }

    public static ColorRGBA color(ItemRegistry registry, ItemDefinition.Rarity rarity) {
        int rgb = Integer.parseInt(registry.color(rarity).substring(1), 16);
        return new ColorRGBA((rgb >> 16) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1);
    }

    public List<MapDefinition.Marker> markers() { return markers; }
    public Prompt prompt() { return prompt; }
    public int count() { return drops.size(); }
}
