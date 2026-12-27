package com.clubrank.logic.format;

import com.clubrank.model.Participant;

/**
 * A place in a tournament. Participants who did equally well have the same rank.
 *
 * @param points null in formats without points
 */
public record Standing(int rank, Participant participant, Integer points) {
}
