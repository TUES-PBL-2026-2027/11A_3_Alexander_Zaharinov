package com.clubrank.logic.format;

import java.util.List;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Participant;

/**
 * Strategy: one way of running a tournament. A format only decides who should play whom.
 * It never saves anything.
 */
public interface TournamentFormat {

    FormatType type();

    /** True when a match cannot end in a draw. */
    boolean needsWinner();

    /** Throws InvalidInputException if these tracks do not fit the format. */
    default void checkTracks(List<Long> trackIds) {
        if (!trackIds.isEmpty()) {
            throw new InvalidInputException(type() + " has no tracks");
        }
    }

    /** The track ids are only used by formats with races. */
    List<Pairing> createFirstRound(List<Participant> entriesBySeed, List<Long> trackIds);

    /**
     * The matches that follow the latest round in the state.
     * Empty while that round is being played, and after the last one.
     */
    List<Pairing> nextRound(TournamentState state);

    /**
     * Throws ConflictException if the tournament can no longer take this change.
     *
     * @param state the tournament as it is saved, with the old result
     * @param corrected one of its matches with the new result
     */
    default void checkCorrection(TournamentState state, Match corrected) {
    }

    List<Standing> standings(TournamentState state);

    /** The standings of the teams, for formats that have them. */
    default List<Standing> teamStandings(TournamentState state) {
        return List.of();
    }
}
