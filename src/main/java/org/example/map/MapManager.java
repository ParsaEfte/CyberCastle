package org.example.map;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Cylinder;

import java.util.HashMap;
import java.util.Map;

public final class MapManager {

    public record ActiveMap(MapDefinition definition, Node scene, Node collision,
                            TerrainManager terrain, NavigationManager navigation, SpawnManager spawn) {
        public Node ballistics() {
            return definition.legacy() ? scene : collision;
        }
    }

    private final AssetManager assets;
    private final Node root;
    private final EnvironmentManager environment;
    private ActiveMap active;

    public MapManager(AssetManager assets, Node root, ViewPort view) {
        this.assets = assets;
        this.root = root;
        environment = new EnvironmentManager(assets, view);
    }

    public ActiveMap activate(MapDefinition definition) {
        if (active != null && active.definition().id().equals(definition.id())) return active;

        Node scene = new Node(definition.name());
        Node collision;
        TerrainManager terrain = null;
        NavigationManager navigation = null;
        if (definition.legacy()) {
            MazeBuilder maze = new MazeBuilder(assets, scene);
            maze.build();
            collision = maze.getWallsNode();
        } else {
            collision = new Node("Static world collision");
            scene.attachChild(collision);
            terrain = new TerrainManager(definition);
            navigation = new NavigationManager(definition);
            collision.attachChild(terrain.build(assets));
            buildProps(definition, terrain, collision, scene);
            buildBoundary(definition, terrain, collision);
        }

        clear();
        root.attachChild(scene);
        environment.activate(root, definition.environment());
        root.updateGeometricState();
        active = new ActiveMap(definition, scene, collision, terrain, navigation,
                new SpawnManager(definition, terrain));
        return active;
    }

    public void clear() {
        if (active != null) {
            active.scene().removeFromParent();
            active = null;
        }
        environment.clear();
    }

    private void buildProps(MapDefinition map, TerrainManager terrain, Node collision, Node scene) {
        Map<MapDefinition.Rgb, Material> palette = new HashMap<>();
        Material bark = EnvironmentManager.solid(assets, new MapDefinition.Rgb(0.30f, 0.21f, 0.14f));
        Material details = EnvironmentManager.solid(assets, new MapDefinition.Rgb(0.23f, 0.27f, 0.30f));
        for (MapDefinition.Prop prop : map.props()) {
            MapDefinition.Area area = prop.footprint();
            float ground = terrain.heightAt(area.x(), area.z());
            float base = ground - 0.32f * (float) Math.hypot(area.width(), area.depth()) / 2f - 0.2f;
            float top = ground + prop.height();
            Material finish = palette.computeIfAbsent(prop.color(), color -> EnvironmentManager.solid(assets, color));

            switch (prop.kind()) {
                case TREE -> {
                    box(collision, "Trunk", area, base, ground + prop.height() * 0.55f, bark);
                    float radius = Math.max(area.width(), area.depth()) * 1.3f;
                    Geometry needles = new Geometry("Pine canopy",
                            new Cylinder(2, 8, 0.03f, radius, prop.height() * 0.85f, true, false));
                    needles.setLocalRotation(new Quaternion().fromAngleAxis(-FastMath.HALF_PI,
                            Vector3f.UNIT_X));
                    needles.setLocalTranslation(area.x(), ground + prop.height() * 0.68f, area.z());
                    needles.setMaterial(finish);
                    scene.attachChild(needles);
                }
                case BUILDING, BUNKER, CONTAINER, PIPE, ROCK -> {
                    box(collision, prop.kind().name(), area, base, top, finish);
                    if (prop.kind() == MapDefinition.Kind.BUILDING || prop.kind() == MapDefinition.Kind.BUNKER) {
                        MapDefinition.Area trim = new MapDefinition.Area(area.x(), area.z(),
                                area.width() + 0.05f, area.depth() + 0.05f);
                        box(scene, "Facade band", trim, top - 0.40f, top - 0.18f, details);
                    }
                }
            }
        }
    }

    private void buildBoundary(MapDefinition map, TerrainManager terrain, Node collision) {
        float half = map.size() / 2f;
        Material barrier = EnvironmentManager.solid(assets, new MapDefinition.Rgb(0.27f, 0.29f, 0.31f));
        for (int sign : new int[]{-1, 1}) {
            float edge = sign * half;
            for (float from = -half; from < half; from += 8f) {
                float width = Math.min(8f, half - from);
                float mid = from + width / 2f;
                boundaryBox(collision, terrain, new MapDefinition.Area(mid, edge, width, 0.5f), barrier);
                boundaryBox(collision, terrain, new MapDefinition.Area(edge, mid, 0.5f, width), barrier);
            }
        }
    }

    private void boundaryBox(Node collision, TerrainManager terrain, MapDefinition.Area area, Material barrier) {
        float ground = terrain.heightAt(area.x(), area.z());
        float variation = 0.32f * Math.max(area.width(), area.depth()) / 2f;
        box(collision, "Boundary wall", area, ground - variation - 0.2f, ground + variation + 1.6f, barrier);
    }

    private void box(Node target, String name, MapDefinition.Area area, float bottom, float top, Material material) {
        Geometry geometry = new Geometry(name, new Box(area.width() / 2f, (top - bottom) / 2f, area.depth() / 2f));
        geometry.setLocalTranslation(area.x(), (top + bottom) / 2f, area.z());
        geometry.setMaterial(material);
        target.attachChild(geometry);
    }
}
