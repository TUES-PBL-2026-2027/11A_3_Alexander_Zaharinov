package com.clubrank.logic.seeding;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.data.RatingRepository;
import com.clubrank.logic.rating.RatingTable;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.SeedingType;

/** The highest Elo rating in this mode gets seed 1. */
@Component
public class ByClubRating implements SeedingStrategy {

    private final RatingRepository ratings;

    public ByClubRating(RatingRepository ratings) {
        this.ratings = ratings;
    }

    @Override
    public SeedingType type() {
        return SeedingType.CLUB_RATING;
    }

    @Override
    public List<Participant> seed(List<Participant> entries, Mode mode) {
        RatingTable table = new RatingTable(ratings.currentRatings(mode));
        // sorted keeps equal entries in the order they came in.
        return entries.stream()
                .sorted(Comparator.comparingDouble((Participant entry) -> table.of(entry)).reversed())
                .toList();
    }
}
