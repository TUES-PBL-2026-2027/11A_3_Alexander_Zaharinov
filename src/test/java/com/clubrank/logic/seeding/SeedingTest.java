package com.clubrank.logic.seeding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.clubrank.data.RatingRepository;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Lineup;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;

/** The lists given to seed are in the order of signing up. */
class SeedingTest {

    @Test
    void byClubRatingPutsTheHighestFirst() {
        RatingRepository ratings = mock(RatingRepository.class);
        when(ratings.currentRatings(Mode.FIFA_1V1)).thenReturn(Map.of(2L, 1100.0, 3L, 900.0));
        List<Participant> entries = List.of(player(1), player(2), player(3), player(4));

        // Players 1 and 4 have not played, so both are at 1000 and keep their order.
        assertEquals(List.of(2L, 1L, 4L, 3L),
                ids(new ByClubRating(ratings).seed(entries, Mode.FIFA_1V1)));
    }

    @Test
    void byInGameRatingPutsUnknownRatingsLast() {
        List<Participant> entries = List.of(
                new Player(1, "Ana", null, 99),
                new Player(2, "Boris", 80, null),
                new Player(3, "Cora", 90, null),
                new Player(4, "Dan", null, null),
                new Player(5, "Eva", 80, null));

        assertEquals(List.of(3L, 2L, 5L, 1L, 4L), ids(new ByInGameRating().seed(entries, Mode.FIFA_1V1)));
    }

    @Test
    void byInGameRatingUsesTheF1RatingForRaces() {
        List<Participant> entries = List.of(new Player(1, "Ana", 99, 70), new Player(2, "Boris", 50, 90));

        assertEquals(List.of(2L, 1L), ids(new ByInGameRating().seed(entries, Mode.F1_RACE)));
    }

    @Test
    void aLineupCountsAsTheAverageOfItsKnownInGameRatings() {
        List<Participant> entries = List.of(
                new Lineup(10, List.of(player(1), player(2))),
                new Lineup(11, List.of(new Player(3, "Cora", 70, null), new Player(4, "Dan", 80, null))),
                new Lineup(12, List.of(new Player(5, "Eva", 90, null), player(6))));

        // 90, then 75, then the side nothing is known about.
        assertEquals(List.of(12L, 11L, 10L), ids(new ByInGameRating().seed(entries, Mode.FIFA_2V2)));
    }

    @Test
    void thereIsNoInGameRatingForCs2() {
        assertThrows(InvalidInputException.class,
                () -> new ByInGameRating().seed(List.of(player(1), player(2)), Mode.CS2_5V5));
    }

    @Test
    void randomSeedingShufflesACopy() {
        List<Participant> entries = List.of(player(1), player(2), player(3), player(4), player(5));
        // The same start value gives the same shuffle, so the expected order can be worked out.
        List<Participant> expected = new ArrayList<>(entries);
        Collections.shuffle(expected, new Random(7));

        assertEquals(expected, new RandomSeeding(new Random(7)).seed(entries, Mode.FIFA_1V1));
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), ids(entries));
    }

    private static Player player(long id) {
        return new Player(id, "P" + id, null, null);
    }

    private static List<Long> ids(List<Participant> entries) {
        return entries.stream().map(Participant::id).toList();
    }
}
