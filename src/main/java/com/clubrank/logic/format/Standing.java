package com.clubrank.logic.format;

import com.clubrank.model.Participant;

/** A place in a tournament. Participants who did equally well have the same rank. */
public record Standing(int rank, Participant participant) {
}
