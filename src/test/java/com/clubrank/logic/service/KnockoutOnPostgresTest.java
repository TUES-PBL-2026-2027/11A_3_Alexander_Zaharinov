package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.clubrank.PostgresTest;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.events.TournamentProgressor;
import com.clubrank.model.Appearance;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

/** Whole knockouts, through the real services, listeners and database. */
class KnockoutOnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    // The real listener, which one test can make fail.
    @MockitoSpyBean
    private TournamentProgressor progressor;

    @Test
    void aFourPlayerKnockoutIsPlayedToTheEnd() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan");
        Tournament cup = knockout(ids);
        assertEquals(2, tournaments.matches(cup.id()).size());

        win(cup, 1, 0, ids.get(0));
        assertEquals(2, tournaments.matches(cup.id()).size());
        win(cup, 1, 1, ids.get(2));
        win(cup, 2, 0, ids.get(2));

        assertEquals(3, tournaments.matches(cup.id()).size());
        assertEquals(List.of("1 Cora", "2 Ana", "3 Boris", "3 Dan"), standings(cup));
        // Cora beat Boris and then Ana, who were both at the same rating as her before.
        assertEquals(Map.of("Ana", "1000.00", "Boris", "984.00", "Cora", "1032.00", "Dan", "984.00"),
                currentRatings());
    }

    @Test
    void aFivePlayerKnockoutIsPlayedToTheEnd() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan", "Eva");
        Tournament cup = knockout(ids);
        assertEquals(1, tournaments.matches(cup.id()).size());

        win(cup, 1, 1, ids.get(4));
        win(cup, 2, 0, ids.get(0));
        win(cup, 2, 1, ids.get(1));
        win(cup, 3, 0, ids.get(1));

        assertEquals(4, tournaments.matches(cup.id()).size());
        assertEquals(List.of("1 Boris", "2 Ana", "3 Cora", "3 Eva", "5 Dan"), standings(cup));
    }

    @Test
    void correctingBeforeTheNextMatchIsPlayedChangesTheOpponentThere() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        Tournament cup = knockout(ids);
        win(cup, 1, 1, ids.get(1));
        assertEquals(List.of(ids.get(0), ids.get(1)), sides(match(cup, 2, 0)));

        correct(cup, 1, 1, ids.get(2));

        assertEquals(List.of(ids.get(0), ids.get(2)), sides(match(cup, 2, 0)));
        assertEquals(2, tournaments.matches(cup.id()).size());
    }

    @Test
    void changingTheWinnerAfterTheNextMatchIsPlayedIsRefusedAndNothingChanges() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        Tournament cup = knockout(ids);
        win(cup, 1, 1, ids.get(1));
        win(cup, 2, 0, ids.get(0));
        List<Object> before = everythingSaved();

        assertThrows(ConflictException.class, () -> correct(cup, 1, 1, ids.get(2)));

        assertEquals(before, everythingSaved());
    }

    @Test
    void theScoreCanChangeWhenTheWinnerStaysTheSame() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        Tournament cup = knockout(ids);
        win(cup, 1, 1, ids.get(1));
        win(cup, 2, 0, ids.get(0));
        Match semi = match(cup, 1, 1);

        matches.correctResult(semi.id(), List.of(
                side(ids.get(1), 7, null, new FifaStats(6, 1, 9, 9.5)),
                side(ids.get(2), 2, null, null)));

        Match saved = match(cup, 1, 1);
        assertEquals(semi.playedAt(), saved.playedAt());
        assertEquals(7, saved.entries().get(0).score());
        assertEquals(new FifaStats(6, 1, 9, 9.5), saved.entries().get(0).appearances().get(0).stats());
    }

    @Test
    void aCorrectionGivesTheSameRatingsAsIfTheRightResultWasEnteredAtTheStart() {
        // The right result was there from the beginning.
        playSeveralMatches(true);
        List<Map<String, Object>> expected = ratingRows();
        emptyAllTables();

        // The first match is entered wrong, more is played, and only then it is corrected.
        Tournament first = playSeveralMatches(false);
        assertNotEquals(expected, ratingRows());
        correct(first, 1, 0, match(first, 1, 0).entries().get(0).participant().id());

        // RESTART IDENTITY gives both runs the same ids, so every row can be compared.
        assertEquals(expected, ratingRows());
    }

    @Test
    void whenAListenerFailsNothingIsSaved() {
        List<Long> ids = createPlayers("Ana", "Boris");
        Tournament cup = knockout(ids);
        List<Object> before = everythingSaved();
        doThrow(new IllegalStateException("boom")).when(progressor).onResultRecorded(any());

        assertThrows(IllegalStateException.class, () -> win(cup, 1, 0, ids.get(0)));

        assertEquals(before, everythingSaved());
    }

    // A final between two players, then a knockout in which both of them play again.
    private Tournament playSeveralMatches(boolean firstMatchIsRight) {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan");
        Tournament first = knockout(ids.subList(0, 2));
        win(first, 1, 0, firstMatchIsRight ? ids.get(0) : ids.get(1));

        Tournament second = knockout(ids);
        win(second, 1, 0, ids.get(0));
        win(second, 1, 1, ids.get(1));
        win(second, 2, 0, ids.get(1));
        return first;
    }

    private List<Long> createPlayers(String... names) {
        List<Long> ids = new ArrayList<>();
        for (String name : names) {
            ids.add(players.create(name, null, null).id());
        }
        return ids;
    }

    // Nobody here has an in-game rating, so the seeds stay in the order of signing up. These tests name
    // matches by their place in the bracket, which the club rating would change after the first results.
    private Tournament knockout(List<Long> ids) {
        return tournaments.create("Cup", Mode.FIFA_1V1, FormatType.KNOCKOUT, SeedingType.IN_GAME_RATING, ids);
    }

    private Match match(Tournament cup, int round, int slot) {
        return tournaments.matches(cup.id()).stream()
                .filter(match -> match.round() == round && match.slot() == slot)
                .findFirst()
                .orElseThrow();
    }

    private void win(Tournament cup, int round, int slot, long winner) {
        Match match = match(cup, round, slot);
        matches.recordResult(match.id(), oneNil(match, winner));
    }

    private void correct(Tournament cup, int round, int slot, long winner) {
        Match match = match(cup, round, slot);
        matches.correctResult(match.id(), oneNil(match, winner));
    }

    private List<SideResult> oneNil(Match match, long winner) {
        return sides(match).stream()
                .map(id -> side(id, id == winner ? 1 : 0, null, null))
                .toList();
    }

    private static SideResult side(long playerId, int score, Integer penalties, FifaStats stats) {
        return new SideResult(playerId, score, penalties, List.of(new Appearance(playerId, stats)));
    }

    private static List<Long> sides(Match match) {
        return match.entries().stream().map(side -> side.participant().id()).toList();
    }

    private List<String> standings(Tournament cup) {
        return tournaments.standings(cup.id()).stream()
                .map(standing -> standing.rank() + " " + standing.participant().displayName())
                .sorted()
                .toList();
    }

    private Map<String, String> currentRatings() {
        Map<String, String> ratings = new HashMap<>();
        jdbc.sql("""
                        SELECT p.nickname, r.rating_after FROM rating_change r
                        JOIN player p ON p.id = r.participant_id
                        ORDER BY r.match_id
                        """)
                .query(row -> {
                    ratings.put(row.getString("nickname"), row.getString("rating_after"));
                });
        return ratings;
    }

    private List<Map<String, Object>> ratingRows() {
        return rows("SELECT * FROM rating_change ORDER BY match_id, participant_id");
    }

    // Everything a result can change.
    private List<Object> everythingSaved() {
        return List.of(
                rows("SELECT * FROM match ORDER BY id"),
                rows("SELECT * FROM match_entry ORDER BY match_id, participant_id"),
                rows("SELECT * FROM appearance ORDER BY id"),
                rows("SELECT * FROM fifa_stats ORDER BY appearance_id"),
                rows("SELECT * FROM club_record ORDER BY id"),
                ratingRows());
    }

    private List<Map<String, Object>> rows(String sql) {
        return jdbc.sql(sql).query().listOfRows();
    }
}
