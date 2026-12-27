package com.clubrank.logic.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.game.FifaGame;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.Tournament;

/** In these tests the id of a player is also their seed. */
class RoundRobinFormatTest {

    private static final Instant PLAYED = Instant.parse("2026-12-27T12:00:00Z");

    private final RoundRobinFormat format = new RoundRobinFormat();

    @Test
    void everyPairMeetsExactlyOnceAndNobodyPlaysTwiceInARound() {
        for (int entries = 2; entries <= 11; entries++) {
            Set<Set<Long>> pairs = new HashSet<>();
            List<Match> matches = new ArrayList<>();
            int rounds = 0;
            List<Pairing> round = format.createFirstRound(players(entries), List.of());
            while (!round.isEmpty()) {
                rounds++;
                Set<Long> busy = new HashSet<>();
                for (Pairing pairing : round) {
                    assertEquals(rounds, pairing.round());
                    List<Long> ids = pairing.participants().stream().map(Participant::id).toList();
                    assertTrue(busy.add(ids.get(0)) && busy.add(ids.get(1)), entries + " entries, round " + rounds);
                    assertTrue(pairs.add(Set.copyOf(ids)), entries + " entries, met twice: " + ids);
                    matches.add(match(pairing.round(), pairing.slot(), ids.get(0), ids.get(1), 1, 0));
                }
                round = format.nextRound(state(entries, matches));
            }
            assertEquals(entries * (entries - 1) / 2, pairs.size(), entries + " entries");
            // With an odd number somebody rests each time, so one round more is needed.
            assertEquals(entries % 2 == 0 ? entries - 1 : entries, rounds, entries + " entries");
        }
    }

    @Test
    void theFirstStaysAndTheOthersRotate() {
        assertEquals(List.of("1.0: 1-4", "1.1: 2-3"), text(format.createFirstRound(players(4), List.of())));

        List<Match> matches = new ArrayList<>(List.of(match(1, 0, 1, 4, 1, 0), match(1, 1, 2, 3, 1, 0)));
        assertEquals(List.of("2.0: 1-3", "2.1: 4-2"), text(format.nextRound(state(4, matches))));

        matches.add(match(2, 0, 1, 3, 1, 0));
        matches.add(match(2, 1, 4, 2, 1, 0));
        assertEquals(List.of("3.0: 1-2", "3.1: 3-4"), text(format.nextRound(state(4, matches))));
    }

    @Test
    void theNextRoundWaitsForEveryMatch() {
        List<Match> matches = List.of(match(1, 0, 1, 4, 1, 0), unplayed(1, 1, 2, 3));

        assertEquals(List.of(), format.nextRound(state(4, matches)));
    }

    @Test
    void aWinIsWorthThreePointsAndADrawOne() {
        // Player 4 has one win, player 1 two draws.
        List<Match> matches = List.of(
                match(1, 0, 1, 2, 0, 0),
                match(2, 0, 1, 3, 0, 0),
                match(3, 0, 4, 2, 1, 0));

        assertEquals(List.of("1: 4", "2: 1", "3: 3", "4: 2"), table(4, matches));
    }

    @Test
    void equalPointsAreDecidedByGoalDifference() {
        // Player 1 scored more goals, but player 2 has the better difference.
        List<Match> matches = List.of(match(1, 0, 1, 3, 4, 3), match(1, 1, 2, 4, 2, 0));

        assertEquals(List.of("1: 2", "2: 1", "3: 3", "4: 4"), table(4, matches));
    }

    @Test
    void thenByGoalsScored() {
        List<Match> matches = List.of(match(1, 0, 1, 3, 1, 0), match(1, 1, 2, 4, 3, 2));

        assertEquals(List.of("1: 2", "2: 1", "3: 4", "4: 3"), table(4, matches));
    }

    @Test
    void thenTheRankIsShared() {
        List<Match> matches = List.of(match(1, 0, 1, 3, 2, 0), match(1, 1, 2, 4, 2, 0));

        assertEquals(List.of("1: 1", "1: 2", "3: 3", "3: 4"), table(4, matches));
    }

    @Test
    void aMatchThatIsNotPlayedGivesNoPoints() {
        List<Match> matches = List.of(unplayed(1, 0, 1, 2));

        assertEquals(List.of("1: 1", "1: 2"), table(2, matches));
    }

    // "rank: id", from the top of the table.
    private List<String> table(int entries, List<Match> matches) {
        return format.standings(state(entries, matches)).stream()
                .map(standing -> standing.rank() + ": " + standing.participant().id())
                .toList();
    }

    private static List<String> text(List<Pairing> pairings) {
        return pairings.stream()
                .map(pairing -> pairing.round() + "." + pairing.slot() + ": "
                        + pairing.participants().get(0).id() + "-" + pairing.participants().get(1).id())
                .toList();
    }

    private static List<Participant> players(int count) {
        return LongStream.rangeClosed(1, count)
                .<Participant>mapToObj(id -> new Player(id, "P" + id, null, null))
                .toList();
    }

    private static TournamentState state(int entries, List<Match> matches) {
        Tournament tournament = new Tournament(1, "League", Mode.FIFA_1V1, FormatType.ROUND_ROBIN,
                SeedingType.CLUB_RATING, null, PLAYED);
        return new TournamentState(tournament, new FifaGame(), players(entries), matches);
    }

    private static Match match(int round, int slot, long first, long second, int firstGoals, int secondGoals) {
        return match(round, slot, PLAYED, side(first, firstGoals), side(second, secondGoals));
    }

    private static Match unplayed(int round, int slot, long first, long second) {
        return match(round, slot, null, side(first, null), side(second, null));
    }

    private static Match match(int round, int slot, Instant playedAt, MatchEntry first, MatchEntry second) {
        return new Match(10L * round + slot, 1L, Mode.FIFA_1V1, round, slot, null, playedAt,
                List.of(first, second));
    }

    private static MatchEntry side(long id, Integer goals) {
        return new MatchEntry(new Player(id, "P" + id, null, null), goals, null, List.of());
    }
}
