package com.clubrank.logic.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.service.MatchService;
import com.clubrank.logic.service.PlayerService;
import com.clubrank.logic.service.TournamentService;
import com.clubrank.model.Appearance;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.RecordType;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;

/** Records, leaderboards and profiles, through the real services and database. */
class StatsOnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    @Autowired
    private StatsService stats;

    @Test
    void aCorrectionGivesARecordBackToItsEarlierHolder() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan");
        play(ids.get(0), ids.get(1), 2, 0);
        Match big = play(ids.get(2), ids.get(3), 5, 0);
        assertEquals("Cora 5.0", holder(RecordType.MOST_GOALS));
        assertEquals("Cora 5.0", holder(RecordType.BIGGEST_WIN_MARGIN));

        matches.correctResult(big.id(), result(ids.get(2), ids.get(3), 1, 0));

        assertEquals("Ana 2.0", holder(RecordType.MOST_GOALS));
        assertEquals("Ana 2.0", holder(RecordType.BIGGEST_WIN_MARGIN));
    }

    @Test
    void equalValuesShareARankOnALeaderboard() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan");
        play(ids.get(0), ids.get(1), 3, 2);
        play(ids.get(2), ids.get(3), 2, 1);

        assertEquals(List.of("1 Ana 3.0", "2 Boris 2.0", "2 Cora 2.0", "4 Dan 1.0"),
                rows(stats.statLeaderboard(Mode.FIFA_1V1, "goals")));
        assertEquals(List.of("1 Ana 1016.0", "1 Cora 1016.0", "3 Boris 984.0", "3 Dan 984.0"),
                rows(stats.ratingLeaderboard(Mode.FIFA_1V1)));
        assertThrows(InvalidInputException.class, () -> stats.statLeaderboard(Mode.FIFA_1V1, "kills"));
    }

    @Test
    void headToHeadCountsOnlyTheMatchesBetweenTheTwo() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        play(ids.get(0), ids.get(1), 2, 0);
        play(ids.get(0), ids.get(1), 1, 1);
        play(ids.get(0), ids.get(1), 0, 3);
        play(ids.get(0), ids.get(1), 1, 0);
        play(ids.get(0), ids.get(2), 4, 0);

        assertEquals(new HeadToHead(2, 1, 1), stats.headToHead(Mode.FIFA_1V1, ids.get(0), ids.get(1)));
        assertEquals(new HeadToHead(1, 1, 2), stats.headToHead(Mode.FIFA_1V1, ids.get(1), ids.get(0)));
        assertThrows(NotFoundException.class, () -> stats.headToHead(Mode.FIFA_1V1, ids.get(0), 99));
        assertThrows(InvalidInputException.class, () -> stats.headToHead(Mode.FIFA_1V1, ids.get(0), ids.get(0)));
    }

    @Test
    void aProfileBringsEverythingTogether() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        play(ids.get(0), ids.get(1), 2, 0);
        play(ids.get(0), ids.get(1), 1, 1);
        play(ids.get(2), ids.get(0), 3, 0);

        Profile ana = stats.profile(ids.get(0), Mode.FIFA_1V1);

        assertEquals("Ana", ana.participant().displayName());
        assertEquals(List.of(1, 1, 1), List.of(ana.wins(), ana.draws(), ana.losses()));
        assertEquals(3, ana.matches().size());
        assertEquals(3, ana.ratingHistory().size());
        assertEquals(1016.0, ana.ratingHistory().get(0).ratingAfter());
        // Every player here is given one assist and a rating of 7 in each match.
        assertEquals(Map.of("goals", 3.0, "assists", 3.0, "shots", 3.0, "average match rating", 7.0), ana.stats());
        assertEquals(List.of(RecordType.HIGHEST_MATCH_RATING, RecordType.LONGEST_WIN_STREAK),
                ana.records().stream().map(record -> record.type()).sorted().toList());
    }

    private List<Long> createPlayers(String... names) {
        List<Long> ids = new ArrayList<>();
        for (String name : names) {
            ids.add(players.create(name, null, null).id());
        }
        return ids;
    }

    // A tournament of its own for every match, so any two players can meet as often as a test needs.
    private Match play(long first, long second, int firstGoals, int secondGoals) {
        long cup = tournaments.create("Cup", Mode.FIFA_1V1, FormatType.ROUND_ROBIN, SeedingType.RANDOM,
                List.of(first, second)).id();
        long match = tournaments.matches(cup).get(0).id();
        return matches.recordResult(match, result(first, second, firstGoals, secondGoals));
    }

    private static List<SideResult> result(long first, long second, int firstGoals, int secondGoals) {
        return List.of(side(first, firstGoals), side(second, secondGoals));
    }

    private static SideResult side(long player, int goals) {
        return new SideResult(player, goals, null,
                List.of(new Appearance(player, new FifaStats(goals, 1, goals, 7.0))));
    }

    private String holder(RecordType type) {
        return stats.records(Mode.FIFA_1V1).stream()
                .filter(record -> record.type() == type)
                .map(record -> players.get(record.participantId()).nickname() + " " + record.value())
                .reduce((a, b) -> a + ", " + b)
                .orElse("nobody");
    }

    private static List<String> rows(List<LeaderboardRow> leaderboard) {
        return leaderboard.stream()
                .map(row -> row.rank() + " " + row.participant().displayName() + " " + row.value())
                .toList();
    }
}
