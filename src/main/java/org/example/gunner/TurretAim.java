package org.example.gunner;

import com.jme3.math.FastMath;
import org.example.arsenal.TankDefinition;
import com.jme3.math.Vector3f;

public final class TurretAim {

    private final BattleSettings settings;
    private float yaw;
    private float pitch;
    private float desiredYaw;
    private float desiredPitch;
    private float minPitch;
    private float maxPitch;

    public TurretAim(BattleSettings settings) {
        this.settings = settings;
        configure(TankDefinition.LEGACY.base());
    }

    public void configure(TankDefinition.Base tank) {
        minPitch = Math.max(settings.minElevation(), tank.minPitch());
        maxPitch = Math.min(settings.maxElevation(), tank.maxPitch());
        if (settings.minElevation() == -17f) minPitch = tank.minPitch();
        if (settings.maxElevation() == 35f) maxPitch = tank.maxPitch();
    }

    public void reset(float hullYaw) {
        yaw = desiredYaw = normalize(hullYaw);
        pitch = desiredPitch = 0;
    }

    public void addMouse(int dx, int dy, float sensitivityScale) {
        float scale = settings.sensitivity() * sensitivityScale * FastMath.DEG_TO_RAD;
        desiredYaw = normalize(desiredYaw - dx * scale);
        desiredPitch = limitPitch(desiredPitch + dy * scale * (settings.invertY() ? -1 : 1));
    }

    public void recenter(float hullYaw) {
        desiredYaw = normalize(hullYaw);
        desiredPitch = 0;
    }

    public void update(float seconds) { update(seconds, 1f); }

    public void update(float seconds, float multiplier) {
        yaw = normalize(yaw + advance(normalize(desiredYaw - yaw),
                settings.turretSpeed() * FastMath.DEG_TO_RAD * multiplier, seconds));
        pitch = limitPitch(pitch + advance(desiredPitch - pitch,
                settings.elevationSpeed() * FastMath.DEG_TO_RAD * multiplier, seconds));
    }

    // Integrate a rate-limited exponential response, including the transition into its easing region.
    private static float advance(float error, float maxSpeed, float dt) {
        float magnitude = Math.abs(error);
        float knee = maxSpeed / 24f;
        float linearTime = Math.max(0, (magnitude - knee) / maxSpeed);
        float remaining = linearTime >= dt ? magnitude - maxSpeed * dt
                : Math.min(magnitude, knee) * (float) Math.exp(-24f * (dt - linearTime));
        return Math.copySign(magnitude - remaining, error);
    }

    public float limitPitch(float radians) {
        return Math.clamp(radians, minPitch * FastMath.DEG_TO_RAD, maxPitch * FastMath.DEG_TO_RAD);
    }

    public static float normalize(float radians) {
        return (float) Math.IEEEremainder(radians, FastMath.TWO_PI);
    }

    public static Vector3f direction(float yaw, float pitch) {
        float horizontal = FastMath.cos(pitch);
        return new Vector3f(-FastMath.sin(yaw) * horizontal, FastMath.sin(pitch),
                -FastMath.cos(yaw) * horizontal);
    }

    public static float bearing(Vector3f direction) {
        return FastMath.atan2(-direction.x, -direction.z);
    }

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public boolean traversing() {
        return Math.abs(normalize(desiredYaw - yaw)) > 0.045f || Math.abs(desiredPitch - pitch) > 0.035f;
    }
}
