package com.clubrank.data.postgres;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.TrackRepository;
import com.clubrank.model.Track;

@Repository
public class PostgresTrackRepository implements TrackRepository {

    private final JdbcClient jdbc;

    public PostgresTrackRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Track create(String name) {
        long id = jdbc.sql("INSERT INTO track (name) VALUES (?) RETURNING id")
                .param(name)
                .query(Long.class)
                .single();
        return new Track(id, name);
    }

    // query(Track.class) fills the record by matching column names to its fields.
    @Override
    public Optional<Track> findByName(String name) {
        return jdbc.sql("SELECT id, name FROM track WHERE name = ?")
                .param(name)
                .query(Track.class)
                .optional();
    }

    @Override
    public List<Track> findAll() {
        return jdbc.sql("SELECT id, name FROM track ORDER BY name")
                .query(Track.class)
                .list();
    }
}
