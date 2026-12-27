package com.clubrank.logic.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.game.FifaGame;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.RatingChange;

class EloCalculatorTest {

    private final EloCalculator elo = new EloCalculator();

    private final Player ana = new Player(1, "Ana", null, null);
    private final Player boris = new Player(2, "Boris", null, null);

    @Test
    void equalPlayersMove16Points() {
        assertChanges(1000, 1000, 1, 0, 16);
    }

    @Test
    void aDrawBetweenEqualPlayersChangesNothing() {
        assertChanges(1000, 1000, 1, 1, 0);
    }

    @Test
    void beatingAWeakerPlayerGivesLess() {
        assertChanges(1016, 1000, 1, 0, 15.26);
    }

    @Test
    void beatingAStrongerPlayerGivesMore() {
        assertChanges(1000, 1016, 1, 0, 16.74);
        assertChanges(1000, 1100, 1, 0, 20.48);
    }

    @Test
    void aPenaltyWinCountsAsAFullWin() {
        Match match = match(
                new MatchEntry(ana, 1, 5, List.of()),
                new MatchEntry(boris, 1, 4, List.of()));

        List<RatingChange> changes = elo.calculate(match, new FifaGame(), new RatingTable(Map.of()));

        assertEquals(List.of(
                new RatingChange(7, 1, 1000, 1016),
                new RatingChange(7, 2, 1000, 984)), changes);
    }

    @Test
    void calculatingDoesNotChangeTheTable() {
        RatingTable table = new RatingTable(Map.of());
        Match match = match(
                new MatchEntry(ana, 1, null, List.of()),
                new MatchEntry(boris, 0, null, List.of()));

        elo.calculate(match, new FifaGame(), table);

        assertEquals(1000.0, table.of(ana));
        assertEquals(1000.0, table.of(boris));
    }

    // Checks both sides: what the first one wins, the second one loses.
    private void assertChanges(double ratingA, double ratingB, int scoreA, int scoreB, double changeA) {
        Match match = match(
                new MatchEntry(ana, scoreA, null, List.of()),
                new MatchEntry(boris, scoreB, null, List.of()));
        RatingTable table = new RatingTable(Map.of(ana.id(), ratingA, boris.id(), ratingB));

        List<RatingChange> changes = elo.calculate(match, new FifaGame(), table);

        assertEquals(2, changes.size());
        assertChange(changes.get(0), ana.id(), ratingA, changeA);
        assertChange(changes.get(1), boris.id(), ratingB, -changeA);
    }

    private void assertChange(RatingChange change, long id, double before, double expected) {
        assertEquals(7, change.matchId());
        assertEquals(id, change.participantId());
        assertEquals(before, change.ratingBefore());
        // Compared to the cent, because that is what the database keeps.
        assertEquals(Math.round((before + expected) * 100) / 100.0, change.ratingAfter());
    }

    private static Match match(MatchEntry... entries) {
        return new Match(7, null, Mode.FIFA_1V1, null, null, null, null, List.of(entries));
    }
}
