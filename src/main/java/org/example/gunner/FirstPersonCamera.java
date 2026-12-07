package org.example.gunner;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Spatial;
import org.example.entities.Tank3D;
import org.example.map.MapManager;

public final class FirstPersonCamera {

    private final BattleSettings settings;
    private final AimResolver rays = new AimResolver();
    private float eyeY;
    private float fov;
    private float appliedFov;
    private int width;
    private int height;
    private float recoil;
    private float shakeTime;
    private boolean optical;
    private int zoomIndex;

    public FirstPersonCamera(BattleSettings settings) {
        this.settings = settings;
        reset();
    }

    public void reset() {
        optical = false;
        zoomIndex = 0;
        fov = settings.fov();
        appliedFov = Float.NaN;
        eyeY = Float.NaN;
        recoil = shakeTime = 0;
    }

    public void setOptical(boolean enabled) { optical = enabled; }
    public boolean optical() { return optical; }
    public float zoom() { return optical ? settings.zoomLevels().get(zoomIndex) : 1f; }
    public float mouseScale() { return optical ? settings.opticalSensitivity() / zoom() : 1f; }

    public void changeZoom(int step) {
        if (optical) zoomIndex = Math.clamp(zoomIndex + step, 0, settings.zoomLevels().size() - 1);
    }

    public void kick(float intensity) { recoil = intensity; }
    public void shake() { shakeTime = 0.25f; }

    public void update(float tpf, Camera camera, Tank3D tank, TurretAim aim, MapManager.ActiveMap map) {
        Vector3f forward = TurretAim.direction(aim.yaw(), aim.pitch());
        Vector3f pivot = tank.getCannonPivot();
        float smooth = 1f - (float) Math.exp(-17f * tpf);
        float desiredY = pivot.y + 0.47f;
        eyeY = Float.isNaN(eyeY) ? desiredY : eyeY + (desiredY - eyeY) * smooth;
        eyeY = Math.clamp(eyeY, desiredY - 0.14f, desiredY + 0.14f);

        recoil *= (float) Math.exp(-14f * tpf);
        shakeTime = Math.max(0, shakeTime - tpf);
        float vertical = FastMath.sin(shakeTime * 80) * shakeTime * 0.15f * settings.shake();
        Vector3f desired = pivot.add(forward.mult(0.17f - recoil));
        desired.y = eyeY + vertical;
        if (map.terrain() != null) desired.y = Math.max(desired.y, map.terrain().heightAt(desired.x, desired.z) + 0.18f);
        camera.setLocation(safeEye(pivot, desired, map.ballistics()));
        camera.lookAtDirection(forward, Vector3f.UNIT_Y);

        float opticalFov = opticalFov(settings.fov(), zoom(), optical);
        fov += (opticalFov - fov) * (1f - (float) Math.exp(-12f * tpf));
        if (width != camera.getWidth() || height != camera.getHeight()
                || !Float.isFinite(appliedFov) || Math.abs(appliedFov - fov) > 0.015f) {
            applyFrustum(camera, fov);
            width = camera.getWidth();
            height = camera.getHeight();
            appliedFov = fov;
        }
    }

    public static float opticalFov(float normalFov, float zoom, boolean optical) {
        float base = normalFov * (optical ? 0.82f : 1f);
        return 2f * FastMath.atan(FastMath.tan(base * FastMath.DEG_TO_RAD / 2f) / zoom) * FastMath.RAD_TO_DEG;
    }

    public static void applyFrustum(Camera camera, float fov) {
        camera.setFrustumPerspective(fov, camera.getWidth() / (float) Math.max(1, camera.getHeight()), 0.055f, 400f);
    }

    private Vector3f safeEye(Vector3f pivot, Vector3f desired, Spatial world) {
        Vector3f delta = desired.subtract(pivot);
        float length = delta.length();
        if (length < 0.001f) return pivot;
        Vector3f direction = delta.divideLocal(length);
        float hit = rays.distance(world, pivot, direction, length + 0.10f);
        if (hit < length + 0.10f) return pivot.add(direction.mult(Math.max(0, hit - 0.10f)));
        return desired;
    }
}
