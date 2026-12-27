package com.clubrank;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for tests that need a real database.
 */
@SpringBootTest
public abstract class PostgresTest {

    // Started once by hand and shared by every test class, because starting PostgreSQL is slow.
    // With @Container it would be stopped after each class. Testcontainers removes it when the tests end.
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcClient jdbc;

    // Each test starts from an empty database, so it cannot depend on what another test saved.
    @BeforeEach
    protected void emptyAllTables() {
        String tables = String.join(", ", tableNames());
        jdbc.sql("TRUNCATE " + tables + " RESTART IDENTITY CASCADE").update();
    }

    // Asked from the database, so a new table is emptied without changing this class.
    // Flyway's own table is left alone: it remembers which migrations already ran.
    protected List<String> tableNames() {
        return jdbc.sql("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_type = 'BASE TABLE'
                          AND table_name <> 'flyway_schema_history'
                        """)
                .query(String.class)
                .list();
    }
}
