package com.clubrank.data;

import java.util.List;
import java.util.Map;

import com.clubrank.model.Mode;
import com.clubrank.model.RatingChange;

public interface RatingRepository {

    /** The rating of everyone who has played in this mode, by id. */
    Map<Long, Double> currentRatings(Mode mode);

    void save(List<RatingChange> changes);

    void deleteAll(Mode mode);
}
