package com.clubrank.data;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.clubrank.model.Participant;

public interface ParticipantRepository {

    /** Players, teams and lineups by id. Ids that do not exist are left out. */
    Map<Long, Participant> findByIds(Collection<Long> ids);

    /** Saves a new lineup and returns its id. */
    long createLineup(List<Long> playerIds);
}
