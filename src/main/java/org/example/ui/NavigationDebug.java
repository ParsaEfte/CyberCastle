package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import org.example.ai.EnemyDirector;
import org.example.entities.Tank3D;

import java.util.ArrayList;
import java.util.List;

public final class NavigationDebug {
    private final Geometry geometry;
    private float timer;
    private boolean enabled;

    public NavigationDebug(AssetManager assets, Node root) {
        geometry = new Geometry("Navigation debug", new Mesh());
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        geometry.setMaterial(material);
        root.attachChild(geometry);
        clear();
    }

    public void toggle() {
        enabled = !enabled;
        timer = 0;
        if (!enabled) clear();
    }

    public boolean enabled() { return enabled; }

    public void clear() {
        timer = 0;
        BattleUi.visible(geometry, false);
    }

    public void update(float seconds, Tank3D player, EnemyDirector director) {
        if (!enabled) return;
        timer -= seconds;
        if (timer > 0) return;
        timer = 0.38f;
        var grid = director.navigation().grid(false);
        var lines = new ArrayList<Float>();
        var colors = new ArrayList<Float>();
        Vector3f playerPosition = player.getPosition();
        for (int i = 0; i < grid.size(); i++) {
            if (Math.abs(grid.x(i) - playerPosition.x) > 24f || Math.abs(grid.z(i) - playerPosition.z) > 24f) continue;
            Vector3f p = grid.position(i).addLocal(0, 0.14f, 0);
            line(lines, colors, p.add(-0.15f, 0, 0), p.add(0.15f, 0, 0), grid.open(i) ? 0.26f : 0.92f, grid.open(i) ? 0.75f : 0.25f, 0.35f);
        }
        for (var enemy : director.debugAgents()) {
            Vector3f center = enemy.tank().getPosition().add(0, 0.35f, 0);
            if (center.distanceSquared(playerPosition) > 2500) continue;
            Vector3f memory = enemy.rememberedTarget(director.gameplayTime());
            if (memory != null) {
                line(lines, colors, center, memory.add(0, 0.65f, 0),
                        enemy.visible() ? 0.30f : 1f, 0.76f, 0.27f);
            }
            float radius = enemy.detectionRadius();
            Vector3f last = center.add(radius, 0, 0);
            for (int arc = 1; arc <= 24; arc++) {
                float angle = arc * FastMath.TWO_PI / 24;
                Vector3f next = center.add(radius * FastMath.cos(angle), 0, radius * FastMath.sin(angle));
                line(lines, colors, last, next, 0.43f, 0.46f, 0.73f);
                last = next;
            }
            Vector3f previous = center;
            for (Vector3f point : enemy.route()) {
                Vector3f end = point.add(0, 0.35f, 0);
                line(lines, colors, previous, end, 0.31f, 0.82f, 1f);
                previous = end;
            }
        }
        if (lines.isEmpty()) return;
        Mesh mesh = new Mesh();
        mesh.setMode(Mesh.Mode.Lines);
        mesh.setBuffer(VertexBuffer.Type.Position, 3, floats(lines));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, floats(colors));
        mesh.updateBound();
        geometry.setMesh(mesh);
        BattleUi.visible(geometry, true);
    }

    private static float[] floats(List<Float> boxed) {
        float[] values = new float[boxed.size()];
        for (int i = 0; i < values.length; i++) values[i] = boxed.get(i);
        return values;
    }

    private static void line(List<Float> positions, List<Float> colors, Vector3f a, Vector3f b, float r, float g, float blue) {
        positions.add(a.x); positions.add(a.y); positions.add(a.z);
        positions.add(b.x); positions.add(b.y); positions.add(b.z);
        for (int i = 0; i < 2; i++) {
            colors.add(r); colors.add(g); colors.add(blue); colors.add(1f);
        }
    }
}
