package com.clubrank.model;

import java.util.List;

/**
 * Anything that can enter a tournament or play a match.
 * Sealed: these three are the only kinds, the same three the database allows.
 */
public sealed interface Participant permits Player, Team, Lineup {

    long id();

    String displayName();

    /** The ids that get the ratings and records when this participant plays. */
    List<Long> competitorIds();
}
