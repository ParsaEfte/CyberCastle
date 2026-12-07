package org.example.entities;

import com.jme3.asset.AssetManager;
import com.jme3.collision.CollisionResults;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Sphere;
import com.jme3.scene.shape.Box;
import org.example.arsenal.DamageProfile;
import org.example.arsenal.WeaponDefinition;
import com.jme3.texture.Texture;
import org.example.audio.SoundManager;
import org.example.gunner.AimResolver;
import org.example.items.ItemDefinition.Round;

import java.util.List;

public class Bullet3D {

    private final Geometry geometry;
    private final Spatial visual;
    private final Vector3f direction;
    private final Node rootNode;
    private final Tank3D owner;
    private final DamageProfile profile;
    private final WeaponDefinition weapon;
    private final Vector3f start;
    private float travelled;
    private static final Sphere SHOT_MESH = new Sphere(10, 10, 0.16f);
    private static final Box TRAIL_MESH = new Box(0.055f, 0.055f, 0.38f);

    private static final float RADIUS = 0.16f;

    private float lifetime = 0f;
    private boolean active = true;
    private Vector3f lastHitPoint = null;

    public Bullet3D(Vector3f startPos, Vector3f dir, ColorRGBA glowColor, Tank3D owner, AssetManager assetManager, Node rootNode) {
        this(startPos, dir, glowColor, owner, assetManager, rootNode, new Round(1, 0, 0));
    }

    public Bullet3D(Vector3f startPos, Vector3f dir, ColorRGBA glowColor, Tank3D owner,
                    AssetManager assetManager, Node rootNode, Round round) {
        this(startPos, dir, glowColor, owner, assetManager, rootNode, WeaponDefinition.STANDARD, DamageProfile.legacy(round));
    }

    public Bullet3D(Vector3f startPos, Vector3f dir, ColorRGBA glowColor, Tank3D owner, AssetManager assetManager,
                    Node rootNode, WeaponDefinition weapon, DamageProfile profile) {
        this.weapon = weapon;
        this.profile = profile;
        this.start = startPos.clone();
        this.direction = dir.normalize();
        this.rootNode = rootNode;
        this.owner = owner;

        this.geometry = new Geometry("Bullet", SHOT_MESH);

        Material bulletMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        bulletMat.setColor("Color", glowColor);
        this.geometry.setMaterial(bulletMat);

        this.geometry.setLocalTranslation(startPos);
        if (weapon.mode() != WeaponDefinition.Mode.BEAM) this.rootNode.attachChild(this.geometry);
        if (weapon.trail()) {
            Geometry trail = new Geometry("Projectile streak", TRAIL_MESH);
            trail.setMaterial(bulletMat);
            trail.setLocalTranslation(direction.mult(-0.49f));
            trail.lookAt(trail.getLocalTranslation().add(direction), Vector3f.UNIT_Y);
            Node moving = new Node("Projectile visuals");
            this.rootNode.attachChild(moving);
            this.geometry.removeFromParent();
            moving.attachChild(trail);
            moving.attachChild(this.geometry);
            this.geometry.setLocalTranslation(0, 0, 0);
            moving.setLocalTranslation(startPos);
            visual = moving;
        } else visual = geometry;
    }

    public record Impact(Tank3D target, boolean damaged, boolean splashDamage) {}

