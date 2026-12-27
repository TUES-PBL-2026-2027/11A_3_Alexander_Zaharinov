package com.clubrank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ModeTest {

    @Test
    void everyModeKnowsItsGameAndSideSize() {
        assertMode(Mode.FIFA_1V1, GameType.FIFA, 1);
        assertMode(Mode.FIFA_2V2, GameType.FIFA, 2);
        assertMode(Mode.FIFA_3V3, GameType.FIFA, 3);
        assertMode(Mode.FIFA_4V4, GameType.FIFA, 4);
        assertMode(Mode.CS2_5V5, GameType.CS2, 5);
        assertMode(Mode.F1_RACE, GameType.F1, 1);
    }

    @Test
    void onlyCs2AndF1HaveTeams() {
        assertFalse(GameType.FIFA.hasTeams());
        assertTrue(GameType.CS2.hasTeams());
        assertTrue(GameType.F1.hasTeams());
    }

    private void assertMode(Mode mode, GameType game, int sideSize) {
        assertEquals(game, mode.game());
        assertEquals(sideSize, mode.sideSize());
    }
}
