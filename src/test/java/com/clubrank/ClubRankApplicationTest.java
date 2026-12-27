package com.clubrank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

class ClubRankApplicationTest extends PostgresTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void applicationStarts() {
        assertNotNull(context.getBean(ClubRankApplication.class));
    }

    @Test
    void migrationCreatesTheSixteenTables() {
        assertEquals(16, tableNames().size());
    }
}
