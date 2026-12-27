package com.clubrank.model;

/** What one player did in one match. Each game has its own kind. */
public sealed interface PlayerStats permits FifaStats, Cs2Stats, F1Stats {
}
