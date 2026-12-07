package org.example.entities;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import org.junit.jupiter.api.Test;
import org.example.items.ItemDefinition.Round;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Bullet3DTest {

    @Test
    void wallWinsAgainstTankBehindItAndTankWinsAgainstWallBehindIt() {
        DesktopAssetManager assets = new DesktopAssetManager(true);
        Node root = new Node("test root");
        Node walls = new Node("walls");
        Geometry wall = new Geometry("cover", new Box(0.2f, 1f, 2f));
        wall.setLocalTranslation(2, 0.4f, 0);
        walls.attachChild(wall);
        root.attachChild(walls);

        Tank3D target = new Tank3D("test", new Vector3f(4, 0, 0), ColorRGBA.Red, assets, root);
        root.updateGeometricState();

        Bullet3D blocked = shot(assets, root);
        blocked.update(0.2f, walls, List.of(target), new ArrayList<>(), null, assets, null);
        assertFalse(blocked.isActive());
        assertEquals(1.8f, blocked.getLastHitPoint().x, 0.001f);

        wall.setLocalTranslation(6, 0.4f, 0);
        root.updateGeometricState();
        Bullet3D clear = shot(assets, root);
        clear.update(0.2f, walls, List.of(target), new ArrayList<>(), null, assets, null);
        assertFalse(clear.isActive());
        assertEquals(2.99f, clear.getLastHitPoint().x, 0.001f);
    }

    @Test
    void sweptIntersectionIgnoresTanksBehindAndOutsideTheShot() {
        assertEquals(Float.POSITIVE_INFINITY,
                Bullet3D.tankHitDistance(Vector3f.ZERO, Vector3f.UNIT_X, new Vector3f(-5, 0, 0)));
        assertEquals(Float.POSITIVE_INFINITY,
                Bullet3D.tankHitDistance(Vector3f.ZERO, Vector3f.UNIT_X, new Vector3f(5, 0, 2)));
    }

    @Test
    void highExplosiveSplashDamagesExposedNeighborsAndRespectsCover() {
        DesktopAssetManager assets = new DesktopAssetManager(true);
        Node root = new Node("test root");
        Node walls = new Node("walls");
        Geometry wall = new Geometry("cover", new Box(0.15f, 1f, 1.2f));
        wall.setLocalTranslation(2.5f, 0.4f, -1.6f);
        walls.attachChild(wall);
        root.attachChild(walls);
        Tank3D hit = new Tank3D("direct", new Vector3f(3.2f, 0, 0), ColorRGBA.Red, assets, root);
        Tank3D open = new Tank3D("open", new Vector3f(2.4f, 0, 1.65f), ColorRGBA.Red, assets, root);
        Tank3D covered = new Tank3D("covered", new Vector3f(3.35f, 0, -1.65f), ColorRGBA.Red, assets, root);
        root.updateGeometricState();

        Bullet3D bullet = new Bullet3D(new Vector3f(0, 0.4f, 0), Vector3f.UNIT_X, ColorRGBA.Yellow, null,
                assets, root, new Round(0.9f, 0, 3.8f));
        var impact = bullet.update(0.2f, walls, List.of(hit, open, covered), new ArrayList<>(), null, assets, null);
        assertNotNull(impact);
        assertTrue(impact.damaged() && impact.splashDamage());
        assertEquals(2.1f, hit.getHealth(), 0.001f);
        assertTrue(open.getHealth() < 3f);
        assertEquals(3f, covered.getHealth());
    }

    private static Bullet3D shot(DesktopAssetManager assets, Node root) {
        return new Bullet3D(new Vector3f(0, 0.4f, 0), Vector3f.UNIT_X, ColorRGBA.Yellow, null, assets, root);
    }
}
