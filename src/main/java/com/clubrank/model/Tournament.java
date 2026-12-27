package com.clubrank.model;

import java.time.Instant;

/** The columns of the tournament table. sideForming is null unless the sides are formed for the tournament. */
public record Tournament(long id, String name, Mode mode, FormatType format, SeedingType seeding,
        SideFormingType sideForming, Instant createdAt) {
}
