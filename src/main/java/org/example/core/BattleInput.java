package org.example.core;

final class BattleInput {

    private final boolean[] keys = new boolean[8];
    private boolean tactical;
    private boolean fire;

    void transition(boolean tactical) {
        this.tactical = tactical;
        java.util.Arrays.fill(keys, false);
        fire = false;
    }

    void move(int direction, boolean pressed) { keys[direction] = pressed; }
    boolean held(int direction) { return keys[direction]; }
    boolean tactical() { return tactical; }

    void fire() {
        if (!tactical) fire = true;
    }

    boolean consumeFire() {
        boolean pressed = fire;
        fire = false;
        return pressed;
    }
}
