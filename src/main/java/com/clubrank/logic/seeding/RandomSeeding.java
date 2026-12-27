package com.clubrank.logic.seeding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.springframework.stereotype.Component;

import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.SeedingType;

/** A draw: every order is equally likely. */
@Component
public class RandomSeeding implements SeedingStrategy {

    private final Random random;

    // Injected, so that a test can give one whose shuffle it knows.
    public RandomSeeding(Random random) {
        this.random = random;
    }

    @Override
    public SeedingType type() {
        return SeedingType.RANDOM;
    }

    @Override
    public List<Participant> seed(List<Participant> entries, Mode mode) {
        List<Participant> shuffled = new ArrayList<>(entries);
        Collections.shuffle(shuffled, random);
        return shuffled;
    }
}
