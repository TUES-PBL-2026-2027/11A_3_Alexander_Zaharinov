package com.clubrank.logic.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

import com.clubrank.data.TeamRepository;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.PlayerStats;
import com.clubrank.model.RecordType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Team;

/**
 * Formula 1: every driver is a side of their own, and a match is a race. A driver who is entered in the
 * championship but missed the race has no appearance in it.
 */
@Component
public class F1Game implements Game {

    private static final int MIN_TEAM_SIZE = 2;

    private static final List<StatType> STATS = List.of(
            StatType.total("wins", F1Stats.class, stats -> finishedWithin(stats, 1)),
            StatType.total("podiums", F1Stats.class, stats -> finishedWithin(stats, 3)),
            StatType.total("positions gained", F1Stats.class,
                    stats -> stats.dnf() ? 0 : stats.positionsGained()),
            new StatType("best lap", true, F1Game::bestLap),
            StatType.total("pit stops", F1Stats.class, F1Stats::pitStops),
            StatType.total("penalty seconds", F1Stats.class, F1Stats::penaltySeconds),
            StatType.total("DNFs", F1Stats.class, stats -> stats.dnf() ? 1 : 0));

    private final TeamRepository teams;

    public F1Game(TeamRepository teams) {
        this.teams = teams;
    }

    @Override
    public GameType type() {
        return GameType.F1;
    }

    @Override
    public Set<Mode> modes() {
        return Set.of(Mode.F1_RACE);
    }

    @Override
    public Set<FormatType> allowedFormats() {
        return Set.of(FormatType.CHAMPIONSHIP);
    }

    @Override
    public boolean needsTrack() {
        return true;
    }

    // A driver may have no team. A team that a driver enters with needs a second driver.
    @Override
    public void checkEntrant(Mode mode, Participant entrant) {
        if (!(entrant instanceof Player)) {
            throw new InvalidInputException("Only drivers can enter a championship");
        }
        teams.findByPlayer(entrant.id(), GameType.F1)
                .filter(team -> team.players().size() < MIN_TEAM_SIZE)
                .ifPresent(team -> {
                    throw new InvalidInputException("The F1 team " + team.name() + " needs at least 2 drivers");
                });
    }

    // The team of each driver is written into the result, so that it stays when the driver moves on.
    @Override
    public List<SideResult> completeResult(Match before, List<SideResult> result) {
        return result.stream()
                .map(side -> new SideResult(side.participantId(), side.score(), side.penaltyScore(),
                        side.appearances().stream().map(appearance -> withTeam(before, appearance)).toList()))
                .toList();
    }

    @Override
    public void validate(Match before, Match after, boolean needsWinner) {
        Set<Long> entered = new HashSet<>();
        before.entries().forEach(side -> entered.add(side.participant().id()));
        Set<Long> listed = new HashSet<>();
        for (MatchEntry side : after.entries()) {
            long driver = side.participant().id();
            if (!entered.contains(driver) || !listed.add(driver)) {
                throw new InvalidInputException("Each driver of the championship can be listed once");
            }
            if (side.score() != null || side.penaltyScore() != null) {
                throw new InvalidInputException("A race has no scores, only positions");
            }
        }

        List<MatchEntry> racing = sidesThatPlayed(after);
        if (racing.size() < 2) {
            throw new InvalidInputException("A race needs at least 2 drivers");
        }
        List<F1Stats> all = new ArrayList<>();
        for (MatchEntry side : racing) {
            all.add(checkDriver(side));
        }
        checkPositions("Grid", all.stream().map(F1Stats::gridPosition).toList());
        checkPositions("Finish", all.stream().map(F1Stats::finishPosition).toList());
        checkDnfsAreLast(all);
    }

    @Override
    public List<MatchEntry> sidesThatPlayed(Match match) {
        return match.entries().stream().filter(side -> !side.appearances().isEmpty()).toList();
    }

    // Finishing ahead wins the duel. That is all Elo needs to know about a race.
    @Override
    public double duel(MatchEntry a, MatchEntry b) {
        Optional<F1Stats> first = statsOf(a);
        Optional<F1Stats> second = statsOf(b);
        if (first.isEmpty() || second.isEmpty()) {
            return 0.5;
        }
        return first.get().finishPosition() < second.get().finishPosition() ? 1 : 0;
    }

    // Even the first place is no win for somebody who did not finish.
    @Override
    public Optional<MatchEntry> winner(Match match) {
        return Game.super.winner(match).filter(side -> statsOf(side).filter(stats -> !stats.dnf()).isPresent());
    }

