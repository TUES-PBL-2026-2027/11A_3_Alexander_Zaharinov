package com.clubrank.logic.sides;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.clubrank.data.RatingRepository;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;

/** For the balanced draw, player 1 is the weakest. So the rating order is the sign-up order backwards. */
class SideFormingTest {

    private final RatingRepository ratings = mock(RatingRepository.class);

    @Test
    void fixedLineupsPutNeighboursTogether() {
        assertEquals(List.of(List.of(1L, 2L), List.of(3L, 4L), List.of(5L, 6L)),
                ids(new FixedLineups().formSides(Mode.FIFA_2V2, players(6))));
        assertEquals(List.of(List.of(1L, 2L, 3L), List.of(4L, 5L, 6L)),
                ids(new FixedLineups().formSides(Mode.FIFA_3V3, players(6))));
    }

    // The expected numbers are places by rating: 1 is the best player.
    @Test
    void theSnakeDraftEvensTheSidesOut() {
        assertEquals(List.of(List.of(1, 4), List.of(2, 3)), draw(Mode.FIFA_2V2, 4));
        assertEquals(List.of(List.of(1, 8), List.of(2, 7), List.of(3, 6), List.of(4, 5)), draw(Mode.FIFA_2V2, 8));
        assertEquals(List.of(List.of(1, 4, 5), List.of(2, 3, 6)), draw(Mode.FIFA_3V3, 6));
        assertEquals(List.of(List.of(1, 4, 5, 8), List.of(2, 3, 6, 7)), draw(Mode.FIFA_4V4, 8));
    }

    private List<List<Integer>> draw(Mode mode, int count) {
        Map<Long, Double> current = new HashMap<>();
        for (long id = 1; id <= count; id++) {
            current.put(id, 900.0 + 10 * id);
        }
        when(ratings.currentRatings(mode)).thenReturn(current);

        return new BalancedDraw(ratings).formSides(mode, players(count)).stream()
                .map(side -> side.stream().map(player -> (int) (count + 1 - player.id())).toList())
                .toList();
    }

    private static List<Player> players(int count) {
        List<Player> players = new ArrayList<>();
        for (long id = 1; id <= count; id++) {
            players.add(new Player(id, "P" + id, null, null));
        }
        return players;
    }

    private static List<List<Long>> ids(List<List<Player>> sides) {
        return sides.stream().map(side -> side.stream().map(Player::id).toList()).toList();
    }
}
