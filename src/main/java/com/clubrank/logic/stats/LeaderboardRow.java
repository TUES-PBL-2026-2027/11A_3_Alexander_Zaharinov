package com.clubrank.logic.stats;

import com.clubrank.model.Participant;

/** A line of a leaderboard. Equal values have the same rank. */
public record LeaderboardRow(int rank, Participant participant, double value) {
}
