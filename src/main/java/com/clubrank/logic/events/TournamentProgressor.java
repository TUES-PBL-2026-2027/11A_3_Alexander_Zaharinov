package com.clubrank.logic.events;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.clubrank.data.MatchRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.format.Pairing;
import com.clubrank.logic.format.TournamentState;
import com.clubrank.logic.service.TournamentService;
import com.clubrank.model.Match;
import com.clubrank.model.Participant;

/** Moves a tournament on. It asks the format who plays next, so it works for every format. */
@Component
public class TournamentProgressor implements ResultListener {

    private final TournamentService tournaments;
    private final MatchRepository matches;
    private final RuleBook rules;

    public TournamentProgressor(TournamentService tournaments, MatchRepository matches, RuleBook rules) {
        this.tournaments = tournaments;
        this.matches = matches;
        this.rules = rules;
    }

    @Override
    public void onResultRecorded(Match match) {
        progress(match);
    }

    @Override
    public void onResultCorrected(Match match) {
        progress(match);
    }

    private void progress(Match changed) {
        TournamentState state = tournaments.state(changed.tournamentId());
        // Only up to the changed round, so that a correction looks again at the round after it.
        TournamentState upToChanged = new TournamentState(state.tournament(), state.game(),
                state.entriesBySeed(),
                state.matches().stream().filter(match -> match.round() <= changed.round()).toList());

        for (Pairing pairing : rules.format(state.tournament().format()).nextRound(upToChanged)) {
            List<Long> ids = pairing.participants().stream().map(Participant::id).toList();
            Optional<Match> existing = state.match(pairing.round(), pairing.slot());
            if (existing.isEmpty()) {
                matches.create(changed.tournamentId(), changed.mode(), pairing.round(), pairing.slot(),
                        pairing.trackId(), ids);
            } else if (existing.get().playedAt() == null && !hasSides(existing.get(), ids)) {
                matches.replaceParticipants(existing.get().id(), ids);
            }
        }
    }

    private boolean hasSides(Match match, List<Long> ids) {
        List<Long> current = match.entries().stream().map(side -> side.participant().id()).toList();
        return new HashSet<>(current).equals(new HashSet<>(ids));
    }
}
