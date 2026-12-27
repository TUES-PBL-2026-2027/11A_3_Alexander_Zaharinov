package com.clubrank.logic.game;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;

class FifaGameTest {

    private final FifaGame game = new FifaGame();

    private final Player ana = new Player(1, "Ana", null, null);
    private final Player boris = new Player(2, "Boris", null, null);
    private final Player vera = new Player(3, "Vera", null, null);

    private final Match unplayed = match(entry(ana, null), entry(boris, null));

    @Test
    void knowsItsTypeModesAndFormats() {
        assertEquals(GameType.FIFA, game.type());
        assertEquals(Set.of(Mode.FIFA_1V1, Mode.FIFA_2V2, Mode.FIFA_3V3, Mode.FIFA_4V4), game.modes());
        assertEquals(Set.of(FormatType.KNOCKOUT, FormatType.ROUND_ROBIN), game.allowedFormats());
    }

    @Test
    void acceptsANormalResultWithStats() {
        assertAccepted(match(
                entry(ana, 3, null, new FifaStats(3, 0, 5, 8.5)),
                entry(boris, 1, null, new FifaStats(1, 0, 2, 6.0))));
    }

    @Test
    void statsMayBeMissing() {
        assertAccepted(match(entry(ana, 2), entry(boris, 0)));
    }

    @Test
    void needsExactlyTwoSides() {
        assertRefused(match(entry(ana, 1)));
        assertRefused(match(entry(ana, 1), entry(boris, 0), entry(vera, 0)));
        // The right two players, but one of them twice: only the count is wrong.
        assertRefused(match(entry(ana, 2), entry(ana, 1), entry(boris, 0)));
    }

    @Test
    void sidesMustBeTheOnesInTheMatch() {
        assertRefused(match(entry(ana, 1), entry(vera, 0)));
        assertRefused(match(entry(ana, 1), entry(ana, 0)));
    }

    @Test
    void sidesMayBeGivenInAnyOrder() {
        assertAccepted(match(entry(boris, 1), entry(ana, 0)));
    }

    @Test
    void scoresAreRequiredAndNotNegative() {
        assertRefused(match(entry(ana, null), entry(boris, 1)));
        assertRefused(match(entry(ana, 1), entry(boris, null)));
        assertRefused(match(entry(ana, -1), entry(boris, 1)));
    }

    @Test
    void aDrawIsFineWhenNoWinnerIsNeeded() {
        assertDoesNotThrow(() -> game.validate(unplayed, match(entry(ana, 2), entry(boris, 2)), false));
    }

    @Test
    void aKnockoutDrawNeedsTwoDifferentPenaltyScores() {
        assertAccepted(match(penalties(ana, 1, 5), penalties(boris, 1, 4)));

        assertRefused(match(entry(ana, 1), entry(boris, 1)));
        assertRefused(match(penalties(ana, 1, 5), entry(boris, 1)));
        assertRefused(match(entry(ana, 1), penalties(boris, 1, 5)));
        assertRefused(match(penalties(ana, 1, 4), penalties(boris, 1, 4)));
        assertRefused(match(penalties(ana, 1, -1), penalties(boris, 1, 4)));
        assertRefused(match(penalties(ana, 1, 4), penalties(boris, 1, -1)));
    }

    @Test
    void penaltiesAreNotAllowedAfterAWin() {
        assertRefused(match(penalties(ana, 2, 5), penalties(boris, 1, 4)));
        assertRefused(match(penalties(ana, 2, 5), entry(boris, 1)));
    }

    @Test
    void penaltiesAreNotAllowedWhenNoWinnerIsNeeded() {
        Match draw = match(penalties(ana, 1, 5), penalties(boris, 1, 4));

        assertThrows(InvalidInputException.class, () -> game.validate(unplayed, draw, false));
    }

    @Test
    void ownGoalsAreAllowed() {
        assertAccepted(match(entry(ana, 3, null, new FifaStats(1, 0, 4, null)), entry(boris, 0)));
    }

    @Test
    void aPlayerCannotHaveMoreGoalsThanTheSide() {
        assertRefused(match(entry(ana, 1, null, new FifaStats(2, 0, 4, null)), entry(boris, 0)));
    }

