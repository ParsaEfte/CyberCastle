package org.example.gunner;

import com.jme3.collision.CollisionResults;
import com.jme3.math.FastMath;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.Spatial;
import org.example.entities.Bullet3D;
import org.example.entities.Tank3D;

import java.util.List;

public final class AimResolver {

    public static final float MAX_RANGE = 125f;
    private static final float MAX_CONVERGENCE = 4f * FastMath.DEG_TO_RAD;
    private final Ray ray = new Ray();
    private final CollisionResults hits = new CollisionResults();

    public record Solution(Vector3f direction, float distance, boolean target, boolean obstructed, float limit, Tank3D contact) {}

    public Solution resolve(Vector3f eye, Vector3f sight, Tank3D tank, TurretAim aim,
                            Spatial world, List<Tank3D> tanks) {
        return resolve(eye, sight, tank, aim, world, tanks, MAX_RANGE);
    }

    public Solution resolve(Vector3f eye, Vector3f sight, Tank3D tank, TurretAim aim,
                            Spatial world, List<Tank3D> tanks, float limit) {
        float worldDistance = distance(world, eye, sight, limit);
        float range = Math.min(limit, worldDistance);
        Tank3D target = null;
        for (Tank3D other : tanks) {
            if (other == tank || !other.isAlive()) continue;
            float hit = Bullet3D.tankHitDistance(eye, sight, other.getPosition().add(0, 0.4f, 0));
            if (hit < range) {
                range = hit;
                target = other;
            }
        }
        Vector3f muzzle = tank.getMuzzlePosition();
        Vector3f point = eye.add(sight.mult(range));
        Vector3f direction = converge(muzzle, point, aim.yaw(), aim.pitch(), aim);
        boolean obstructed = blockedBarrel(world, tank.getCannonPivot(), muzzle);
        if (!obstructed && range > 0.1f) {
            float fromMuzzle = muzzle.distance(point);
            obstructed = distance(world, muzzle, direction, Math.max(0, fromMuzzle - 0.35f))
                    < fromMuzzle - 0.35f;
        }
        return new Solution(direction, range, target != null, obstructed, limit, target);
    }

    public static Vector3f converge(Vector3f muzzle, Vector3f point, float yaw, float pitch, TurretAim aim) {
        Vector3f offset = point.subtract(muzzle);
        Vector3f bore = TurretAim.direction(yaw, pitch);
        if (offset.dot(bore) <= 0.05f) return bore;
        float targetYaw = TurretAim.bearing(offset);
        float targetPitch = FastMath.atan2(offset.y, FastMath.sqrt(offset.x * offset.x + offset.z * offset.z));
        float relativeYaw = Math.clamp(TurretAim.normalize(targetYaw - yaw), -MAX_CONVERGENCE, MAX_CONVERGENCE);
        float elevation = aim.limitPitch(pitch + Math.clamp(targetPitch - pitch, -MAX_CONVERGENCE, MAX_CONVERGENCE));
        return TurretAim.direction(yaw + relativeYaw, elevation);
    }

    public boolean blockedBarrel(Spatial world, Vector3f pivot, Vector3f muzzle) {
        Vector3f delta = muzzle.subtract(pivot);
        float length = delta.length();
        return length > 0 && distance(world, pivot, delta.divideLocal(length), length + 0.03f) <= length + 0.03f;
    }

    public float distance(Spatial world, Vector3f from, Vector3f direction, float limit) {
        if (world == null || limit <= 0) return Float.POSITIVE_INFINITY;
        ray.setOrigin(from);
        ray.setDirection(direction);
        ray.setLimit(limit);
        hits.clear();
        world.collideWith(ray, hits);
        if (hits.size() == 0) return Float.POSITIVE_INFINITY;
        float distance = hits.getClosestCollision().getDistance();
        return distance <= limit ? distance : Float.POSITIVE_INFINITY;
    }
}
