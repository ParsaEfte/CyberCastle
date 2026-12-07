package org.example.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BattleInputTest {

    @Test
    void tacticalTransitionClearsHeldDriveAndFireAndRequiresFreshInput() {
        BattleInput input = new BattleInput();
        input.move(0, true);
        input.fire();
        input.transition(true);
        assertTrue(input.tactical());
        assertFalse(input.held(0));
        input.fire();
        assertFalse(input.consumeFire());
        input.move(0, true);
        input.transition(false);
        assertFalse(input.tactical());
        assertFalse(input.held(0));
        assertFalse(input.consumeFire());
        input.fire();
        assertTrue(input.consumeFire());
        assertFalse(input.consumeFire());
    }
}
