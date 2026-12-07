package org.example.entities;

import com.jme3.asset.AssetManager;
import com.jme3.collision.CollisionResults;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.SceneGraphVisitor;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Cylinder;
import org.example.gunner.TurretAim;
import org.example.arsenal.DamageProfile;
import org.example.arsenal.TankDefinition;
import org.example.arsenal.WeaponDefinition;
import org.example.arsenal.GarageProfile;
import org.example.items.TankStats;
import org.example.items.TankVitals;
import org.example.map.MapManager;
import org.example.map.NavigationManager;

public class Tank3D {

    private final Node tankNode;
    private final Node turretNode = new Node("Turret yaw");
    private final Node cannonNode = new Node("Cannon elevation");
    private final Node muzzle = new Node("Muzzle");
    private Geometry barrelGeo;
    private final Node healthHudNode;
    private final AssetManager assetManager;
    private final ColorRGBA primaryColor;
    private final String name;

    private final TankDefinition definition;
    private final TankVitals vitals;
    private TankStats.Effective effective;
    private final int barrelVariant;
    private WeaponDefinition weapon = WeaponDefinition.STANDARD;
    private float velocity;
    private float empTime;
    private float empSlow;
    private int hitSequence;
    private final Vector3f hitDirection = new Vector3f(0, 0, -1);
    private TankStats stats = TankStats.BASE;
    private float lastDisplayedHealth;
    private boolean alive = true;
    private float damageImmunity;

    private float currentYaw = 0f;

    private boolean movingForward = false;
    private boolean movingBackward = false;
    private boolean rotatingLeft = false;
    private boolean rotatingRight = false;

    private static final float COLLISION_RADIUS = 1.15f;

    // کامپوننت نوار افقی نئونی
    private Geometry healthBeamBar;
    private Material beamMat;
    private static final float MAX_BEAM_LENGTH = 1.8f;
    private static final float BEAM_RADIUS = 0.07f;

    public Tank3D(String name, Vector3f startPos, ColorRGBA color, AssetManager assetManager, Node rootNode) {
        this(name, startPos, color, assetManager, rootNode, TankDefinition.LEGACY, 0, 0);
    }

    public Tank3D(String name, Vector3f startPos, ColorRGBA color, AssetManager assetManager, Node rootNode,
                 TankDefinition definition, int turretVariant, int barrelVariant) {
        this.name = name;
        this.definition = definition;
        this.barrelVariant = barrelVariant;
        this.vitals = new TankVitals(definition.base().hull());
        this.lastDisplayedHealth = vitals.hull();
        this.stats = new TankStats(definition.base().armor(), 1, 1, 1, 1, 1, 1, 0);
        this.effective = stats.forChassis(definition.base());
        this.assetManager = assetManager;
        this.primaryColor = color;

        this.tankNode = new Node("TankNode_" + name);
        this.healthHudNode = new Node("HealthHudNode");

        buildCompactTankGeometry(turretVariant);
        buildHorizontalHealthBeam();

        tankNode.setLocalTranslation(startPos);
        rootNode.attachChild(tankNode);
    }

