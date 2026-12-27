package com.clubrank.logic.format;

import java.util.List;

import com.clubrank.model.Participant;

/** A match that should exist. Rounds start at 1 and slots at 0. The track is only used by races. */
public record Pairing(int round, int slot, Long trackId, List<Participant> participants) {

    public Pairing {
        participants = List.copyOf(participants);
    }
}
