package com.clubrank.logic.stats;

import java.util.List;
import java.util.Map;

import com.clubrank.model.ClubRecord;
import com.clubrank.model.Match;
import com.clubrank.model.Participant;
import com.clubrank.model.RatingChange;

/**
 * Everything about one player or team in one mode. Only tournament matches count for the numbers.
 *
 * @param ratingHistory empty for someone who is not rated in this mode
 * @param stats the statistic's name and value, without the ones nothing is known about
 * @param matches the oldest first, friendlies included
 */
public record Profile(Participant participant, List<RatingChange> ratingHistory, int wins, int draws, int losses,
        Map<String, Double> stats, List<ClubRecord> records, List<Match> matches) {
}