    public Impact update(float tpf, Spatial walls, List<Tank3D> tanks, List<Explosion3D> explosions, Texture[] explosionTextures, AssetManager assetManager, SoundManager soundManager) {
        if (!active) return null;

        boolean beam = weapon.mode() == WeaponDefinition.Mode.BEAM;
        float step = Math.min(tpf, Math.max(0, weapon.lifetime() - lifetime));
        lifetime += step;
        float travel = beam ? weapon.range() : Math.min(weapon.range() - travelled, weapon.speed() * step);
        if (travel <= 0) {
            destroy();
            return null;
        }
        Vector3f origin = visual.getLocalTranslation();
        float nearest = Float.POSITIVE_INFINITY;
        if (walls != null) {
            Ray ray = new Ray(origin, direction);
            ray.setLimit(travel + RADIUS);
            CollisionResults hits = new CollisionResults();
            walls.collideWith(ray, hits);
            if (hits.size() > 0) nearest = hits.getClosestCollision().getDistance();
        }

        Tank3D hitTank = null;
        for (Tank3D tank : tanks) {
            if (tank == owner || !tank.isAlive()) continue;
            float distance = tankHitDistance(origin, direction, tank.getPosition().add(0, 0.4f, 0));
            if (distance <= travel && distance < nearest) {
                nearest = distance;
                hitTank = tank;
            }
        }

        if (hitTank == null && nearest > travel + RADIUS) {
            visual.move(direction.mult(travel));
            travelled += travel;
            if (beam || lifetime >= weapon.lifetime() || travelled >= weapon.range()) {
                lastHitPoint = visual.getLocalTranslation().clone();
                destroy();
            }
            return null;
        }

        float healthBefore = hitTank == null ? 0 : hitTank.getHealth() + hitTank.vitals().shield();
        boolean destroyed = hitTank != null && hitTank.takeProjectile(profile, direction, travelled + nearest);
        lastHitPoint = origin.add(direction.mult(nearest));
        boolean splash = profile.splash() > 0 && applySplash(walls, tanks, hitTank);
        if (soundManager != null) soundManager.playExplosion();
        if (explosionTextures != null && explosionTextures.length > 0 && !beam) {
            Vector3f effectPosition = hitTank == null
                    ? lastHitPoint.subtract(direction.mult(0.35f)) : lastHitPoint;
            explosions.add(new Explosion3D(effectPosition, explosionTextures, assetManager, rootNode));
            if (destroyed) {
                explosions.add(new Explosion3D(hitTank.getPosition().add(0, 0.8f, 0),
                        explosionTextures, assetManager, rootNode));
            }
        }
        destroy();
        return hitTank == null && !splash ? null : new Impact(hitTank,
                hitTank != null && hitTank.getHealth() + hitTank.vitals().shield() < healthBefore, splash);
    }

    private boolean applySplash(Spatial walls, List<Tank3D> tanks, Tank3D directHit) {
        AimResolver rays = new AimResolver();
        Vector3f center = lastHitPoint.subtract(direction.mult(0.08f));
        boolean damaged = false;
        for (Tank3D tank : tanks) {
            if (tank == owner || tank == directHit || !tank.isAlive()) continue;
            Vector3f offset = tank.getPosition().add(0, 0.45f, 0).subtractLocal(center);
            float distance = offset.length();
            if (distance >= profile.splash() || distance < 0.001f
                    || rays.distance(walls, center, offset.divideLocal(distance), distance) < distance) continue;
            float before = tank.getHealth() + tank.vitals().shield();
            tank.takeSplash(profile, distance);
            damaged |= tank.getHealth() + tank.vitals().shield() < before;
        }
        return damaged;
    }

    public static float tankHitDistance(Vector3f origin, Vector3f direction, Vector3f center) {
        float hitRadius = 0.85f + RADIUS;
        Vector3f offset = center.subtract(origin);
        float projection = offset.dot(direction);
        float outside = offset.lengthSquared() - hitRadius * hitRadius;
        if (outside <= 0f) return 0f;
        float discriminant = projection * projection - outside;
        if (projection < 0f || discriminant < 0f) return Float.POSITIVE_INFINITY;
        return projection - (float) Math.sqrt(discriminant);
    }

    public void destroy() {
        if (!active) return;
        active = false;
        visual.removeFromParent();
    }

    public boolean isActive() {
        return active;
    }

    public Vector3f getLastHitPoint() {
        return lastHitPoint != null ? lastHitPoint : visual.getLocalTranslation();
    }

    public boolean isBeam() { return weapon.mode() == WeaponDefinition.Mode.BEAM; }
    public Vector3f start() { return start; }
    public String color() { return weapon.color(); }
    public Tank3D getOwner() { return owner; }

    public Vector3f getDirection() {
        return direction;
    }
}