package com.clubrank.logic.stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.RatingRepository;
import com.clubrank.data.RecordRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.game.Game;
import com.clubrank.logic.game.StatType;
import com.clubrank.model.Appearance;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.PlayerStats;

/**
 * Leaderboards, records, head-to-head and profiles. It only reads. Totals are counted from the matches
 * each time, so a corrected result can never leave an old total behind.
 */
@Service
@Transactional(readOnly = true)
public class StatsService {

    private final MatchRepository matches;
    private final RatingRepository ratings;
    private final RecordRepository records;
    private final ParticipantRepository participants;
    private final RuleBook rules;

    public StatsService(MatchRepository matches, RatingRepository ratings, RecordRepository records,
            ParticipantRepository participants, RuleBook rules) {
        this.matches = matches;
        this.ratings = ratings;
        this.records = records;
        this.participants = participants;
        this.rules = rules;
    }

    public List<LeaderboardRow> ratingLeaderboard(Mode mode) {
        return ranked(ratings.currentRatings(mode), false);
    }

    /** Players by one statistic of the game, such as "goals". */
    public List<LeaderboardRow> statLeaderboard(Mode mode, String statName) {
        StatType stat = rules.game(mode.game()).statTypes().stream()
                .filter(type -> type.name().equals(statName))
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(mode.game() + " has no statistic " + statName));

        Map<Long, List<PlayerStats>> statsByPlayer = new HashMap<>();
        for (Match match : matches.findPlayed(mode)) {
            for (MatchEntry side : match.entries()) {
                for (Appearance appearance : side.appearances()) {
                    if (appearance.stats() != null) {
                        statsByPlayer.computeIfAbsent(appearance.playerId(), id -> new ArrayList<>())
                                .add(appearance.stats());
                    }
                }
            }
        }
        Map<Long, Double> values = new HashMap<>();
        statsByPlayer.forEach((id, stats) -> stat.of(stats).ifPresent(value -> values.put(id, value)));
        return ranked(values, stat.lowerIsBetter());
    }

    public List<ClubRecord> records(Mode mode) {
        return records.findByMode(mode);
    }

    public HeadToHead headToHead(Mode mode, long first, long second) {
        if (first == second) {
            throw new InvalidInputException("Head-to-head needs two different competitors");
        }
        find(first);
        find(second);
        Game game = rules.game(mode.game());
        int firstWins = 0;
        int draws = 0;
        int secondWins = 0;
        for (Match match : matches.findPlayed(mode)) {
            Optional<MatchEntry> a = sideOf(game, match, first);
            Optional<MatchEntry> b = sideOf(game, match, second);
            // Team mates are on the same side, so they did not play against each other.
            if (a.isEmpty() || b.isEmpty() || a.get() == b.get()) {
                continue;
            }
            double result = game.duel(a.get(), b.get());
            if (result == 1) {
                firstWins++;
            } else if (result == 0) {
                secondWins++;
            } else {
                draws++;
            }
        }
        return new HeadToHead(firstWins, draws, secondWins);
    }

    public Profile profile(long participantId, Mode mode) {
        Participant participant = find(participantId);
        Game game = rules.game(mode.game());
        List<Match> played = new ArrayList<>();
        List<PlayerStats> own = new ArrayList<>();
        int wins = 0;
        int draws = 0;
        int losses = 0;
        for (Match match : matches.findPlayed(mode)) {
            Optional<MatchEntry> side = sideOf(game, match, participantId);
            if (side.isEmpty()) {
                continue;
            }
            played.add(match);
            Optional<MatchEntry> winner = game.winner(match);
            if (winner.isEmpty()) {
                draws++;
            } else if (winner.get() == side.get()) {
                wins++;
            } else {
                losses++;
            }
            own.addAll(statsOf(side.get(), participantId));
        }

        // Friendlies are shown in the list, but count for nothing above.
        List<Match> history = Stream.concat(
                        played.stream(),
                        matches.findFriendlies(mode).stream()
                                .filter(match -> sideOf(game, match, participantId).isPresent()))
                .sorted(Comparator.comparing(Match::playedAt).thenComparingLong(Match::id))
                .toList();

        Map<String, Double> stats = new LinkedHashMap<>();
        for (StatType type : game.statTypes()) {
            type.of(own).ifPresent(value -> stats.put(type.name(), value));
        }
        List<ClubRecord> held = records.findByMode(mode).stream()
                .filter(record -> record.participantId() == participantId)
                .toList();
        return new Profile(participant, ratings.history(participantId, mode), wins, draws, losses, stats, held,
                history);
    }

    private Participant find(long id) {
        Participant participant = participants.findByIds(List.of(id)).get(id);
        if (participant == null) {
            throw new NotFoundException("There is no participant with id " + id);
        }
        return participant;
    }

    // The side a player or team was on. A player may be on it through a lineup, or only as one of those
    // who played for a team.
    private Optional<MatchEntry> sideOf(Game game, Match match, long id) {
        return game.sidesThatPlayed(match).stream()
                .filter(side -> side.participant().competitorIds().contains(id)
                        || side.appearances().stream().anyMatch(appearance -> appearance.playerId() == id))
                .findFirst();
    }

    // A team gets the stats of everyone who played for it, a player only their own.
    private List<PlayerStats> statsOf(MatchEntry side, long id) {
        return side.appearances().stream()
                .filter(appearance -> side.participant().id() == id || appearance.playerId() == id)
                .map(Appearance::stats)
                .filter(Objects::nonNull)
                .toList();
    }

    private List<LeaderboardRow> ranked(Map<Long, Double> values, boolean lowerIsBetter) {
        Map<Long, Participant> found = participants.findByIds(values.keySet());
        Comparator<Long> byValue = Comparator.comparing(values::get);
        if (!lowerIsBetter) {
            byValue = byValue.reversed();
        }
        List<Long> ordered = values.keySet().stream()
                .sorted(byValue.thenComparing(id -> found.get(id).displayName()))
                .toList();

        List<LeaderboardRow> rows = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Long id = ordered.get(i);
            boolean sharesRank = i > 0 && values.get(ordered.get(i - 1)).equals(values.get(id));
            rows.add(new LeaderboardRow(sharesRank ? rows.get(i - 1).rank() : i + 1, found.get(id), values.get(id)));
        }
        return rows;
    }
}
