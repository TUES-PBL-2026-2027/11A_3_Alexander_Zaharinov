package com.clubrank.logic.game;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;

/** What games with two sides and a score have in common. FIFA now, CS2 later. */
public abstract class TwoSidedGame implements Game {

    @Override
    public void validate(Match before, Match after, boolean needsWinner) {
        if (after.entries().size() != 2) {
            throw new InvalidInputException("A match has exactly two sides");
        }
        // A result says how the match went, it cannot change who was playing it.
        if (!participantIds(after).equals(participantIds(before))) {
            throw new InvalidInputException("The sides must be the ones in the match");
        }
        for (MatchEntry side : after.entries()) {
            if (side.score() == null || side.score() < 0) {
                throw new InvalidInputException("Both sides need a score of 0 or more");
            }
        }
    }

    @Override
    public double duel(MatchEntry a, MatchEntry b) {
        // Nobody is ahead in a match that is not played yet.
        if (a.score() == null || b.score() == null) {
            return 0.5;
        }
        return compare(a.score(), b.score());
    }

    protected static double compare(int mine, int theirs) {
        if (mine == theirs) {
            return 0.5;
        }
        return mine > theirs ? 1 : 0;
    }

    // A set, because the two sides may be given in any order.
    private Set<Long> participantIds(Match match) {
        List<MatchEntry> sides = match.entries();
        return sides.stream().map(side -> side.participant().id()).collect(Collectors.toSet());
    }
}
