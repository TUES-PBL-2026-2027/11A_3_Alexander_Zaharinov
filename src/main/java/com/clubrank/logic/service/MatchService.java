package com.clubrank.logic.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.TrackRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.events.ResultListener;
import com.clubrank.logic.format.TournamentState;
import com.clubrank.logic.game.Game;
import com.clubrank.model.Appearance;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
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
    private final ParticipantRepository participants;
    private final TrackRepository tracks;
    private final RuleBook rules;
    private final List<ResultListener> listeners;
    private final Clock clock;

    public MatchService(MatchRepository matches, TournamentService tournaments, ParticipantRepository participants,
            TrackRepository tracks, RuleBook rules, List<ResultListener> listeners, Clock clock) {
        this.matches = matches;
        this.tournaments = tournaments;
        this.participants = participants;
        this.tracks = tracks;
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
        Match after = withResult(before, state.game().completeResult(before, result), now());
        validate(before, after, state);

        matches.saveResult(after);
        listeners.forEach(listener -> listener.onResultRecorded(after));
        return after;
    }

    /**
     * Saves a casual match with its result. It is only history: no listener hears about it, so it
     * changes no rating, stat, record or tournament.
     *
     * @param trackId only for a race, otherwise null
     * @param sides the result of each side. In FIFA 2v2 and bigger the sides do not exist yet, so their
     *        participant ids are not used: the players of a side are those in its appearances.
     */
    public Match logFriendly(Mode mode, Long trackId, List<SideResult> sides) {
        if (mode == null || sides == null) {
            throw new InvalidInputException("A friendly needs a mode and the result");
        }
        Game game = rules.game(mode.game());
        if (!game.modes().contains(mode)) {
            throw new InvalidInputException(mode + " is not supported yet");
        }
        checkTrack(game, trackId);
        List<SideResult> named = mode.needsSideForming() ? createLineups(mode, sides) : sides;

        List<Long> ids = named.stream().map(SideResult::participantId).toList();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new InvalidInputException("Nobody can play against themselves");
        }
        Match before = new Match(0, null, mode, null, null, trackId, null, unplayedSides(game, mode, ids));
        Match after = withResult(before, game.completeResult(before, named), now());
        game.validate(before, after, false);

        long id = matches.createFriendly(mode, trackId, ids);
        Match saved = new Match(id, null, mode, null, null, trackId, after.playedAt(), after.entries());
        matches.saveResult(saved);
        return saved;
    }

    public Match correctResult(long matchId, List<SideResult> result) {
        Match before = get(matchId);
        if (before.playedAt() == null) {
            throw new ConflictException("The match has no result to correct");
        }
        if (before.tournamentId() == null) {
            return correctFriendly(before, result);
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

    // Nothing was worked out from a friendly, so there is nothing to work out again.
    private Match correctFriendly(Match before, List<SideResult> result) {
        Game game = rules.game(before.mode().game());
        Match after = withResult(before, game.completeResult(before, result), before.playedAt());
        game.validate(before, after, false);
        matches.saveResult(after);
        return after;
    }

    // Microseconds, because the database keeps no more than that.
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private void checkTrack(Game game, Long trackId) {
        if (game.needsTrack() != (trackId != null)) {
            throw new InvalidInputException(game.needsTrack()
                    ? "A race needs a track"
                    : game.type() + " is not played on a track");
        }
        if (trackId != null && tracks.findAll().stream().noneMatch(track -> track.id() == trackId)) {
            throw new NotFoundException("There is no track with id " + trackId);
        }
    }

    // One new lineup for each side, made of the players who appear for it.
    private List<SideResult> createLineups(Mode mode, List<SideResult> sides) {
        Set<Long> playing = new HashSet<>();
        for (SideResult side : sides) {
            if (side.appearances().size() != mode.sideSize()) {
                throw new InvalidInputException(mode + " needs " + mode.sideSize() + " players on each side");
            }
            for (Appearance appearance : side.appearances()) {
                if (!playing.add(appearance.playerId())) {
                    throw new InvalidInputException("Nobody can play twice in one match");
                }
            }
        }
        Map<Long, Participant> found = participants.findByIds(playing);
        for (long id : playing) {
            if (!(found.get(id) instanceof Player)) {
                throw new NotFoundException("There is no player with id " + id);
            }
        }
        return sides.stream()
                .map(side -> new SideResult(
                        participants.createLineup(side.appearances().stream().map(Appearance::playerId).toList()),
                        side.score(), side.penaltyScore(), side.appearances()))
                .toList();
    }

    private List<MatchEntry> unplayedSides(Game game, Mode mode, List<Long> ids) {
        Map<Long, Participant> found = participants.findByIds(ids);
        return ids.stream()
                .map(id -> {
                    Participant side = found.get(id);
                    if (side == null) {
                        throw new NotFoundException("There is no participant with id " + id);
                    }
                    // A lineup was just made from checked players. Everyone else is checked like an entrant.
                    if (!mode.needsSideForming()) {
                        game.checkEntrant(mode, side);
                    }
                    return new MatchEntry(side, null, null, List.of());
                })
                .toList();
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
