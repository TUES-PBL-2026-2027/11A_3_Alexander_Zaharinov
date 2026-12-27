package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

/** Round-robin and seeding, through the real services and database. */
class RoundRobinOnPostgresTest extends PostgresTest {

    @Autowired
    private PlayerService players;

    @Autowired
    private TournamentService tournaments;

    @Autowired
    private MatchService matches;

    @Test
    void aRoundRobinWithDrawsIsPlayedToTheEnd() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora", "Dan");
        Tournament league = create(FormatType.ROUND_ROBIN, SeedingType.IN_GAME_RATING, ids);
        assertEquals(2, tournaments.matches(league.id()).size());

        play(league, 1, 0, 2, 0); // Ana - Dan
        assertEquals(2, tournaments.matches(league.id()).size());
        play(league, 1, 1, 1, 1); // Boris - Cora
        assertEquals(4, tournaments.matches(league.id()).size());
        play(league, 2, 0, 1, 0); // Ana - Cora
        play(league, 2, 1, 3, 0); // Boris - Dan
        assertEquals(6, tournaments.matches(league.id()).size());
        play(league, 3, 0, 0, 0); // Ana - Boris
        play(league, 3, 1, 2, 1); // Cora - Dan

        assertEquals(6, tournaments.matches(league.id()).size());
        assertEquals(List.of("1 Ana", "2 Boris", "3 Cora", "4 Dan"), standings(league));
    }

    @Test
    void aWinnerCanBeCorrectedAfterTheNextRoundIsPlayed() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        Tournament league = create(FormatType.ROUND_ROBIN, SeedingType.IN_GAME_RATING, ids);
        play(league, 1, 1, 1, 0); // Boris - Cora
        play(league, 2, 0, 1, 0); // Ana - Cora

        correct(league, 1, 1, 0, 1); // Cora won after all

        assertEquals(3, tournaments.matches(league.id()).size());
        assertEquals(List.of("1 Ana", "2 Cora", "3 Boris"), standings(league));
    }

    @Test
    void aDrawIsAcceptedInARoundRobinButNotInAKnockout() {
        List<Long> ids = createPlayers("Ana", "Boris");
        Tournament league = create(FormatType.ROUND_ROBIN, SeedingType.CLUB_RATING, ids);
        Tournament cup = create(FormatType.KNOCKOUT, SeedingType.CLUB_RATING, ids);

        play(league, 1, 0, 1, 1);

        assertThrows(InvalidInputException.class, () -> play(cup, 1, 0, 1, 1));
        assertEquals(List.of("1 Ana", "1 Boris"), standings(league));
    }

    @Test
    void theInGameRatingDecidesTheSeedsAndTheFirstRound() {
        // Mixed up on purpose: in the order of signing up, Ana would meet Dan instead of Boris.
        List<Long> ids = List.of(
                players.create("Ana", 90, null).id(),
                players.create("Boris", 60, null).id(),
                players.create("Cora", 70, null).id(),
                players.create("Dan", 80, null).id());

        Tournament cup = create(FormatType.KNOCKOUT, SeedingType.IN_GAME_RATING, ids);

        assertEquals(List.of(ids.get(0), ids.get(3), ids.get(2), ids.get(1)), seeds(cup));
        // Seed 1 meets seed 4, and seed 2 meets seed 3.
        assertEquals(List.of(ids.get(0), ids.get(1)), sides(match(cup, 1, 0)));
        assertEquals(List.of(ids.get(2), ids.get(3)), sides(match(cup, 1, 1)));
    }

    @Test
    void theClubRatingDecidesTheSeeds() {
        List<Long> ids = createPlayers("Ana", "Boris", "Cora");
        Tournament first = create(FormatType.KNOCKOUT, SeedingType.CLUB_RATING, ids.subList(0, 2));
        play(first, 1, 0, 0, 1); // Boris beats Ana

        Tournament second = create(FormatType.KNOCKOUT, SeedingType.CLUB_RATING, ids);

        assertEquals(List.of(ids.get(1), ids.get(2), ids.get(0)), seeds(second));
    }

    private List<Long> createPlayers(String... names) {
        List<Long> ids = new ArrayList<>();
        for (String name : names) {
            ids.add(players.create(name, null, null).id());
        }
        return ids;
    }

    private Tournament create(FormatType format, SeedingType seeding, List<Long> ids) {
        return tournaments.create("Cup", Mode.FIFA_1V1, format, seeding, ids);
    }

    private Match match(Tournament tournament, int round, int slot) {
        return tournaments.matches(tournament.id()).stream()
                .filter(match -> match.round() == round && match.slot() == slot)
                .findFirst()
                .orElseThrow();
    }

    // The goals go to the sides in the order of their ids, so the player who signed up first is first.
    private void play(Tournament tournament, int round, int slot, int firstGoals, int secondGoals) {
        Match match = match(tournament, round, slot);
        matches.recordResult(match.id(), result(match, firstGoals, secondGoals));
    }

    private void correct(Tournament tournament, int round, int slot, int firstGoals, int secondGoals) {
        Match match = match(tournament, round, slot);
        matches.correctResult(match.id(), result(match, firstGoals, secondGoals));
    }

    private List<SideResult> result(Match match, int firstGoals, int secondGoals) {
        List<Long> ids = sides(match);
        return List.of(side(ids.get(0), firstGoals), side(ids.get(1), secondGoals));
    }

    private static SideResult side(long playerId, int goals) {
        return new SideResult(playerId, goals, null, List.of(new Appearance(playerId, null)));
    }

    // A loaded match lists its sides by id, not in the order of the pairing.
    private static List<Long> sides(Match match) {
        return match.entries().stream().map(side -> side.participant().id()).toList();
    }

    private List<Long> seeds(Tournament tournament) {
        return jdbc.sql("SELECT participant_id FROM tournament_entry WHERE tournament_id = ? ORDER BY seed")
                .param(tournament.id())
                .query(Long.class)
                .list();
    }

    private List<String> standings(Tournament tournament) {
        return tournaments.standings(tournament.id()).stream()
                .map(standing -> standing.rank() + " " + standing.participant().displayName())
                .sorted()
                .toList();
    }
}
