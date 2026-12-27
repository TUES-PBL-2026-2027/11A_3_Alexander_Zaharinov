package com.clubrank.logic.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.RatingRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.game.Game;
import com.clubrank.logic.rating.EloCalculator;
import com.clubrank.logic.rating.RatingTable;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.RatingChange;

/** Keeps the Elo ratings up to date. */
@Component
public class RatingUpdater implements ResultListener {

    private final MatchRepository matches;
    private final RatingRepository ratings;
    private final EloCalculator elo;
    private final RuleBook rules;

    public RatingUpdater(MatchRepository matches, RatingRepository ratings, EloCalculator elo, RuleBook rules) {
        this.matches = matches;
        this.ratings = ratings;
        this.elo = elo;
        this.rules = rules;
    }

    // A new result is the latest one, so it only adds to the ratings.
    @Override
    public void onResultRecorded(Match match) {
        Game game = rules.game(match.mode().game());
        RatingTable current = new RatingTable(ratings.currentRatings(match.mode()));
        ratings.save(elo.calculate(match, game, current));
    }

    // Every later change was worked out from the ratings the old result gave, and so were the changes
    // that came after those. So the whole history of the mode is calculated again.
    @Override
    public void onResultCorrected(Match match) {
        replay(match.mode());
    }

    private void replay(Mode mode) {
        ratings.deleteAll(mode);
        Game game = rules.game(mode.game());
        Map<Long, Double> current = new HashMap<>();
        List<RatingChange> all = new ArrayList<>();
        for (Match played : matches.findPlayed(mode)) {
            for (RatingChange change : elo.calculate(played, game, new RatingTable(current))) {
                current.put(change.participantId(), change.ratingAfter());
                all.add(change);
            }
        }
        ratings.save(all);
    }
}
