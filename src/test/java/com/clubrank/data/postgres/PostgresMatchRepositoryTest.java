package com.clubrank.data.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.data.MatchRepository;
import com.clubrank.data.PlayerRepository;
import com.clubrank.data.TournamentRepository;
import com.clubrank.model.Appearance;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;

class PostgresMatchRepositoryTest extends PostgresTest {

    @Autowired
    private MatchRepository matches;

    @Autowired
    private TournamentRepository tournaments;

    @Autowired
    private PlayerRepository players;

    @Test
    void aResultIsReadBackAndCanBeReplaced() {
        Player ana = players.create("Ana", null, null);
        Player boris = players.create("Boris", null, null);
        long cup = tournaments.create("Cup", Mode.FIFA_1V1, FormatType.KNOCKOUT, SeedingType.RANDOM, null,
                Instant.parse("2026-12-01T10:00:00Z"), List.of(ana.id(), boris.id())).id();
        matches.create(cup, Mode.FIFA_1V1, 1, 0, null, List.of(ana.id(), boris.id()));

        Match unplayed = matches.findByTournament(cup).get(0);
        assertNull(unplayed.playedAt());
        assertEquals(List.of(new MatchEntry(ana, null, null, List.of()),
                new MatchEntry(boris, null, null, List.of())), unplayed.entries());

        Instant time = Instant.parse("2026-12-02T18:30:00.123456Z");
        // One side with stats but no match rating, and one without any stats.
        Match draw = withSides(unplayed, time,
                new MatchEntry(ana, 1, 5, List.of(new Appearance(ana.id(), new FifaStats(1, 0, 3, null)))),
                new MatchEntry(boris, 1, 4, List.of(new Appearance(boris.id(), null))));
        matches.saveResult(draw);
        assertEquals(draw, matches.findById(unplayed.id()).orElseThrow());

        Match corrected = withSides(unplayed, time,
                new MatchEntry(ana, 2, null, List.of(new Appearance(ana.id(), null))),
                new MatchEntry(boris, 1, null,
                        List.of(new Appearance(boris.id(), new FifaStats(1, 0, 2, 7.5)))));
        matches.saveResult(corrected);
        assertEquals(corrected, matches.findById(unplayed.id()).orElseThrow());
        assertEquals(List.of(corrected), matches.findPlayed(Mode.FIFA_1V1));
    }

    private static Match withSides(Match match, Instant playedAt, MatchEntry... sides) {
        return new Match(match.id(), match.tournamentId(), match.mode(), match.round(), match.slot(),
                match.trackId(), playedAt, List.of(sides));
    }
}
