package com.clubrank.data.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.data.TrackRepository;
import com.clubrank.model.Track;

class PostgresTrackRepositoryTest extends PostgresTest {

    @Autowired
    private TrackRepository tracks;

    @Test
    void savesAndListsByName() {
        Track spa = tracks.create("Spa");
        Track monza = tracks.create("Monza");

        assertEquals(List.of(monza, spa), tracks.findAll());
        assertEquals(spa, tracks.findByName("Spa").orElseThrow());
        assertTrue(tracks.findByName("Imola").isEmpty());
    }
}
