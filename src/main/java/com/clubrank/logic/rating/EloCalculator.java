package com.clubrank.logic.rating;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.logic.game.Game;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.RatingChange;

/** Elo for any game. It only asks the game who did better, through duel. */
@Component
public class EloCalculator {

    private static final double K = 32;

    /** Works out the changes of a played match. The table itself is not changed. */
    public List<RatingChange> calculate(Match match, Game game, RatingTable ratings) {
        List<RatingChange> changes = new ArrayList<>();
        List<MatchEntry> sides = game.sidesThatPlayed(match);
        for (MatchEntry side : sides) {
            double mine = ratings.of(side.participant());
            double surprise = 0;
            for (MatchEntry other : sides) {
                if (other != side) {
                    surprise += game.duel(side, other) - expected(mine, ratings.of(other.participant()));
                }
            }
            // Divided by the number of opponents, so a race moves a rating about as much as one match.
            double change = round(K / (sides.size() - 1) * surprise);

            for (long id : side.participant().competitorIds()) {
                double before = ratings.of(id);
                changes.add(new RatingChange(match.id(), id, before, round(before + change)));
            }
        }
        return changes;
    }

    // The score to expect from a rating a against a rating b, from 0 to 1.
    private double expected(double a, double b) {
        return 1 / (1 + Math.pow(10, (b - a) / 400));
    }

    // Two decimals, like the database, so a replay gives exactly the same numbers.
    private double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
