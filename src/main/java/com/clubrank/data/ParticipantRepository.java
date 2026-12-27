package com.clubrank.data;

import java.util.Collection;
import java.util.Map;

import com.clubrank.model.Participant;

public interface ParticipantRepository {

    /** Players, teams and lineups by id. Ids that do not exist are left out. */
    Map<Long, Participant> findByIds(Collection<Long> ids);
}