    @Override
    public Set<RecordType> recordTypes() {
        return Set.of(RecordType.LAP_RECORD, RecordType.PERSONAL_BEST_LAP, RecordType.MOST_POSITIONS_GAINED,
                RecordType.LONGEST_WIN_STREAK);
    }

    @Override
    public List<ClubRecord> recordCandidates(Match match) {
        List<ClubRecord> candidates = new ArrayList<>();
        for (MatchEntry side : sidesThatPlayed(match)) {
            F1Stats stats = statsOf(side).orElse(null);
            if (stats == null) {
                continue;
            }
            long driver = side.participant().id();
            // Lap records are kept per track, so a lap without one cannot count.
            if (stats.bestLapMs() != null && match.trackId() != null) {
                for (RecordType type : List.of(RecordType.LAP_RECORD, RecordType.PERSONAL_BEST_LAP)) {
                    candidates.add(new ClubRecord(type, match.mode(), match.trackId(), driver, match.id(),
                            stats.bestLapMs()));
                }
            }
            if (!stats.dnf()) {
                candidates.add(new ClubRecord(RecordType.MOST_POSITIONS_GAINED, match.mode(), null, driver,
                        match.id(), stats.positionsGained()));
            }
        }
        return candidates;
    }

    @Override
    public List<StatType> statTypes() {
        return STATS;
    }

    private Appearance withTeam(Match before, Appearance appearance) {
        if (!(appearance.stats() instanceof F1Stats stats)) {
            return appearance; // validate refuses it
        }
        Optional<F1Stats> saved = before.entries().stream()
                .flatMap(side -> side.appearances().stream())
                .filter(old -> old.playerId() == appearance.playerId())
                .map(old -> (F1Stats) old.stats())
                .findFirst();
        Long team;
        if (saved.isPresent()) {
            // A correction keeps the team of that day, also when it was none.
            team = saved.get().teamId();
        } else if (stats.teamId() != null) {
            team = teams.findById(stats.teamId())
                    .filter(given -> given.game() == GameType.F1)
                    .orElseThrow(() -> new InvalidInputException("There is no F1 team with id " + stats.teamId()))
                    .id();
        } else {
            team = teams.findByPlayer(appearance.playerId(), GameType.F1).map(Team::id).orElse(null);
        }
        return new Appearance(appearance.playerId(), new F1Stats(team, stats.gridPosition(), stats.finishPosition(),
                stats.totalTimeMs(), stats.bestLapMs(), stats.pitStops(), stats.penaltySeconds(), stats.dnf()));
    }

    private F1Stats checkDriver(MatchEntry side) {
        if (side.appearances().size() != 1
                || side.appearances().get(0).playerId() != side.participant().id()
                || !(side.appearances().get(0).stats() instanceof F1Stats stats)) {
            throw new InvalidInputException("Each driver needs their own race result");
        }
        if (stats.totalTimeMs() != null && stats.totalTimeMs() <= 0
                || stats.bestLapMs() != null && stats.bestLapMs() <= 0) {
            throw new InvalidInputException("Times must be more than 0");
        }
        if (stats.pitStops() < 0 || stats.penaltySeconds() < 0) {
            throw new InvalidInputException("Pit stops and penalty seconds cannot be negative");
        }
        return stats;
    }

    private void checkPositions(String name, List<Integer> positions) {
        List<Integer> expected = IntStream.rangeClosed(1, positions.size()).boxed().toList();
        if (!positions.stream().sorted().toList().equals(expected)) {
            throw new InvalidInputException(name + " positions must be 1 to " + positions.size() + " without repeats");
        }
    }

    private void checkDnfsAreLast(List<F1Stats> all) {
        int finishers = (int) all.stream().filter(stats -> !stats.dnf()).count();
        if (all.stream().anyMatch(stats -> !stats.dnf() && stats.finishPosition() > finishers)) {
            throw new InvalidInputException("Drivers who did not finish are placed after all finishers");
        }
    }

    private Optional<F1Stats> statsOf(MatchEntry side) {
        return side.appearances().stream()
                .map(Appearance::stats)
                .filter(F1Stats.class::isInstance)
                .map(F1Stats.class::cast)
                .findFirst();
    }

    private static int finishedWithin(F1Stats stats, int place) {
        return !stats.dnf() && stats.finishPosition() <= place ? 1 : 0;
    }

    private static OptionalDouble bestLap(List<PlayerStats> stats) {
        return stats.stream()
                .map(one -> ((F1Stats) one).bestLapMs())
                .filter(lap -> lap != null)
                .mapToDouble(Integer::doubleValue)
                .min();
    }
}