    private void buildCompactTankGeometry(int turretVariant) {
        Material bodyMat = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        bodyMat.setBoolean("UseMaterialColors", true);
        bodyMat.setColor("Diffuse", primaryColor);
        bodyMat.setColor("Ambient", primaryColor.mult(0.6f));

        Material darkMat = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        darkMat.setBoolean("UseMaterialColors", true);
        darkMat.setColor("Diffuse", new ColorRGBA(0.18f, 0.18f, 0.22f, 1.0f));
        darkMat.setColor("Ambient", new ColorRGBA(0.15f, 0.15f, 0.18f, 1.0f));

        TankDefinition.Visual visual = definition.visual();
        Box bodyBox = new Box(0.6f * visual.width(), 0.22f * visual.height(), 0.8f * visual.length());
        Geometry bodyGeo = new Geometry("Chassis", bodyBox);
        bodyGeo.setMaterial(bodyMat);
        bodyGeo.setLocalTranslation(0, 0.32f, 0);
        tankNode.attachChild(bodyGeo);

        Box trackBox = new Box(0.18f * visual.width(), 0.25f, 0.9f * visual.length());

        Geometry leftTrack = new Geometry("LeftTrack", trackBox);
        leftTrack.setMaterial(darkMat);
        leftTrack.setLocalTranslation(-0.75f * visual.width(), 0.25f, 0);
        tankNode.attachChild(leftTrack);

        Geometry rightTrack = new Geometry("RightTrack", trackBox);
        rightTrack.setMaterial(darkMat);
        rightTrack.setLocalTranslation(0.75f * visual.width(), 0.25f, 0);
        tankNode.attachChild(rightTrack);

        float turretScale = visual.turret();
        Geometry turret = new Geometry("Turret", turretVariant == 1
                ? new Cylinder(2, 8, 0.43f * turretScale, 0.32f, true)
                : new Box(0.4f * turretScale, turretVariant == 2 ? 0.14f : 0.2f, 0.45f * turretScale));
        if (turretVariant == 1) turret.setLocalRotation(new Quaternion().fromAngleAxis(
                com.jme3.math.FastMath.HALF_PI, Vector3f.UNIT_X));
        turret.setMaterial(bodyMat);
        turret.setLocalTranslation(0, 0.2f, 0);
        turretNode.attachChild(turret);

        barrelGeo = new Geometry("Barrel");
        barrelGeo.setMaterial(darkMat);
        cannonNode.attachChild(barrelGeo);
        cannonNode.attachChild(muzzle);
        cannonNode.setLocalTranslation(0, 0.2f, 0);
        turretNode.attachChild(cannonNode);
        turretNode.setLocalTranslation(0, 0.54f * visual.height(), 0);
        tankNode.attachChild(turretNode);
        setWeaponShape(WeaponDefinition.STANDARD);

        switch (definition.chassis()) {
            case SCOUT -> detail("Recon aerial", darkMat, 0.035f, 0.32f, 0.035f, -0.26f, 0.88f, 0.40f);
            case TITAN -> {
                detail("Left reactive skirt", bodyMat, 0.16f, 0.14f, 0.68f, -0.70f, 0.52f, 0.05f);
                detail("Right reactive skirt", bodyMat, 0.16f, 0.14f, 0.68f, 0.70f, 0.52f, 0.05f);
            }
            case ARTILLERY -> detail("Rear stowage", bodyMat, 0.48f, 0.22f, 0.20f, 0, 0.56f, 0.64f);
            case PHANTOM -> {
                detail("Left energy conduit", bodyMat, 0.085f, 0.19f, 0.50f, -0.54f, 0.51f, 0.14f);
                detail("Right energy conduit", bodyMat, 0.085f, 0.19f, 0.50f, 0.54f, 0.51f, 0.14f);
            }
            case ASSAULT -> { }
        }
        if (!visual.model().equals("procedural")) {
            var model = assetManager.loadModel(visual.model());
            tankNode.attachChild(model);
        }
    }

    private void detail(String name, Material material, float w, float h, float l, float x, float y, float z) {
        Geometry geometry = new Geometry(name, new Box(w, h, l));
        geometry.setMaterial(material);
        geometry.setLocalTranslation(x, y, z);
        tankNode.attachChild(geometry);
    }

