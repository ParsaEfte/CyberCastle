package org.example.ai;

import com.jme3.collision.CollisionResults;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.Spatial;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.util.GameLogger;

import java.util.List;
import java.util.Random;

public class TankAIController {

    private static final float VISION_RANGE = 45.0f;
    private static final float TARGET_MEMORY_DURATION = 3.0f;
    private static final float PREFERRED_COMBAT_DISTANCE = 7.0f;
    private static final float WALL_AVOID_DISTANCE = 2.8f;
    private static final float SIDE_AVOID_DISTANCE = 1.7f;
    private static final float AIM_DOT_THRESHOLD = 0.97f;
    private static final float FIRE_DOT_THRESHOLD = 0.985f;
    private static final float MIN_SHOOT_INTERVAL = 1.25f;
    private static final float MAX_SHOOT_INTERVAL = 2.1f;
    private static final float STUCK_SAMPLE_INTERVAL = 0.75f;
    private static final float STUCK_DISTANCE = 0.12f;
    private static final float RECOVERY_DURATION = 0.9f;

    private final Tank3D aiTank;
    private final TankCombatManager combatManager;
    private final Random random = new Random();

    private AIState currentState = AIState.PATROL;
    private Tank3D currentTarget;
    private Vector3f lastKnownTargetPosition;
    private float targetMemoryTimer;

    private float shootTimer;
    private float nextShotDelay;
    private float steerCooldown;
    private boolean forceTurnRight;

    private float patrolDecisionTimer;
    private float patrolTurnTimer;
    private boolean patrolTurnRight;

    private final Vector3f lastMovementSample;
    private float movementSampleTimer;
    private float recoveryTimer;
    private boolean recoveryTurnRight;
    private boolean attemptingMovement;

    private enum AIState {
        PATROL,
        PURSUE,
        ENGAGE,
        RECOVER
    }

    public TankAIController(Tank3D aiTank, TankCombatManager combatManager) {
        this.aiTank = aiTank;
        this.combatManager = combatManager;
        this.forceTurnRight = random.nextBoolean();
        this.patrolTurnRight = random.nextBoolean();
        this.lastMovementSample = aiTank.getPosition().clone();
        this.nextShotDelay = randomShotDelay();
        this.patrolDecisionTimer = randomPatrolDecisionDelay();
    }

    public void update(float tpf, List<Tank3D> allTanks, Spatial wallsNode) {
        clearControls();

        if (!aiTank.isAlive()) {
            currentTarget = null;
            lastKnownTargetPosition = null;
            attemptingMovement = false;
            return;
        }

        shootTimer += tpf;
        steerCooldown = Math.max(0f, steerCooldown - tpf);
        patrolDecisionTimer -= tpf;
        patrolTurnTimer = Math.max(0f, patrolTurnTimer - tpf);
        targetMemoryTimer = Math.max(0f, targetMemoryTimer - tpf);

        Vector3f aiPosition = aiTank.getPosition();
        Vector3f forward = horizontalUnit(aiTank.getForwardVector());
        Vector3f right = horizontalUnit(
                aiTank.getTankNode().getLocalRotation().getRotationColumn(0)
        );

        float forwardObstacle = checkRayDistance(aiPosition, forward, wallsNode);
        float leftObstacle = checkRayDistance(
                aiPosition,
                horizontalUnit(forward.subtract(right)),
                wallsNode
        );
        float rightObstacle = checkRayDistance(
                aiPosition,
                horizontalUnit(forward.add(right)),
                wallsNode
        );

        updateStuckDetection(tpf, aiPosition, leftObstacle, rightObstacle);
        attemptingMovement = false;
        updateTarget(allTanks, wallsNode, aiPosition);

        if (recoveryTimer > 0f) {
            currentState = AIState.RECOVER;
            recoveryTimer = Math.max(0f, recoveryTimer - tpf);
            recoverFromObstacle();
        } else if (avoidImmediateObstacle(forwardObstacle, leftObstacle, rightObstacle)) {
            // Navigation takes priority so chasing cannot pin the tank against a wall.
        } else if (currentState == AIState.ENGAGE && currentTarget != null) {
            engageTarget(aiPosition, forward, right, wallsNode);
        } else if (currentState == AIState.PURSUE && lastKnownTargetPosition != null) {
            pursueLastKnownPosition(aiPosition, forward, right);
        } else {
            currentState = AIState.PATROL;
            patrol(leftObstacle, rightObstacle);
        }

    }

