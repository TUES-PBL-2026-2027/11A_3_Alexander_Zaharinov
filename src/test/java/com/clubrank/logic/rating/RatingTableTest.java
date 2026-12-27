package com.clubrank.logic.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.clubrank.model.Lineup;
import com.clubrank.model.Player;

class RatingTableTest {

    private final Player ana = new Player(1, "Ana", null, null);
    private final Player boris = new Player(2, "Boris", null, null);

    @Test
    void anyoneWithoutARatingHas1000() {
        RatingTable table = new RatingTable(Map.of());

        assertEquals(1000.0, table.of(ana.id()));
        assertEquals(1000.0, table.of(ana));
    }

    @Test
    void returnsTheSavedRating() {
        RatingTable table = new RatingTable(Map.of(1L, 1016.0));

        assertEquals(1016.0, table.of(ana));
    }

    @Test
    void aLineupHasTheAverageOfItsPlayers() {
        RatingTable table = new RatingTable(Map.of(1L, 1100.0));

        assertEquals(1050.0, table.of(new Lineup(9, List.of(ana, boris))));
    }
}
