package com.clubrank.logic.rating;

import java.util.Map;

import com.clubrank.model.Participant;

/** The ratings of one mode at one moment. */
public class RatingTable {

    private static final double START = 1000;

    private final Map<Long, Double> ratings;

    public RatingTable(Map<Long, Double> ratings) {
        this.ratings = Map.copyOf(ratings);
    }

    public double of(long id) {
        return ratings.getOrDefault(id, START);
    }

    /** A player or team has its own rating. A lineup has the average of its players. */
    public double of(Participant participant) {
        return participant.competitorIds().stream().mapToDouble(this::of).average().orElseThrow();
    }
}
