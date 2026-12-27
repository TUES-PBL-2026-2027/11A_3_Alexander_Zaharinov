package com.clubrank.model;

import java.util.List;

/**
 * What the organizer types in for one side of a match. It has only the id of the participant,
 * so a result cannot change who the participant is.
 */
public record SideResult(long participantId, Integer score, Integer penaltyScore, List<Appearance> appearances) {

    public SideResult {
        appearances = List.copyOf(appearances);
    }
}
