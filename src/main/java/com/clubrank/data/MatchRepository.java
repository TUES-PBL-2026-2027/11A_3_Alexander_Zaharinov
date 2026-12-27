package com.clubrank.data;

import java.util.List;
import java.util.Optional;

import com.clubrank.model.Match;
import com.clubrank.model.Mode;

public interface MatchRepository {

    /** Saves a match that is not played yet. */
    void create(long tournamentId, Mode mode, int round, int slot, Long trackId, List<Long> participantIds);

    /** Saves a match without a tournament, not played yet, and returns its id. */
    long createFriendly(Mode mode, Long trackId, List<Long> participantIds);

    Optional<Match> findById(long id);

    /** By round, then slot. */
    List<Match> findByTournament(long tournamentId);

    /** The played tournament matches of a mode, oldest first. */
    List<Match> findPlayed(Mode mode);

    /** The played friendlies of a mode, oldest first. */
    List<Match> findFriendlies(Mode mode);

    /** Saves playedAt, the scores and the appearances, replacing an earlier result. */
    void saveResult(Match match);

    /** Only for a match that is not played yet. */
    void replaceParticipants(long matchId, List<Long> participantIds);
}
