package com.clubrank.logic.format;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.game.FifaGame;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.Tournament;

/** In these tests the id of a player is also their seed, so "1-4" reads as seed 1 against seed 4. */
class KnockoutFormatTest {

    private final KnockoutFormat format = new KnockoutFormat();

    @Test
    void firstRoundForEachNumberOfEntries() {
        assertEquals(List.of("1.0: 1-2"), firstRound(2));
        assertEquals(List.of("1.1: 2-3"), firstRound(3));
        assertEquals(List.of("1.0: 1-4", "1.1: 2-3"), firstRound(4));
        assertEquals(List.of("1.1: 4-5"), firstRound(5));
        assertEquals(List.of("1.1: 4-5", "1.3: 3-6"), firstRound(6));
        assertEquals(List.of("1.0: 1-8", "1.1: 4-5", "1.2: 2-7", "1.3: 3-6"), firstRound(8));
    }

    @Test
    void theNextRoundWaitsForEveryMatch() {
        List<Match> matches = start(4);
        assertEquals(List.of(), next(4, matches));

        play(matches, 1, 0, 1);
        assertEquals(List.of(), next(4, matches));

        play(matches, 1, 1, 3);
        assertEquals(List.of("2.0: 1-3"), next(4, matches));
    }

    @Test
    void byesGoStraightToTheSecondRound() {
        List<Match> three = start(3);
        play(three, 1, 1, 2);
        assertEquals(List.of("2.0: 1-2"), next(3, three));

        List<Match> five = start(5);
        play(five, 1, 1, 5);
        assertEquals(List.of("2.0: 1-5", "2.1: 2-3"), next(5, five));

        List<Match> six = start(6);
        play(six, 1, 1, 4);
        play(six, 1, 3, 6);
        assertEquals(List.of("2.0: 1-4", "2.1: 2-6"), next(6, six));
    }

    @Test
    void nothingFollowsTheFinal() {
        List<Match> matches = start(2);
        play(matches, 1, 0, 2);

        assertEquals(List.of(), next(2, matches));
    }

    @Test
    void standingsAreChampionFirstAndLosersOfARoundShareARank() {
        List<Match> matches = start(5);
        play(matches, 1, 1, 4);
        add(matches, format.nextRound(state(5, matches)));
        play(matches, 2, 0, 4);
        play(matches, 2, 1, 2);
        add(matches, format.nextRound(state(5, matches)));
        play(matches, 3, 0, 2);

        assertEquals(List.of("1: 2", "2: 4", "3: 1", "3: 3", "5: 5"), standings(5, matches));
    }

    @Test
    void thoseStillInShareTheFirstRank() {
        List<Match> matches = start(4);
        play(matches, 1, 0, 4);

        assertEquals(List.of("1: 2", "1: 3", "1: 4", "4: 1"), standings(4, matches));
    }

    @Test
    void theWinnerCanChangeOnlyUntilTheNextMatchIsPlayed() {
        List<Match> matches = start(4);
        play(matches, 1, 0, 1);
        play(matches, 1, 1, 2);
        add(matches, format.nextRound(state(4, matches)));
        Match otherWinner = played(matches.get(0), 4);

        assertDoesNotThrow(() -> format.checkCorrection(state(4, matches), otherWinner));

        play(matches, 2, 0, 1);
        assertThrows(ConflictException.class, () -> format.checkCorrection(state(4, matches), otherWinner));
        assertDoesNotThrow(() -> format.checkCorrection(state(4, matches), played(matches.get(0), 1)));
    }

    private List<String> firstRound(int entries) {
        return describe(format.createFirstRound(players(entries), List.of()));
    }

    private List<String> next(int entries, List<Match> matches) {
        return describe(format.nextRound(state(entries, matches)));
    }

    private List<String> standings(int entries, List<Match> matches) {
        return format.standings(state(entries, matches)).stream()
                .map(standing -> standing.rank() + ": " + standing.participant().id())
                .toList();
    }

    private List<Match> start(int entries) {
        List<Match> matches = new ArrayList<>();
        add(matches, format.createFirstRound(players(entries), List.of()));
        return matches;
    }

    private static void add(List<Match> matches, List<Pairing> pairings) {
        for (Pairing pairing : pairings) {
            List<MatchEntry> sides = pairing.participants().stream()
                    .map(participant -> new MatchEntry(participant, null, null, List.of()))
                    .toList();
            matches.add(new Match(matches.size() + 1, 1L, Mode.FIFA_1V1, pairing.round(), pairing.slot(),
                    null, null, sides));
        }
    }

    private static void play(List<Match> matches, int round, int slot, long winner) {
        for (int i = 0; i < matches.size(); i++) {
            Match match = matches.get(i);
            if (match.round() == round && match.slot() == slot) {
                matches.set(i, played(match, winner));
                return;
            }
        }
        throw new AssertionError("No match in round " + round + ", slot " + slot);
    }

    private static Match played(Match match, long winner) {
        List<MatchEntry> sides = match.entries().stream()
                .map(side -> new MatchEntry(side.participant(), side.participant().id() == winner ? 1 : 0,
                        null, List.of()))
                .toList();
        return new Match(match.id(), match.tournamentId(), match.mode(), match.round(), match.slot(), null,
                Instant.EPOCH, sides);
    }

    private static TournamentState state(int entries, List<Match> matches) {
        Tournament cup = new Tournament(1, "Cup", Mode.FIFA_1V1, FormatType.KNOCKOUT,
                SeedingType.CLUB_RATING, null, Instant.EPOCH);
        return new TournamentState(cup, new FifaGame(), players(entries), matches);
    }

    private static List<Participant> players(int count) {
        return LongStream.rangeClosed(1, count)
                .<Participant>mapToObj(id -> new Player(id, "P" + id, null, null))
                .toList();
    }

    private static List<String> describe(List<Pairing> pairings) {
        return pairings.stream()
                .map(pairing -> pairing.round() + "." + pairing.slot() + ": "
                        + pairing.participants().get(0).id() + "-" + pairing.participants().get(1).id())
                .toList();
    }
}
