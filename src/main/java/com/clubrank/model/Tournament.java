package com.clubrank.model;

import java.time.Instant;

/** The columns of the tournament table. Side forming comes with the bigger FIFA modes. */
public record Tournament(long id, String name, Mode mode, FormatType format, SeedingType seeding,
        Instant createdAt) {
}
