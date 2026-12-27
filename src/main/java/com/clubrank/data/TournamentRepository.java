package com.clubrank.data;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.clubrank.model.FormatType;
import com.clubrank.model.Mode;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;
import com.clubrank.model.Tournament;

public interface TournamentRepository {

    /** The first id gets seed 1. */
    Tournament create(String name, Mode mode, FormatType format, SeedingType seeding, SideFormingType sideForming,
            Instant createdAt, List<Long> participantIdsBySeed);

    Optional<Tournament> findById(long id);

    /** The best seed first. */
    List<Long> findEntrantIds(long tournamentId);
}
