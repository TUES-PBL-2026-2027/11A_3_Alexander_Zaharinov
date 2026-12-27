package com.clubrank.logic.sides;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.data.RatingRepository;
import com.clubrank.logic.rating.RatingTable;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SideFormingType;

/** Sides of about equal strength, made by a snake draft on the club rating in this mode. */
@Component
public class BalancedDraw implements SideFormingStrategy {

    private final RatingRepository ratings;

    public BalancedDraw(RatingRepository ratings) {
        this.ratings = ratings;
    }

    @Override
    public SideFormingType type() {
        return SideFormingType.BALANCED_DRAW;
    }

    // The sides pick in the order 1, 2, 3, then 3, 2, 1, and so on. Whoever picks first in one round
    // picks last in the next, which evens the sides out.
    @Override
    public List<List<Player>> formSides(Mode mode, List<Player> players) {
        RatingTable table = new RatingTable(ratings.currentRatings(mode));
        List<Player> strongestFirst = players.stream()
                .sorted(Comparator.comparingDouble((Player player) -> table.of(player.id())).reversed())
                .toList();

        int count = players.size() / mode.sideSize();
        List<List<Player>> sides = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            sides.add(new ArrayList<>());
        }
        for (int pick = 0; pick < strongestFirst.size(); pick++) {
            boolean backwards = pick / count % 2 == 1;
            int side = backwards ? count - 1 - pick % count : pick % count;
            sides.get(side).add(strongestFirst.get(pick));
        }
        return sides;
    }
}
