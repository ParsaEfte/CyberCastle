package org.example.gunner;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import org.example.entities.Tank3D;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class GunnerTest {
    private final BattleSettings settings = BattleSettings.from(new Properties());

    @Test
    void wrapsAnglesAndFollowsShortestPath() {
        TurretAim aim = new TurretAim(settings);
        aim.reset(179 * FastMath.DEG_TO_RAD);
        aim.addMouse(-22, 0, 1);
        aim.update(1f);
        assertEquals(-177f, aim.yaw() * FastMath.RAD_TO_DEG, 0.1f);
        assertEquals(0.25f, TurretAim.normalize(FastMath.TWO_PI * 3 + 0.25f), 0.00001f);
    }

    @Test
    void pitchUsesConfiguredLimitsAndInversion() {
        Properties data = new Properties();
        data.setProperty("mouse.invertY", "true");
        data.setProperty("cannon.minElevation", "-9");
        data.setProperty("cannon.maxElevation", "25");
        TurretAim aim = new TurretAim(BattleSettings.from(data));
        aim.addMouse(0, 400, 1);
        aim.update(2);
        assertEquals(-9f, aim.pitch() * FastMath.RAD_TO_DEG, 0.01f);
        aim.addMouse(0, -400, 1);
        aim.update(2);
        assertEquals(25f, aim.pitch() * FastMath.RAD_TO_DEG, 0.01f);
    }

    @Test
    void rateLimitedServoIsIndependentOfFrameSubdivision() {
        TurretAim coarse = new TurretAim(settings);
        TurretAim fine = new TurretAim(settings);
        coarse.addMouse(540, 160, 1);
        fine.addMouse(540, 160, 1);
        for (int i = 0; i < 13; i++) coarse.update(1f / 30);
        for (int i = 0; i < 52; i++) fine.update(1f / 120);
        assertEquals(coarse.yaw(), fine.yaw(), 0.00001f);
        assertEquals(coarse.pitch(), fine.pitch(), 0.00001f);
    }

    @Test
    void opticsConfigurationAndSensitivityFollowZoom() {
        Properties properties = new Properties();
        properties.setProperty("zoom.low", "2");
        properties.setProperty("zoom.medium", "1.5");
        assertEquals(List.of(1f, 2f, 4f), BattleSettings.from(properties).zoomLevels());
        FirstPersonCamera optics = new FirstPersonCamera(settings);
        optics.changeZoom(1);
        assertEquals(1f, optics.zoom());
        optics.setOptical(true);
        assertEquals(1f, optics.zoom());
        optics.changeZoom(1);
        assertEquals(2f, optics.zoom());
        optics.changeZoom(7);
        assertEquals(4f, optics.zoom());
        assertEquals(0.2f, optics.mouseScale(), 0.0001f);
        assertTrue(FirstPersonCamera.opticalFov(68, 4, true) < 20);
        optics.setOptical(false);
        assertEquals(1f, optics.mouseScale());
    }

    @Test
    void muzzleConvergesToAimPointWithoutExceedingCannonLimits() {
        TurretAim aim = new TurretAim(settings);
        Vector3f muzzle = new Vector3f(2, 4, 8);
        Vector3f point = new Vector3f(2.4f, 4.3f, -22f);
        assertEquals(0, AimResolver.converge(muzzle, point, 0, 0, aim)
                .distance(point.subtract(muzzle).normalize()), 0.0001f);
        Vector3f high = new Vector3f(2, 60f, -2f);
        float pitch = settings.maxElevation() * FastMath.DEG_TO_RAD;
        assertEquals(FastMath.sin(pitch), AimResolver.converge(muzzle, high, 0, pitch, aim).y, 0.0001f);
        assertEquals(TurretAim.direction(0, 0), AimResolver.converge(muzzle, new Vector3f(2, 4, 12), 0, 0, aim));
    }

    @Test
    void gunUsesWorldAnglesOverOffsetTerrainAndCoverIsCheckedAtTheBarrel() {
        Node root = new Node();
        Tank3D tank = new Tank3D("Player", new Vector3f(4, 3, 5), ColorRGBA.Blue,
                new DesktopAssetManager(true), root);
        tank.setInitialYaw(1.4f);
        float pitch = 0.25f;
        tank.setGunAim(0, pitch);
        Vector3f pivot = tank.getCannonPivot();
        Vector3f muzzle = tank.getMuzzlePosition();
        assertEquals(0, pivot.add(TurretAim.direction(0, pitch).mult(1.35f)).distance(muzzle), 0.0001f);
        assertTrue(tank.getForwardVector().dot(TurretAim.direction(0, pitch)) < 0.3f);
        Geometry cover = new Geometry("Low wall", new Box(0.35f, 0.14f, 0.1f));
        cover.setLocalTranslation(pivot.interpolateLocal(muzzle, 0.65f));
        root.attachChild(cover);
        root.updateGeometricState();
        AimResolver resolver = new AimResolver();
        assertTrue(resolver.blockedBarrel(cover, tank.getCannonPivot(), muzzle));
        assertEquals(Float.POSITIVE_INFINITY,
                resolver.distance(cover, new Vector3f(4, 5, 5), TurretAim.direction(0, 0), 30));
    }
}
