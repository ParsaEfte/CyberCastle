package org.example.ai;

public final class EnemyStateMachine {
    public enum State { IDLE, PATROL, INVESTIGATE, PURSUE, ENGAGE, REPOSITION, SEEK_COVER, RECOVER, RETREAT, DISABLED, DESTROYED }

    private State state = State.IDLE;
    private final float cooldownScale;
    private float entered;
    private float locked;

    public EnemyStateMachine() { this(1); }

    EnemyStateMachine(float cooldownScale) { this.cooldownScale = cooldownScale; }

    public boolean transition(State next, float now) {
        if (state == next || state == State.DESTROYED) return false;
        boolean interrupt = next == State.DESTROYED || next == State.DISABLED || next == State.RECOVER;
        if (!interrupt && now < locked) return false;
        if (state == State.RECOVER && now - entered < 0.85f && !interrupt) return false;
        state = next;
        entered = now;
        locked = now + cooldownScale * switch (next) {
            case REPOSITION, SEEK_COVER, RETREAT -> 0.85f;
            case ENGAGE, PURSUE, INVESTIGATE, PATROL -> 0.45f;
            default -> 0.25f;
        };
        return true;
    }

    public State state() { return state; }
    public float age(float now) { return now - entered; }
}
