package com.clubrank.logic.game;

import java.util.Optional;
import java.util.Set;

import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;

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

    /** The side that beat every other side. Empty after a draw. */
    default Optional<MatchEntry> winner(Match match) {
        return match.entries().stream()
                .filter(side -> match.entries().stream()
                        .allMatch(other -> other == side || duel(side, other) == 1))
                .findFirst();
    }
}
