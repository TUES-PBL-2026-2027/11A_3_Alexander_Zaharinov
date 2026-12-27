package com.clubrank.logic.records;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.clubrank.logic.game.Game;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.RecordType;

/**
 * Reads the matches of one mode, the oldest first, and keeps the records that stand. A new book is
 * made every time, so it holds nothing from before a correction.
 */
public class RecordBook {

    // Records with the same key compete with each other. A personal best competes only with the
    // earlier times of the same player, so for it the holder is part of the key.
    private record Key(RecordType type, Long trackId, Long holder) {
    }

    private final Game game;
    // The list has more than one record only when several reached the value in the same match.
    private final Map<Key, List<ClubRecord>> best = new LinkedHashMap<>();
    private final Map<Long, Integer> streaks = new HashMap<>();

    public RecordBook(Game game) {
        this.game = game;
    }

    public void add(Match match) {
        game.recordCandidates(match).forEach(this::offer);
        countStreaks(match);
    }

    public List<ClubRecord> records() {
        return best.values().stream().flatMap(List::stream).toList();
    }

    // A win makes the streak one longer. A draw or a loss ends it.
    private void countStreaks(Match match) {
        Optional<MatchEntry> winner = game.winner(match);
        for (MatchEntry side : game.sidesThatPlayed(match)) {
            boolean won = winner.filter(entry -> entry == side).isPresent();
            for (long id : side.participant().competitorIds()) {
                if (won) {
                    int streak = streaks.merge(id, 1, Integer::sum);
                    offer(new ClubRecord(RecordType.LONGEST_WIN_STREAK, match.mode(), null, id, match.id(), streak));
                } else {
                    streaks.remove(id);
                }
            }
        }
    }

    private void offer(ClubRecord candidate) {
        if (candidate.value() <= 0) {
            return;
        }
        Long holder = candidate.type() == RecordType.PERSONAL_BEST_LAP ? candidate.participantId() : null;
        Key key = new Key(candidate.type(), candidate.trackId(), holder);
        List<ClubRecord> standing = best.get(key);

        if (standing == null || beats(candidate, standing.get(0))) {
            best.put(key, new ArrayList<>(List.of(candidate)));
        } else if (candidate.value() == standing.get(0).value() && candidate.matchId() == standing.get(0).matchId()) {
            // Equalling an older record changes nothing: the first holder keeps it.
            standing.add(candidate);
        }
    }

    private boolean beats(ClubRecord candidate, ClubRecord standing) {
        return candidate.type().lowerIsBetter()
                ? candidate.value() < standing.value()
                : candidate.value() > standing.value();
    }
}
