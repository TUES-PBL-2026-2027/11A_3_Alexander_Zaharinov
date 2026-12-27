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
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.stats.Profile;
import com.clubrank.logic.stats.StatsService;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.RecordType;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

/** Championships through the real services, listeners and database. */
class F1OnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TeamService teams;

    @Autowired
    private TrackService tracks;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    @Autowired
    private StatsService stats;

    @Test
    void fourDriversAtTheStartChangeByTheirPlaces() {
        List<Long> ids = drivers("Ana", "Boris", "Cora", "Dan");
        Tournament season = season(ids, 1);

        race(season, 1, ids.get(0), ids.get(1), ids.get(2), ids.get(3));

        assertEquals(Map.of(ids.get(0), 16.0, ids.get(1), 5.33, ids.get(2), -5.33, ids.get(3), -16.0),
                ratingChanges());
    }

    @Test
    void aMissedRaceCountsForNothing() {
        List<Long> ids = drivers("Ana", "Boris", "Cora");
        Tournament season = season(ids, 3);
        long ana = ids.get(0);
        race(season, 1, ana, ids.get(1), ids.get(2));
        race(season, 2, ids.get(1), ids.get(2)); // Ana is ill
        race(season, 3, ana, ids.get(2), ids.get(1));

        Profile profile = stats.profile(ana, Mode.F1_RACE);
        assertEquals(2, profile.matches().size());
        assertEquals(2, profile.ratingHistory().size());
        assertEquals(List.of(2, 0, 0), List.of(profile.wins(), profile.draws(), profile.losses()));
        // The two wins are still a streak, with the missed race between them.
        ClubRecord streak = profile.records().stream()
                .filter(record -> record.type() == RecordType.LONGEST_WIN_STREAK)
                .findFirst()
                .orElseThrow();
        assertEquals(2.0, streak.value());
        assertEquals(2, stats.headToHead(Mode.F1_RACE, ana, ids.get(1)).firstWins());
    }

    @Test
    void correctingARaceGivesTheSameRatingsAsEnteringItRightAtTheStart() {
        playSeason(true);
        List<Map<String, Object>> expected = rows("SELECT * FROM rating_change ORDER BY match_id, participant_id");
        emptyAllTables();

        List<Long> ids = playSeason(false);
        Tournament season = tournaments.get(1);
        correct(season, 1, ids.get(0), ids.get(1), ids.get(2));

        assertEquals(expected, rows("SELECT * FROM rating_change ORDER BY match_id, participant_id"));
    }

    @Test
    void theTeamOfTheDayKeepsThePointsAfterTheDriverMoves() {
        List<Long> ids = drivers("Ana", "Boris", "Cora", "Dan");
        long red = team("Red", ids.get(0), ids.get(1));
        long blue = team("Blue", ids.get(2), ids.get(3));
        Tournament season = season(ids, 2);

        race(season, 1, ids.get(0), ids.get(2), ids.get(1), ids.get(3));
        teams.removePlayer(red, ids.get(0));
        teams.addPlayer(blue, ids.get(0));
        race(season, 2, ids.get(0), ids.get(2), ids.get(1), ids.get(3));
        // Ana (25) and Boris (15) for Red, then Boris (15). Blue: 18 + 12, then 25 + 18 + 12.
        assertEquals(List.of("Blue 85", "Red 55"), teamTable(season));

        // Correcting the first race must not move Ana's old points to the new team.
        correct(season, 1, ids.get(0), ids.get(2), ids.get(1), ids.get(3));
        assertEquals(List.of("Blue 85", "Red 55"), teamTable(season));
    }

    @Test
    void aCorrectedLapChangesTheLapRecord() {
        List<Long> ids = drivers("Ana", "Boris");
        Tournament season = season(ids, 1);
        Match race = tournaments.matches(season.id()).get(0);
        matches.recordResult(race.id(), List.of(
                side(ids.get(0), 1, 1, 80_000, false),
                side(ids.get(1), 2, 2, 90_000, false)));
        assertEquals("Ana 80000.0", lapRecord());

        matches.correctResult(race.id(), List.of(
                side(ids.get(0), 1, 1, 95_000, false),
                side(ids.get(1), 2, 2, 90_000, false)));

        assertEquals("Boris 90000.0", lapRecord());
        assertEquals(95_000.0, stats.profile(ids.get(0), Mode.F1_RACE).stats().get("best lap"));
    }

    @Test
    void everyStatIsSavedAndReadBack() {
        List<Long> ids = drivers("Ana", "Boris");
        long red = team("Red", ids.get(0), ids.get(1));
        Tournament season = season(ids, 1);
        Match race = tournaments.matches(season.id()).get(0);
        // A different value in every column, and nothing at all in the optional ones of the second.
        F1Stats full = new F1Stats(red, 2, 1, 5_432_100, 81_234, 3, 5, false);
        F1Stats empty = new F1Stats(red, 1, 2, null, null, 0, 0, true);

        matches.recordResult(race.id(), List.of(entry(ids.get(0), full), entry(ids.get(1), empty)));

        List<Object> saved = tournaments.matches(season.id()).get(0).entries().stream()
                .map(side -> (Object) side.appearances().get(0).stats())
                .toList();
        assertEquals(List.of(full, empty), saved);
    }

    @Test
    void aChampionshipNeedsTracksAndTeamsOfTwo() {
        List<Long> ids = drivers("Ana", "Boris", "Cora");
        long track = tracks.create("Monza").id();

        assertThrows(InvalidInputException.class, () -> create(ids, List.of()));
        assertThrows(NotFoundException.class, () -> create(ids, List.of(99L)));
        assertThrows(InvalidInputException.class, () -> tournaments.create("Cup", Mode.FIFA_1V1,
                FormatType.KNOCKOUT, SeedingType.RANDOM, ids, List.of(track)));

        team("Lonely", ids.get(2));
        assertThrows(InvalidInputException.class, () -> create(ids, List.of(track)));
    }

    // Three races, Ana missing the second.
    private List<Long> playSeason(boolean firstRaceIsRight) {
        List<Long> ids = drivers("Ana", "Boris", "Cora");
        Tournament season = season(ids, 3);
        if (firstRaceIsRight) {
            race(season, 1, ids.get(0), ids.get(1), ids.get(2));
        } else {
            race(season, 1, ids.get(2), ids.get(1), ids.get(0));
        }
        race(season, 2, ids.get(1), ids.get(2));
        race(season, 3, ids.get(0), ids.get(2), ids.get(1));
        return ids;
    }

    private List<Long> drivers(String... names) {
        List<Long> ids = new ArrayList<>();
        for (String name : names) {
            ids.add(players.create(name, null, null).id());
        }
        return ids;
    }

    private long team(String name, Long... driverIds) {
        long id = teams.create(GameType.F1, name).id();
        for (long driver : driverIds) {
            teams.addPlayer(id, driver);
        }
        return id;
    }

    private Tournament season(List<Long> ids, int races) {
        List<Long> calendar = new ArrayList<>();
        for (int i = 1; i <= races; i++) {
            calendar.add(tracks.create("Track " + i).id());
        }
        return create(ids, calendar);
    }

    private Tournament create(List<Long> ids, List<Long> calendar) {
        return tournaments.create("Season", Mode.F1_RACE, FormatType.CHAMPIONSHIP, SeedingType.CLUB_RATING,
                ids, calendar);
    }

    // The drivers are given in the order they finished, and started in that order too.
    private void race(Tournament season, int round, Long... finishOrder) {
        matches.recordResult(raceId(season, round), result(finishOrder));
    }

    private void correct(Tournament season, int round, Long... finishOrder) {
        matches.correctResult(raceId(season, round), result(finishOrder));
    }

    private long raceId(Tournament season, int round) {
        return tournaments.matches(season.id()).get(round - 1).id();
    }

    private List<SideResult> result(Long... finishOrder) {
        List<SideResult> result = new ArrayList<>();
        for (int i = 0; i < finishOrder.length; i++) {
            result.add(side(finishOrder[i], i + 1, i + 1, null, false));
        }
        return result;
    }

    private static SideResult side(long driver, int grid, int finish, Integer lap, boolean dnf) {
        return entry(driver, new F1Stats(null, grid, finish, null, lap, 1, 0, dnf));
    }

    private static SideResult entry(long driver, F1Stats stats) {
        return new SideResult(driver, null, null, List.of(new Appearance(driver, stats)));
    }

    private Map<Long, Double> ratingChanges() {
        return jdbc.sql("SELECT participant_id, rating_after - rating_before AS change FROM rating_change")
                .query((row, number) -> Map.entry(row.getLong("participant_id"), row.getDouble("change")))
                .list()
                .stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private List<String> teamTable(Tournament season) {
        return tournaments.teamStandings(season.id()).stream()
                .map(line -> line.participant().displayName() + " " + line.points())
                .toList();
    }

    private String lapRecord() {
        return stats.records(Mode.F1_RACE).stream()
                .filter(record -> record.type() == RecordType.LAP_RECORD)
                .map(record -> players.get(record.participantId()).nickname() + " " + record.value())
                .findFirst()
                .orElse("nobody");
    }

    private List<Map<String, Object>> rows(String sql) {
        return jdbc.sql(sql).query().listOfRows();
    }
}
