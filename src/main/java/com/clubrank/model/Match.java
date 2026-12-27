package com.clubrank.model;

import java.time.Instant;
import java.util.List;

/**
 * One match. A match without a tournament is a friendly, and one without playedAt is not played yet.
 * The game is not stored here, because the mode already knows it.
 */
public record Match(long id, Long tournamentId, Mode mode, Integer round, Integer slot, Long trackId,
        Instant playedAt, List<MatchEntry> entries) {

    public Match {
        entries = List.copyOf(entries);
    }
}
