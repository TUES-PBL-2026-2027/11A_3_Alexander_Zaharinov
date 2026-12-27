package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.stats.Profile;
import com.clubrank.logic.stats.StatsService;
import com.clubrank.model.Appearance;
import com.clubrank.model.Cs2Stats;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

/**
 * Friendlies change nothing. For each game the same competitive matches are played twice, once with a
 * friendly in between that would break every record, and everything competitive must come out the same.
 */
class FriendliesOnPostgresTest extends PostgresTest {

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

    @Autowired
    private RuleBook rules;

    @Test
    void aFifaFriendlyChangesNothing() {
        List<Object> without = fifaHistory(false);
        emptyAllTables();

        assertEquals(without, fifaHistory(true));
    }

    @Test
    void aCs2FriendlyChangesNothing() {
        List<Object> without = cs2History(false);
        emptyAllTables();

        assertEquals(without, cs2History(true));
    }

    @Test
    void anF1FriendlyChangesNothing() {
        List<Object> without = f1History(false);
        emptyAllTables();

        assertEquals(without, f1History(true));
    }

    @Test
    void aFifaFriendlyMayBeADrawAndIsShownInTheProfile() {
        long ana = player("Ana");
        long boris = player("Boris");

        Match friendly = matches.logFriendly(Mode.FIFA_1V1, null, List.of(fifa(ana, 2), fifa(boris, 2)));

        Profile profile = stats.profile(ana, Mode.FIFA_1V1);
        assertEquals(List.of(friendly.id()), profile.matches().stream().map(Match::id).toList());
        assertEquals(List.of(0, 0, 0), List.of(profile.wins(), profile.draws(), profile.losses()));
        assertThrows(InvalidInputException.class, () -> matches.logFriendly(Mode.FIFA_1V1, null, List.of(
                new SideResult(ana, 1, 5, List.of(new Appearance(ana, null))),
                new SideResult(boris, 1, 4, List.of(new Appearance(boris, null))))));
    }

    @Test
    void aTwoAgainstTwoFriendlyMakesItsOwnLineups() {
        long ana = player("Ana");
        long boris = player("Boris");
        long cora = player("Cora");
        long dan = player("Dan");

        Match friendly = matches.logFriendly(Mode.FIFA_2V2, null, List.of(side(1, ana, boris), side(0, cora, dan)));

        assertEquals(List.of(ana, boris),
                friendly.entries().get(0).participant().competitorIds().stream().sorted().toList());
        assertEquals(1, stats.profile(ana, Mode.FIFA_2V2).matches().size());
        matches.correctResult(friendly.id(), List.of(
                new SideResult(friendly.entries().get(0).participant().id(), 3, null,
                        friendly.entries().get(0).appearances()),
                new SideResult(friendly.entries().get(1).participant().id(), 0, null,
                        friendly.entries().get(1).appearances())));
    }

    @Test
    void aFriendlyThatBreaksARuleLeavesNothingBehind() {
        long ana = player("Ana");
        long boris = player("Boris");
        long cora = player("Cora");
        long dan = player("Dan");
        long track = tracks.create("Monza").id();

        refused(Mode.FIFA_1V1, null, fifa(ana, 1), fifa(ana, 0));
        refused(Mode.FIFA_2V2, null, side(1, ana), side(0, cora));
        refused(Mode.FIFA_2V2, null, side(1, ana, boris), side(0, boris, cora));
        refused(Mode.FIFA_2V2, null, side(1, ana, boris), side(0, cora, dan), side(0, dan, ana));
        refused(Mode.FIFA_1V1, track, fifa(ana, 1), fifa(boris, 0));
        refused(Mode.F1_RACE, null, f1(ana, 1), f1(boris, 2));
        assertThrows(NotFoundException.class,
                () -> matches.logFriendly(Mode.F1_RACE, 99L, List.of(f1(ana, 1), f1(boris, 2))));
        assertThrows(NotFoundException.class,
                () -> matches.logFriendly(Mode.FIFA_1V1, null, List.of(fifa(ana, 1), fifa(99, 0))));

        assertEquals(List.of(), rows("SELECT * FROM match"));
        assertEquals(List.of(), rows("SELECT * FROM lineup_player"));
    }

    private void refused(Mode mode, Long track, SideResult... sides) {
        assertThrows(InvalidInputException.class, () -> matches.logFriendly(mode, track, List.of(sides)));
    }

    private List<Object> fifaHistory(boolean withFriendly) {
        long ana = player("Ana");
        long boris = player("Boris");
        Tournament first = cup(Mode.FIFA_1V1, List.of(ana, boris));
        Tournament second = cup(Mode.FIFA_1V1, List.of(ana, boris));
        record(first, List.of(fifa(ana, 1), fifa(boris, 0)));

        if (withFriendly) {
            List<Object> before = competitive(Mode.FIFA_1V1, ana, boris);
            Match friendly = matches.logFriendly(Mode.FIFA_1V1, null, List.of(fifa(ana, 0), fifa(boris, 9)));
            matches.correctResult(friendly.id(), List.of(fifa(ana, 0), fifa(boris, 20)));
            assertEquals(before, competitive(Mode.FIFA_1V1, ana, boris));
        }

        record(second, List.of(fifa(ana, 2), fifa(boris, 1)));
        // A correction replays the history, which is where a friendly could slip in.
        matches.correctResult(firstMatch(first), List.of(fifa(ana, 3), fifa(boris, 0)));
        return competitive(Mode.FIFA_1V1, ana, boris);
    }

