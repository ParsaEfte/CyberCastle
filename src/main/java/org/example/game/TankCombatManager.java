package org.example.game;

import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Sphere;
import com.jme3.material.Material;
import org.example.arsenal.TankDefinition;
import org.example.arsenal.WeaponDefinition;
import org.example.arsenal.WeaponRuntime;
import org.example.arsenal.DamageProfile;
import org.example.arsenal.GarageProfile;
import org.example.items.ItemDefinition.EffectType;
import com.jme3.scene.Spatial;
import com.jme3.texture.Texture;
import org.example.ai.EnemyDirector;
import org.example.ai.EnemyRegistry;
import org.example.ai.navigation.ArenaNavigation;
import java.util.Random;
import java.util.Map;
import java.util.HashMap;
import org.example.audio.SoundManager;
import org.example.audio.SoundManager.Cue;
import org.example.entities.Bullet3D;
import org.example.entities.Explosion3D;
import org.example.entities.Tank3D;
import org.example.gunner.AimResolver;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.ItemDefinition.Round;
import org.example.map.MapManager;
import org.example.map.SpawnManager;
import org.example.util.GameLogger;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class TankCombatManager {

    private final AssetManager assetManager;
    private final Node rootNode;
    private final SoundManager soundManager;

    private Tank3D localPlayerTank;
    private final List<Tank3D> allTanks = new ArrayList<>();
    private final Map<String, ArenaNavigation> navigationCache = new HashMap<>();
    private EnemyDirector director;
    private EncounterRun encounter;
    private EnemyRegistry catalog;
    private MapManager.ActiveMap activeMap;
    private final Random random = Boolean.getBoolean("cybercastle.dev")
            && System.getProperty("cybercastle.ai.seed") != null
            ? new Random(Long.getLong("cybercastle.ai.seed", 0L)) : new Random();
    private java.util.function.BiPredicate<String, Vector3f> reward = (table, place) -> false;
    private String pendingReward;
    private float rewardRetry;
    private int waveSpawns;
    private final java.util.ArrayDeque<String> pendingWave = new java.util.ArrayDeque<>();
    private float waveRetry;
    private int lootBonus;
    private final List<Bullet3D> bullets = new ArrayList<>();
    private final List<Explosion3D> explosions = new ArrayList<>();
    private Texture[] explosionTextures;

    private static final Sphere FLASH = new Sphere(8, 8, 0.19f);
    private static final Box BEAM = new Box(0.04f, 0.04f, 1);
    private record Flash(Geometry geometry, float remaining) {}
    private final List<Flash> flashes = new ArrayList<>();
    private final java.util.Map<String, Material> effectMaterials = new java.util.HashMap<>();
    private WeaponRuntime weapons;
    private final AimResolver obstruction = new AimResolver();
    private Spatial ballistics;
    private float hitFeedback;
    private float damageFeedback;
    private float damageBearing;
    private int damageSequence;
    private float nearbyCueCooldown;

    public TankCombatManager(AssetManager assetManager, Node rootNode, SoundManager soundManager) {
        this.assetManager = assetManager;
        this.rootNode = new Node("Combatants and effects");
        rootNode.attachChild(this.rootNode);
        this.soundManager = soundManager;
        loadExplosionTextures();
    }

    public void initCombatants(int playerCount, MapManager.ActiveMap map, TankDefinition player,
                               GarageProfile.Setup setup, WeaponDefinition primary, WeaponDefinition secondary,
                               EnemyRegistry catalog, EncounterRun.Selection selection, int stressTanks) {
        if (playerCount < 2 || playerCount > map.spawn().capacity()) {
            throw new IllegalArgumentException("Invalid combatant count: " + playerCount);
        }
        clearBattle();
        this.catalog = catalog;
        activeMap = map;
        encounter = new EncounterRun(catalog, selection);
        var nav = navigationCache.computeIfAbsent(map.definition().id(), key -> new ArenaNavigation(map));
        director = new EnemyDirector(catalog, encounter.difficulty(), nav, map, this,
                selection.mode() != EncounterRun.Mode.BATTLE, random,
                (id, near) -> spawnEnemy(catalog.enemy(id), null, near, map.definition().legacy() ? 4.5f : 8f, true));
        SpawnManager.Placement spawn = map.spawn().get(0);
        if (map.definition().legacy()) {
            spawn = mazeCombatStart(nav, spawn);
        }
        localPlayerTank = new Tank3D(player.name() + " (You)", spawn.position(), color(setup.paint().hex()),
                assetManager, rootNode, player, setup.turret(), setup.barrel());
        localPlayerTank.setInitialYaw(spawn.yaw());
        allTanks.add(localPlayerTank);
        weapons = new WeaponRuntime(primary, secondary, player.base());
        localPlayerTank.setWeaponShape(primary);
        localPlayerTank.applyCamouflage(setup.paint());

        switch (selection.mode()) {
            case BATTLE -> {
                int count = Math.clamp(Math.max(playerCount, stressTanks), 2, 32);
                // Preserve the familiar starting assault opponent. The other slots rotate by arena.
                List<EnemyRegistry.Enemy> roster = catalog.enemies();
                int start = Math.floorMod(map.definition().id().hashCode(), roster.size());
                for (int i = 1; i < count; i++) {
                    var next = i == 1 ? catalog.enemy("assault-tank") : roster.get((start + i) % roster.size());
                    var at = i < map.spawn().capacity() ? map.spawn().get(i).position()
                            : spawn.position().add(random.nextFloat(-24, 24), 0, random.nextFloat(-24, 24));
                    if (!spawnEnemy(next, null, at, i < map.spawn().capacity() ? 7 : 6, count > 2 && i > 1)) {
                        pendingWave.addLast(next.id());
                    }
                }
            }
            case BOSS -> {
                EnemyRegistry.Boss boss = catalog.boss(selection.boss());
                if (boss == null || !boss.arena().equals(map.definition().id())) {
                    throw new IllegalArgumentException("Boss incompatible with arena");
                }
                // Place the challenge on the first reachable forward approach, beyond point-blank range.
                Vector3f ahead = localPlayerTank.getPosition().add(localPlayerTank.getForwardVector().mult(map.definition().legacy() ? 9f : 20f));
                if (!spawnEnemy(catalog.enemy(boss.enemy()), boss, ahead, map.definition().legacy() ? 7f : 11f, false)
                        && !spawnEnemy(catalog.enemy(boss.enemy()), boss, map.spawn().get(1).position(), 9f, false)) {
                    throw new IllegalStateException("No valid boss spawn on " + boss.arena());
                }
            }
            case SURVIVAL -> { }
        }
        GameLogger.info("GameMode", selection.mode() + " initialized with " + allTanks.size() + " combat tanks.");
    }

    private static SpawnManager.Placement mazeCombatStart(ArenaNavigation nav, SpawnManager.Placement authored) {
        var grid = nav.grid(true);
        var best = authored;
        float nearest = Float.POSITIVE_INFINITY;
        for (int cell = 0; cell < grid.size(); cell++) {
            if (!grid.open(cell)) continue;
            var point = grid.position(cell);
            float distance = point.distanceSquared(authored.position());
            if (distance >= nearest) continue;
            for (int direction = 0; direction < 8; direction++) {
                float heading = direction * com.jme3.math.FastMath.QUARTER_PI;
                Vector3f end = point.add(TurretAim.direction(heading, 0).mult(9f));
                if (!grid.direct(point, end)) continue;
                best = new SpawnManager.Placement(point, heading);
                nearest = distance;
                break;
            }
        }
        return best;
    }

    private boolean spawnEnemy(EnemyRegistry.Enemy enemy, EnemyRegistry.Boss boss, Vector3f near,
                               float minDistance, boolean mayBeElite) {
        var grid = director.navigation().grid(enemy.chassis().chassis() == TankDefinition.Chassis.TITAN);
        int playerCell = grid.cellNear(localPlayerTank.getPosition(), 4, 0, true);
        if (playerCell < 0) playerCell = grid.cellNear(localPlayerTank.getPosition(), 4, 0, false);
        int component = grid.component(playerCell);
        Vector3f location = null;
        // Score only a bounded neighborhood. For a boss, prefer a clear position on the player's connected component.
        for (int ring = 0; ring <= 9 && location == null; ring++) {
            for (int direction = 0; direction < (ring == 0 ? 1 : 8); direction++) {
                float sweep = (direction + (ring % 2) * 0.5f) * com.jme3.math.FastMath.QUARTER_PI;
                Vector3f desired = near.add((float) Math.cos(sweep) * ring * 2.0f, 0,
                        (float) Math.sin(sweep) * ring * 2.0f);
                int cell = grid.cellNear(desired, 2, 0, false);
                if (cell < 0 || component != grid.component(cell)) continue;
                Vector3f candidate = grid.position(cell);
                if (!freeSpawn(candidate, minDistance)) continue;
                if (boss != null && ring < 6) {
                    Vector3f eye = localPlayerTank.getPosition().add(0, 0.88f, 0);
                    Vector3f delta = candidate.add(0, 0.65f, 0).subtractLocal(eye);
                    float length = delta.length();
                    if (obstruction.distance(activeMap.ballistics(), eye, delta.divideLocal(length), length - 0.2f) < length - 0.2f) continue;
                }
                location = candidate;
                break;
            }
        }
        if (location == null) {
            // A maze approach may be separated from an authored corner by a long corridor.
            // Search the connected region before falling back to an authored enemy placement.
            float closest = Float.POSITIVE_INFINITY;
            for (int cell = 0; cell < grid.size(); cell++) {
                if (!grid.open(cell) || grid.component(cell) != component) continue;
                var candidate = grid.position(cell);
                if (!freeSpawn(candidate, minDistance)) continue;
                float fromApproach = candidate.distanceSquared(near);
                if (fromApproach < closest) {
                    closest = fromApproach;
                    location = candidate;
                }
            }
        }
        if (location == null) return false;

        EnemyRegistry.Elite elite = mayBeElite && encounter.difficulty().eliteChance() > random.nextFloat()
                ? catalog.elites().get(random.nextInt(catalog.elites().size())) : null;
        var chassis = enemy.chassis();
        var base = chassis.base();
        float hull = (boss == null ? base.hull() * enemy.hull() : boss.hull()) * encounter.difficulty().hull();
        if (elite != null) hull *= 1.12f;
        var tuned = new TankDefinition.Base(hull, Math.min(0.48f, base.armor() * enemy.armor()
                + (elite == null ? 0 : elite.armor())), base.speed() * enemy.movement(), base.reverse() * enemy.movement(),
                base.acceleration(), base.steering(), base.traverse(), base.minPitch(), base.maxPitch(), base.damage(),
                base.reload(), base.radar(), base.battery(), base.regen(), base.energyResistance());
        var visual = chassis.visual();
        TankDefinition model = new TankDefinition(chassis.id(), chassis.name(), chassis.description(), chassis.chassis(),
                tuned, chassis.equipment(), chassis.weapons(), chassis.ability(), visual);
        String label = boss != null ? boss.label() : elite == null ? enemy.label() : elite.label() + " " + enemy.label();
        String tint = boss != null ? boss.phases().getFirst().color() : elite == null ? enemy.color() : elite.color();
        Tank3D tank = new Tank3D(label, location, color(tint), assetManager, rootNode, model,
                boss != null || elite != null ? 1 : 0, boss != null ? 2 : 0);
        tank.setInitialYaw(TurretAim.bearing(localPlayerTank.getPosition().subtract(location)));
        tank.setWeaponShape(enemy.primary());
        if (boss != null || elite != null) tank.setHealthBeamVisible(true);
        allTanks.add(tank);
        director.add(tank, enemy, elite, boss);
        return true;
    }

    private boolean freeSpawn(Vector3f candidate, float separation) {
        if (candidate.distanceSquared(localPlayerTank.getPosition()) < separation * separation) return false;
        for (Tank3D tank : allTanks) {
            if (tank.isAlive() && candidate.distanceSquared(tank.getPosition()) < 11f) return false;
        }
        return true;
    }

    public void onEncounterReward(java.util.function.BiPredicate<String, Vector3f> listener) {
        reward = listener;
    }

    public void clearBattle() {
        if (director != null) director.clear();
        rootNode.detachAllChildren();
        localPlayerTank = null;
        allTanks.clear();
        director = null;
        encounter = null;
        activeMap = null;
        waveSpawns = 0;
        pendingWave.clear();
        waveRetry = rewardRetry = 0;
        pendingReward = null;
        bullets.clear();
        explosions.clear();
        flashes.clear();
        weapons = null;
        ballistics = null;
        hitFeedback = damageFeedback = damageBearing = 0;
        damageSequence = 0;
        nearbyCueCooldown = 0;
    }

    public boolean handleLocalShoot(Vector3f direction, Spatial world, InventoryService items) {
        if (localPlayerTank == null || !localPlayerTank.isAlive()
                || weapons.readiness() != WeaponRuntime.Readiness.READY) return false;
        ballistics = world;
        Vector3f muzzle = localPlayerTank.getMuzzlePosition();
        if (obstruction.blockedBarrel(ballistics, localPlayerTank.getCannonPivot(), muzzle)) return false;
        WeaponDefinition weapon = weapons.current();
        Round round = items.fireRound(weapon);
        var effects = items.effects();
        var profile = DamageProfile.shot(weapon, round, localPlayerTank.effective().damage(),
                effects.amount(EffectType.EXPLOSIVE), effects.amount(EffectType.ENERGY));

        weapons.fire(weapon.reload() * localPlayerTank.effective().reload());
        bullets.add(new Bullet3D(muzzle, direction, color(weapon.color()), localPlayerTank, assetManager,
                rootNode, weapon, profile));
        flash(muzzle, weapon.color(), 0.065f);
        if ("shoot".equals(weapon.audio())) soundManager.playShoot();
        GameLogger.combat("FIRE", "Player fired " + weapon.name() + ".");
        return true;
    }

    public void switchWeapon() {
        if (weapons == null || localPlayerTank == null || !localPlayerTank.isAlive()) return;
        weapons.switchWeapon();
        localPlayerTank.setWeaponShape(weapons.current());
    }

    public void spawnBullet(Vector3f pos, Vector3f dir, Tank3D owner) {
        if (!obstruction.blockedBarrel(ballistics, owner.getCannonPivot(), pos)) {
            bullets.add(new Bullet3D(pos, dir, color(WeaponDefinition.STANDARD.color()), owner, assetManager, rootNode));
        }
    }

    public boolean fireEnemy(Tank3D tank, Vector3f direction, WeaponRuntime runtime, float damage,
                             float explosive, float overdrive) {
        if (!tank.isAlive() || runtime.readiness() != WeaponRuntime.Readiness.READY) return false;
        Vector3f muzzle = tank.getMuzzlePosition();
        if (obstruction.blockedBarrel(ballistics, tank.getCannonPivot(), muzzle)) return false;
        WeaponDefinition weapon = runtime.current();
        float shellPower = weapon.consumption() > 0 ? 0.95f : 1f;
        var profile = DamageProfile.shot(weapon, new Round(shellPower, 0, 0),
                tank.effective().damage() * damage, explosive, overdrive);
        if (!runtime.fire(weapon.reload() * tank.effective().reload())) return false;
        bullets.add(new Bullet3D(muzzle, direction, color(weapon.color()), tank, assetManager, rootNode, weapon, profile));
        flash(muzzle, weapon.color(), 0.065f);
        if ("shoot".equals(weapon.audio())) soundManager.playShoot();
        return true;
    }

    public void flash(Vector3f position, String color, float duration) {
        Geometry geometry = new Geometry("Combat flash", FLASH);
        geometry.setMaterial(effectMaterial(color));
        geometry.setLocalTranslation(position);
        rootNode.attachChild(geometry);
        flashes.add(new Flash(geometry, duration));
    }

    public void cue(Cue cue, Vector3f source) {
        if (source != null) {
            if (localPlayerTank == null || nearbyCueCooldown > 0
                    || localPlayerTank.getPosition().distanceSquared(source) > 24f * 24f) return;
            nearbyCueCooldown = 0.35f;
        }
        soundManager.playCue(cue);
    }

    private void beam(Bullet3D bullet) {
        Vector3f target = bullet.getLastHitPoint();
        float length = bullet.start().distance(target);
        if (length < 0.05f) return;
        Geometry geometry = new Geometry("Laser beam", BEAM);
        geometry.setMaterial(effectMaterial(bullet.color()));
        geometry.setLocalTranslation(bullet.start().add(target).multLocal(0.5f));
        geometry.setLocalScale(1, 1, length / 2f);
        geometry.lookAt(target, Vector3f.UNIT_Y);
        rootNode.attachChild(geometry);
        flashes.add(new Flash(geometry, 0.16f));
    }

    private Material effectMaterial(String hex) {
        return effectMaterials.computeIfAbsent(hex, key -> {
            Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
            material.setColor("Color", color(key));
            return material;
        });
    }

    public static ColorRGBA color(String hex) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return new ColorRGBA((rgb >> 16) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1f);
    }

    public void update(float tpf, MapManager.ActiveMap map, Camera cam, float energyBoost) {
        ballistics = map.ballistics();
        weapons.update(tpf, energyBoost, localPlayerTank.stats());
        for (int i = flashes.size() - 1; i >= 0; i--) {
            var flash = flashes.get(i);
            if (flash.remaining() <= tpf) {
                flash.geometry().removeFromParent();
                flashes.remove(i);
            } else flashes.set(i, new Flash(flash.geometry(), flash.remaining() - tpf));
        }
        hitFeedback = Math.max(0, hitFeedback - tpf);
        damageFeedback = Math.max(0, damageFeedback - tpf);
        nearbyCueCooldown = Math.max(0, nearbyCueCooldown - tpf);
        director.update(tpf);

        for (Tank3D tank : allTanks) {
            tank.update(tpf, map, cam);
        }

        Iterator<Bullet3D> bulletIt = bullets.iterator();
        while (bulletIt.hasNext()) {
            Bullet3D b = bulletIt.next();
            Bullet3D.Impact impact = b.update(tpf, ballistics, allTanks, explosions, explosionTextures, assetManager, soundManager);
            if (b.isBeam()) beam(b);
            if (impact != null) {
                if (impact.target() != null && impact.target().empActive()) flash(b.getLastHitPoint(), "#8A83FF", 0.24f);
                if (b.getOwner() == localPlayerTank && (impact.damaged() || impact.splashDamage())) hitFeedback = 0.24f;
                if (impact.target() == localPlayerTank && impact.damaged()) {
                    damageFeedback = 0.65f;
                    damageBearing = TurretAim.bearing(b.getDirection().negate());
                    damageSequence++;
                }
            }
            if (!b.isActive()) {
                bulletIt.remove();
            }
        }

        if (localPlayerTank.isAlive()) advanceEncounter(tpf);

        Iterator<Explosion3D> expIt = explosions.iterator();
        while (expIt.hasNext()) {
            Explosion3D exp = expIt.next();
            exp.update(tpf, cam);
            if (exp.isFinished()) {
                expIt.remove();
            }
        }
    }

    private void advanceEncounter(float seconds) {
        int clearedBefore = encounter.cleared();
        pendingWave.addAll(encounter.update(seconds, remainingEnemies() + pendingWave.size()));
        if (encounter.cleared() > clearedBefore && !encounter.completed()) cue(Cue.WAVE, null);
        waveRetry = Math.max(0, waveRetry - seconds);
        if (!pendingWave.isEmpty() && waveRetry == 0) {
            for (int attempts = pendingWave.size(); attempts > 0; attempts--) {
                String id = pendingWave.removeFirst();
                int slot = 1 + waveSpawns++ % 3;
                Vector3f base = activeMap.spawn().get(slot).position();
                Vector3f player = localPlayerTank.getPosition();
                float minimum = encounter.selection().mode() == EncounterRun.Mode.BATTLE ? 6f : 10f;
                if (!spawnEnemy(catalog.enemy(id), null, base, minimum, true)
                        && !spawnEnemy(catalog.enemy(id), null, player.add(localPlayerTank.getForwardVector().mult(15)),
                        activeMap.definition().legacy() ? 4.5f : 8f, true)) {
                    pendingWave.addLast(id);
                }
            }
            if (!pendingWave.isEmpty()) waveRetry = 1f;
        }
        String bonus = encounter.claimReward();
        if (bonus != null) {
            cue(Cue.VICTORY, null);
            pendingReward = bonus;
        }
        rewardRetry = Math.max(0, rewardRetry - seconds);
        if (pendingReward != null && rewardRetry == 0) {
            var forward = localPlayerTank.getPosition().add(localPlayerTank.getForwardVector().mult(2.4f));
            if (reward.test(pendingReward, forward)) pendingReward = null;
            else rewardRetry = 1f;
        }
    }

    public int remainingEnemies() {
        int alive = 0;
        for (Tank3D tank : allTanks) if (tank != localPlayerTank && tank.isAlive()) alive++;
        return alive;
    }

    public int pendingWaveEnemies() { return pendingWave.size(); }

    public EncounterRun encounter() { return encounter; }
    public EnemyDirector.Metrics aiMetrics() { return director == null ? null : director.metrics(); }
    public EnemyDirector director() { return director; }
    public String lootTable(Tank3D tank) { return director == null ? "wreck" : director.loot(tank); }

    private void loadExplosionTextures() {
        List<Texture> loadedList = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            String path = String.format("Textures/Explosion/explosion%02d.png", i);
            try {
                TextureKey key = new TextureKey(path, false);
                Texture tex = assetManager.loadTexture(key);
                tex.setMagFilter(Texture.MagFilter.Bilinear);
                tex.setMinFilter(Texture.MinFilter.BilinearNearestMipMap);
                loadedList.add(tex);
            } catch (Exception ignored) {}
        }
        if (!loadedList.isEmpty()) {
            explosionTextures = loadedList.toArray(new Texture[0]);
        }
    }

    public WeaponRuntime weapons() { return weapons; }
    public float reloadProgress() { return weapons == null ? 1f : weapons.reload(); }
    public boolean hitConfirmed() { return hitFeedback > 0; }
    public boolean damageVisible() { return damageFeedback > 0; }
    public float damageBearing() { return damageBearing; }
    public int damageSequence() { return damageSequence; }

    public Tank3D getLocalPlayerTank() {
        return localPlayerTank;
    }

    public List<Tank3D> getAllTanks() {
        return allTanks;
    }
}
