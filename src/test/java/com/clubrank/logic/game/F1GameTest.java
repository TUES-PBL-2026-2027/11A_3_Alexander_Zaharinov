package com.clubrank.logic.game;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.clubrank.data.TeamRepository;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.F1Stats;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SideResult;
import com.clubrank.model.Team;

/** The drivers 1, 2 and 3 are entered in the race. */
class F1GameTest {

    private final TeamRepository teams = mock(TeamRepository.class);
    private final F1Game game = new F1Game(teams);
    private final Match unplayed = race(absent(1), absent(2), absent(3));

    @Test
    void aRaceWithOneDriverMissingIsAccepted() {
        assertDoesNotThrow(() -> check(driver(1, 2, 1), driver(2, 1, 2), absent(3)));
        assertDoesNotThrow(() -> check(driver(1, 2, 1), driver(2, 1, 2)));
    }

    @Test
    void aRaceNeedsTwoDriversListedOnce() {
        assertRefused(driver(1, 1, 1), absent(2), absent(3));
        assertRefused(driver(1, 1, 1), driver(1, 2, 2));
        assertRefused(driver(1, 1, 1), driver(4, 2, 2));
    }

    @Test
    void positionsAreOneToNWithoutRepeats() {
        assertRefused(driver(1, 1, 1), driver(2, 1, 2));
        assertRefused(driver(1, 1, 1), driver(2, 2, 1));
        assertRefused(driver(1, 1, 1), driver(2, 2, 3));
        assertRefused(driver(1, 3, 1), driver(2, 2, 2));
    }

    @Test
    void whoDidNotFinishIsPlacedAfterTheFinishers() {
        assertDoesNotThrow(() -> check(driver(1, 1, 1), stats(2, new F1Stats(null, 2, 2, null, null, 0, 0, true))));
        assertRefused(stats(1, new F1Stats(null, 1, 1, null, null, 0, 0, true)), driver(2, 2, 2));
    }

    @Test
    void thereAreNoScoresAndTimesAndCountsMustMakeSense() {
        MatchEntry second = driver(2, 2, 2);

        assertRefused(new MatchEntry(player(1), 3, null, driver(1, 1, 1).appearances()), second);
        assertRefused(stats(1, new F1Stats(null, 1, 1, 0, null, 0, 0, false)), second);
        assertRefused(stats(1, new F1Stats(null, 1, 1, null, -1, 0, 0, false)), second);
        assertRefused(stats(1, new F1Stats(null, 1, 1, null, null, -1, 0, false)), second);
        assertRefused(stats(1, new F1Stats(null, 1, 1, null, null, 0, -1, false)), second);
        assertRefused(stats(1, null), second);
    }

    @Test
    void theCurrentTeamIsFilledInAndAGivenOneMustBeAnF1Team() {
        when(teams.findByPlayer(1, GameType.F1)).thenReturn(Optional.of(new Team(50, GameType.F1, "Red", List.of())));
        when(teams.findById(60)).thenReturn(Optional.of(new Team(60, GameType.CS2, "Wolves", List.of())));

        assertEquals(50L, teamAfterCompleting(unplayed, null));
        assertThrows(InvalidInputException.class, () -> teamAfterCompleting(unplayed, 60L));
        assertThrows(InvalidInputException.class, () -> teamAfterCompleting(unplayed, 99L));
    }

    @Test
    void aCorrectionKeepsTheTeamOfThatDayEvenWhenItWasNone() {
        when(teams.findByPlayer(1, GameType.F1)).thenReturn(Optional.of(new Team(50, GameType.F1, "Red", List.of())));

        assertEquals(null, teamAfterCompleting(race(driver(1, 1, 1), driver(2, 2, 2)), null));
    }

    private Long teamAfterCompleting(Match before, Long givenTeam) {
        Appearance appearance = new Appearance(1, new F1Stats(givenTeam, 1, 1, null, null, 0, 0, false));
        SideResult result = new SideResult(1, null, null, List.of(appearance));
        return ((F1Stats) game.completeResult(before, List.of(result)).get(0).appearances().get(0).stats()).teamId();
    }

    private void check(MatchEntry... sides) {
        game.validate(unplayed, race(sides), false);
    }

    private void assertRefused(MatchEntry... sides) {
        assertThrows(InvalidInputException.class, () -> check(sides));
    }

    private static Match race(MatchEntry... sides) {
        return new Match(1, 1L, Mode.F1_RACE, 1, 0, 1L, Instant.parse("2026-12-27T12:00:00Z"), List.of(sides));
    }

    private static MatchEntry driver(long id, int grid, int finish) {
        return stats(id, new F1Stats(null, grid, finish, 5_400_000, 90_000, 1, 0, false));
    }

    private static MatchEntry stats(long id, F1Stats stats) {
        return new MatchEntry(player(id), null, null, List.of(new Appearance(id, stats)));
    }

    private static MatchEntry absent(long id) {
        return new MatchEntry(player(id), null, null, List.of());
    }

    private static Player player(long id) {
        return new Player(id, "P" + id, null, null);
    }
}
