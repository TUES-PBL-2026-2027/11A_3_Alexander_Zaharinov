package com.clubrank.logic.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.Cs2Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.PlayerStats;
import com.clubrank.model.RecordType;
import com.clubrank.model.Team;

/** Counter-Strike 2: two teams of 5, and the score is the rounds they won. */
@Component
public class Cs2Game extends TwoSidedGame {

    private static final List<StatType> STATS = List.of(
            StatType.total("kills", Cs2Stats.class, Cs2Stats::kills),
            StatType.total("deaths", Cs2Stats.class, Cs2Stats::deaths),
            StatType.total("assists", Cs2Stats.class, Cs2Stats::assists),
            StatType.total("MVPs", Cs2Stats.class, Cs2Stats::mvps),
            StatType.average("average ADR", Cs2Stats.class, Cs2Stats::adr),
            StatType.average("average headshot %", Cs2Stats.class, Cs2Stats::headshotPct),
            new StatType("K/D", false, Cs2Game::killsPerDeath));

    @Override
    public GameType type() {
        return GameType.CS2;
    }

    @Override
    public Set<Mode> modes() {
        return Set.of(Mode.CS2_5V5);
    }

    @Override
    public Set<FormatType> allowedFormats() {
        return Set.of(FormatType.KNOCKOUT, FormatType.ROUND_ROBIN);
    }

    @Override
    public void checkEntrant(Mode mode, Participant entrant) {
        if (!(entrant instanceof Team team) || team.game() != GameType.CS2) {
            throw new InvalidInputException("Only CS2 teams can enter a CS2 tournament");
        }
        if (team.players().size() < mode.sideSize()) {
            throw new InvalidInputException(team.name() + " needs at least 5 players to enter");
        }
    }

    // needsWinner makes no difference here: a CS2 match never ends in a draw.
    @Override
    public void validate(Match before, Match after, boolean needsWinner) {
        super.validate(before, after, needsWinner);
        MatchEntry first = after.entries().get(0);
        MatchEntry second = after.entries().get(1);
        if (first.score().equals(second.score())) {
            throw new InvalidInputException("A CS2 match cannot end in a draw");
        }
        // Also across the two sides: after a transfer somebody could be allowed on both.
        Set<Long> playing = new HashSet<>();
        for (MatchEntry side : after.entries()) {
            if (side.penaltyScore() != null) {
                throw new InvalidInputException("CS2 has no penalties");
            }
            checkPlayers(before, side, playing);
            side.appearances().forEach(appearance -> checkStats(appearance.stats()));
        }
    }

    @Override
    public Set<RecordType> recordTypes() {
        return Set.of(RecordType.MOST_KILLS, RecordType.HIGHEST_ADR, RecordType.BEST_KD,
                RecordType.LONGEST_WIN_STREAK);
    }

    // These belong to the player. Only the win streak belongs to the team.
    @Override
    public List<ClubRecord> recordCandidates(Match match) {
        List<ClubRecord> candidates = new ArrayList<>();
        for (MatchEntry side : match.entries()) {
            for (Appearance appearance : side.appearances()) {
                if (appearance.stats() instanceof Cs2Stats stats) {
                    long player = appearance.playerId();
                    candidates.add(candidate(RecordType.MOST_KILLS, match, player, stats.kills()));
                    candidates.add(candidate(RecordType.HIGHEST_ADR, match, player, stats.adr()));
                    candidates.add(candidate(RecordType.BEST_KD, match, player, StatType.round(stats.kd())));
                }
            }
        }
        return candidates;
    }

    @Override
    public List<StatType> statTypes() {
        return STATS;
    }

    private void checkPlayers(Match before, MatchEntry side, Set<Long> playing) {
        if (side.appearances().size() != Mode.CS2_5V5.sideSize()) {
            throw new InvalidInputException("Each side needs exactly 5 players");
        }
        Set<Long> allowed = allowedPlayers(before, (Team) side.participant());
        for (Appearance appearance : side.appearances()) {
            if (!allowed.contains(appearance.playerId())) {
                throw new InvalidInputException("Player " + appearance.playerId() + " does not play for "
                        + side.participant().displayName());
            }
            if (!playing.add(appearance.playerId())) {
                throw new InvalidInputException("Nobody can play twice in one match");
            }
        }
    }

    // The team as it is today, and whoever already played for it in this match. So an old match can
    // still be corrected after a player has left.
    private Set<Long> allowedPlayers(Match before, Team team) {
        Set<Long> allowed = before.entries().stream()
                .filter(side -> side.participant().id() == team.id())
                .flatMap(side -> side.appearances().stream())
                .map(Appearance::playerId)
                .collect(Collectors.toSet());
        team.players().forEach(player -> allowed.add(player.id()));
        return allowed;
    }

    private void checkStats(PlayerStats written) {
        if (written == null) {
            return;
        }
        if (!(written instanceof Cs2Stats stats)) {
            throw new InvalidInputException("A CS2 match takes CS2 stats");
        }
        if (stats.kills() < 0 || stats.deaths() < 0 || stats.assists() < 0 || stats.mvps() < 0) {
            throw new InvalidInputException("Kills, deaths, assists and MVPs cannot be negative");
        }
        // Written as "not inside the range", so that NaN is refused too.
        if (!(stats.adr() >= 0)) {
            throw new InvalidInputException("ADR cannot be negative");
        }
        if (!(stats.headshotPct() >= 0 && stats.headshotPct() <= 100)) {
            throw new InvalidInputException("The headshot percentage is from 0 to 100");
        }
    }

    // All kills divided by all deaths, which is not the same as the average of the K/D of each match.
    private static OptionalDouble killsPerDeath(List<PlayerStats> stats) {
        int kills = 0;
        int deaths = 0;
        for (PlayerStats one : stats) {
            kills += ((Cs2Stats) one).kills();
            deaths += ((Cs2Stats) one).deaths();
        }
        return OptionalDouble.of(StatType.round((double) kills / Math.max(deaths, 1)));
    }

    private static ClubRecord candidate(RecordType type, Match match, long player, double value) {
        return new ClubRecord(type, match.mode(), null, player, match.id(), value);
    }
}
