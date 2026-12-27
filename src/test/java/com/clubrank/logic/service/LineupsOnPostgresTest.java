package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.stats.HeadToHead;
import com.clubrank.logic.stats.StatsService;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.RecordType;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

/** FIFA with sides of more than one, through the real services and database. */
class LineupsOnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    @Autowired
    private StatsService stats;

    @Test
    void aTwoAgainstTwoKnockoutRatesThePlayersAndNotTheLineups() {
        List<Long> ids = createPlayers(8);
        Tournament cup = knockout(ids, SideFormingType.FIXED_LINEUPS);
        assertEquals(SideFormingType.FIXED_LINEUPS, tournaments.get(cup.id()).sideForming());

        win(cup, 1, 0);
        win(cup, 1, 1);
        win(cup, 2, 0);

        Participant champions = tournaments.standings(cup.id()).get(0).participant();
        assertEquals(2, champions.competitorIds().size());
        // Every rating and record belongs to a player, none to a lineup.
        assertEquals(ids, jdbc.sql("SELECT DISTINCT participant_id FROM rating_change ORDER BY 1")
                .query(Long.class)
                .list());
        List<ClubRecord> records = stats.records(Mode.FIFA_2V2);
        assertEquals(true, records.stream().allMatch(record -> ids.contains(record.participantId())));
        for (RecordType type : List.of(RecordType.LONGEST_WIN_STREAK, RecordType.BIGGEST_WIN_MARGIN)) {
            assertEquals(true, records.stream()
                    .filter(record -> record.type() == type)
                    .map(ClubRecord::participantId)
                    .toList()
                    .containsAll(champions.competitorIds()), type.name());
        }
        assertEquals(List.of(), stats.ratingLeaderboard(Mode.FIFA_1V1));

        long first = champions.competitorIds().get(0);
        long second = champions.competitorIds().get(1);
        assertEquals(new HeadToHead(0, 0, 0), stats.headToHead(Mode.FIFA_2V2, first, second));
        assertEquals(2, stats.profile(first, Mode.FIFA_2V2).wins());
    }

    @Test
    void theBalancedDrawUsesTheClubRatingOfThisMode() {
        List<Long> ids = createPlayers(4);
        // Players 1 and 2 beat 3 and 4, so the ratings are high, high, low, low.
        Tournament first = knockout(ids, SideFormingType.FIXED_LINEUPS);
        win(first, 1, 0);

        Tournament second = knockout(ids, SideFormingType.BALANCED_DRAW);

        // The best gets the worst: 1 with 4, and 2 with 3.
        assertEquals(List.of(List.of(ids.get(0), ids.get(3)), List.of(ids.get(1), ids.get(2))),
                match(second, 1, 0).entries().stream()
                        .map(side -> side.participant().competitorIds().stream().sorted().toList())
                        .sorted((a, b) -> Long.compare(a.get(0), b.get(0)))
                        .toList());
    }

    @Test
    void theResultMustHaveExactlyThePlayersOfTheLineup() {
        List<Long> ids = createPlayers(4);
        Tournament cup = knockout(ids, SideFormingType.FIXED_LINEUPS);
        Match match = match(cup, 1, 0);
        SideResult right = side(match.entries().get(1).participant(), 0);
        Participant first = match.entries().get(0).participant();
        SideResult onePlayerOnly = new SideResult(first.id(), 1, null,
                List.of(new Appearance(first.competitorIds().get(0), null)));

        assertThrows(InvalidInputException.class,
                () -> matches.recordResult(match.id(), List.of(onePlayerOnly, right)));
    }

    private List<Long> createPlayers(int count) {
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            ids.add(players.create("Player " + i, null, null).id());
        }
        return ids;
    }

    private Tournament knockout(List<Long> ids, SideFormingType sideForming) {
        return tournaments.create("Cup", Mode.FIFA_2V2, FormatType.KNOCKOUT, SeedingType.CLUB_RATING, ids,
                sideForming);
    }

    private Match match(Tournament cup, int round, int slot) {
        return tournaments.matches(cup.id()).stream()
                .filter(one -> one.round() == round && one.slot() == slot)
                .findFirst()
                .orElseThrow();
    }

    // The side listed first, which is the lineup created first, wins 1-0.
    private void win(Tournament cup, int round, int slot) {
        Match match = match(cup, round, slot);
        matches.recordResult(match.id(), List.of(
                side(match.entries().get(0).participant(), 1),
                side(match.entries().get(1).participant(), 0)));
    }

    private static SideResult side(Participant lineup, int goals) {
        return new SideResult(lineup.id(), goals, null, lineup.competitorIds().stream()
                .map(player -> new Appearance(player, null))
                .toList());
    }
}
