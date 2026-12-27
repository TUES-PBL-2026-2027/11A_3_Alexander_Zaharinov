package com.clubrank.model;

/**
 * One driver in one race.
 *
 * @param teamId the team the driver scored for that day, or null without a team
 * @param totalTimeMs null when not known
 * @param bestLapMs null when not known
 * @param dnf did not finish
 */
public record F1Stats(Long teamId, int gridPosition, int finishPosition, Integer totalTimeMs, Integer bestLapMs,
        int pitStops, int penaltySeconds, boolean dnf) implements PlayerStats {

    public int positionsGained() {
        return gridPosition - finishPosition;
    }
}
