package com.clubrank.logic.game;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.clubrank.model.ClubRecord;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.RecordType;
import com.clubrank.model.SideResult;

/** The rules of one game. */
public interface Game {

    GameType type();

    Set<Mode> modes();

    Set<FormatType> allowedFormats();

    /**
     * Throws InvalidInputException if the result breaks a rule.
     *
     * @param before the match as it is saved now
     * @param after the same match with the new result
     * @param needsWinner true when the format cannot go on after a draw
     */
    void validate(Match before, Match after, boolean needsWinner);

    /** How a did against b: 1 for a win, 0.5 for a draw, 0 for a loss. */
    double duel(MatchEntry a, MatchEntry b);

    Set<RecordType> recordTypes();

    /**
     * Everything reached in this match that could be a record. Win streaks are left out, because they
     * need more than one match.
     */
    List<ClubRecord> recordCandidates(Match match);

    List<StatType> statTypes();

    /** True when a match is driven on a track. */
    default boolean needsTrack() {
        return false;
    }

    /** Throws InvalidInputException if this participant cannot enter a tournament of the mode. */
    void checkEntrant(Mode mode, Participant entrant);

    /** Fills in what the organizer may leave out. Called before the result is checked. */
    default List<SideResult> completeResult(Match before, List<SideResult> result) {
        return result;
    }

    /** The sides that took part. Only in a race can somebody be entered and not turn up. */
    default List<MatchEntry> sidesThatPlayed(Match match) {
        return match.entries();
    }

    /** The side that beat every other side. Empty after a draw. */
    default Optional<MatchEntry> winner(Match match) {
        List<MatchEntry> sides = sidesThatPlayed(match);
        return sides.stream()
                .filter(side -> sides.stream()
                        .allMatch(other -> other == side || duel(side, other) == 1))
                .findFirst();
    }
}
