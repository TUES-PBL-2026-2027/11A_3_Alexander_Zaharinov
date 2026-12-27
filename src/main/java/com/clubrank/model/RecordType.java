package com.clubrank.model;

/** The records of all games. Each game says which of them it tracks. */
public enum RecordType {
    MOST_GOALS,
    BIGGEST_WIN_MARGIN,
    HIGHEST_MATCH_RATING,
    MOST_KILLS,
    HIGHEST_ADR,
    BEST_KD,
    LAP_RECORD,
    PERSONAL_BEST_LAP,
    MOST_POSITIONS_GAINED,
    LONGEST_WIN_STREAK;

    // Lap times are the only values where less is better.
    public boolean lowerIsBetter() {
        return this == LAP_RECORD || this == PERSONAL_BEST_LAP;
    }
}
