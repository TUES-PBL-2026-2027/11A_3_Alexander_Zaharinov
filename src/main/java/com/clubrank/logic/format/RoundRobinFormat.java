package com.clubrank.logic.format;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Participant;

/**
 * Everyone plays everyone once. Who meets whom depends only on the seeds, never on the results, so a
 * correction cannot change any pairing and checkCorrection has nothing to check.
 */
@Component
public class RoundRobinFormat implements TournamentFormat {

    private static final int WIN_POINTS = 3;
    private static final int DRAW_POINTS = 1;

    // One line of the table.
    private record Row(Participant participant, int points, int scored, int conceded) {

        int difference() {
            return scored - conceded;
        }
    }

    private static final Comparator<Row> BEST_FIRST = Comparator.comparingInt(Row::points)
            .thenComparingInt(Row::difference)
            .thenComparingInt(Row::scored)
            .reversed();

    @Override
    public FormatType type() {
        return FormatType.ROUND_ROBIN;
    }

    @Override
    public boolean needsWinner() {
        return false;
    }

    @Override
    public List<Pairing> createFirstRound(List<Participant> entriesBySeed, List<Long> trackIds) {
        return pairings(entriesBySeed, 1);
    }

    @Override
    public List<Pairing> nextRound(TournamentState state) {
        int round = state.matches().stream().mapToInt(Match::round).max().orElse(0);
        boolean stillPlaying = state.matches().stream()
                .anyMatch(match -> match.round() == round && match.playedAt() == null);
        if (round == 0 || round >= rounds(state.entriesBySeed().size()) || stillPlaying) {
            return List.of();
        }
        return pairings(state.entriesBySeed(), round + 1);
    }

    // By points, then goal difference, then goals scored. Whoever is equal in all three shares a rank.
    @Override
    public List<Standing> standings(TournamentState state) {
        List<Row> table = state.entriesBySeed().stream()
                .map(entry -> row(state, entry))
                .sorted(BEST_FIRST)
                .toList();
        List<Standing> standings = new ArrayList<>();
        for (int i = 0; i < table.size(); i++) {
            boolean sharesRank = i > 0 && BEST_FIRST.compare(table.get(i - 1), table.get(i)) == 0;
            standings.add(new Standing(sharesRank ? standings.get(i - 1).rank() : i + 1,
                    table.get(i).participant(), table.get(i).points()));
        }
        return standings;
    }

    // The circle method: the first place stays, the others move one place further each round.
    // Then the first plays the last, the second plays the second-last, and so on.
    private List<Pairing> pairings(List<Participant> entries, int round) {
        List<Participant> places = new ArrayList<>(entries);
        if (places.size() % 2 != 0) {
            places.add(null); // the empty place: whoever meets it rests this round
        }
        Collections.rotate(places.subList(1, places.size()), round - 1);

        List<Pairing> pairings = new ArrayList<>();
        for (int slot = 0; slot < places.size() / 2; slot++) {
            Participant first = places.get(slot);
            Participant second = places.get(places.size() - 1 - slot);
            if (first != null && second != null) {
                pairings.add(new Pairing(round, slot, null, List.of(first, second)));
            }
        }
        return pairings;
    }

    // Everyone needs an opponent in turn: 4 entries take 3 rounds. 5 take 5, because one rests each time.
    private int rounds(int entries) {
        return entries % 2 == 0 ? entries - 1 : entries;
    }

    private Row row(TournamentState state, Participant entry) {
        int points = 0;
        int scored = 0;
        int conceded = 0;
        for (Match match : state.matches()) {
            // duel calls an unplayed match a draw, so those are left out here.
            if (match.playedAt() == null) {
                continue;
            }
            for (MatchEntry mine : match.entries()) {
                if (mine.participant().id() != entry.id()) {
                    continue;
                }
                MatchEntry theirs = match.entries().stream().filter(side -> side != mine).findFirst().orElseThrow();
                double result = state.game().duel(mine, theirs);
                if (result == 1) {
                    points += WIN_POINTS;
                } else if (result == 0.5) {
                    points += DRAW_POINTS;
                }
                scored += mine.score();
                conceded += theirs.score();
            }
        }
        return new Row(entry, points, scored, conceded);
    }
}