    public void applyCamouflage(GarageProfile.Paint paint) {
        Material markings = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        markings.setBoolean("UseMaterialColors", true);
        ColorRGBA tone = primaryColor.mult(paint == GarageProfile.Paint.ARCTIC ? 0.53f : 0.59f);
        tone.a = 1;
        markings.setColor("Diffuse", tone);
        markings.setColor("Ambient", tone.mult(0.7f));
        float w = definition.visual().width();
        float l = definition.visual().length();
        float y = 0.323f + 0.22f * definition.visual().height();
        int pattern = paint.ordinal();
        for (int i = 0; i < 3; i++) {
            float x = ((i + pattern) % 3 - 1) * 0.22f * w;
            float z = (i - 1) * 0.41f * l;
            detail("Camouflage patch " + i, markings, (0.12f + (pattern % 2) * 0.08f) * w,
                    0.006f, 0.12f * l, x, y, z);
        }
    }

    public void setWeaponShape(WeaponDefinition next) {
        if (weapon == next && barrelGeo.getMesh() != null) return;
        weapon = next;
        float width = next.mode() == WeaponDefinition.Mode.BEAM ? 0.105f : switch (next.category()) {
            case BALLISTIC -> 0.08f;
            case ENERGY, DISRUPTOR -> 0.10f;
            case EXPLOSIVE -> 0.145f;
        };
        float length = definition.visual().barrel() * (barrelVariant == 1 ? 0.88f : barrelVariant == 2 ? 1.12f : 1f);
        if (next.category() == WeaponDefinition.Category.EXPLOSIVE) length *= 0.95f;
        barrelGeo.setMesh(new Cylinder(2, barrelVariant == 2 ? 7 : 12, width, length, true));
        barrelGeo.setLocalTranslation(0, 0, -0.25f - length / 2f);
        muzzle.setLocalTranslation(0, 0, -0.25f - length);
    }

    private void buildHorizontalHealthBeam() {
        // ساخت استوانه افقی نئونی
        Cylinder beamMesh = new Cylinder(16, 16, BEAM_RADIUS, MAX_BEAM_LENGTH, true);
        healthBeamBar = new Geometry("HealthBeam", beamMesh);

        beamMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        beamMat.setColor("Color", new ColorRGBA(0.1f, 1.0f, 0.2f, 1.0f)); // سبز نئونی اولیه
        healthBeamBar.setMaterial(beamMat);

        // چرخش استوانه به حالت افقی (راست به چپ)
        Quaternion rot = new Quaternion().fromAngleAxis(com.jme3.math.FastMath.HALF_PI, Vector3f.UNIT_Y);
        healthBeamBar.setLocalRotation(rot);

        healthHudNode.attachChild(healthBeamBar);
        healthHudNode.setLocalTranslation(0, 1.75f, 0); // قرارگیری بالای سقف تانک
        healthHudNode.setCullHint(Spatial.CullHint.Always); // در ابتدا مخفی است تا نشانه‌گیری شود
        tankNode.attachChild(healthHudNode);
    }

    public void update(float tpf, MapManager.ActiveMap map, Camera cam) {
        if (!alive) return;

        // چرخش نوار به سمت دید دوربین
        if (cam != null && healthHudNode.getCullHint() != Spatial.CullHint.Always) {
            healthHudNode.setLocalRotation(cam.getRotation());
        }

        vitals.update(tpf, stats.shield());
        refreshHealthBeam();
        empTime = Math.max(0, empTime - tpf);
        float control = controlMultiplier();
        if (rotatingLeft) currentYaw += effective.steering() * control * tpf;
        if (rotatingRight) currentYaw -= effective.steering() * control * tpf;
        currentYaw = TurretAim.normalize(currentYaw);
        Quaternion rot = new Quaternion().fromAngleAxis(currentYaw, Vector3f.UNIT_Y);
        tankNode.setLocalRotation(rot);

        float goal = movingForward ? effective.speed() * control : movingBackward ? -effective.reverse() * control : 0;
        float acceleration = definition.base().acceleration() * (goal == 0 ? 2 : 1);
        velocity += Math.clamp(goal - velocity, -acceleration * tpf, acceleration * tpf);
        Vector3f moveDelta = velocity == 0 ? Vector3f.ZERO : rot.getRotationColumn(2).negate().multLocal(velocity * tpf);

        if (!moveDelta.equals(Vector3f.ZERO)) {
            moveOnMap(moveDelta, map);
        }

        if (damageImmunity > 0) {
            damageImmunity = Math.max(0, damageImmunity - tpf);
            boolean visible = damageImmunity == 0 || (int) (damageImmunity * 10) % 2 == 0;
            tankNode.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        }
    }