    private void updateTarget(List<Tank3D> allTanks, Spatial wallsNode, Vector3f aiPosition) {
        Tank3D visibleTarget = findVisibleTarget(allTanks, wallsNode, aiPosition);

        if (visibleTarget != null) {
            currentTarget = visibleTarget;
            lastKnownTargetPosition = visibleTarget.getPosition().clone();
            targetMemoryTimer = TARGET_MEMORY_DURATION;
            currentState = AIState.ENGAGE;
            return;
        }

        if (currentTarget != null
                && currentTarget.isAlive()
                && lastKnownTargetPosition != null
                && targetMemoryTimer > 0f) {
            currentState = AIState.PURSUE;
            return;
        }

        currentTarget = null;
        lastKnownTargetPosition = null;
        currentState = AIState.PATROL;
    }

    private void engageTarget(Vector3f aiPosition, Vector3f forward, Vector3f right, Spatial wallsNode) {
        Vector3f targetPosition = currentTarget.getPosition();
        Vector3f toTarget = horizontalUnit(targetPosition.subtract(aiPosition));
        float distance = aiPosition.distance(targetPosition);
        float forwardDot = forward.dot(toTarget);
        float rightDot = right.dot(toTarget);

        steerToward(forwardDot, rightDot);
        if (distance > PREFERRED_COMBAT_DISTANCE && forwardDot > 0.45f) {
            moveForward();
        }

        if (forwardDot >= FIRE_DOT_THRESHOLD
                && shootTimer >= nextShotDelay
                && hasClearLineOfSight(aiPosition, targetPosition, wallsNode)) {
            shootTimer = 0f;
            nextShotDelay = randomShotDelay();
            combatManager.spawnBullet(aiTank.getMuzzlePosition(), aiTank.getForwardVector(), aiTank);
            GameLogger.combat("AI_FIRE", aiTank.getName() + " fired at " + currentTarget.getName());
        }
    }

    private void pursueLastKnownPosition(Vector3f aiPosition, Vector3f forward, Vector3f right) {
        Vector3f offset = lastKnownTargetPosition.subtract(aiPosition);
        offset.setY(0f);

        if (offset.lengthSquared() < 2.25f) {
            targetMemoryTimer = 0f;
            currentTarget = null;
            lastKnownTargetPosition = null;
            currentState = AIState.PATROL;
            patrol(Float.MAX_VALUE, Float.MAX_VALUE);
            return;
        }

        Vector3f direction = offset.normalizeLocal();
        float forwardDot = forward.dot(direction);
        steerToward(forwardDot, right.dot(direction));
        if (forwardDot > 0.3f) {
            moveForward();
        }
    }

    private void steerToward(float forwardDot, float rightDot) {
        if (forwardDot >= AIM_DOT_THRESHOLD) {
            aiTank.setRotatingLeft(false);
            aiTank.setRotatingRight(false);
        } else if (rightDot > 0f) {
            aiTank.setRotatingRight(true);
        } else {
            aiTank.setRotatingLeft(true);
        }
    }

    private boolean avoidImmediateObstacle(float forwardDistance, float leftDistance, float rightDistance) {
        if (forwardDistance < WALL_AVOID_DISTANCE) {
            if (steerCooldown <= 0f) {
                forceTurnRight = chooseRightTurn(leftDistance, rightDistance);
                steerCooldown = 0.55f + random.nextFloat() * 0.35f;
            }
            turn(forceTurnRight);
            return true;
        }

        if (leftDistance < SIDE_AVOID_DISTANCE) {
            moveForward();
            turn(true);
            return true;
        }

        if (rightDistance < SIDE_AVOID_DISTANCE) {
            moveForward();
            turn(false);
            return true;
        }

        return false;
    }

    private void patrol(float leftObstacle, float rightObstacle) {
        moveForward();

        if (patrolDecisionTimer <= 0f) {
            patrolDecisionTimer = randomPatrolDecisionDelay();
            if (random.nextFloat() < 0.45f) {
                patrolTurnTimer = 0.25f + random.nextFloat() * 0.45f;
                patrolTurnRight = chooseRightTurn(leftObstacle, rightObstacle);
            }
        }

        if (patrolTurnTimer > 0f) {
            turn(patrolTurnRight);
        }
    }

