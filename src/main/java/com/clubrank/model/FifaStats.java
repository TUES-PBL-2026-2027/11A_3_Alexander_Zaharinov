package com.clubrank.model;

/** The match rating is from 0 to 10, or null when it is not known. */
public record FifaStats(int goals, int assists, int shots, Double matchRating) implements PlayerStats {
}
