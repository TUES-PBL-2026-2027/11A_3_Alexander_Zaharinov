package com.clubrank.logic.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.clubrank.logic.game.FifaGame;
import com.clubrank.logic.game.Game;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.FifaStats;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.RecordType;

/** "holder match value" describes a record. Players are named by their id. */
class RecordBookTest {

    private final RecordBook book = new RecordBook(new FifaGame());

    @Test
    void aBetterValueTakesTheRecord() {
        book.add(match(1, side(1, 2, 7.0), side(2, 0, 6.0)));
        book.add(match(2, side(3, 4, 9.0), side(4, 1, 6.0)));

        assertEquals(List.of("3 in 2: 4.0"), records(RecordType.MOST_GOALS));
        assertEquals(List.of("3 in 2: 3.0"), records(RecordType.BIGGEST_WIN_MARGIN));
        assertEquals(List.of("3 in 2: 9.0"), records(RecordType.HIGHEST_MATCH_RATING));
    }

    @Test
    void whoeverOnlyEqualsItLaterDoesNotGetIt() {
        book.add(match(1, side(1, 3, null), side(2, 0, null)));
        book.add(match(2, side(3, 3, null), side(4, 0, null)));

        assertEquals(List.of("1 in 1: 3.0"), records(RecordType.MOST_GOALS));
        assertEquals(List.of("1 in 1: 3.0"), records(RecordType.BIGGEST_WIN_MARGIN));
    }

    @Test
    void thoseWhoReachItInTheSameMatchShareIt() {
        book.add(match(1, side(1, 2, 8.0), side(2, 2, 8.0)));

        assertEquals(List.of("1 in 1: 2.0", "2 in 1: 2.0"), records(RecordType.MOST_GOALS));
        assertEquals(List.of("1 in 1: 8.0", "2 in 1: 8.0"), records(RecordType.HIGHEST_MATCH_RATING));
    }

    @Test
    void zeroIsNeverARecord() {
        book.add(match(1, side(1, 0, null), side(2, 0, null)));

        assertEquals(List.of(), book.records());
    }

    @Test
    void aDrawEndsAWinStreak() {
        book.add(match(1, side(1, 1, null), side(2, 0, null)));
        book.add(match(2, side(1, 1, null), side(2, 1, null)));
        book.add(match(3, side(1, 1, null), side(2, 0, null)));

        // Without the draw player 1 would have 2 in a row.
        assertEquals(List.of("1 in 1: 1.0"), records(RecordType.LONGEST_WIN_STREAK));

        book.add(match(4, side(1, 1, null), side(2, 0, null)));
        assertEquals(List.of("1 in 4: 2.0"), records(RecordType.LONGEST_WIN_STREAK));
    }

    @Test
    void aPenaltyWinCountsForTheStreakButHasNoMargin() {
        MatchEntry winner = new MatchEntry(player(1), 0, 5, List.of());
        MatchEntry loser = new MatchEntry(player(2), 0, 4, List.of());

        book.add(match(1, winner, loser));

        assertEquals(List.of("1 in 1: 1.0"), records(RecordType.LONGEST_WIN_STREAK));
        assertEquals(List.of(), records(RecordType.BIGGEST_WIN_MARGIN));
    }

    // FIFA has no lap times, so a made-up game gives them.
    @Test
    void aLowerLapTimeIsBetterAndAPersonalBestIsPerPlayerAndTrack() {
        Game laps = mock(Game.class);
        Match first = match(1);
        Match second = match(2);
        when(laps.recordCandidates(first)).thenReturn(List.of(
                lap(RecordType.LAP_RECORD, 10, 1, 1, 90_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 1, 1, 90_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 2, 1, 95_000)));
        when(laps.recordCandidates(second)).thenReturn(List.of(
                lap(RecordType.LAP_RECORD, 10, 2, 2, 89_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 1, 2, 91_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 2, 2, 89_000),
                lap(RecordType.PERSONAL_BEST_LAP, 11, 1, 2, 80_000)));
        RecordBook lapBook = new RecordBook(laps);

        lapBook.add(first);
        lapBook.add(second);

        assertEquals(List.of(
                lap(RecordType.LAP_RECORD, 10, 2, 2, 89_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 1, 1, 90_000),
                lap(RecordType.PERSONAL_BEST_LAP, 10, 2, 2, 89_000),
                lap(RecordType.PERSONAL_BEST_LAP, 11, 1, 2, 80_000)),
                lapBook.records());
    }

    private List<String> records(RecordType type) {
        return book.records().stream()
                .filter(record -> record.type() == type)
                .map(record -> record.participantId() + " in " + record.matchId() + ": " + record.value())
                .toList();
    }

    private static ClubRecord lap(RecordType type, long track, long player, long match, double time) {
        return new ClubRecord(type, Mode.F1_RACE, track, player, match, time);
    }

    private static Match match(long id, MatchEntry... sides) {
        return new Match(id, 1L, Mode.FIFA_1V1, 1, 0, null, Instant.parse("2026-12-27T12:00:00Z"),
                List.of(sides));
    }

    private static MatchEntry side(long id, int goals, Double rating) {
        return new MatchEntry(player(id), goals, null,
                List.of(new Appearance(id, new FifaStats(goals, 0, goals, rating))));
    }

    private static Player player(long id) {
        return new Player(id, "P" + id, null, null);
    }
}
