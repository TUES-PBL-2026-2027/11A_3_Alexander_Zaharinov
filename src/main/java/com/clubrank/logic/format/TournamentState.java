package com.clubrank.logic.format;

import java.util.List;
import java.util.Optional;

import com.clubrank.logic.game.Game;
import com.clubrank.model.Match;
import com.clubrank.model.Participant;
import com.clubrank.model.Tournament;

/**
 * Everything a format needs to know about a tournament at one moment.
 *
 * @param entriesBySeed the best seed first
 * @param matches all matches created so far, played or not
 */
public record TournamentState(Tournament tournament, Game game, List<Participant> entriesBySeed,
        List<Match> matches) {

    public TournamentState {
        entriesBySeed = List.copyOf(entriesBySeed);
        matches = List.copyOf(matches);
    }

    public Optional<Match> match(int round, int slot) {
        return matches.stream()
                .filter(match -> match.round() == round && match.slot() == slot)
                .findFirst();
    }
}