    private void updateStuckDetection(
            float tpf,
            Vector3f currentPosition,
            float leftObstacle,
            float rightObstacle
    ) {
        movementSampleTimer += tpf;
        if (movementSampleTimer < STUCK_SAMPLE_INTERVAL) {
            return;
        }

        float distanceMoved = currentPosition.distance(lastMovementSample);
        if (attemptingMovement && distanceMoved < STUCK_DISTANCE && recoveryTimer <= 0f) {
            recoveryTimer = RECOVERY_DURATION;
            recoveryTurnRight = chooseRightTurn(leftObstacle, rightObstacle);
        }

        lastMovementSample.set(currentPosition);
        movementSampleTimer = 0f;
    }

    private void recoverFromObstacle() {
        aiTank.setMovingBackward(true);
        attemptingMovement = true;
        turn(recoveryTurnRight);
    }

    private Tank3D findVisibleTarget(List<Tank3D> allTanks, Spatial wallsNode, Vector3f aiPosition) {
        if (isVisibleTarget(currentTarget, wallsNode, aiPosition)) {
            return currentTarget;
        }

        Tank3D nearest = null;
        float nearestDistanceSquared = VISION_RANGE * VISION_RANGE;

        for (Tank3D tank : allTanks) {
            if (tank == aiTank || !tank.isAlive()) {
                continue;
            }

            float distanceSquared = aiPosition.distanceSquared(tank.getPosition());
            if (distanceSquared <= nearestDistanceSquared
                    && hasClearLineOfSight(aiPosition, tank.getPosition(), wallsNode)) {
                nearest = tank;
                nearestDistanceSquared = distanceSquared;
            }
        }
        return nearest;
    }

    private boolean isVisibleTarget(Tank3D target, Spatial wallsNode, Vector3f aiPosition) {
        return target != null
                && target.isAlive()
                && aiPosition.distanceSquared(target.getPosition()) <= VISION_RANGE * VISION_RANGE
                && hasClearLineOfSight(aiPosition, target.getPosition(), wallsNode);
    }

    private float checkRayDistance(Vector3f origin, Vector3f direction, Spatial wallsNode) {
        if (wallsNode == null) {
            return Float.MAX_VALUE;
        }

        Ray ray = new Ray(origin.add(0f, 0.45f, 0f), direction);
        CollisionResults results = new CollisionResults();
        wallsNode.collideWith(ray, results);
        return results.size() > 0
                ? results.getClosestCollision().getDistance()
                : Float.MAX_VALUE;
    }

    private boolean hasClearLineOfSight(Vector3f start, Vector3f target, Spatial wallsNode) {
        if (wallsNode == null) {
            return true;
        }

        Vector3f direction = target.subtract(start);
        float distance = direction.length();
        if (distance == 0f) {
            return true;
        }

        Ray ray = new Ray(start.add(0f, 0.5f, 0f), direction.normalizeLocal());
        CollisionResults results = new CollisionResults();
        wallsNode.collideWith(ray, results);
        return results.size() == 0 || results.getClosestCollision().getDistance() >= distance;
    }

    private Vector3f horizontalUnit(Vector3f vector) {
        vector.setY(0f);
        return vector.lengthSquared() > 0f ? vector.normalizeLocal() : Vector3f.UNIT_Z.clone();
    }

    private boolean chooseRightTurn(float leftDistance, float rightDistance) {
        if (leftDistance == rightDistance || Math.abs(leftDistance - rightDistance) < 0.15f) {
            return random.nextBoolean();
        }
        return rightDistance > leftDistance;
    }

    private void turn(boolean right) {
        aiTank.setRotatingRight(right);
        aiTank.setRotatingLeft(!right);
    }

    private void moveForward() {
        aiTank.setMovingForward(true);
        attemptingMovement = true;
    }

    private void clearControls() {
        aiTank.setMovingForward(false);
        aiTank.setMovingBackward(false);
        aiTank.setRotatingLeft(false);
        aiTank.setRotatingRight(false);
    }

    private float randomShotDelay() {
        return MIN_SHOOT_INTERVAL + random.nextFloat() * (MAX_SHOOT_INTERVAL - MIN_SHOOT_INTERVAL);
    }

    private float randomPatrolDecisionDelay() {
        return 1.4f + random.nextFloat() * 2.0f;
    }
}
