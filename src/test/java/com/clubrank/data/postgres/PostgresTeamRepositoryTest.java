package com.clubrank.data.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.data.PlayerRepository;
import com.clubrank.data.TeamRepository;
import com.clubrank.model.GameType;
import com.clubrank.model.Player;
import com.clubrank.model.Team;

class PostgresTeamRepositoryTest extends PostgresTest {

    @Autowired
    private TeamRepository teams;

    @Autowired
    private PlayerRepository players;

    @Test
    void savesAnEmptyTeamAndReadsItBack() {
        Team wolves = teams.create(GameType.CS2, "Wolves");

        Team expected = new Team(wolves.id(), GameType.CS2, "Wolves", List.of());
        assertEquals(expected, wolves);
        assertEquals(expected, teams.findById(wolves.id()).orElseThrow());
    }

    @Test
    void rosterChangesAreSaved() {
        Team wolves = teams.create(GameType.CS2, "Wolves");
        Player boris = players.create("Boris", null, null);
        Player ana = players.create("Ana", 80, null);

        teams.addPlayer(wolves.id(), boris.id());
        teams.addPlayer(wolves.id(), ana.id());
        assertEquals(List.of(ana, boris), teams.findById(wolves.id()).orElseThrow().players());

        teams.removePlayer(wolves.id(), boris.id());
        assertEquals(List.of(ana), teams.findById(wolves.id()).orElseThrow().players());
    }

    @Test
    void renames() {
        Team wolves = teams.create(GameType.CS2, "Wolves");

        teams.rename(wolves.id(), "Bears");

        assertEquals("Bears", teams.findById(wolves.id()).orElseThrow().name());
    }

    @Test
    void findsByNameInOneGameOnly() {
        Team cs2 = teams.create(GameType.CS2, "Wolves");
        Team f1 = teams.create(GameType.F1, "Wolves");

        assertEquals(cs2, teams.findByName(GameType.CS2, "Wolves").orElseThrow());
        assertEquals(f1, teams.findByName(GameType.F1, "Wolves").orElseThrow());
        assertTrue(teams.findByName(GameType.CS2, "Bears").isEmpty());
    }

    @Test
    void findsThePlayersTeamForAGameWithTheWholeRoster() {
        Team wolves = teams.create(GameType.CS2, "Wolves");
        Player ana = players.create("Ana", null, null);
        Player boris = players.create("Boris", null, null);
        teams.addPlayer(wolves.id(), ana.id());
        teams.addPlayer(wolves.id(), boris.id());

        Team found = teams.findByPlayer(boris.id(), GameType.CS2).orElseThrow();

        assertEquals(List.of(ana, boris), found.players());
        assertTrue(teams.findByPlayer(boris.id(), GameType.F1).isEmpty());
    }

    @Test
    void listsEveryTeamIncludingEmptyOnes() {
        Team wolves = teams.create(GameType.CS2, "Wolves");
        Team bears = teams.create(GameType.F1, "Bears");
        Player ana = players.create("Ana", null, null);
        teams.addPlayer(wolves.id(), ana.id());

        assertEquals(List.of(bears, new Team(wolves.id(), GameType.CS2, "Wolves", List.of(ana))),
                teams.findAll());
    }
}
