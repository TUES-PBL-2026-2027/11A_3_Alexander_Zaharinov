package com.clubrank.logic.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.MatchRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.events.ResultListener;
import com.clubrank.logic.format.TournamentState;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Participant;
import com.clubrank.model.SideResult;

/**
 * Records and corrects results. It checks and saves them, and then only says that it happened.
 * Each method is one transaction: if anything fails, a listener included, nothing is changed.
 */
@Service
@Transactional
public class MatchService {

    private final MatchRepository matches;
    private final TournamentService tournaments;
    private final RuleBook rules;
    private final List<ResultListener> listeners;
    private final Clock clock;

    public MatchService(MatchRepository matches, TournamentService tournaments, RuleBook rules,
            List<ResultListener> listeners, Clock clock) {
        this.matches = matches;
        this.tournaments = tournaments;
        this.rules = rules;
        this.listeners = listeners;
        this.clock = clock;
    }

    public Match recordResult(long matchId, List<SideResult> result) {
        Match before = get(matchId);
        if (before.playedAt() != null) {
            throw new ConflictException("The match already has a result, so it can only be corrected");
        }
        TournamentState state = tournaments.state(before.tournamentId());
        // Microseconds, because the database keeps no more than that.
        Match after = withResult(before, state.game().completeResult(before, result),
                clock.instant().truncatedTo(ChronoUnit.MICROS));
        validate(before, after, state);

        matches.saveResult(after);
        listeners.forEach(listener -> listener.onResultRecorded(after));
        return after;
    }

    public Match correctResult(long matchId, List<SideResult> result) {
        Match before = get(matchId);
        if (before.playedAt() == null) {
            throw new ConflictException("The match has no result to correct");
        }
        TournamentState state = tournaments.state(before.tournamentId());
        // The original time, so the match keeps its place in the history.
        Match after = withResult(before, state.game().completeResult(before, result), before.playedAt());
        validate(before, after, state);
        rules.format(state.tournament().format()).checkCorrection(state, after);

        matches.saveResult(after);
        listeners.forEach(listener -> listener.onResultCorrected(after));
        return after;
    }

    private Match get(long matchId) {
        return matches.findById(matchId)
                .orElseThrow(() -> new NotFoundException("There is no match with id " + matchId));
    }

    private void validate(Match before, Match after, TournamentState state) {
        boolean needsWinner = rules.format(state.tournament().format()).needsWinner();
        state.game().validate(before, after, needsWinner);
    }

    private Match withResult(Match before, List<SideResult> result, Instant playedAt) {
        List<MatchEntry> entries = result.stream()
                .map(side -> new MatchEntry(participantOf(before, side.participantId()), side.score(),
                        side.penaltyScore(), side.appearances()))
                .toList();
        return new Match(before.id(), before.tournamentId(), before.mode(), before.round(), before.slot(),
                before.trackId(), playedAt, entries);
    }

    // Taken from the saved match, so the game checks the players against the real participant.
    private Participant participantOf(Match match, long id) {
        return match.entries().stream()
                .map(MatchEntry::participant)
                .filter(participant -> participant.id() == id)
                .findFirst()
                .orElseThrow(() -> new InvalidInputException("The sides must be the ones in the match"));
    }
}
