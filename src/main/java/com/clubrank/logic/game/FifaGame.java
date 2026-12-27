package com.clubrank.logic.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.FifaStats;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.RecordType;

@Component
public class FifaGame extends TwoSidedGame {

    private static final List<StatType> STATS = List.of(
            StatType.total("goals", FifaStats.class, FifaStats::goals),
            StatType.total("assists", FifaStats.class, FifaStats::assists),
            StatType.total("shots", FifaStats.class, FifaStats::shots),
            StatType.average("average match rating", FifaStats.class, FifaStats::matchRating));

    @Override
    public GameType type() {
        return GameType.FIFA;
    }

    @Override
    public Set<Mode> modes() {
        return Set.of(Mode.FIFA_1V1, Mode.FIFA_2V2, Mode.FIFA_3V3, Mode.FIFA_4V4);
    }

    @Override
    public Set<FormatType> allowedFormats() {
        return Set.of(FormatType.KNOCKOUT, FormatType.ROUND_ROBIN);
    }

    // People sign up one by one. The sides of the bigger modes are formed from them afterwards.
    @Override
    public void checkEntrant(Mode mode, Participant entrant) {
        if (!(entrant instanceof Player)) {
            throw new InvalidInputException("Only players can enter " + mode);
        }
    }

    @Override
    public void validate(Match before, Match after, boolean needsWinner) {
        super.validate(before, after, needsWinner);
        checkPenalties(after.entries().get(0), after.entries().get(1), needsWinner);
        for (MatchEntry side : after.entries()) {
            checkPlayers(side);
            checkStats(side);
        }
    }

    @Override
    public Set<RecordType> recordTypes() {
        return Set.of(RecordType.MOST_GOALS, RecordType.BIGGEST_WIN_MARGIN, RecordType.HIGHEST_MATCH_RATING,
                RecordType.LONGEST_WIN_STREAK);
    }

    @Override
    public List<ClubRecord> recordCandidates(Match match) {
        List<ClubRecord> candidates = new ArrayList<>();
        for (MatchEntry side : match.entries()) {
            for (Appearance appearance : side.appearances()) {
                if (appearance.stats() instanceof FifaStats stats) {
                    candidates.add(candidate(RecordType.MOST_GOALS, match, appearance.playerId(), stats.goals()));
                    if (stats.matchRating() != null) {
                        candidates.add(candidate(RecordType.HIGHEST_MATCH_RATING, match, appearance.playerId(),
                                stats.matchRating()));
                    }
                }
            }
            // Zero or less for a draw, a penalty win or a loss, which is never a record.
            MatchEntry other = match.entries().stream().filter(entry -> entry != side).findFirst().orElseThrow();
            for (long playerId : side.participant().competitorIds()) {
                candidates.add(candidate(RecordType.BIGGEST_WIN_MARGIN, match, playerId,
                        side.score() - other.score()));
            }
        }
        return candidates;
    }

    @Override
    public List<StatType> statTypes() {
        return STATS;
    }

    @Override
    public double duel(MatchEntry a, MatchEntry b) {
        double byGoals = super.duel(a, b);
        if (byGoals != 0.5 || a.penaltyScore() == null || b.penaltyScore() == null) {
            return byGoals;
        }
        return compare(a.penaltyScore(), b.penaltyScore());
    }

    private static ClubRecord candidate(RecordType type, Match match, long playerId, double value) {
        return new ClubRecord(type, match.mode(), null, playerId, match.id(), value);
    }

    private void checkPenalties(MatchEntry first, MatchEntry second, boolean needsWinner) {
        // equals, because == on two Integer objects does not compare the numbers.
        if (!needsWinner || !first.score().equals(second.score())) {
            if (first.penaltyScore() != null || second.penaltyScore() != null) {
                throw new InvalidInputException("Penalties are only for a draw that needs a winner");
            }
            return;
        }
        if (first.penaltyScore() == null || second.penaltyScore() == null) {
            throw new InvalidInputException("This match needs a winner, so both sides need a penalty score");
        }
        if (first.penaltyScore() < 0 || second.penaltyScore() < 0
                || first.penaltyScore().equals(second.penaltyScore())) {
            throw new InvalidInputException("Penalty scores must be 0 or more and different");
        }
    }

    // Without this, goals could be given to someone who was not in the match.
    private void checkPlayers(MatchEntry side) {
        List<Long> played = side.appearances().stream().map(Appearance::playerId).sorted().toList();
        List<Long> expected = side.participant().competitorIds().stream().sorted().toList();
        if (!played.equals(expected)) {
            throw new InvalidInputException("The players of a side must be exactly its own players");
        }
    }

    private void checkStats(MatchEntry side) {
        int playerGoals = 0;
        for (Appearance appearance : side.appearances()) {
            if (appearance.stats() == null) {
                continue;
            }
            if (!(appearance.stats() instanceof FifaStats stats)) {
                throw new InvalidInputException("A FIFA match takes FIFA stats");
            }
            if (stats.goals() < 0 || stats.assists() < 0 || stats.shots() < 0) {
                throw new InvalidInputException("Goals, assists and shots cannot be negative");
            }
            if (stats.goals() > stats.shots()) {
                throw new InvalidInputException("A player cannot have more goals than shots");
            }
            Double rating = stats.matchRating();
            // Written as "not inside the range", so that NaN is refused too.
            if (rating != null && !(rating >= 0 && rating <= 10)) {
                throw new InvalidInputException("A match rating is from 0 to 10");
            }
            playerGoals += stats.goals();
        }
        // Fewer is fine: the other side may have scored an own goal.
        if (playerGoals > side.score()) {
            throw new InvalidInputException("The players cannot have more goals than their side");
        }
    }
}
