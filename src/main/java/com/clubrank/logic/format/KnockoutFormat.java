package com.clubrank.logic.format;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.ConflictException;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Participant;

/**
 * Single elimination. The bracket has 2, 4, 8, 16... places. The winner of slot s plays in slot s / 2
 * of the next round, so the slots 0 and 1 lead to slot 0, the slots 2 and 3 to slot 1, and so on.
 */
@Component
public class KnockoutFormat implements TournamentFormat {

    @Override
    public FormatType type() {
        return FormatType.KNOCKOUT;
    }

    @Override
    public boolean needsWinner() {
        return true;
    }

    @Override
    public List<Pairing> createFirstRound(List<Participant> entriesBySeed, List<Long> trackIds) {
        List<Integer> places = seedOrder(entriesBySeed.size());
        List<Pairing> pairings = new ArrayList<>();
        for (int slot = 0; slot < places.size() / 2; slot++) {
            int first = places.get(2 * slot);
            int second = places.get(2 * slot + 1);
            // A seed that does not exist is an empty place. Its opponent has a bye: no match.
            if (first <= entriesBySeed.size() && second <= entriesBySeed.size()) {
                pairings.add(new Pairing(1, slot, null,
                        List.of(entriesBySeed.get(first - 1), entriesBySeed.get(second - 1))));
            }
        }
        return pairings;
    }

    @Override
    public List<Pairing> nextRound(TournamentState state) {
        int round = state.matches().stream().mapToInt(Match::round).max().orElse(0);
        boolean stillPlaying = state.matches().stream()
                .anyMatch(match -> match.round() == round && match.playedAt() == null);
        if (round == 0 || round >= rounds(state) || stillPlaying) {
            return List.of();
        }
        List<Pairing> pairings = new ArrayList<>();
        for (int slot = 0; slot < matchesInRound(state, round + 1); slot++) {
            pairings.add(new Pairing(round + 1, slot, null,
                    List.of(winnerOf(state, round, 2 * slot), winnerOf(state, round, 2 * slot + 1))));
        }
        return pairings;
    }

    // The next match already has the old winner in it, so it cannot be changed once it is played.
    @Override
    public void checkCorrection(TournamentState state, Match corrected) {
        Match saved = state.match(corrected.round(), corrected.slot()).orElseThrow();
        if (winnerId(state, saved).equals(winnerId(state, corrected))) {
            return;
        }
        boolean nextPlayed = state.match(corrected.round() + 1, corrected.slot() / 2)
                .filter(next -> next.playedAt() != null)
                .isPresent();
        if (nextPlayed) {
            throw new ConflictException("The winner cannot change, because the next match is already played");
        }
    }

    // The champion first, then by how far the others got. Before the end, everyone still in shares rank 1.
    @Override
    public List<Standing> standings(TournamentState state) {
        List<Participant> ordered = state.entriesBySeed().stream()
                .sorted(Comparator.comparingInt((Participant entry) -> lostIn(state, entry)).reversed())
                .toList();
        List<Standing> standings = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Participant entry = ordered.get(i);
            boolean sharesRank = i > 0 && lostIn(state, ordered.get(i - 1)) == lostIn(state, entry);
            standings.add(new Standing(sharesRank ? standings.get(i - 1).rank() : i + 1, entry, null));
        }
        return standings;
    }

    // The round in which the entry was knocked out. Still in counts as later than any round.
    private int lostIn(TournamentState state, Participant entry) {
        return state.matches().stream()
                .filter(match -> match.playedAt() != null)
                .filter(match -> match.entries().stream()
                        .anyMatch(side -> side.participant().id() == entry.id()))
                .filter(match -> winnerId(state, match).filter(id -> id != entry.id()).isPresent())
                .mapToInt(Match::round)
                .findFirst()
                .orElse(Integer.MAX_VALUE);
    }

    private Participant winnerOf(TournamentState state, int round, int slot) {
        Optional<Match> match = state.match(round, slot);
        if (match.isPresent()) {
            return state.game().winner(match.get()).orElseThrow().participant();
        }
        // Only round 1 can miss a match: a bye. The entry there goes through without playing.
        // The better seed of a pair is always a real entry.
        List<Integer> places = seedOrder(state.entriesBySeed().size());
        int seed = Math.min(places.get(2 * slot), places.get(2 * slot + 1));
        return state.entriesBySeed().get(seed - 1);
    }

    private Optional<Long> winnerId(TournamentState state, Match match) {
        return state.game().winner(match).map(MatchEntry::participant).map(Participant::id);
    }

    // The seeds in bracket order. Each step doubles the bracket and gives every seed an opponent,
    // so that the best seeds can only meet late.
    private List<Integer> seedOrder(int entries) {
        List<Integer> order = List.of(1);
        while (order.size() < entries) {
            List<Integer> doubled = new ArrayList<>();
            for (int seed : order) {
                doubled.add(seed);
                doubled.add(2 * order.size() + 1 - seed);
            }
            order = doubled;
        }
        return order;
    }

    // 2 places are 1 round, 4 places are 2, 8 places are 3.
    private int rounds(TournamentState state) {
        return Integer.numberOfTrailingZeros(seedOrder(state.entriesBySeed().size()).size());
    }

    private int matchesInRound(TournamentState state, int round) {
        return seedOrder(state.entriesBySeed().size()).size() >> round;
    }
}