    public void setHealthBeamVisible(boolean visible) {
        if (!alive) {
            healthHudNode.setCullHint(Spatial.CullHint.Always);
            return;
        }
        healthHudNode.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    public boolean takeDamage() { return takeDamage(1f, 0); }

    public boolean takeDamage(float damage, float penetration) {
        if (!alive || damageImmunity > 0) return false;
        return apply(new DamageProfile.Hit(damage, stats.armor(), penetration));
    }

    private boolean apply(DamageProfile.Hit hit) {
        float hullDamage = vitals.damage(hit.damage(), hit.armor(), hit.penetration());
        if (hullDamage > 0) damageImmunity = 1.5f;
        refreshHealthBeam();
        if (vitals.hull() <= 0.0001f) {
            turnIntoWreck();
            return true;
        }
        return false;
    }

    public boolean takeProjectile(DamageProfile profile, Vector3f direction, float distance) {
        if (!alive || damageImmunity > 0) return false;
        hitSequence++;
        hitDirection.set(-direction.x, 0, -direction.z).normalizeLocal();
        float horizontal = (float) Math.hypot(direction.x, direction.z);
        float facing = horizontal < 0.001f ? 0 : -getForwardVector().dot(direction) / horizontal;
        if (profile.empDuration() > 0) {
            empSlow = Math.max(empTime > 0 ? empSlow : 0, profile.empSlow());
            empTime = Math.max(empTime, profile.empDuration());
        }
        return apply(profile.direct(facing, distance, stats.armor(), definition.base().energyResistance()));
    }

    public boolean takeSplash(DamageProfile profile, float distance) {
        if (!alive || damageImmunity > 0) return false;
        return apply(profile.area(distance, stats.armor(), definition.base().energyResistance()));
    }

    public TankDefinition definition() { return definition; }
    public TankStats.Effective effective() { return effective; }
    public float controlMultiplier() { return empTime > 0 ? 1f - empSlow : 1f; }
    public int hitSequence() { return hitSequence; }
    public Vector3f hitDirection() { return hitDirection; }
    public boolean empActive() { return empTime > 0; }

    private void refreshHealthBeam() {
        if (lastDisplayedHealth == vitals.hull()) return;
        lastDisplayedHealth = vitals.hull();
        healthBeamBar.setLocalScale(1f, 1f, Math.max(0.001f, vitals.hull() / vitals.maximum()));
        beamMat.setColor("Color", vitals.hull() / vitals.maximum() > 0.66f ? ColorRGBA.Green
                : vitals.hull() / vitals.maximum() > 0.33f ? ColorRGBA.Yellow : ColorRGBA.Red);
    }

    private void turnIntoWreck() {
        this.alive = false;
        tankNode.setCullHint(Spatial.CullHint.Inherit);
        healthHudNode.removeFromParent();

        // تغییر متریال کل تانک به آهن قراضه و سوخته
        Material burntMat = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        burntMat.setBoolean("UseMaterialColors", true);
        burntMat.setColor("Diffuse", new ColorRGBA(0.12f, 0.12f, 0.13f, 1.0f));
        burntMat.setColor("Ambient", new ColorRGBA(0.08f, 0.08f, 0.08f, 1.0f));

        tankNode.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial sp) {
                if (sp instanceof Geometry) {
                    ((Geometry) sp).setMaterial(burntMat);
                }
            }
        });

        // کج شدن برجک و لوله تانک به عنوان لاشه
        turretNode.setLocalRotation(new Quaternion().fromAngles(0.25f, 0.45f, -0.3f));
        turretNode.setLocalTranslation(0.1f, 0.45f, 0.1f);
    }

    private void moveOnMap(Vector3f delta, MapManager.ActiveMap map) {
        NavigationManager navigation = map.navigation();
        if (navigation == null) {
            if (!checkCollision(delta, map.collision())) tankNode.move(delta);
            return;
        }

        Vector3f position = tankNode.getLocalTranslation();
        float x = position.x + delta.x;
        float z = position.z + delta.z;
        if (!navigation.canMove(position.x, position.z, x, z)) {
            if (navigation.canMove(position.x, position.z, x, position.z)) {
                z = position.z;
            } else if (navigation.canMove(position.x, position.z, position.x, z)) {
                x = position.x;
            } else {
                return;
            }
        }
        tankNode.setLocalTranslation(x, map.terrain().heightAt(x, z), z);
    }

    private boolean checkCollision(Vector3f moveDelta, Spatial obstacles) {
        if (obstacles == null) return false;

        Vector3f dirNorm = moveDelta.normalize();
        float moveDistance = moveDelta.length();

        Vector3f pos = tankNode.getLocalTranslation();
        Vector3f rayOriginCenter = pos.add(0, 0.5f, 0);
        Vector3f rightVec = tankNode.getLocalRotation().getRotationColumn(0);

        Vector3f[] origins = new Vector3f[]{
                rayOriginCenter,
                rayOriginCenter.add(rightVec.mult(0.55f)),
                rayOriginCenter.add(rightVec.mult(-0.55f))
        };

        for (Vector3f origin : origins) {
            Ray ray = new Ray(origin, dirNorm);
            CollisionResults results = new CollisionResults();
            obstacles.collideWith(ray, results);

            if (results.size() > 0) {
                float dist = results.getClosestCollision().getDistance();
                if (dist <= (COLLISION_RADIUS + moveDistance)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void setInitialYaw(float yawAngle) {
        this.currentYaw = yawAngle;
        Quaternion rot = new Quaternion().fromAngleAxis(currentYaw, Vector3f.UNIT_Y);
        tankNode.setLocalRotation(rot);
    }

    public void setGunAim(float worldYaw, float elevation) {
        turretNode.setLocalRotation(new Quaternion().fromAngleAxis(
                TurretAim.normalize(worldYaw - currentYaw), Vector3f.UNIT_Y));
        cannonNode.setLocalRotation(new Quaternion().fromAngleAxis(elevation, Vector3f.UNIT_X));
    }

    public Vector3f getMuzzlePosition() {
        return muzzle.getWorldTranslation().clone();
    }

    public Vector3f getCannonPivot() {
        return cannonNode.getWorldTranslation().clone();
    }

    public void setBarrelVisible(boolean visible) {
        barrelGeo.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    public float getHullYaw() { return currentYaw; }
    public float getHealth() { return alive ? vitals.hull() : 0; }
    public TankVitals vitals() { return vitals; }
    public TankStats stats() { return stats; }
    public void setStats(TankStats stats) {
        this.stats = stats;
        effective = stats.forChassis(definition.base());
        vitals.update(0, stats.shield());
    }

    public void clearDriveInput() {
        movingForward = movingBackward = rotatingLeft = rotatingRight = false;
        velocity = 0;
    }

    public Vector3f getForwardVector() {
        return tankNode.getLocalRotation().getRotationColumn(2).negate();
    }

    public void setMovingForward(boolean val) { this.movingForward = val; }
    public void setMovingBackward(boolean val) { this.movingBackward = val; }
    public void setRotatingLeft(boolean val) { this.rotatingLeft = val; }
    public void setRotatingRight(boolean val) { this.rotatingRight = val; }

    public Node getTankNode() { return tankNode; }
    public Vector3f getPosition() { return tankNode.getLocalTranslation(); }
    public boolean isAlive() { return alive; }
    public String getName() { return name; }
}