    private List<Object> cs2History(boolean withFriendly) {
        long wolves = cs2Team("Wolves");
        long bears = cs2Team("Bears");
        Tournament first = cup(Mode.CS2_5V5, List.of(wolves, bears));
        Tournament second = cup(Mode.CS2_5V5, List.of(wolves, bears));
        record(first, List.of(cs2(wolves, 13, 20), cs2(bears, 7, 10)));

        if (withFriendly) {
            List<Object> before = competitive(Mode.CS2_5V5, wolves, bears);
            Match friendly = matches.logFriendly(Mode.CS2_5V5, null, List.of(cs2(wolves, 0, 1), cs2(bears, 13, 60)));
            matches.correctResult(friendly.id(), List.of(cs2(wolves, 1, 2), cs2(bears, 16, 70)));
            assertEquals(before, competitive(Mode.CS2_5V5, wolves, bears));
        }

        record(second, List.of(cs2(wolves, 13, 22), cs2(bears, 11, 18)));
        matches.correctResult(firstMatch(first), List.of(cs2(wolves, 13, 25), cs2(bears, 3, 5)));
        return competitive(Mode.CS2_5V5, wolves, bears);
    }

    private List<Object> f1History(boolean withFriendly) {
        long ana = player("Ana");
        long boris = player("Boris");
        long monza = tracks.create("Monza").id();
        long season = tournaments.create("Season", Mode.F1_RACE, FormatType.CHAMPIONSHIP, SeedingType.CLUB_RATING,
                List.of(ana, boris), List.of(monza, monza)).id();
        List<Match> races = tournaments.matches(season);
        matches.recordResult(races.get(0).id(), List.of(f1(ana, 1), f1(boris, 2)));

        if (withFriendly) {
            List<Object> before = competitive(Mode.F1_RACE, ana, boris);
            // Faster laps than anything in the championship.
            Match friendly = matches.logFriendly(Mode.F1_RACE, monza, List.of(f1(boris, 1), f1(ana, 2)));
            matches.correctResult(friendly.id(), List.of(
                    lap(boris, 1, 60_000), lap(ana, 2, 61_000)));
            assertEquals(before, competitive(Mode.F1_RACE, ana, boris));
        }

        matches.recordResult(races.get(1).id(), List.of(f1(boris, 1), f1(ana, 2)));
        matches.correctResult(races.get(0).id(), List.of(f1(boris, 1), f1(ana, 2)));
        return competitive(Mode.F1_RACE, ana, boris);
    }

    // Everything that only competitive matches may change.
    private List<Object> competitive(Mode mode, long first, long second) {
        List<Object> all = new ArrayList<>();
        all.add(rows("SELECT match_id, participant_id, rating_before, rating_after FROM rating_change"
                + " ORDER BY match_id, participant_id"));
        all.add(rows("SELECT record_type, track_id, participant_id, match_id, value FROM club_record"
                + " ORDER BY record_type, track_id, participant_id"));
        all.add(stats.ratingLeaderboard(mode));
        rules.game(mode.game()).statTypes()
                .forEach(type -> all.add(stats.statLeaderboard(mode, type.name())));
        all.add(stats.headToHead(mode, first, second));
        Profile profile = stats.profile(first, mode);
        all.add(List.of(profile.wins(), profile.draws(), profile.losses(), profile.stats()));
        return all;
    }

    private long player(String name) {
        return players.create(name, null, null).id();
    }

    private long cs2Team(String name) {
        long team = teams.create(GameType.CS2, name).id();
        for (int i = 1; i <= 5; i++) {
            teams.addPlayer(team, player(name + " " + i));
        }
        return team;
    }

    private Tournament cup(Mode mode, List<Long> ids) {
        return tournaments.create("Cup", mode, FormatType.ROUND_ROBIN, SeedingType.RANDOM, ids);
    }

    private long firstMatch(Tournament tournament) {
        return tournaments.matches(tournament.id()).get(0).id();
    }

    private void record(Tournament tournament, List<SideResult> result) {
        matches.recordResult(firstMatch(tournament), result);
    }

    private static SideResult fifa(long player, int goals) {
        return new SideResult(player, goals, null,
                List.of(new Appearance(player, new FifaStats(goals, 0, goals, 8.0))));
    }

    private static SideResult side(int goals, long... players) {
        List<Appearance> appearances = new ArrayList<>();
        for (long player : players) {
            appearances.add(new Appearance(player, null));
        }
        return new SideResult(0, goals, null, appearances);
    }

    private SideResult cs2(long team, int rounds, int kills) {
        return new SideResult(team, rounds, null, teams.get(team).players().stream()
                .map(player -> new Appearance(player.id(), new Cs2Stats(kills, 10, 1, 80, 40, 1)))
                .toList());
    }

    private static SideResult f1(long driver, int place) {
        return lap(driver, place, 90_000 + place);
    }

    private static SideResult lap(long driver, int place, int bestLap) {
        return new SideResult(driver, null, null, List.of(new Appearance(driver,
                new F1Stats(null, place, place, null, bestLap, 1, 0, false))));
    }

    private List<?> rows(String sql) {
        return jdbc.sql(sql).query().listOfRows();
    }
}
