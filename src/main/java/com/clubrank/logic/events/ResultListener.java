package com.clubrank.logic.events;

import com.clubrank.model.Match;

/**
 * Observer: something that reacts to results. The result is already saved when these are called.
 */
public interface ResultListener {

    void onResultRecorded(Match match);

    void onResultCorrected(Match match);
}
