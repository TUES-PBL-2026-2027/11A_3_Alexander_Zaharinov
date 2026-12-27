package com.clubrank.logic.game;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.Cs2Stats;
import com.clubrank.model.FifaStats;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.PlayerStats;
import com.clubrank.model.Team;

/** Team 100 has the players 1 to 6, team 200 the players 11 to 15. */
class Cs2GameTest {

    private final Cs2Game game = new Cs2Game();

    private final Team wolves = team(100, 1, 6);
    private final Team bears = team(200, 11, 15);
    private final Match unplayed = match(entry(wolves, null, List.of()), entry(bears, null, List.of()));

    @Test
    void aNormalResultIsAccepted() {
        assertDoesNotThrow(() -> check(side(wolves, 13, 1, 2, 3, 4, 5), side(bears, 7, 11, 12, 13, 14, 15)));
    }

    @Test
    void thereAreNoDrawsInAnyFormat() {
        Match draw = match(side(wolves, 12, 1, 2, 3, 4, 5), side(bears, 12, 11, 12, 13, 14, 15));

        assertThrows(InvalidInputException.class, () -> game.validate(unplayed, draw, true));
        assertThrows(InvalidInputException.class, () -> game.validate(unplayed, draw, false));
    }

    @Test
    void thereAreNoPenalties() {
        MatchEntry withPenalties = new MatchEntry(wolves, 13, 5, appearances(null, 1, 2, 3, 4, 5));

        assertThrows(InvalidInputException.class,
                () -> check(withPenalties, side(bears, 7, 11, 12, 13, 14, 15)));
    }

    @Test
    void eachSideHasExactlyFiveDifferentPlayersOfItsTeam() {
        MatchEntry other = side(bears, 7, 11, 12, 13, 14, 15);

        assertThrows(InvalidInputException.class, () -> check(side(wolves, 13, 1, 2, 3, 4), other));
        assertThrows(InvalidInputException.class, () -> check(side(wolves, 13, 1, 2, 3, 4, 5, 6), other));
        assertThrows(InvalidInputException.class, () -> check(side(wolves, 13, 1, 2, 3, 4, 4), other));
        assertThrows(InvalidInputException.class, () -> check(side(wolves, 13, 1, 2, 3, 4, 11), other));
    }

    @Test
    void whoeverPlayedInTheMatchMayStayAfterLeavingTheTeam() {
        // Player 7 is not in the team any more.
        Match before = match(side(wolves, 13, 1, 2, 3, 4, 7), side(bears, 7, 11, 12, 13, 14, 15));
        Match corrected = match(side(wolves, 13, 1, 2, 3, 4, 7), side(bears, 9, 11, 12, 13, 14, 15));

        assertDoesNotThrow(() -> game.validate(before, corrected, true));
        assertThrows(InvalidInputException.class, () -> game.validate(unplayed, corrected, true));
    }

    @Test
    void nobodyCanPlayOnBothSides() {
        // Player 7 played for the wolves in this match and has moved to the bears since.
        Team bearsNow = new Team(200, GameType.CS2, "Bears",
                List.of(player(7), player(11), player(12), player(13), player(14)));
        Match before = match(side(wolves, 13, 1, 2, 3, 4, 7), side(bearsNow, 7, 11, 12, 13, 14, 15));
        Match both = match(side(wolves, 13, 1, 2, 3, 4, 7), side(bearsNow, 7, 7, 11, 12, 13, 14));

        assertThrows(InvalidInputException.class, () -> game.validate(before, both, true));
    }

    @Test
    void theStatsMustMakeSense() {
        assertRefused(new Cs2Stats(-1, 0, 0, 80, 40, 0));
        assertRefused(new Cs2Stats(0, -1, 0, 80, 40, 0));
        assertRefused(new Cs2Stats(0, 0, -1, 80, 40, 0));
        assertRefused(new Cs2Stats(0, 0, 0, 80, 40, -1));
        assertRefused(new Cs2Stats(0, 0, 0, -0.1, 40, 0));
        assertRefused(new Cs2Stats(0, 0, 0, Double.NaN, 40, 0));
        assertRefused(new Cs2Stats(0, 0, 0, 80, -0.1, 0));
        assertRefused(new Cs2Stats(0, 0, 0, 80, 100.1, 0));
        assertRefused(new FifaStats(1, 0, 1, null));
    }

    @Test
    void aFifaMatchRefusesCs2Stats() {
        Player ana = player(1);
        Player boris = player(2);
        Match before = match(new MatchEntry(ana, null, null, List.of()),
                new MatchEntry(boris, null, null, List.of()));
        Match after = match(new MatchEntry(ana, 1, null, appearances(new Cs2Stats(1, 1, 1, 1, 1, 1), 1)),
                new MatchEntry(boris, 0, null, appearances(null, 2)));

        assertThrows(InvalidInputException.class, () -> new FifaGame().validate(before, after, true));
    }

    @Test
    void theKdStatisticIsAllKillsDividedByAllDeaths() {
        List<PlayerStats> two = List.of(new Cs2Stats(10, 0, 0, 80, 40, 0), new Cs2Stats(2, 4, 0, 90, 50, 0));

        assertEquals(3.0, stat("K/D", two));
        assertEquals(12.0, stat("kills", two));
        assertEquals(85.0, stat("average ADR", two));
        assertEquals(45.0, stat("average headshot %", two));
        // One match without a death counts as one death.
        assertEquals(10.0, ((Cs2Stats) two.get(0)).kd());
    }

    private double stat(String name, List<PlayerStats> stats) {
        return game.statTypes().stream()
                .filter(type -> type.name().equals(name))
                .findFirst()
                .orElseThrow()
                .of(stats)
                .orElseThrow();
    }

    private void assertRefused(PlayerStats stats) {
        MatchEntry side = new MatchEntry(wolves, 13, null, appearances(stats, 1, 2, 3, 4, 5));

        assertThrows(InvalidInputException.class, () -> check(side, side(bears, 7, 11, 12, 13, 14, 15)),
                () -> "accepted " + stats);
    }

    private void check(MatchEntry first, MatchEntry second) {
        game.validate(unplayed, match(first, second), true);
    }

    private static Match match(MatchEntry first, MatchEntry second) {
        return new Match(1, 1L, Mode.CS2_5V5, 1, 0, null, Instant.parse("2026-12-27T12:00:00Z"),
                List.of(first, second));
    }

    private static MatchEntry side(Team team, int rounds, long... players) {
        return entry(team, rounds, appearances(null, players));
    }

    private static MatchEntry entry(Team team, Integer rounds, List<Appearance> appearances) {
        return new MatchEntry(team, rounds, null, appearances);
    }

    private static List<Appearance> appearances(PlayerStats stats, long... players) {
        List<Appearance> appearances = new ArrayList<>();
        for (long player : players) {
            appearances.add(new Appearance(player, stats));
        }
        return appearances;
    }

    private static Team team(long id, long firstPlayer, long lastPlayer) {
        return new Team(id, GameType.CS2, "Team " + id,
                LongStream.rangeClosed(firstPlayer, lastPlayer).mapToObj(Cs2GameTest::player).toList());
    }

    private static Player player(long id) {
        return new Player(id, "P" + id, null, null);
    }
}
