package com.clubrank.logic.seeding;

import java.util.List;

import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.SeedingType;

/** Strategy: one way of deciding who gets which seed. */
public interface SeedingStrategy {

    SeedingType type();

    /**
     * The entries with the best seed first. The given list is in the order of signing up, which
     * equal entries keep. It is not changed.
     */
    List<Participant> seed(List<Participant> entries, Mode mode);
}
