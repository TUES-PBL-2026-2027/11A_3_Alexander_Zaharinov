package com.clubrank.logic.events;

import org.springframework.stereotype.Component;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.RecordRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.records.RecordBook;
import com.clubrank.model.Match;
import com.clubrank.model.Mode;

/** Keeps the club records up to date. */
@Component
public class RecordTracker implements ResultListener {

    private final MatchRepository matches;
    private final RecordRepository records;
    private final RuleBook rules;

    public RecordTracker(MatchRepository matches, RecordRepository records, RuleBook rules) {
        this.matches = matches;
        this.records = records;
        this.rules = rules;
    }

    @Override
    public void onResultRecorded(Match match) {
        rebuild(match.mode());
    }

    @Override
    public void onResultCorrected(Match match) {
        rebuild(match.mode());
    }

    // Always from the whole history: a streak needs the earlier matches, and after a correction an
    // older record may stand again. A club has few enough matches for this to be fast.
    private void rebuild(Mode mode) {
        RecordBook book = new RecordBook(rules.game(mode.game()));
        matches.findPlayed(mode).forEach(book::add);
        records.replaceAll(mode, book.records());
    }
}
