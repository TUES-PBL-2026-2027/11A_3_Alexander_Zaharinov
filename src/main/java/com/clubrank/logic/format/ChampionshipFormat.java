package com.clubrank.logic.format;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import com.clubrank.data.ParticipantRepository;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Appearance;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Participant;

/** A series of races. The calendar is known from the start, so all races are created at once. */
@Component
public class ChampionshipFormat implements TournamentFormat {

    private static final int[] POINTS = {25, 18, 15, 12, 10, 8, 6, 4, 2, 1};
    private static final int FASTEST_LAP_POINTS = 1;

    // What a driver or a team has collected. finishes[1] counts the wins, finishes[2] the 2nd places...
    private static final class Tally {
        private final int[] finishes;
        private int points;

        private Tally(int drivers) {
            finishes = new int[drivers + 1];
        }
    }

    private final ParticipantRepository participants;

    public ChampionshipFormat(ParticipantRepository participants) {
        this.participants = participants;
    }

    @Override
    public FormatType type() {
        return FormatType.CHAMPIONSHIP;
    }

    @Override
    public boolean needsWinner() {
        return false;
    }

    @Override
    public void checkTracks(List<Long> trackIds) {
        if (trackIds.isEmpty()) {
            throw new InvalidInputException("A championship needs at least one track");
        }
    }

    // Race 1 is round 1. Every driver is entered in every race, and may still miss one.
    @Override
    public List<Pairing> createFirstRound(List<Participant> entriesBySeed, List<Long> trackIds) {
        List<Pairing> races = new ArrayList<>();
        for (int i = 0; i < trackIds.size(); i++) {
            races.add(new Pairing(i + 1, 0, trackIds.get(i), entriesBySeed));
        }
        return races;
    }

    @Override
    public List<Pairing> nextRound(TournamentState state) {
        return List.of();
    }

    @Override
    public List<Standing> standings(TournamentState state) {
        Map<Long, Tally> tallies = new HashMap<>();
        state.entriesBySeed().forEach(driver -> tallies.put(driver.id(), newTally(state)));
        score(state, tallies, (driver, stats) -> driver);
        Map<Long, Participant> drivers = new LinkedHashMap<>();
        state.entriesBySeed().forEach(driver -> drivers.put(driver.id(), driver));
        return ranked(drivers, tallies);
    }

    // A team gets the points of whoever drove for it on the day, not of who is in it now.
    @Override
    public List<Standing> teamStandings(TournamentState state) {
        Map<Long, Tally> tallies = new HashMap<>();
        score(state, tallies, (driver, stats) -> stats.teamId());
        return ranked(participants.findByIds(tallies.keySet()), tallies);
    }

    private interface Scorer {
        /** Who the result counts for, or null for nobody. */
        Long of(long driver, F1Stats stats);
    }

    private void score(TournamentState state, Map<Long, Tally> tallies, Scorer scorer) {
        for (Match race : state.matches()) {
            if (race.playedAt() == null) {
                continue;
            }
            Map<Long, F1Stats> results = new HashMap<>();
            for (MatchEntry side : race.entries()) {
                for (Appearance appearance : side.appearances()) {
                    results.put(appearance.playerId(), (F1Stats) appearance.stats());
                }
            }
            Long fastest = fastestLap(results);
            results.forEach((driver, stats) -> {
                Long holder = scorer.of(driver, stats);
                if (holder == null) {
                    return;
                }
                Tally tally = tallies.computeIfAbsent(holder, id -> newTally(state));
                if (!stats.dnf()) {
                    tally.finishes[stats.finishPosition()]++;
                    if (stats.finishPosition() <= POINTS.length) {
                        tally.points += POINTS[stats.finishPosition() - 1];
                    }
                }
                // Always given, even to somebody who did not finish.
                if (driver.equals(fastest)) {
                    tally.points += FASTEST_LAP_POINTS;
                }
            });
        }
    }

    // The quickest lap. With equal times it goes to who finished higher. Null when no lap was noted.
    private Long fastestLap(Map<Long, F1Stats> results) {
        return results.entrySet().stream()
                .filter(result -> result.getValue().bestLapMs() != null)
                .min(Comparator.comparingInt((Map.Entry<Long, F1Stats> result) -> result.getValue().bestLapMs())
                        .thenComparingInt(result -> result.getValue().finishPosition()))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private Tally newTally(TournamentState state) {
        return new Tally(state.entriesBySeed().size());
    }

    // By points, then by who has more wins, then more 2nd places, and so on.
    private List<Standing> ranked(Map<Long, Participant> who, Map<Long, Tally> tallies) {
        Comparator<Participant> bestFirst = Comparator
                .comparing((Function<Participant, Tally>) one -> tallies.get(one.id()), (a, b) -> {
                    int byPoints = Integer.compare(b.points, a.points);
                    return byPoints != 0 ? byPoints : Arrays.compare(b.finishes, a.finishes);
                });
        List<Participant> ordered = who.values().stream()
                .sorted(bestFirst.thenComparingLong(Participant::id))
                .toList();

        List<Standing> standings = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Participant one = ordered.get(i);
            boolean sharesRank = i > 0 && bestFirst.compare(ordered.get(i - 1), one) == 0;
            standings.add(new Standing(sharesRank ? standings.get(i - 1).rank() : i + 1, one,
                    tallies.get(one.id()).points));
        }
        return standings;
    }
}
