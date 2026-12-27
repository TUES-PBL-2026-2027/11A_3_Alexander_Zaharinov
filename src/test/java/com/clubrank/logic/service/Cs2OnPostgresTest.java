package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.stats.LeaderboardRow;
import com.clubrank.logic.stats.Profile;
import com.clubrank.logic.stats.StatsService;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.Cs2Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.RecordType;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Team;
import com.clubrank.model.Tournament;

/** CS2 through the real services, listeners and database. */
class Cs2OnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TeamService teams;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    @Autowired
    private StatsService stats;

    @Test
    void onlyTheTeamIsRatedAndOnlyPlayersHoldTheMatchRecords() {
        List<Team> four = List.of(team("Wolves"), team("Bears"), team("Foxes"), team("Owls"));
        Tournament cup = knockout(four);

        play(cup, 1, 0, 13, 7);
        play(cup, 1, 1, 13, 9);
        play(cup, 2, 0, 16, 14);

        List<Long> teamIds = four.stream().map(Team::id).toList();
        List<Long> rated = jdbc.sql("SELECT DISTINCT participant_id FROM rating_change ORDER BY 1")
                .query(Long.class)
                .list();
        assertEquals(teamIds, rated);
        for (ClubRecord record : stats.records(Mode.CS2_5V5)) {
            boolean byTeam = teamIds.contains(record.participantId());
            assertEquals(record.type() == RecordType.LONGEST_WIN_STREAK, byTeam, record.toString());
        }
        // sorted() follows the order of the enum.
        assertEquals(List.of(RecordType.MOST_KILLS, RecordType.HIGHEST_ADR, RecordType.BEST_KD,
                        RecordType.LONGEST_WIN_STREAK),
                stats.records(Mode.CS2_5V5).stream().map(ClubRecord::type).distinct().sorted().toList());

        // A team's profile adds up its players, and a player's profile has only their own numbers.
        long winner = tournaments.standings(cup.id()).get(0).participant().id();
        Profile team = stats.profile(winner, Mode.CS2_5V5);
        Profile player = stats.profile(teams.get(winner).players().get(0).id(), Mode.CS2_5V5);
        assertEquals(2, team.wins());
        assertEquals(200.0, team.stats().get("kills"));
        assertEquals(2, player.wins());
        assertEquals(40.0, player.stats().get("kills"));
        assertEquals(List.of(), player.ratingHistory());
        assertEquals(4, stats.ratingLeaderboard(Mode.CS2_5V5).size());
        assertEquals(20, stats.statLeaderboard(Mode.CS2_5V5, "kills").size());
    }

    @Test
    void everyStatIsSavedAndReadBack() {
        Tournament cup = knockout(List.of(team("Wolves"), team("Bears")));
        Match match = tournaments.matches(cup.id()).get(0);
        long first = match.entries().get(0).participant().id();
        long player = teams.get(first).players().get(0).id();
        // A different number in every column, so that two swapped columns would be noticed.
        Cs2Stats written = new Cs2Stats(21, 13, 5, 87.4, 52.5, 3);
        List<SideResult> result = result(match, 13, 7);
        List<Appearance> appearances = new ArrayList<>(result.get(0).appearances());
        appearances.set(0, new Appearance(player, written));

        matches.recordResult(match.id(),
                List.of(new SideResult(first, 13, null, appearances), result.get(1)));

        assertEquals(written, tournaments.matches(cup.id()).get(0).entries().get(0).appearances().stream()
                .filter(appearance -> appearance.playerId() == player)
                .findFirst()
                .orElseThrow()
                .stats());
        assertEquals(Map.of("kills", 21.0, "deaths", 13.0, "assists", 5.0, "MVPs", 3.0, "average ADR", 87.4,
                "average headshot %", 52.5, "K/D", 1.62), stats.profile(player, Mode.CS2_5V5).stats());
    }

    @Test
    void anOldMatchCanBeCorrectedAfterAPlayerLeft() {
        Team wolves = team("Wolves");
        Team bears = team("Bears");
        Tournament cup = knockout(List.of(wolves, bears));
        List<SideResult> played = result(tournaments.matches(cup.id()).get(0), 13, 7);
        long match = tournaments.matches(cup.id()).get(0).id();
        matches.recordResult(match, played);

        long leaver = wolves.players().get(0).id();
        teams.removePlayer(wolves.id(), leaver);
        teams.addPlayer(wolves.id(), players.create("Substitute", null, null).id());

        matches.correctResult(match, List.of(
                new SideResult(wolves.id(), 16, null, played.get(0).appearances()),
                played.get(1)));
        assertEquals(16, tournaments.matches(cup.id()).get(0).entries().get(0).score());

        // In a new match the player who left is no longer allowed.
        Tournament rematch = knockout(List.of(wolves, bears));
        long next = tournaments.matches(rematch.id()).get(0).id();
        assertThrows(InvalidInputException.class, () -> matches.recordResult(next, played));
    }

    @Test
    void onlyCs2TeamsWithFivePlayersCanEnter() {
        Team wolves = team("Wolves");
        Team small = team("Small");
        teams.removePlayer(small.id(), small.players().get(0).id());
        Team racing = teams.create(GameType.F1, "Racing");
        long single = players.create("Solo", null, null).id();

        for (long other : List.of(small.id(), racing.id(), single)) {
            assertThrows(InvalidInputException.class, () -> tournaments.create("Cup", Mode.CS2_5V5,
                    FormatType.KNOCKOUT, SeedingType.RANDOM, List.of(wolves.id(), other)));
        }
    }

    private Team team(String name) {
        Team team = teams.create(GameType.CS2, name);
        for (int i = 1; i <= 5; i++) {
            teams.addPlayer(team.id(), players.create(name + " " + i, null, null).id());
        }
        return teams.get(team.id());
    }

    // Everyone is at 1000 when a cup here is seeded by club rating, or the test does not care who meets whom.
    private Tournament knockout(List<Team> entrants) {
        return tournaments.create("Cup", Mode.CS2_5V5, FormatType.KNOCKOUT, SeedingType.CLUB_RATING,
                entrants.stream().map(Team::id).toList());
    }

    private void play(Tournament cup, int round, int slot, int firstRounds, int secondRounds) {
        Match match = tournaments.matches(cup.id()).stream()
                .filter(one -> one.round() == round && one.slot() == slot)
                .findFirst()
                .orElseThrow();
        matches.recordResult(match.id(), result(match, firstRounds, secondRounds));
    }

    private List<SideResult> result(Match match, int firstRounds, int secondRounds) {
        return List.of(
                side(match.entries().get(0).participant().id(), firstRounds),
                side(match.entries().get(1).participant().id(), secondRounds));
    }

    // Every player gets 20 kills, 10 deaths and 85 ADR.
    private SideResult side(long team, int rounds) {
        List<Appearance> appearances = teams.get(team).players().stream()
                .limit(5)
                .map(player -> new Appearance(player.id(), new Cs2Stats(20, 10, 4, 85, 50, 1)))
                .toList();
        return new SideResult(team, rounds, null, appearances);
    }
}
