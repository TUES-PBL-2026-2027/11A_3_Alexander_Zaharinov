package com.clubrank.logic.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import com.clubrank.data.ParticipantRepository;
import com.clubrank.logic.game.F1Game;
import com.clubrank.model.Appearance;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.Team;
import com.clubrank.model.Tournament;

/** "rank: id points" describes a line of the standings. */
class ChampionshipFormatTest {

    private final ParticipantRepository participants = mock(ParticipantRepository.class);
    private final ChampionshipFormat format = new ChampionshipFormat(participants);

    @Test
    void allRacesAreCreatedAtTheStart() {
        List<Pairing> races = format.createFirstRound(drivers(3), List.of(7L, 8L, 7L));

        assertEquals(List.of("1 7 3", "2 8 3", "3 7 3"), races.stream()
                .map(race -> race.round() + " " + race.trackId() + " " + race.participants().size())
                .toList());
    }

    @Test
    void thePointsForTheFirstTenPlusOneForTheFastestLap() {
        List<F1Stats> results = new ArrayList<>();
        for (int place = 1; place <= 12; place++) {
            // Driver number 3 has the quickest lap.
            results.add(finished(place, place == 3 ? 80_000 : 90_000));
        }

        assertEquals(List.of("1: 1 25", "2: 2 18", "3: 3 16", "4: 4 12", "5: 5 10", "6: 6 8", "7: 7 6", "8: 8 4",
                        "9: 9 2", "10: 10 1", "11: 11 0", "12: 12 0"),
                standings(12, race(1, results.toArray(F1Stats[]::new))));
    }

    @Test
    void withEqualLapsTheHigherFinisherGetsThePoint() {
        assertEquals(List.of("1: 1 26", "2: 2 18"), standings(2, race(1, finished(1, 90_000), finished(2, 90_000))));
    }

    @Test
    void whoDidNotFinishGetsNoPlacePointsButCanHaveTheFastestLap() {
        F1Stats retired = new F1Stats(null, 2, 2, null, 80_000, 0, 0, true);

        assertEquals(List.of("1: 1 25", "2: 2 1"), standings(2, race(1, finished(1, 90_000), retired)));
    }

    @Test
    void driversWithTheSamePointsAndPlacesShareARank() {
        // Drivers 1 and 2 each have one win and one 2nd place.
        Match first = race(1, finished(1, null), finished(2, null));
        Match second = race(2, finished(2, null), finished(1, null));

        assertEquals(List.of("1: 1 43", "1: 2 43"), standings(2, first, second));
    }

    @Test
    void withEqualPointsMoreWinsComeFirst() {
        // Both have 25 points. Driver 1 has them from one win, driver 2 from 15 + 10 for a 3rd and a 5th.
        Match first = race(1, at(1), at(3));
        Match second = race(2, at(11), at(5));

        assertEquals(List.of("1: 1 25", "2: 2 25"), standings(12, first, second).subList(0, 2));
    }

    @Test
    void thenMoreSecondPlaces() {
        // Both have 18 points and no win: a 2nd place against 10 + 8 for a 5th and a 6th.
        Match first = race(1, at(5), at(2));
        Match second = race(2, at(6), at(11));

        assertEquals(List.of("1: 2 18", "2: 1 18"), standings(12, first, second).subList(0, 2));
    }

    @Test
    void aTeamGetsThePointsOfWhoeverDroveForItThatDay() {
        when(participants.findByIds(Set.of(100L, 200L))).thenReturn(Map.of(
                100L, new Team(100, GameType.F1, "Red", List.of()),
                200L, new Team(200, GameType.F1, "Blue", List.of())));
        // Driver 2 drove for Red in the first race and for Blue in the second.
        Match first = race(1, inTeam(100L, 1), inTeam(100L, 2), inTeam(200L, 3));
        Match second = race(2, inTeam(100L, 1), inTeam(200L, 2), inTeam(null, 3));

        assertEquals(List.of("1: 100 68", "2: 200 33"),
                text(format.teamStandings(state(3, first, second))));
    }

    private List<String> standings(int drivers, Match... races) {
        return text(format.standings(state(drivers, races)));
    }

    private static List<String> text(List<Standing> standings) {
        return standings.stream()
                .map(line -> line.rank() + ": " + line.participant().id() + " " + line.points())
                .toList();
    }

    private static F1Stats finished(int place, Integer lap) {
        return new F1Stats(null, place, place, null, lap, 0, 0, false);
    }

    // A finishing place without a lap time, for a race in which not every place is listed.
    private static F1Stats at(int place) {
        return finished(place, null);
    }

    private static F1Stats inTeam(Long team, int place) {
        return new F1Stats(team, place, place, null, null, 0, 0, false);
    }

    // The first result belongs to driver 1, the second to driver 2, and so on.
    private static Match race(int round, F1Stats... results) {
        List<MatchEntry> sides = new ArrayList<>();
        for (int i = 0; i < results.length; i++) {
            long id = i + 1;
            sides.add(new MatchEntry(new Player(id, "P" + id, null, null), null, null,
                    List.of(new Appearance(id, results[i]))));
        }
        return new Match(round, 1L, Mode.F1_RACE, round, 0, 1L, Instant.parse("2026-12-27T12:00:00Z"), sides);
    }

    private static List<Participant> drivers(int count) {
        return LongStream.rangeClosed(1, count)
                .<Participant>mapToObj(id -> new Player(id, "P" + id, null, null))
                .toList();
    }

    private static TournamentState state(int drivers, Match... races) {
        Tournament tournament = new Tournament(1, "Season", Mode.F1_RACE, FormatType.CHAMPIONSHIP,
                SeedingType.RANDOM, null, Instant.parse("2026-12-27T12:00:00Z"));
        return new TournamentState(tournament, new F1Game(null), drivers(drivers), List.of(races));
    }
}
