package com.clubrank.data.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.data.PlayerRepository;
import com.clubrank.model.Player;

class PostgresPlayerRepositoryTest extends PostgresTest {

    @Autowired
    private PlayerRepository players;

    @Test
    void savesAndReadsBack() {
        Player ana = players.create("Ana", 85, 70);

        assertEquals(new Player(ana.id(), "Ana", 85, 70), players.findById(ana.id()).orElseThrow());
        assertEquals(ana, players.findByNickname("Ana").orElseThrow());
    }

    @Test
    void missingRatingsStayNullAndDoNotBecomeZero() {
        Player ana = players.create("Ana", null, null);

        Player read = players.findById(ana.id()).orElseThrow();

        assertNull(read.fifaRating());
        assertNull(read.f1Rating());
    }

    @Test
    void updateChangesEveryField() {
        Player ana = players.create("Ana", 85, null);
        Player changed = new Player(ana.id(), "Anna", null, 60);

        players.update(changed);

        assertEquals(changed, players.findById(ana.id()).orElseThrow());
    }

    @Test
    void listsPlayersByNickname() {
        Player boris = players.create("Boris", null, null);
        Player ana = players.create("Ana", null, null);

        assertEquals(List.of(ana, boris), players.findAll());
    }

    @Test
    void findsNothingForAnUnknownPlayer() {
        assertTrue(players.findById(99).isEmpty());
        assertTrue(players.findByNickname("Nobody").isEmpty());
    }
}
