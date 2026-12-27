package com.clubrank.model;

import java.util.List;

/**
 * One side of a match. The scores are Integer because an unplayed match has none,
 * and most matches have no penalties.
 */
public record MatchEntry(Participant participant, Integer score, Integer penaltyScore,
        List<Appearance> appearances) {

    public MatchEntry {
        appearances = List.copyOf(appearances);
    }
}
