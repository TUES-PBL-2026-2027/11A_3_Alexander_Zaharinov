package com.clubrank.model;

/** ADR is the average damage per round, and headshotPct the share of kills by headshot, 0 to 100. */
public record Cs2Stats(int kills, int deaths, int assists, double adr, double headshotPct, int mvps)
        implements PlayerStats {

    // Calculated, not typed in. Somebody who never died counts as having died once.
    public double kd() {
        return (double) kills / Math.max(deaths, 1);
    }
}