    @Test
    void goalsCannotBeMoreThanShots() {
        assertAccepted(match(entry(ana, 2, null, new FifaStats(2, 0, 2, null)), entry(boris, 0)));
        assertRefused(match(entry(ana, 2, null, new FifaStats(2, 0, 1, null)), entry(boris, 0)));
    }

    @Test
    void countsCannotBeNegative() {
        assertRefused(match(entry(ana, 1, null, new FifaStats(-1, 0, 2, null)), entry(boris, 0)));
        assertRefused(match(entry(ana, 1, null, new FifaStats(1, -1, 2, null)), entry(boris, 0)));
        assertRefused(match(entry(ana, 0, null, new FifaStats(0, 0, -1, null)), entry(boris, 0)));
    }

    @Test
    void matchRatingIsFromZeroToTenOrMissing() {
        assertAccepted(match(entry(ana, 0, null, new FifaStats(0, 0, 0, 0.0)),
                entry(boris, 1, null, new FifaStats(0, 0, 0, 10.0))));
        assertAccepted(match(entry(ana, 1, null, new FifaStats(0, 0, 0, null)), entry(boris, 0)));

        assertRefused(match(entry(ana, 1, null, new FifaStats(0, 0, 0, -0.1)), entry(boris, 0)));
        assertRefused(match(entry(ana, 1, null, new FifaStats(0, 0, 0, 10.1)), entry(boris, 0)));
        assertRefused(match(entry(ana, 1, null, new FifaStats(0, 0, 0, Double.NaN)), entry(boris, 0)));
    }

    @Test
    void theAppearancesAreExactlyThePlayersOfTheSide() {
        MatchEntry nobody = new MatchEntry(ana, 1, null, List.of());
        MatchEntry stranger = new MatchEntry(ana, 1, null, List.of(new Appearance(vera.id(), null)));
        MatchEntry twice = new MatchEntry(ana, 1, null,
                List.of(new Appearance(ana.id(), null), new Appearance(ana.id(), null)));

        assertRefused(match(nobody, entry(boris, 0)));
        assertRefused(match(stranger, entry(boris, 0)));
        assertRefused(match(twice, entry(boris, 0)));
    }

    @Test
    void theHigherScoreWinsTheDuel() {
        MatchEntry winner = entry(ana, 2);
        MatchEntry loser = entry(boris, 1);

        assertEquals(1.0, game.duel(winner, loser));
        assertEquals(0.0, game.duel(loser, winner));
        assertEquals(Optional.of(winner), game.winner(match(loser, winner)));
    }

    @Test
    void aDrawHasNoWinner() {
        assertEquals(0.5, game.duel(entry(ana, 1), entry(boris, 1)));
        assertEquals(Optional.empty(), game.winner(match(entry(ana, 1), entry(boris, 1))));
    }

    @Test
    void penaltiesDecideALevelScore() {
        MatchEntry winner = penalties(ana, 1, 5);
        MatchEntry loser = penalties(boris, 1, 4);

        assertEquals(1.0, game.duel(winner, loser));
        assertEquals(0.0, game.duel(loser, winner));
        assertEquals(Optional.of(winner), game.winner(match(winner, loser)));
    }

    @Test
    void anUnplayedMatchHasNoWinner() {
        assertEquals(Optional.empty(), game.winner(unplayed));
    }

    private void assertAccepted(Match after) {
        assertDoesNotThrow(() -> game.validate(unplayed, after, true));
    }

    private void assertRefused(Match after) {
        assertThrows(InvalidInputException.class, () -> game.validate(unplayed, after, true));
    }

    private static Match match(MatchEntry... entries) {
        return new Match(1, null, Mode.FIFA_1V1, null, null, null, null, List.of(entries));
    }

    private static MatchEntry entry(Player player, Integer score) {
        return entry(player, score, null, null);
    }

    private static MatchEntry penalties(Player player, int score, int penaltyScore) {
        return entry(player, score, penaltyScore, null);
    }

    private static MatchEntry entry(Player player, Integer score, Integer penaltyScore, FifaStats stats) {
        return new MatchEntry(player, score, penaltyScore, List.of(new Appearance(player.id(), stats)));
    }
}
