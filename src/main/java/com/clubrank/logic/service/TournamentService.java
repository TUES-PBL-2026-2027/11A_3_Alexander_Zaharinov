package com.clubrank.logic.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.TournamentRepository;
import com.clubrank.data.TrackRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.format.Pairing;
import com.clubrank.logic.format.Standing;
import com.clubrank.logic.format.TournamentFormat;
import com.clubrank.logic.format.TournamentState;
import com.clubrank.logic.game.Game;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;
import com.clubrank.model.Track;
import com.clubrank.model.Tournament;

@Service
@Transactional
public class TournamentService {

    private static final int MAX_NAME = 100;

    private final TournamentRepository tournaments;
    private final MatchRepository matches;
    private final ParticipantRepository participants;
    private final TrackRepository tracks;
    private final RuleBook rules;
    private final Clock clock;

    public TournamentService(TournamentRepository tournaments, MatchRepository matches,
            ParticipantRepository participants, TrackRepository tracks, RuleBook rules, Clock clock) {
        this.tracks = tracks;
        this.tournaments = tournaments;
        this.matches = matches;
        this.participants = participants;
        this.rules = rules;
        this.clock = clock;
    }

    /** For entrants that are already sides: single players and teams, without tracks. */
    public Tournament create(String name, Mode mode, FormatType formatType, SeedingType seeding,
            List<Long> participantIds) {
        return createTournament(name, mode, formatType, seeding, participantIds, List.of(), null);
    }

    /**
     * For FIFA 2v2, 3v3 and 4v4, where players sign up and the sides are formed for this tournament.
     *
     * @param playerIds in the order of signing up
     */
    public Tournament create(String name, Mode mode, FormatType formatType, SeedingType seeding,
            List<Long> playerIds, SideFormingType sideForming) {
        return createTournament(name, mode, formatType, seeding, playerIds, List.of(), sideForming);
    }

    /**
     * For a championship.
     *
     * @param trackIds one for each race, in calendar order
     */
    public Tournament create(String name, Mode mode, FormatType formatType, SeedingType seeding,
            List<Long> participantIds, List<Long> trackIds) {
        return createTournament(name, mode, formatType, seeding, participantIds, trackIds, null);
    }

    // Creates the tournament and its first matches.
    private Tournament createTournament(String name, Mode mode, FormatType formatType, SeedingType seeding,
            List<Long> participantIds, List<Long> trackIds, SideFormingType sideForming) {
        String clean = Names.clean(name, MAX_NAME);
        if (mode == null || formatType == null || seeding == null) {
            throw new InvalidInputException("A tournament needs a mode, a format and a seeding");
        }
        Game game = rules.game(mode.game());
        if (!game.modes().contains(mode)) {
            throw new InvalidInputException(mode + " is not supported yet");
        }
        if (!game.allowedFormats().contains(formatType)) {
            throw new InvalidInputException(game.type() + " does not allow " + formatType);
        }
        TournamentFormat format = rules.format(formatType);
        checkTracks(format, trackIds);
        if (mode.needsSideForming() != (sideForming != null)) {
            throw new InvalidInputException(mode.needsSideForming()
                    ? mode + " needs a way of forming the sides"
                    : mode + " has no sides to form");
        }
        List<Participant> entries = findEntrants(participantIds, game, mode);
        if (sideForming != null) {
            entries = formSides(entries, mode, sideForming);
        }
        List<Participant> entriesBySeed = rules.seeding(seeding).seed(entries, mode);

        Tournament tournament = tournaments.create(clean, mode, formatType, seeding, sideForming,
                clock.instant().truncatedTo(ChronoUnit.MICROS),
                entriesBySeed.stream().map(Participant::id).toList());
        for (Pairing pairing : format.createFirstRound(entriesBySeed, trackIds)) {
            matches.create(tournament.id(), mode, pairing.round(), pairing.slot(), pairing.trackId(),
                    pairing.participants().stream().map(Participant::id).toList());
        }
        return tournament;
    }

    public Tournament get(long id) {
        return tournaments.findById(id)
                .orElseThrow(() -> new NotFoundException("There is no tournament with id " + id));
    }

    public List<Match> matches(long tournamentId) {
        get(tournamentId);
        return matches.findByTournament(tournamentId);
    }

    public List<Standing> standings(long tournamentId) {
        TournamentState state = state(tournamentId);
        return rules.format(state.tournament().format()).standings(state);
    }

    /** The constructors' standings of a championship. Empty for other formats. */
    public List<Standing> teamStandings(long tournamentId) {
        TournamentState state = state(tournamentId);
        return rules.format(state.tournament().format()).teamStandings(state);
    }

    /** The tournament as it is saved now, in the shape a format works with. */
    public TournamentState state(long tournamentId) {
        Tournament tournament = get(tournamentId);
        List<Long> ids = tournaments.findEntrantIds(tournamentId);
        Map<Long, Participant> found = participants.findByIds(ids);
        return new TournamentState(tournament, rules.game(tournament.mode().game()),
                ids.stream().map(found::get).toList(), matches.findByTournament(tournamentId));
    }

    // Turns the players into lineups, which then enter the tournament instead of them.
    private List<Participant> formSides(List<Participant> entrants, Mode mode, SideFormingType sideForming) {
        int size = mode.sideSize();
        if (entrants.size() % size != 0 || entrants.size() < 2 * size) {
            throw new InvalidInputException(
                    mode + " needs a number of players that makes at least two sides of " + size);
        }
        // checkEntrant has made sure that they are all players.
        List<Player> players = entrants.stream().map(Player.class::cast).toList();
        List<Long> ids = rules.sideForming(sideForming).formSides(mode, players).stream()
                .map(side -> participants.createLineup(side.stream().map(Player::id).toList()))
                .toList();
        Map<Long, Participant> lineups = participants.findByIds(ids);
        return ids.stream().map(lineups::get).toList();
    }

    private void checkTracks(TournamentFormat format, List<Long> trackIds) {
        format.checkTracks(trackIds);
        if (trackIds.isEmpty()) {
            return;
        }
        List<Long> known = tracks.findAll().stream().map(Track::id).toList();
        for (Long id : trackIds) {
            if (!known.contains(id)) {
                throw new NotFoundException("There is no track with id " + id);
            }
        }
    }

    private List<Participant> findEntrants(List<Long> ids, Game game, Mode mode) {
        if (ids == null || ids.size() < 2) {
            throw new InvalidInputException("A tournament needs at least 2 entrants");
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new InvalidInputException("Nobody can enter twice");
        }
        // The map has no order, so the entrants are picked in the order of the ids.
        Map<Long, Participant> found = participants.findByIds(ids);
        return ids.stream().map(id -> {
            Participant entrant = found.get(id);
            if (entrant == null) {
                throw new NotFoundException("There is no participant with id " + id);
            }
            game.checkEntrant(mode, entrant);
            return entrant;
        }).toList();
    }
}
