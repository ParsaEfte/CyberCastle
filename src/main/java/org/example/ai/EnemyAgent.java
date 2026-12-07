package org.example.ai;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import org.example.ai.EnemyRegistry.EliteKind;
import org.example.ai.EnemyRegistry.Style;
import org.example.ai.EnemyStateMachine.State;
import org.example.ai.navigation.NavigationGrid;
import org.example.arsenal.WeaponDefinition;
import org.example.arsenal.WeaponRuntime;
import org.example.audio.SoundManager.Cue;
import org.example.entities.Tank3D;
import org.example.gunner.AimResolver;
import org.example.gunner.TurretAim;
import org.example.items.ItemDefinition.Effect;
import org.example.items.ItemDefinition.EffectType;
import org.example.items.ItemEffects;
import org.example.items.TankStats;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class EnemyAgent {
    private final Tank3D tank;
    private final EnemyRegistry.Enemy definition;
    private final EnemyRegistry.Elite elite;
    private final EnemyRegistry.Boss bossDefinition;
    private final BossController boss;
    private final int squad;
    private final int index;
    private final EnemyDirector director;
    private final NavigationGrid grid;
    private final WeaponRuntime guns;
    private final Map<String, WeaponRuntime> specialGuns = new HashMap<>();
    private final TankStats base;
    private final ItemEffects effects = new ItemEffects();
    private final Perception perception = new Perception();
    private final EnemyStateMachine states;
    private final StuckRecovery stuck = new StuckRecovery();
    private final AimResolver rays = new AimResolver();

    private Tank3D target;
    private Vector3f goal;
    private Vector3f requested;
    private List<Vector3f> route = List.of();
    private int waypoint;
    private int seenDamage;
    private int strafe = 1;
    private float scan;
    private float decision;
    private float replan;
    private float reactionUntil;
    private float switchAt;
    private float nextShot;
    private float supportAt;
    private float lastDamage = Float.NEGATIVE_INFINITY;
    private float telegraphUntil;
    private float yaw;
    private float pitch;
    private float regenBudget = 1.4f;
    private boolean driving;
    private boolean warning;
    private float nextAlert;
    private long appliedEffectRevision = -1;
    private float appliedShield = -1;

    EnemyAgent(Tank3D tank, EnemyRegistry.Enemy definition, EnemyRegistry.Elite elite, EnemyRegistry.Boss boss,
               int squad, int index, EnemyDirector director, float time) {
        this.tank = tank;
        this.definition = definition;
        this.elite = elite;
        this.bossDefinition = boss;
        this.boss = boss == null ? null : new BossController(boss);
        this.index = index;
        this.squad = squad;
        this.director = director;
        states = new EnemyStateMachine(definition.transitionScale());
        grid = director.navigation.grid(tank.definition().chassis() == org.example.arsenal.TankDefinition.Chassis.TITAN);
        guns = new WeaponRuntime(definition.primary(), definition.secondary(), tank.definition().base());
        base = new TankStats(tank.definition().base().armor(), 1, 1, elite == null ? 1 : 1 + elite.damage(),
                elite == null ? 1 : elite.reload(), 1, 1, elite == null ? 0 : elite.shield());
        yaw = tank.getHullYaw();
        scan = time + index % 17 * 0.017f;
        decision = time + 0.15f + index % 13 * 0.033f;
        reactionUntil = time + reactionDelay();
        tank.setStats(base);
        if (boss != null) bossShield();
    }

    void update(float seconds, float now) {
        effects.update(seconds, tank.vitals());
        if (tank.hitSequence() != seenDamage) {
            seenDamage = tank.hitSequence();
            lastDamage = now;
            if (!perception.visible()) {
                perception.alert(tank.getPosition().add(tank.hitDirection().mult(8)), now, definition.memory() * 0.55f);
            }
            scan = Math.min(scan, now + 0.08f);
        }
        if (now >= scan) {
            scan = now + definition.perception() * director.difficulty.decisions();
            perceive(now);
        }

        if (boss != null && boss.health(tank.getHealth() / tank.vitals().maximum())) {
            tank.vitals().temporaryShield(0);
            director.combat.flash(tank.getCannonPivot(), boss.current().color(), 0.6f);
            director.combat.cue(Cue.PHASE, null);
            director.reinforce(boss.reinforcement(), tank.getPosition());
            if (!boss.exposed()) bossShield();
        }

        boolean canSee = perception.visible() && target != null && target.isAlive();
        warning = false;
        if (boss != null) {
            boolean winding = boss.windingUp();
            boss.update(seconds, canSee && !tank.empActive(), director.difficulty.bossCooldown());
            if (boss.windingUp() && !winding) {
                director.combat.flash(tank.getCannonPivot(), boss.current().color(), boss.current().windup());
                if (boss.current().special() == EnemyRegistry.Special.CRYO && !boss.exposed() && !tank.empActive()) bossShield();
            }
            warning = boss.windingUp() && target == director.combat.getLocalPlayerTank() && canSee;
        }

        if (tank.empActive()) {
            states.transition(State.DISABLED, now);
            telegraphUntil = 0;
        } else if (driving && stuck.update(seconds, true, tank.getPosition())) {
            states.transition(State.RECOVER, now);
            route = List.of();
            waypoint = 0;
            requested = null;
            director.paths.cancel(this);
            strafe = -strafe;
        } else {
            if (!driving) stuck.update(seconds, false, tank.getPosition());
            if (now >= decision) {
                decision = now + definition.decision() * director.difficulty.decisions();
                decide(now, canSee);
            }
        }

        applyEffects(seconds, now);
        guns.update(seconds, effects.amount(EffectType.ENERGY), tank.stats());
        for (var runtime : specialGuns.values()) runtime.update(seconds, effects.amount(EffectType.ENERGY), tank.stats());
        if (!tank.empActive() && canSee) fight(seconds, now);
        else {
            telegraphUntil = 0;
            rotateGun(seconds, tank.getHullYaw(), 0);
        }
        steer(now);
    }

    private float reactionDelay() { return definition.reaction() * director.difficulty.delay(); }

    private void perceive(float now) {
        boolean saw = perception.visible();
        Tank3D previous = target;
        if (previous != null && previous.isAlive() && !director.ally(this, previous) && visible(previous)) {
            see(previous, now, saw);
            return;
        }
        perception.loseSight();
        Tank3D player = director.combat.getLocalPlayerTank();
        Tank3D best = player != null && player.isAlive() && visible(player) ? player : null;
        if (!director.teams) {
            float square = best == null ? Float.POSITIVE_INFINITY : tank.getPosition().distanceSquared(player.getPosition());
            for (Tank3D candidate : director.combat.getAllTanks()) {
                if (candidate == tank || candidate == player || !candidate.isAlive() || director.ally(this, candidate)) continue;
                float distance = tank.getPosition().distanceSquared(candidate.getPosition());
                if (distance + 4f < square && visible(candidate)) {
                    best = candidate;
                    square = distance;
                }
            }
        }
        if (best != null) see(best, now, saw && previous == best);
        else {
            target = null;
            var allyAlert = director.squads.alert(squad, tank.getPosition(), detectionRadius() * 0.55f, now);
            if (allyAlert != null) perception.alert(allyAlert.location(), allyAlert.time(), SquadController.ALERT_MEMORY);
        }
    }

    private void see(Tank3D candidate, float now, boolean alreadySeen) {
        target = candidate;
        perception.observe(candidate.getPosition(), now, definition.memory());
        if (!alreadySeen) {
            reactionUntil = Math.max(now + reactionDelay(), nextAlert);
            if (now >= nextAlert) {
                director.combat.flash(tank.getCannonPivot(), "#F7B054", 0.26f);
                director.combat.cue(Cue.ALERT, tank.getPosition());
                nextAlert = now + definition.detectionCooldown();
            }
        }
        if (director.teams) director.squads.report(squad, tank.getPosition(), candidate.getPosition(), now);
    }

    private boolean visible(Tank3D other) {
        Vector3f eye = tank.getCannonPivot().add(0, 0.20f, 0);
        Vector3f point = other.getPosition().add(0, 0.52f, 0);
        float radius = definition.radius() * (elite == null ? 1 : elite.radius());
        return Perception.canSee(eye, tank.getForwardVector(), point, radius, definition.fov()) && lineOfSight(eye, point);
    }

    private boolean lineOfSight(Vector3f eye, Vector3f point) {
        Vector3f offset = point.subtract(eye);
        float length = offset.length();
        return length < 0.1f || !Float.isFinite(rays.distance(director.map.ballistics(), eye,
                offset.divideLocal(length), Math.max(0, length - 0.25f)));
    }

    private void decide(float now, boolean canSee) {
        Vector3f memory = perception.position(now);
        if (memory == null) {
            telegraphUntil = 0;
            boolean changed = states.transition(State.PATROL, now);
            if (states.state() != State.PATROL) return;
            if (changed || goal == null || close(goal, 2) || waypoint >= route.size()) {
                Vector3f patrol = choosePosition(tank.getPosition(), 7 + index % 3 * 3, 0, false, now);
                setGoal(patrol, now);
            }
            if (goal != null) requestRoute(now);
            return;
        }

        float health = tank.getHealth() / tank.vitals().maximum();
        float distance = tank.getPosition().distance(memory);
        boolean committedCombat = boss != null || definition.style() == Style.COMMAND;
        boolean pinned = !committedCombat && now - lastDamage < 1.1f && health < 0.60f;
        State next;
        if (!committedCombat && health < 0.28f && distance < 30f) next = State.RETREAT;
        else if (pinned && canSee) next = State.SEEK_COVER;
        else if (!canSee) next = State.INVESTIGATE;
        else if (distance > definition.preferred() * 1.20f && boss == null) next = State.PURSUE;
        else if (boss == null && (distance < definition.preferred() * 0.62f
                && definition.style() != Style.LINE || definition.style() == Style.RECON && now % 3f < 0.65f)) next = State.REPOSITION;
        else next = State.ENGAGE;
        boolean changed = states.transition(next, now);
        switch (states.state()) {
            case PURSUE -> setGoal(approach(memory), now);
            case INVESTIGATE -> {
                if (distance < 1.8f) {
                    if (changed || goal == null || close(goal, 2)) setGoal(choosePosition(memory, 5, 0, false, now), now);
                } else setGoal(memory, now);
            }
            case RETREAT, SEEK_COVER -> {
                if (changed || goal == null || close(goal, 2)) {
                    setGoal(choosePosition(tank.getPosition(), 8, TurretAim.bearing(tank.getPosition().subtract(memory)), true, now), now);
                }
            }
            case REPOSITION -> {
                if (changed || goal == null || close(goal, 2)) {
                    float direction = TurretAim.bearing(memory.subtract(tank.getPosition())) + strafe * FastMath.HALF_PI;
                    setGoal(choosePosition(tank.getPosition(), 6, direction, false, now), now);
                    strafe = -strafe;
                }
            }
            case ENGAGE, DISABLED, IDLE -> { if (changed) setGoal(null, now); }
            default -> { }
        }
        if (goal != null) requestRoute(now);
    }

    private Vector3f approach(Vector3f target) {
        Vector3f offset = tank.getPosition().subtract(target).setY(0);
        if (offset.lengthSquared() < 0.1f) return target;
        Vector3f direction = offset.normalizeLocal();
        float spacing = director.teams ? director.difficulty.formationSpacing() * ((index % 5) - 2) : 0;
        Vector3f point = target.add(direction.mult(Math.min(definition.preferred() * 0.78f, offsetDistance(target))));
        return point.addLocal(-direction.z * spacing, 0, direction.x * spacing);
    }

    private float offsetDistance(Vector3f target) {
        return Math.max(0, tank.getPosition().distance(target) - 2);
    }

    private Vector3f choosePosition(Vector3f center, float radius, float direction, boolean cover, float now) {
        Vector3f threat = cover ? perception.position(now) : null;
        int component = grid.component(grid.cellNear(tank.getPosition(), 3, 0, true));
        if (component == 0) return null;
        for (int ring = 0; ring < 3; ring++) {
            float distance = radius * (1f - 0.34f * ring);
            for (int i = 0; i < 8; i++) {
                float pivot = direction + (i % 2 == 0 ? 1 : -1) * (i / 2) * FastMath.QUARTER_PI;
                if (!cover && direction == 0) pivot += (index * 0.87f + i) % FastMath.TWO_PI;
                Vector3f desired = center.add(TurretAim.direction(pivot, 0).mult(distance));
                int cell = grid.cellNear(desired, 2, component, false);
                if (cell < 0) continue;
                Vector3f candidate = grid.position(cell);
                if (candidate.distanceSquared(tank.getPosition()) < 2.25f) continue;
                if (threat == null || !lineOfSight(candidate.add(0, 0.8f, 0), threat.add(0, 0.65f, 0))) return candidate;
            }
        }
        if (cover) return choosePosition(center, radius * 0.8f, direction, false, now);
        return null;
    }

    private void setGoal(Vector3f next, float now) {
        if (next != null && goal != null && goal.distanceSquared(next) < 6.25f) return;
        goal = next;
        if (next == null) {
            route = List.of();
            waypoint = 0;
            director.paths.cancel(this);
            requested = null;
        } else if (requested == null) replan = Math.min(replan, now);
    }

    private void requestRoute(float now) {
        if (now < replan || close(goal, 1.4f)) return;
        if (requested != null && requested.distanceSquared(goal) < 4f && waypoint < route.size()) return;
        requested = goal.clone();
        replan = now + 0.72f + (index % 7) * 0.049f;
        director.paths.request(this, grid, tank.getPosition(), goal, result -> {
            route = result;
            waypoint = 0;
        });
    }

    private boolean close(Vector3f point, float radius) {
        return point != null && tank.getPosition().distanceSquared(point) <= radius * radius;
    }

    private void steer(float now) {
        driving = false;
        boolean forward = false;
        boolean back = false;
        boolean left = false;
        boolean right = false;
        if (states.state() == State.RECOVER) {
            back = states.age(now) < 0.44f;
            left = strafe > 0;
            right = !left;
        } else if (states.state() != State.DISABLED && !(boss != null && boss.windingUp())) {
            while (waypoint < route.size() && close(route.get(waypoint), 1.12f)) {
                if (waypoint + 1 < route.size()
                        && !grid.direct(tank.getPosition(), route.get(waypoint + 1))
                        && !close(route.get(waypoint), 0.19f)) break;
                waypoint++;
            }
            Vector3f next = waypoint < route.size() ? route.get(waypoint) : null;
            if (next != null) {
                Vector3f offset = next.subtract(tank.getPosition()).setY(0);
                if (offset.lengthSquared() > 0.1f) {
                    Vector3f unit = offset.normalizeLocal();
                    Vector3f avoidance = avoid(unit);
                    float angle = TurretAim.normalize(TurretAim.bearing(avoidance) - tank.getHullYaw());
                    left = angle > 0.09f;
                    right = angle < -0.09f;
                    forward = Math.abs(angle) < 0.50f && avoidance.lengthSquared() > 0.05f;
                    driving = forward;
                }
            } else if (states.state() == State.ENGAGE && target != null) {
                // Keep the hull near the turret on tight approaches so the muzzle can clear walls.
                float angle = TurretAim.normalize(yaw - tank.getHullYaw());
                left = angle > 0.85f;
                right = angle < -0.85f;
            }
        }
        tank.setMovingForward(forward);
        tank.setMovingBackward(back);
        tank.setRotatingLeft(left);
        tank.setRotatingRight(right);
    }

    private Vector3f avoid(Vector3f direction) {
        Vector3f position = tank.getPosition();
        Vector3f result = direction.clone();
        Vector3f side = new Vector3f(direction.z, 0, -direction.x);
        for (Tank3D other : director.nearby.query(position, 3.7f)) {
            if (other == tank) continue;
            Vector3f offset = other.getPosition().subtract(position).setY(0);
            float square = offset.lengthSquared();
            if (square < 0.015f || square > 13f) continue;
            float distance = FastMath.sqrt(square);
            float approach = offset.dot(direction) / distance;
            if (approach < 0.52f) continue;
            float sign = offset.dot(side) > 0 ? -1 : 1;
            result.addLocal(side.mult(sign * (3.7f - distance) * 0.58f));
            if (distance < 1.65f) result.subtractLocal(direction.mult(0.65f));
        }
        return result;
    }

    private void applyEffects(float seconds, float now) {
        if (elite != null && elite.kind() == EliteKind.REGENERATING && now - lastDamage > 4f && tank.vitals().hurt() && regenBudget > 0) {
            float repair = Math.min(regenBudget, elite.regeneration() * seconds);
            tank.vitals().heal(repair);
            regenBudget -= repair;
        }
        if (boss == null && definition.chassisAbility() && perception.visible() && !tank.empActive()) {
            var power = tank.definition().ability().effect();
            if (effects.canActivate(power, tank.vitals())
                    && (power.type() == EffectType.SHIELD ? tank.vitals().hurt() : now - lastDamage < 3f)) {
                effects.activate(power, tank.vitals());
                director.combat.flash(tank.getCannonPivot(), "#72D8FF", 0.32f);
                if (power.type() == EffectType.SHIELD) director.combat.cue(Cue.SHIELD, tank.getPosition());
            }
        }
        if (definition.supportRange() > 0 && now >= supportAt && !tank.empActive()) support(now);
        float shield = boss != null && boss.exposed() ? 0 : base.shield();
        if (appliedEffectRevision != effects.revision() || appliedShield != shield) {
            tank.setStats(new TankStats(base.armor(), base.speed() + effects.amount(EffectType.BOOST), base.steering(), base.damage(),
                    Math.max(0.55f, base.reload() - effects.amount(EffectType.RELOAD)), base.traverse(), base.radar(), shield));
            appliedEffectRevision = effects.revision();
            appliedShield = shield;
        }
    }

    private void support(float now) {
        supportAt = now + 0.45f;
        var shield = new Effect(EffectType.SHIELD, 0.8f, 3.5f, definition.supportCooldown());
        for (Tank3D candidate : director.nearby.query(tank.getPosition(), definition.supportRange())) {
            EnemyAgent ally = director.member(candidate);
            if (ally == null || ally == this || ally.squad != squad || !candidate.isAlive()
                    || candidate.getPosition().distanceSquared(tank.getPosition()) > definition.supportRange() * definition.supportRange()
                    || !candidate.vitals().hurt() || !ally.effects.canActivate(shield, candidate.vitals())
                    || !lineOfSight(tank.getCannonPivot(), candidate.getCannonPivot())) continue;
            ally.effects.activate(shield, candidate.vitals());
            supportAt = now + definition.supportCooldown();
            director.combat.flash(candidate.getCannonPivot(), "#78EFCB", 0.46f);
            director.combat.cue(Cue.SHIELD, candidate.getPosition());
            return;
        }
    }

    private void bossShield() {
        if (boss.current().special() == EnemyRegistry.Special.OVERDRIVE) return;
        var shield = new Effect(EffectType.SHIELD, 0.9f, 5f, 8f);
        if (effects.canActivate(shield, tank.vitals())) {
            effects.activate(shield, tank.vitals());
            director.combat.cue(Cue.SHIELD, tank.getPosition());
        }
    }

    private void fight(float seconds, float now) {
        Vector3f center = perception.position(now).add(0, 0.47f, 0);
        Vector3f delta = center.subtract(tank.getCannonPivot());
        float distance = delta.length();
        if (boss == null && now >= switchAt && (guns.readiness() == WeaponRuntime.Readiness.OVERHEATED
                || guns.readiness() == WeaponRuntime.Readiness.LOW_ENERGY && guns.alternate().energy() == 0
                || definition.style() == Style.ROCKET && distance < 7f && guns.current() == definition.primary()
                || definition.style() == Style.ROCKET && distance >= 13f && guns.current() == definition.secondary())) {
            guns.switchWeapon();
            switchAt = now + 3f;
        }
        float desiredYaw = TurretAim.bearing(delta);
        float desiredPitch = FastMath.atan2(delta.y, (float) Math.hypot(delta.x, delta.z));
        rotateGun(seconds, desiredYaw, desiredPitch);
        boolean aligned = Math.abs(TurretAim.normalize(desiredYaw - yaw)) <= 0.07f && Math.abs(desiredPitch - pitch) <= 0.09f;
        if (boss != null && boss.released()) {
            var special = specialGuns.computeIfAbsent(boss.current().weapon(), id ->
                    new WeaponRuntime(director.registry.weapon(id), director.registry.weapon("autocannon"), tank.definition().base()));
            if (aligned && now >= reactionUntil && distance <= special.current().range() * 0.9f
                    && special.readiness() == WeaponRuntime.Readiness.READY) fire(special, distance, true);
            nextShot = now + 1.4f;
            return;
        }

        if (boss != null && boss.windingUp()) return;
        if (now < reactionUntil || now < nextShot || distance > guns.current().range() * 0.9f
                || states.state() == State.RECOVER || !director.squads.mayFire(squad, now, director.difficulty.attackSlots())
                || guns.readiness() != WeaponRuntime.Readiness.READY) return;
        if (definition.style() == Style.SNIPER) {
            if (telegraphUntil == 0) {
                telegraphUntil = now + 0.70f;
                director.combat.flash(tank.getCannonPivot(), "#FFB369", 0.70f);
            }
            warning = target == director.combat.getLocalPlayerTank();
            if (now < telegraphUntil) return;
        }
        if (!aligned) return;
        if (fire(guns, distance, false)) {
            float interval = definition.attackInterval();
            nextShot = now + (target == director.combat.getLocalPlayerTank() ? interval : interval * (0.84f / 1.24f))
                    * director.difficulty.delay() + director.random.nextFloat(0.16f, 0.48f);
            telegraphUntil = 0;
        }
    }

    private boolean fire(WeaponRuntime runtime, float distance, boolean special) {
        if (!target.isAlive() || !lineOfSight(tank.getCannonPivot(), target.getPosition().add(0, 0.55f, 0))) return false;
        tank.setWeaponShape(runtime.current());
        float spread = definition.accuracy() * director.difficulty.accuracy() * FastMath.DEG_TO_RAD;
        Vector3f direction = TurretAim.direction(yaw + director.random.nextFloat(-1, 1) * spread,
                pitch + director.random.nextFloat(-1, 1) * spread * 0.42f);
        float damage = special ? definition.damage() * 0.95f : definition.damage();
        for (Tank3D other : director.nearby.query(tank.getPosition(), Math.min(distance, 18f))) {
            if (other == tank || !director.ally(this, other) || !other.isAlive()) continue;
            if (org.example.entities.Bullet3D.tankHitDistance(tank.getMuzzlePosition(), direction,
                    other.getPosition().add(0, 0.4f, 0)) < distance - 1f) return false;
        }
        if (director.combat.fireEnemy(tank, direction, runtime, damage * director.difficulty.damage(),
                special && boss.current().special() == EnemyRegistry.Special.SHOCKWAVE ? 0.62f : effects.amount(EffectType.EXPLOSIVE),
                effects.amount(EffectType.ENERGY) + (special && boss.current().special() == EnemyRegistry.Special.OVERDRIVE ? 0.25f : 0))) {
            director.squads.fired(squad);
            return true;
        }
        return false;
    }

    private void rotateGun(float seconds, float desiredYaw, float desiredPitch) {
        float step = tank.effective().traverse() * FastMath.DEG_TO_RAD * seconds * 0.43f * tank.controlMultiplier();
        yaw = TurretAim.normalize(yaw + Math.clamp(TurretAim.normalize(desiredYaw - yaw), -step, step));
        var baseStats = tank.definition().base();
        pitch = Math.clamp(pitch + Math.clamp(desiredPitch - pitch, -step * 0.62f, step * 0.62f),
                baseStats.minPitch() * FastMath.DEG_TO_RAD, baseStats.maxPitch() * FastMath.DEG_TO_RAD);
        tank.setGunAim(yaw, pitch);
    }

    void destroy(float now) { states.transition(State.DESTROYED, now); tank.clearDriveInput(); }
    public int squad() { return squad; }
    BossController boss() { return boss; }
    public boolean elite() { return elite != null; }
    public Tank3D tank() { return tank; }
    public String label() { return bossDefinition != null ? bossDefinition.label()
            : (elite == null ? "" : elite.label() + " ") + definition.label(); }
    String loot() { return elite == null ? definition.loot() : elite.loot(); }
    String warning() { return warning ? label() + (boss == null ? "  /  CHARGING SHOT" : "  /  " + boss.current().special()) : ""; }
    public State state() { return states.state(); }
    public List<Vector3f> route() { return route; }
    public float detectionRadius() { return definition.radius() * (elite == null ? 1 : elite.radius()); }
    public Vector3f rememberedTarget(float now) { return perception.position(now); }
    public boolean visible() { return perception.visible(); }
}
