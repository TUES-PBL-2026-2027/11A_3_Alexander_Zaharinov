package com.clubrank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class ParticipantTest {

    private final Player ana = new Player(1, "Ana", null, null);
    private final Player boris = new Player(2, "Boris", null, null);

    @Test
    void aPlayerCompetesAsThemselves() {
        assertEquals("Ana", ana.displayName());
        assertEquals(List.of(1L), ana.competitorIds());
    }

    @Test
    void aTeamIsRatedAsOne() {
        Team team = new Team(10, GameType.CS2, "Wolves", List.of(ana, boris));

        assertEquals("Wolves", team.displayName());
        assertEquals(List.of(10L), team.competitorIds());
    }

    @Test
    void aLineupPassesRatingsToEveryPlayer() {
        Lineup lineup = new Lineup(20, List.of(ana, boris));

        assertEquals("Ana & Boris", lineup.displayName());
        assertEquals(List.of(1L, 2L), lineup.competitorIds());
    }
}
