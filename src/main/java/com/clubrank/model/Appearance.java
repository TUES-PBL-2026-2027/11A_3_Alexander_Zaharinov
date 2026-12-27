package com.clubrank.model;

/** A player who actually played. The stats are null when nobody wrote them down. */
public record Appearance(long playerId, PlayerStats stats) {
}
